"""Automated integration tests for the Antigravity Companion Bridge server."""

import asyncio
import json
import pathlib
import tempfile
import unittest
import urllib.request

from server import BridgeServer, DISCOVERY_MAGIC, start_discovery_server


class BridgeServerTests(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self) -> None:
        self.tmpdir = tempfile.TemporaryDirectory()
        root = pathlib.Path(self.tmpdir.name)
        (root / "sample.kt").write_text("fun main() = println(\"Antigravity\")", encoding="utf-8")
        self.bridge = BridgeServer(
            host="127.0.0.1",
            port=0,
            workspace=root,
            data_dir=root / "data",
            token="test-secret",
            gemini_api_key="",
            enable_agy_cli=False,
            binding_id="a17-test",
            bound_device_name="Samsung Galaxy A17",
        )
        self.server = await asyncio.start_server(self.bridge.handle_client, "127.0.0.1", 0)
        self.port = self.server.sockets[0].getsockname()[1]
        self.base = f"http://127.0.0.1:{self.port}"

    async def asyncTearDown(self) -> None:
        self.server.close()
        await self.server.wait_closed()
        self.tmpdir.cleanup()

    def _req(self, method: str, path: str, body: dict | None = None, auth: bool = True) -> tuple[int, dict]:
        headers = {"Content-Type": "application/json"}
        if auth:
            headers["Authorization"] = "Bearer test-secret"
        data = json.dumps(body).encode("utf-8") if body is not None else None
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        req = urllib.request.Request(self.base + path, data=data, headers=headers, method=method)
        try:
            with opener.open(req, timeout=10) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            raw = err.read().decode("utf-8", errors="replace")
            return err.code, (json.loads(raw) if raw.strip().startswith("{") else {"raw": raw})

    async def test_health_auth_and_conversation_lifecycle(self) -> None:
        status, health = await asyncio.to_thread(self._req, "GET", "/api/v1/health", None, False)
        self.assertEqual(status, 200)
        self.assertEqual(health["status"], "ok")
        self.assertTrue(health["authRequired"])

        # Unauthorized should be rejected
        status, _ = await asyncio.to_thread(self._req, "GET", "/api/v1/conversations", None, False)
        self.assertEqual(status, 401)

        # Create conversation
        status, created = await asyncio.to_thread(
            self._req, "POST", "/api/v1/conversations", {"title": "Android Client Test", "model": "gemini-2.5-flash"}
        )
        self.assertEqual(status, 201)
        conv_id = created["conversation"]["id"]

        # Update conversation (pin + star)
        status, updated = await asyncio.to_thread(
            self._req, "PATCH", f"/api/v1/conversations/{conv_id}", {"pinned": True, "starred": True}
        )
        self.assertEqual(status, 200)
        self.assertTrue(updated["conversation"]["pinned"])
        self.assertTrue(updated["conversation"]["starred"])

        # Stream chat SSE (falls back to setup message when no key is set)
        def stream_chat() -> list[tuple[str, dict]]:
            req = urllib.request.Request(
                f"{self.base}/api/v1/conversations/{conv_id}/chat",
                data=json.dumps({"prompt": "Привет, Antigravity!"}).encode("utf-8"),
                headers={"Content-Type": "application/json", "Authorization": "Bearer test-secret"},
                method="POST",
            )
            events: list[tuple[str, dict]] = []
            current_event = "message"
            opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
            with opener.open(req, timeout=10) as resp:
                for raw in resp:
                    line = raw.decode("utf-8").strip()
                    if line.startswith("event:"):
                        current_event = line[6:].strip()
                    elif line.startswith("data:"):
                        events.append((current_event, json.loads(line[5:].strip())))
            return events

        events = await asyncio.to_thread(stream_chat)
        event_types = [e[0] for e in events]
        self.assertIn("thought_delta", event_types)
        self.assertIn("text_delta", event_types)
        self.assertIn("done", event_types)

        # Verify workspace files
        status, ws = await asyncio.to_thread(self._req, "GET", "/api/v1/workspace/files")
        self.assertEqual(status, 200)
        self.assertTrue(any(f["path"] == "sample.kt" for f in ws["files"]))

        # Delete conversation
        status, deleted = await asyncio.to_thread(self._req, "DELETE", f"/api/v1/conversations/{conv_id}")
        self.assertEqual(status, 200)
        self.assertTrue(deleted["deleted"])

    async def test_agy_cmd_includes_accept_edits_and_unlimited_timeout(self) -> None:
        self.bridge.agy_bin = "agy"
        cmd = self.bridge._build_agy_cmd(
            {"agyConversationId": "abc-123"},
            "hello",
            "gemini-4-neon-xhigh",
        )
        self.assertIn("--mode", cmd)
        self.assertEqual(cmd[cmd.index("--mode") + 1], "accept-edits")
        self.assertIn("--print-timeout", cmd)
        self.assertEqual(cmd[cmd.index("--print-timeout") + 1], "0")
        self.assertIn("--conversation", cmd)
        self.assertEqual(cmd[cmd.index("--conversation") + 1], "abc-123")

    async def test_client_disconnect_still_persists_assistant_message(self) -> None:
        status, created = await asyncio.to_thread(
            self._req, "POST", "/api/v1/conversations", {"title": "Disconnect Resilience"}
        )
        self.assertEqual(status, 201)
        conv_id = created["conversation"]["id"]

        # Open a raw socket, send chat request, read first chunk, then drop connection immediately
        reader, writer = await asyncio.open_connection("127.0.0.1", self.port)
        body = json.dumps({"prompt": "Сохрани ответ даже если клиент отвалился"}).encode("utf-8")
        req = (
            f"POST /api/v1/conversations/{conv_id}/chat HTTP/1.1\r\n"
            f"Host: 127.0.0.1:{self.port}\r\n"
            "Authorization: Bearer test-secret\r\n"
            "Content-Type: application/json\r\n"
            f"Content-Length: {len(body)}\r\n"
            "\r\n"
        ).encode("utf-8") + body
        writer.write(req)
        await writer.drain()
        await reader.read(64)
        writer.close()
        await writer.wait_closed()

        # Wait briefly for background turn completion
        for _ in range(30):
            conv = self.bridge.store.get(conv_id)
            if conv and conv.get("runState") == "RUN_STATE_IDLE" and len(conv.get("messages", [])) >= 2:
                break
            await asyncio.sleep(0.05)

        conv = self.bridge.store.get(conv_id)
        assert conv is not None
        self.assertEqual(conv["runState"], "RUN_STATE_IDLE")
        roles = [m["role"] for m in conv["messages"]]
        self.assertEqual(roles, ["user", "assistant"])
        self.assertTrue(len(conv["messages"][1]["content"]) > 20)

    async def test_health_reports_binding_and_udp_discovery_replies(self) -> None:
        status, health_unauth = await asyncio.to_thread(self._req, "GET", "/api/v1/health", None, False)
        self.assertEqual(status, 200)
        self.assertEqual(health_unauth["bindingId"], "a17-test")
        self.assertEqual(health_unauth["boundDevice"], "Samsung Galaxy A17")
        self.assertFalse(health_unauth["authenticated"])

        status, health_auth = await asyncio.to_thread(self._req, "GET", "/api/v1/health", None, True)
        self.assertEqual(status, 200)
        self.assertTrue(health_auth["authenticated"])

        # Test UDP discovery protocol on an ephemeral port
        import socket
        probe_sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        probe_sock.bind(("127.0.0.1", 0))
        disc_port = probe_sock.getsockname()[1]
        probe_sock.close()

        self.bridge.port = self.port
        transport = await start_discovery_server(self.bridge, disc_port)
        self.assertIsNotNone(transport)
        try:
            def send_and_recv() -> dict:
                s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
                s.settimeout(2.0)
                try:
                    s.sendto(DISCOVERY_MAGIC + b":a17-test", ("127.0.0.1", disc_port))
                    data, _ = s.recvfrom(4096)
                    return json.loads(data.decode("utf-8"))
                finally:
                    s.close()

            reply = await asyncio.to_thread(send_and_recv)
            self.assertEqual(reply["port"], self.port)
            self.assertEqual(reply["bindingId"], "a17-test")
            self.assertNotIn("token", reply)
        finally:
            assert transport is not None
            transport.close()


if __name__ == "__main__":
    unittest.main()
