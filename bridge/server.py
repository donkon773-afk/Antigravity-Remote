#!/usr/bin/env python3
"""
Antigravity Companion Bridge Server
===================================
Lightweight async HTTP + SSE companion server that bridges the native Android
Antigravity client to:
  1. Installed `agy` CLI (`agy models` + `agy -p --output-format stream-json`)
     giving direct access to ALL signed-in Antigravity models (Gemini 4 Neon /
     Carbon / Hydrogen, Orchestrator, Claude Opus 5.5, Claude Sonnet 5.5) with
     real-time token streaming, tool call telemetry, and persistent conversations
     — NO separate Gemini API key required!
  2. Google Antigravity Python SDK (`google-antigravity`) when installed.
  3. Direct Gemini API SSE fallback (`GEMINI_API_KEY`).
  4. Local Antigravity Desktop sessions & artifacts (`~/.gemini/antigravity/brain`).

Zero external dependencies are required to launch the bridge.
"""

from __future__ import annotations

import argparse
import asyncio
import datetime as dt
import importlib.util
import json
import os
import pathlib
import shutil
import socket
import ssl
import time
import traceback
import urllib.error
import urllib.parse
import urllib.request
import uuid
from dataclasses import dataclass, field
from typing import Any, AsyncIterator

DEFAULT_PORT = 8787
DEFAULT_DISCOVERY_PORT = 8788
DEFAULT_HOST = "0.0.0.0"
DISCOVERY_MAGIC = b"AGY_BRIDGE_DISCOVER"


def load_device_binding(data_dir: pathlib.Path) -> dict[str, Any]:
    path = data_dir / "device_binding.json"
    if not path.exists():
        return {}
    try:
        raw = json.loads(path.read_text(encoding="utf-8"))
        return raw if isinstance(raw, dict) else {}
    except Exception:
        return {}

FALLBACK_MODELS = [
    {
        "id": "gemini-4-neon-high",
        "name": "Gemini 4 Neon (High)",
        "provider": "Antigravity (Gemini 4)",
        "supportsThinking": True,
        "badge": "Gemini 4",
    },
    {
        "id": "gemini-4-neon-xhigh",
        "name": "Gemini 4 Neon (XHigh)",
        "provider": "Antigravity (Gemini 4)",
        "supportsThinking": True,
        "badge": "Max",
    },
    {
        "id": "gemini-4-neon-medium",
        "name": "Gemini 4 Neon (Medium)",
        "provider": "Antigravity (Gemini 4)",
        "supportsThinking": True,
        "badge": "Gemini 4",
    },
    {
        "id": "gemini-4-carbon-high",
        "name": "Gemini 4 Carbon (High)",
        "provider": "Antigravity (Gemini 4)",
        "supportsThinking": True,
        "badge": "Gemini 4",
    },
    {
        "id": "gemini-4-hydrogen-high",
        "name": "Gemini 4 Hydrogen (High)",
        "provider": "Antigravity (Gemini 4)",
        "supportsThinking": True,
        "badge": "Fast 4",
    },
    {
        "id": "gemini-4-hydrogen-low",
        "name": "Gemini 4 Hydrogen (Low)",
        "provider": "Antigravity (Gemini 4)",
        "supportsThinking": True,
        "badge": "Instant",
    },
    {
        "id": "claude-opus-5-5-high",
        "name": "Claude Opus 5.5 (High)",
        "provider": "Antigravity (Claude 5.5)",
        "supportsThinking": True,
        "badge": "Claude 5.5",
    },
    {
        "id": "claude-sonnet-5-5-high",
        "name": "Claude Sonnet 5.5 (High)",
        "provider": "Antigravity (Claude 5.5)",
        "supportsThinking": True,
        "badge": "Claude 5.5",
    },
    {
        "id": "gemini-2.5-pro",
        "name": "Gemini 2.5 Pro",
        "provider": "Gemini API",
        "supportsThinking": True,
        "badge": "API",
    },
    {
        "id": "gemini-2.5-flash",
        "name": "Gemini 2.5 Flash",
        "provider": "Gemini API",
        "supportsThinking": True,
        "badge": "API",
    },
]


def utc_now_iso() -> str:
    return dt.datetime.now(dt.timezone.utc).isoformat().replace("+00:00", "Z")


def find_agy_binary() -> str | None:
    return shutil.which("agy")


def has_antigravity_sdk() -> bool:
    return importlib.util.find_spec("google.antigravity") is not None


def classify_model(model_id: str, display_name: str) -> dict[str, Any]:
    low = model_id.lower()
    if "gemini-4-neon" in low:
        provider, badge = "Antigravity • Gemini 4", "Neon 4"
    elif "gemini-4-carbon" in low:
        provider, badge = "Antigravity • Gemini 4", "Carbon 4"
    elif "gemini-4-hydrogen" in low:
        provider, badge = "Antigravity • Gemini 4", "Hydrogen 4"
    elif "orchestrator" in low:
        provider, badge = "Antigravity • Orchestrator", "Orchestrator"
    elif "claude-opus" in low:
        provider, badge = "Antigravity • Anthropic", "Opus 5.5"
    elif "claude-sonnet" in low:
        provider, badge = "Antigravity • Anthropic", "Sonnet 5.5"
    else:
        provider, badge = "Antigravity", "Model"
    return {
        "id": model_id,
        "name": display_name or model_id,
        "provider": provider,
        "supportsThinking": True,
        "badge": badge,
    }


def get_lan_ips() -> list[str]:
    ips: list[str] = []
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            ip = s.getsockname()[0]
            if ip and ip not in ips:
                ips.append(ip)
    except OSError:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if ip and not ip.startswith("127.") and ip not in ips:
                ips.append(ip)
    except OSError:
        pass
    return ips or ["127.0.0.1"]


class ConversationStore:
    """Thread-safe JSON persistence for mobile-created bridge conversations."""

    def __init__(self, data_dir: pathlib.Path) -> None:
        self.data_dir = data_dir
        self.data_dir.mkdir(parents=True, exist_ok=True)
        self.db_path = self.data_dir / "conversations.json"
        self.sdk_save_dir = self.data_dir / "sdk_sessions"
        self.sdk_save_dir.mkdir(parents=True, exist_ok=True)
        self._conversations: dict[str, dict[str, Any]] = {}
        self._load()

    def _load(self) -> None:
        if not self.db_path.exists():
            return
        try:
            raw = json.loads(self.db_path.read_text(encoding="utf-8"))
            if isinstance(raw, dict):
                self._conversations = raw
        except Exception:
            self._conversations = {}

    def _save(self) -> None:
        tmp = self.db_path.with_suffix(".tmp")
        tmp.write_text(
            json.dumps(self._conversations, ensure_ascii=False, indent=2),
            encoding="utf-8",
        )
        tmp.replace(self.db_path)

    def list_conversations(self, include_archived: bool = False) -> list[dict[str, Any]]:
        items = []
        for conv in self._conversations.values():
            if not include_archived and conv.get("archived", False):
                continue
            items.append(self._summary_view(conv))
        pinned = sorted(
            [c for c in items if c.get("pinned")],
            key=lambda c: c.get("updatedAt", ""),
            reverse=True,
        )
        regular = sorted(
            [c for c in items if not c.get("pinned")],
            key=lambda c: c.get("updatedAt", ""),
            reverse=True,
        )
        return pinned + regular

    def _summary_view(self, conv: dict[str, Any]) -> dict[str, Any]:
        messages = conv.get("messages", [])
        last_preview = ""
        if messages:
            last_text = messages[-1].get("content", "")
            last_preview = last_text.strip().replace("\n", " ")[:120]
        return {
            "id": conv["id"],
            "title": conv.get("title") or "Новый диалог",
            "summary": last_preview or conv.get("summary", ""),
            "model": conv.get("model", "gemini-4-neon-high"),
            "workspacePath": conv.get("workspacePath", ""),
            "pinned": bool(conv.get("pinned", False)),
            "starred": bool(conv.get("starred", False)),
            "archived": bool(conv.get("archived", False)),
            "runState": conv.get("runState", "RUN_STATE_IDLE"),
            "source": conv.get("source", "bridge"),
            "sdkConversationId": conv.get("sdkConversationId", ""),
            "agyConversationId": conv.get("agyConversationId", ""),
            "createdAt": conv.get("createdAt", utc_now_iso()),
            "updatedAt": conv.get("updatedAt", utc_now_iso()),
            "messageCount": len(messages),
        }

    def get(self, conv_id: str) -> dict[str, Any] | None:
        return self._conversations.get(conv_id)

    def create(
        self,
        title: str = "",
        model: str = "gemini-4-neon-high",
        workspace_path: str = "",
        system_instructions: str = "",
    ) -> dict[str, Any]:
        now = utc_now_iso()
        conv_id = str(uuid.uuid4())
        conv = {
            "id": conv_id,
            "title": title.strip() or "Новый диалог",
            "summary": "",
            "model": model,
            "workspacePath": workspace_path,
            "systemInstructions": system_instructions,
            "pinned": False,
            "starred": False,
            "archived": False,
            "runState": "RUN_STATE_IDLE",
            "source": "bridge",
            "sdkConversationId": "",
            "agyConversationId": "",
            "createdAt": now,
            "updatedAt": now,
            "messages": [],
        }
        self._conversations[conv_id] = conv
        self._save()
        return conv

    def update(self, conv_id: str, patch: dict[str, Any]) -> dict[str, Any] | None:
        conv = self._conversations.get(conv_id)
        if not conv:
            return None
        for key in (
            "title",
            "model",
            "workspacePath",
            "systemInstructions",
            "pinned",
            "starred",
            "archived",
            "runState",
            "sdkConversationId",
            "agyConversationId",
        ):
            if key in patch and patch[key] is not None:
                conv[key] = patch[key]
        conv["updatedAt"] = utc_now_iso()
        self._save()
        return conv

    def append_message(self, conv_id: str, msg: dict[str, Any]) -> None:
        conv = self._conversations.get(conv_id)
        if not conv:
            return
        conv.setdefault("messages", []).append(msg)
        if (
            msg.get("role") == "user"
            and (not conv.get("title") or conv.get("title") == "Новый диалог")
        ):
            snippet = msg.get("content", "").strip().splitlines()[0][:48]
            if snippet:
                conv["title"] = snippet
        conv["updatedAt"] = utc_now_iso()
        self._save()

    def delete(self, conv_id: str) -> bool:
        if conv_id in self._conversations:
            del self._conversations[conv_id]
            self._save()
            return True
        return False


class DesktopBrainReader:
    """Reads local Antigravity Desktop conversations & artifacts from ~/.gemini/antigravity/brain."""

    def __init__(self, brain_dir: pathlib.Path | None = None) -> None:
        self.brain_dir = brain_dir or (pathlib.Path.home() / ".gemini" / "antigravity" / "brain")

    def list_desktop_conversations(self, limit: int = 30) -> list[dict[str, Any]]:
        if not self.brain_dir.exists():
            return []
        entries: list[dict[str, Any]] = []
        for child in self.brain_dir.iterdir():
            if not child.is_dir():
                continue
            conv_id = child.name
            transcript = child / ".system_generated" / "logs" / "transcript.jsonl"
            artifacts = self._list_artifacts(child)
            mtime = child.stat().st_mtime
            if transcript.exists():
                mtime = max(mtime, transcript.stat().st_mtime)
            title, preview, count = self._peek_transcript(transcript, conv_id)
            entries.append(
                {
                    "id": f"desktop:{conv_id}",
                    "rawId": conv_id,
                    "title": title,
                    "summary": preview,
                    "model": "Antigravity Desktop",
                    "workspacePath": "",
                    "pinned": False,
                    "starred": False,
                    "archived": False,
                    "runState": "RUN_STATE_IDLE",
                    "source": "desktop",
                    "createdAt": dt.datetime.fromtimestamp(child.stat().st_ctime, dt.timezone.utc)
                    .isoformat()
                    .replace("+00:00", "Z"),
                    "updatedAt": dt.datetime.fromtimestamp(mtime, dt.timezone.utc)
                    .isoformat()
                    .replace("+00:00", "Z"),
                    "messageCount": count,
                    "artifactCount": len(artifacts),
                }
            )
        entries.sort(key=lambda e: e["updatedAt"], reverse=True)
        return entries[:limit]

    def _list_artifacts(self, conv_dir: pathlib.Path) -> list[dict[str, Any]]:
        artifacts: list[dict[str, Any]] = []
        for p in sorted(conv_dir.glob("*.md")):
            try:
                stat = p.stat()
                artifacts.append(
                    {
                        "name": p.name,
                        "path": str(p),
                        "sizeBytes": stat.st_size,
                        "updatedAt": dt.datetime.fromtimestamp(stat.st_mtime, dt.timezone.utc)
                        .isoformat()
                        .replace("+00:00", "Z"),
                    }
                )
            except OSError:
                continue
        return artifacts

    def _peek_transcript(self, transcript: pathlib.Path, fallback_id: str) -> tuple[str, str, int]:
        if not transcript.exists():
            return (f"Desktop {fallback_id[:8]}", "Локальная сессия Antigravity", 0)
        title = f"Desktop {fallback_id[:8]}"
        preview = ""
        count = 0
        try:
            with transcript.open("r", encoding="utf-8", errors="replace") as fh:
                for idx, line in enumerate(fh):
                    if idx > 200:
                        break
                    line = line.strip()
                    if not line:
                        continue
                    try:
                        obj = json.loads(line)
                    except json.JSONDecodeError:
                        continue
                    text = self._extract_text(obj)
                    if text:
                        count += 1
                        if count == 1:
                            title = text.splitlines()[0][:52]
                        preview = text.replace("\n", " ")[:120]
        except OSError:
            pass
        return (title, preview, count)

    def _extract_text(self, obj: Any) -> str:
        if isinstance(obj, str):
            return obj.strip()
        if not isinstance(obj, dict):
            return ""
        for key in ("text", "content", "message", "prompt", "user_request"):
            val = obj.get(key)
            if isinstance(val, str) and val.strip():
                return val.strip()
            if isinstance(val, list):
                parts = [self._extract_text(item) for item in val]
                joined = "\n".join(p for p in parts if p)
                if joined:
                    return joined
        return ""

    def read_desktop_messages(self, raw_id: str) -> tuple[list[dict[str, Any]], list[dict[str, Any]]]:
        conv_dir = self.brain_dir / raw_id
        if not conv_dir.exists() or not conv_dir.is_dir():
            return ([], [])
        artifacts = self._list_artifacts(conv_dir)
        transcript = conv_dir / ".system_generated" / "logs" / "transcript.jsonl"
        messages: list[dict[str, Any]] = []
        if transcript.exists():
            try:
                with transcript.open("r", encoding="utf-8", errors="replace") as fh:
                    for idx, line in enumerate(fh):
                        if idx > 250:
                            break
                        line = line.strip()
                        if not line:
                            continue
                        try:
                            obj = json.loads(line)
                        except json.JSONDecodeError:
                            continue
                        text = self._extract_text(obj)
                        if not text:
                            continue
                        role_raw = str(obj.get("role", obj.get("type", "assistant"))).lower()
                        role = "user" if "user" in role_raw else "assistant"
                        messages.append(
                            {
                                "id": f"dt-{idx}",
                                "role": role,
                                "content": text[:8000],
                                "thinking": "",
                                "toolCalls": [],
                                "timestamp": obj.get("timestamp", utc_now_iso()),
                            }
                        )
            except OSError:
                pass
        return (messages, artifacts)

    def read_artifact(self, raw_id: str, name: str) -> str | None:
        safe_name = pathlib.Path(name).name
        target = self.brain_dir / raw_id / safe_name
        if not target.exists() or not target.is_file():
            return None
        try:
            return target.read_text(encoding="utf-8", errors="replace")
        except OSError:
            return None


@dataclass
class ActiveTurn:
    cancel_event: asyncio.Event = field(default_factory=asyncio.Event)
    sdk_response: Any = None
    proc: asyncio.subprocess.Process | None = None


class BridgeServer:
    def __init__(
        self,
        host: str,
        port: int,
        workspace: pathlib.Path,
        data_dir: pathlib.Path,
        token: str = "",
        gemini_api_key: str = "",
        enable_agy_cli: bool = True,
        binding_id: str = "",
        bound_device_name: str = "",
    ) -> None:
        self.host = host
        self.port = port
        self.workspace = workspace
        self.token = token
        self.gemini_api_key = gemini_api_key or os.environ.get("GEMINI_API_KEY", "")
        self.agy_bin = find_agy_binary() if enable_agy_cli else None
        self.binding_id = binding_id
        self.bound_device_name = bound_device_name
        self.store = ConversationStore(data_dir)
        self.desktop = DesktopBrainReader()
        self.active_turns: dict[str, ActiveTurn] = {}
        self._cached_models: list[dict[str, Any]] = []
        self._models_cached_at: float = 0.0

    def _authorized(self, headers: dict[str, str]) -> bool:
        if not self.token:
            return True
        auth = headers.get("authorization", "")
        if auth == f"Bearer {self.token}":
            return True
        if headers.get("x-bridge-token", "") == self.token:
            return True
        return False

    async def fetch_live_models(self) -> list[dict[str, Any]]:
        now = time.monotonic()
        if self._cached_models and (now - self._models_cached_at) < 300:
            return self._cached_models
        if not self.agy_bin:
            return FALLBACK_MODELS
        try:
            proc = await asyncio.create_subprocess_exec(
                self.agy_bin,
                "models",
                stdout=asyncio.subprocess.PIPE,
                stderr=asyncio.subprocess.PIPE,
                stdin=asyncio.subprocess.DEVNULL,
            )
            stdout, _ = await asyncio.wait_for(proc.communicate(), timeout=15.0)
            parsed: list[dict[str, Any]] = []
            for raw_line in stdout.decode("utf-8", errors="replace").splitlines():
                line = raw_line.strip()
                if not line or "\t" not in line:
                    continue
                model_id, display_name = line.split("\t", 1)
                model_id = model_id.strip()
                display_name = display_name.strip()
                if model_id:
                    parsed.append(classify_model(model_id, display_name))
            if parsed:
                self._cached_models = parsed
                self._models_cached_at = now
                return parsed
        except Exception:
            pass
        return self._cached_models or FALLBACK_MODELS

    async def handle_client(
        self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter
    ) -> None:
        try:
            request_line = await asyncio.wait_for(reader.readline(), timeout=30.0)
            if not request_line:
                return
            parts = request_line.decode("utf-8", errors="replace").strip().split(" ")
            if len(parts) < 2:
                await self._send_json(writer, 400, {"error": "Malformed HTTP request"})
                return
            method, raw_path = parts[0].upper(), parts[1]
            parsed = urllib.parse.urlsplit(raw_path)
            path = parsed.path
            query = urllib.parse.parse_qs(parsed.query)

            headers: dict[str, str] = {}
            while True:
                line = await reader.readline()
                if not line or line in (b"\r\n", b"\n"):
                    break
                decoded = line.decode("utf-8", errors="replace").strip()
                if ":" in decoded:
                    k, v = decoded.split(":", 1)
                    headers[k.strip().lower()] = v.strip()

            body_bytes = b""
            content_length = int(headers.get("content-length", "0") or "0")
            if content_length > 0:
                body_bytes = await reader.readexactly(min(content_length, 16 * 1024 * 1024))

            if method == "OPTIONS":
                await self._send_empty(writer, 204)
                return

            if path != "/api/v1/health" and not self._authorized(headers):
                await self._send_json(writer, 401, {"error": "Unauthorized: invalid bridge token"})
                return

            await self._route(method, path, query, headers, body_bytes, writer)
        except (asyncio.IncompleteReadError, ConnectionResetError, ConnectionAbortedError, BrokenPipeError, OSError):
            pass
        except Exception as exc:
            traceback.print_exc()
            if not writer.is_closing():
                try:
                    await self._send_json(writer, 500, {"error": str(exc)})
                except Exception:
                    pass
        finally:
            try:
                writer.close()
                await writer.wait_closed()
            except Exception:
                pass

    async def _route(
        self,
        method: str,
        path: str,
        query: dict[str, list[str]],
        headers: dict[str, str],
        body_bytes: bytes,
        writer: asyncio.StreamWriter,
    ) -> None:
        def parse_json_body() -> dict[str, Any]:
            if not body_bytes:
                return {}
            return json.loads(body_bytes.decode("utf-8"))

        if method == "GET" and path == "/api/v1/health":
            sdk_ready = has_antigravity_sdk()
            agy_ready = bool(self.agy_bin)
            engine = (
                "agy-cli"
                if agy_ready
                else ("antigravity-sdk" if sdk_ready else ("gemini-api" if self.gemini_api_key else "local-sync-only"))
            )
            await self._send_json(
                writer,
                200,
                {
                    "status": "ok",
                    "service": "Antigravity Companion Bridge",
                    "version": "1.2.0",
                    "engine": engine,
                    "agyInstalled": agy_ready,
                    "sdkInstalled": sdk_ready,
                    "geminiKeyConfigured": bool(self.gemini_api_key),
                    "workspace": str(self.workspace),
                    "hostname": socket.gethostname(),
                    "port": self.port,
                    "lanIps": get_lan_ips(),
                    "bindingId": self.binding_id,
                    "boundDevice": self.bound_device_name,
                    "authRequired": bool(self.token),
                    "authenticated": self._authorized(headers),
                    "timestamp": utc_now_iso(),
                },
            )
            return

        if method == "GET" and path == "/api/v1/models":
            models = await self.fetch_live_models()
            await self._send_json(writer, 200, {"models": models})
            return

        if method == "GET" and path == "/api/v1/workspace/files":
            files = self._list_workspace_files(self.workspace, max_files=80)
            await self._send_json(
                writer,
                200,
                {"workspace": str(self.workspace), "files": files},
            )
            return

        if method == "GET" and path == "/api/v1/conversations":
            include_archived = query.get("includeArchived", ["false"])[0].lower() == "true"
            include_desktop = query.get("includeDesktop", ["true"])[0].lower() == "true"
            bridge_convs = self.store.list_conversations(include_archived=include_archived)
            desktop_convs = self.desktop.list_desktop_conversations() if include_desktop else []
            await self._send_json(
                writer,
                200,
                {"conversations": bridge_convs + desktop_convs},
            )
            return

        if method == "POST" and path == "/api/v1/conversations":
            data = parse_json_body()
            conv = self.store.create(
                title=data.get("title", ""),
                model=data.get("model", "gemini-4-neon-high"),
                workspace_path=data.get("workspacePath", str(self.workspace)),
                system_instructions=data.get("systemInstructions", ""),
            )
            await self._send_json(writer, 201, {"conversation": self.store._summary_view(conv)})
            return

        prefix = "/api/v1/conversations/"
        if path.startswith(prefix):
            rest = path[len(prefix) :]
            segments = [urllib.parse.unquote(seg) for seg in rest.split("/") if seg]
            if not segments:
                await self._send_json(writer, 404, {"error": "Missing conversation id"})
                return
            conv_id = segments[0]

            if len(segments) == 1 and method == "GET":
                if conv_id.startswith("desktop:"):
                    raw_id = conv_id[len("desktop:") :]
                    msgs, artifacts = self.desktop.read_desktop_messages(raw_id)
                    await self._send_json(
                        writer,
                        200,
                        {
                            "conversation": {
                                "id": conv_id,
                                "title": f"Desktop {raw_id[:8]}",
                                "source": "desktop",
                                "runState": "RUN_STATE_IDLE",
                            },
                            "messages": msgs,
                            "artifacts": artifacts,
                        },
                    )
                    return
                conv = self.store.get(conv_id)
                if not conv:
                    await self._send_json(writer, 404, {"error": "Conversation not found"})
                    return
                await self._send_json(
                    writer,
                    200,
                    {
                        "conversation": self.store._summary_view(conv),
                        "messages": conv.get("messages", []),
                        "artifacts": [],
                    },
                )
                return

            if len(segments) == 1 and method == "PATCH":
                data = parse_json_body()
                updated = self.store.update(conv_id, data)
                if not updated:
                    await self._send_json(writer, 404, {"error": "Conversation not found"})
                    return
                await self._send_json(writer, 200, {"conversation": self.store._summary_view(updated)})
                return

            if len(segments) == 1 and method == "DELETE":
                ok = self.store.delete(conv_id)
                await self._send_json(writer, 200 if ok else 404, {"deleted": ok})
                return

            if len(segments) == 2 and segments[1] == "cancel" and method == "POST":
                turn = self.active_turns.get(conv_id)
                if turn:
                    turn.cancel_event.set()
                    if turn.proc is not None and turn.proc.returncode is None:
                        try:
                            turn.proc.terminate()
                        except Exception:
                            pass
                    if turn.sdk_response is not None:
                        try:
                            await turn.sdk_response.cancel()
                        except Exception:
                            pass
                self.store.update(conv_id, {"runState": "RUN_STATE_IDLE"})
                await self._send_json(writer, 200, {"cancelled": True})
                return

            if len(segments) == 3 and segments[1] == "artifacts" and method == "GET":
                if conv_id.startswith("desktop:"):
                    raw_id = conv_id[len("desktop:") :]
                    content = self.desktop.read_artifact(raw_id, segments[2])
                    if content is None:
                        await self._send_json(writer, 404, {"error": "Artifact not found"})
                        return
                    await self._send_json(writer, 200, {"name": segments[2], "content": content})
                    return

            if len(segments) == 2 and segments[1] == "chat" and method == "POST":
                data = parse_json_body()
                await self._handle_chat_sse(conv_id, data, writer)
                return

        await self._send_json(writer, 404, {"error": f"Route not found: {method} {path}"})

    async def _handle_chat_sse(
        self, conv_id: str, data: dict[str, Any], writer: asyncio.StreamWriter
    ) -> None:
        prompt = str(data.get("prompt", "")).strip()
        if not prompt:
            await self._send_json(writer, 400, {"error": "Prompt cannot be empty"})
            return

        conv = self.store.get(conv_id)
        if not conv:
            conv = self.store.create(
                title=prompt[:48],
                model=data.get("model", "gemini-4-neon-high"),
                workspace_path=data.get("workspacePath", str(self.workspace)),
            )
            conv_id = conv["id"]

        model = data.get("model") or conv.get("model") or "gemini-4-neon-high"
        system_instructions = data.get("systemInstructions") or conv.get("systemInstructions") or ""
        thinking_enabled = bool(data.get("thinkingEnabled", True))
        api_key = data.get("apiKey") or self.gemini_api_key

        user_msg = {
            "id": str(uuid.uuid4()),
            "role": "user",
            "content": prompt,
            "thinking": "",
            "toolCalls": [],
            "timestamp": utc_now_iso(),
        }
        self.store.append_message(conv_id, user_msg)
        self.store.update(conv_id, {"model": model, "runState": "RUN_STATE_RUNNING"})

        header_block = (
            "HTTP/1.1 200 OK\r\n"
            "Content-Type: text/event-stream; charset=utf-8\r\n"
            "Cache-Control: no-cache\r\n"
            "Connection: keep-alive\r\n"
            "Access-Control-Allow-Origin: *\r\n"
            "\r\n"
        )
        writer.write(header_block.encode("utf-8"))
        await writer.drain()

        turn = ActiveTurn()
        self.active_turns[conv_id] = turn

        full_text: list[str] = []
        full_thinking: list[str] = []
        recorded_tools: list[dict[str, Any]] = []
        usage_info: dict[str, int] = {}
        client_connected = True
        saved_assistant = False

        async def emit(event_name: str, payload: dict[str, Any]) -> None:
            nonlocal client_connected
            if not client_connected:
                return
            chunk = f"event: {event_name}\ndata: {json.dumps(payload, ensure_ascii=False)}\n\n"
            try:
                writer.write(chunk.encode("utf-8"))
                await writer.drain()
            except (ConnectionError, OSError):
                client_connected = False

        async def keepalive_loop() -> None:
            nonlocal client_connected
            while client_connected and not turn.cancel_event.is_set():
                await asyncio.sleep(15.0)
                if not client_connected or turn.cancel_event.is_set():
                    break
                try:
                    writer.write(b": keepalive\n\n")
                    await writer.drain()
                except (ConnectionError, OSError):
                    client_connected = False
                    break

        keepalive_task = asyncio.create_task(keepalive_loop())

        def persist_assistant_if_needed() -> dict[str, Any]:
            nonlocal saved_assistant
            assistant_msg = {
                "id": str(uuid.uuid4()),
                "role": "assistant",
                "content": "".join(full_text),
                "thinking": "".join(full_thinking),
                "toolCalls": recorded_tools,
                "usage": usage_info,
                "timestamp": utc_now_iso(),
            }
            if not saved_assistant and (
                assistant_msg["content"] or assistant_msg["thinking"] or recorded_tools
            ):
                self.store.append_message(conv_id, assistant_msg)
                saved_assistant = True
            return assistant_msg

        try:
            # Prefer signed-in Antigravity CLI (`agy`) for Gemini 4 / Claude 5.5 / Orchestrator!
            use_agy = bool(self.agy_bin) and not (
                api_key and model.startswith("gemini-2.")
            )
            if use_agy:
                async for ev_name, payload in self._stream_agy_cli(
                    conv=conv,
                    prompt=prompt,
                    model=model,
                    turn=turn,
                ):
                    if turn.cancel_event.is_set():
                        break
                    if ev_name == "text_delta":
                        full_text.append(payload["delta"])
                    elif ev_name == "thought_delta":
                        full_thinking.append(payload["delta"])
                    elif ev_name == "tool_call":
                        self._upsert_tool(recorded_tools, payload)
                    elif ev_name == "usage":
                        usage_info = payload
                    await emit(ev_name, payload)
            elif has_antigravity_sdk() and api_key:
                async for ev_name, payload in self._stream_antigravity_sdk(
                    conv=conv,
                    prompt=prompt,
                    model=model,
                    system_instructions=system_instructions,
                    api_key=api_key,
                    turn=turn,
                ):
                    if turn.cancel_event.is_set():
                        break
                    if ev_name == "text_delta":
                        full_text.append(payload["delta"])
                    elif ev_name == "thought_delta":
                        full_thinking.append(payload["delta"])
                    elif ev_name == "tool_call":
                        self._upsert_tool(recorded_tools, payload)
                    elif ev_name == "usage":
                        usage_info = payload
                    await emit(ev_name, payload)
            elif api_key:
                async for ev_name, payload in self._stream_gemini_rest(
                    history=conv.get("messages", []),
                    model=model,
                    system_instructions=system_instructions,
                    thinking_enabled=thinking_enabled,
                    api_key=api_key,
                    turn=turn,
                ):
                    if turn.cancel_event.is_set():
                        break
                    if ev_name == "text_delta":
                        full_text.append(payload["delta"])
                    elif ev_name == "thought_delta":
                        full_thinking.append(payload["delta"])
                    elif ev_name == "usage":
                        usage_info = payload
                    await emit(ev_name, payload)
            else:
                msg = (
                    "### ПК-мост Antigravity подключён!\n\n"
                    "На этом компьютере не найден `agy` CLI и не задан `GEMINI_API_KEY`.\n\n"
                    "Установите Antigravity CLI (`agy`) для доступа к моделям **Gemini 4** и **Claude 5.5**, "
                    "или укажите `GEMINI_API_KEY` в настройках."
                )
                await emit("thought_delta", {"delta": "Проверяю движок генерации: agy CLI и GEMINI_API_KEY не найдены."})
                full_thinking.append("Проверяю движок генерации: agy CLI и GEMINI_API_KEY не найдены.")
                for i in range(0, len(msg), 24):
                    if turn.cancel_event.is_set():
                        break
                    part = msg[i : i + 24]
                    full_text.append(part)
                    await emit("text_delta", {"delta": part})
                    await asyncio.sleep(0.01)

            assistant_msg = persist_assistant_if_needed()

            await emit(
                "done",
                {
                    "conversationId": conv_id,
                    "messageId": assistant_msg["id"],
                    "title": self.store.get(conv_id).get("title", "Новый диалог"),
                    "cancelled": turn.cancel_event.is_set(),
                },
            )
        except Exception as exc:
            persist_assistant_if_needed()
            await emit("error", {"message": str(exc)})
        finally:
            keepalive_task.cancel()
            try:
                await keepalive_task
            except asyncio.CancelledError:
                pass
            persist_assistant_if_needed()
            self.active_turns.pop(conv_id, None)
            self.store.update(conv_id, {"runState": "RUN_STATE_IDLE"})

    @staticmethod
    def _upsert_tool(tools: list[dict[str, Any]], payload: dict[str, Any]) -> None:
        tid = payload.get("id")
        for existing in tools:
            if existing.get("id") == tid:
                existing.update(payload)
                return
        tools.append(dict(payload))

    def _build_agy_cmd(self, conv: dict[str, Any], prompt: str, model: str) -> list[str]:
        assert self.agy_bin is not None
        cmd = [
            self.agy_bin,
            "-p",
            prompt,
            "--model",
            model,
            "--mode",
            "accept-edits",
            "--print-timeout",
            "0",
            "--output-format",
            "stream-json",
        ]
        agy_conv_id = conv.get("agyConversationId", "")
        if agy_conv_id:
            cmd.extend(["--conversation", agy_conv_id])
        return cmd

    async def _stream_agy_cli(
        self,
        conv: dict[str, Any],
        prompt: str,
        model: str,
        turn: ActiveTurn,
    ) -> AsyncIterator[tuple[str, dict[str, Any]]]:
        cmd = self._build_agy_cmd(conv, prompt, model)

        proc = await asyncio.create_subprocess_exec(
            *cmd,
            cwd=str(self.workspace),
            stdout=asyncio.subprocess.PIPE,
            stderr=asyncio.subprocess.PIPE,
            stdin=asyncio.subprocess.DEVNULL,
            limit=16 * 1024 * 1024,
        )
        turn.proc = proc
        emitted_any_text = False
        assert proc.stdout is not None

        try:
            while True:
                if turn.cancel_event.is_set():
                    if proc.returncode is None:
                        proc.terminate()
                    break
                try:
                    raw_line = await proc.stdout.readline()
                except ValueError:
                    # Single NDJSON line exceeded stream buffer; skip oversized chunk safely.
                    continue
                if not raw_line:
                    break
                line = raw_line.decode("utf-8", errors="replace").strip()
                if not line or not line.startswith("{"):
                    continue
                try:
                    evt = json.loads(line)
                except json.JSONDecodeError:
                    continue

                ev_type = evt.get("event", "")
                if ev_type == "init":
                    cid = evt.get("conversation_id")
                    if cid:
                        self.store.update(conv["id"], {"agyConversationId": str(cid)})
                    init_model = evt.get("init", {}).get("model", model)
                    yield ("thought_delta", {"delta": f"Сессия Antigravity ({init_model}) активна.\n"})

                elif ev_type == "step_update":
                    upd = evt.get("step_update", {})
                    step_type = upd.get("step_type", "")
                    state = str(upd.get("state", "")).upper()
                    step_idx = upd.get("step_index", 0)

                    # Thinking / reasoning deltas if provided
                    for tk in ("thought_delta", "thinking_delta", "thought", "thinking"):
                        tval = upd.get(tk)
                        if isinstance(tval, str) and tval:
                            yield ("thought_delta", {"delta": tval})

                    if step_type == "agent_response":
                        delta = upd.get("text_delta", "")
                        if isinstance(delta, str) and delta:
                            emitted_any_text = True
                            yield ("text_delta", {"delta": delta})
                        usage = upd.get("usage")
                        if isinstance(usage, dict):
                            yield (
                                "usage",
                                {
                                    "promptTokens": int(usage.get("input_tokens", 0)),
                                    "outputTokens": int(usage.get("output_tokens", 0)),
                                    "thoughtTokens": int(usage.get("thinking_tokens", 0)),
                                },
                            )

                    elif step_type == "tool":
                        info = upd.get("tool_info", {}) or {}
                        tool_name = upd.get("tool_name") or info.get("name") or "tool"
                        params = info.get("parameters", {})
                        output = info.get("output", "")
                        err_text = info.get("error", "")
                        tool_status = (
                            "error"
                            if ("ERR" in state or "FAIL" in state or err_text)
                            else ("completed" if state == "DONE" else "running")
                        )
                        yield (
                            "tool_call",
                            {
                                "id": f"step-{step_idx}-{tool_name}",
                                "name": str(tool_name),
                                "args": json.dumps(params, ensure_ascii=False)
                                if not isinstance(params, str)
                                else params,
                                "status": tool_status,
                                "result": str(err_text or output)[:4000],
                            },
                        )

                elif ev_type == "result":
                    res = evt.get("result", {})
                    cid = res.get("conversation_id")
                    if cid:
                        self.store.update(conv["id"], {"agyConversationId": str(cid)})
                    usage = res.get("usage")
                    if isinstance(usage, dict):
                        yield (
                            "usage",
                            {
                                "promptTokens": int(usage.get("input_tokens", 0)),
                                "outputTokens": int(usage.get("output_tokens", 0)),
                                "thoughtTokens": int(usage.get("thinking_tokens", 0)),
                            },
                        )
                    resp_text = res.get("response", "")
                    if not emitted_any_text and isinstance(resp_text, str) and resp_text:
                        emitted_any_text = True
                        yield ("text_delta", {"delta": resp_text})
                    status = str(res.get("status", "SUCCESS")).upper()
                    if status not in ("SUCCESS", "OK") and res.get("error"):
                        yield ("error", {"message": str(res.get("error"))})

            await proc.wait()
            if proc.returncode not in (0, None) and not turn.cancel_event.is_set() and not emitted_any_text:
                stderr_txt = ""
                if proc.stderr is not None:
                    stderr_txt = (await proc.stderr.read()).decode("utf-8", errors="replace").strip()
                yield ("error", {"message": f"agy завершился с кодом {proc.returncode}: {stderr_txt[:400]}"})
        finally:
            if proc.returncode is None:
                try:
                    proc.terminate()
                    await asyncio.wait_for(proc.wait(), timeout=3.0)
                except Exception:
                    try:
                        proc.kill()
                    except Exception:
                        pass

    async def _stream_antigravity_sdk(
        self,
        conv: dict[str, Any],
        prompt: str,
        model: str,
        system_instructions: str,
        api_key: str,
        turn: ActiveTurn,
    ) -> AsyncIterator[tuple[str, dict[str, Any]]]:
        from google.antigravity import Agent, CapabilitiesConfig, LocalAgentConfig  # type: ignore

        kwargs: dict[str, Any] = {
            "api_key": api_key,
            "save_dir": str(self.store.sdk_save_dir),
            "capabilities": CapabilitiesConfig(),
        }
        if model:
            kwargs["model"] = model
        if system_instructions:
            kwargs["system_instructions"] = system_instructions
        if conv.get("sdkConversationId"):
            kwargs["conversation_id"] = conv["sdkConversationId"]

        config = LocalAgentConfig(**kwargs)
        queue: asyncio.Queue[tuple[str, dict[str, Any]] | None] = asyncio.Queue()

        async with Agent(config) as agent:
            if getattr(agent, "conversation_id", None):
                self.store.update(conv["id"], {"sdkConversationId": str(agent.conversation_id)})
            response = await agent.chat(prompt)
            turn.sdk_response = response

            async def pump_tokens() -> None:
                async for tok in response:
                    await queue.put(("text_delta", {"delta": str(tok)}))

            async def pump_thoughts() -> None:
                if hasattr(response, "thoughts"):
                    async for thought in response.thoughts:
                        await queue.put(("thought_delta", {"delta": str(thought)}))

            async def pump_tools() -> None:
                if hasattr(response, "tool_calls"):
                    async for call in response.tool_calls:
                        call_id = str(getattr(call, "id", uuid.uuid4()))
                        name = str(getattr(call, "name", "tool"))
                        args = getattr(call, "args", {})
                        result = getattr(call, "result", "")
                        status = "completed" if result else "running"
                        await queue.put(
                            (
                                "tool_call",
                                {
                                    "id": call_id,
                                    "name": name,
                                    "args": json.dumps(args, ensure_ascii=False)
                                    if not isinstance(args, str)
                                    else args,
                                    "status": status,
                                    "result": str(result)[:4000] if result else "",
                                },
                            )
                        )

            tasks = [
                asyncio.create_task(pump_tokens()),
                asyncio.create_task(pump_thoughts()),
                asyncio.create_task(pump_tools()),
            ]

            async def joiner() -> None:
                await asyncio.gather(*tasks, return_exceptions=True)
                await queue.put(None)

            join_task = asyncio.create_task(joiner())
            try:
                while True:
                    item = await queue.get()
                    if item is None:
                        break
                    yield item
            finally:
                for t in tasks:
                    if not t.done():
                        t.cancel()
                if not join_task.done():
                    join_task.cancel()

    async def _stream_gemini_rest(
        self,
        history: list[dict[str, Any]],
        model: str,
        system_instructions: str,
        thinking_enabled: bool,
        api_key: str,
        turn: ActiveTurn,
    ) -> AsyncIterator[tuple[str, dict[str, Any]]]:
        url = (
            f"https://generativelanguage.googleapis.com/v1beta/models/"
            f"{urllib.parse.quote(model, safe='')}:streamGenerateContent?alt=sse&key="
            f"{urllib.parse.quote(api_key, safe='')}"
        )
        contents = []
        for m in history[-24:]:
            text = m.get("content", "")
            if not text:
                continue
            contents.append(
                {
                    "role": "user" if m.get("role") == "user" else "model",
                    "parts": [{"text": text}],
                }
            )
        payload: dict[str, Any] = {"contents": contents}
        if system_instructions.strip():
            payload["systemInstruction"] = {"parts": [{"text": system_instructions.strip()}]}
        if thinking_enabled and ("2.5" in model or "3." in model or "4" in model):
            payload["generationConfig"] = {"thinkingConfig": {"includeThoughts": True}}

        loop = asyncio.get_running_loop()
        queue: asyncio.Queue[tuple[str, dict[str, Any]] | None] = asyncio.Queue()

        def worker() -> None:
            req = urllib.request.Request(
                url,
                data=json.dumps(payload).encode("utf-8"),
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            ctx = ssl.create_default_context()
            try:
                with urllib.request.urlopen(req, context=ctx, timeout=120) as resp:
                    for raw_line in resp:
                        if turn.cancel_event.is_set():
                            break
                        line = raw_line.decode("utf-8", errors="replace").strip()
                        if not line.startswith("data:"):
                            continue
                        data_str = line[5:].strip()
                        if not data_str or data_str == "[DONE]":
                            continue
                        try:
                            chunk = json.loads(data_str)
                        except json.JSONDecodeError:
                            continue
                        for cand in chunk.get("candidates", []):
                            parts = cand.get("content", {}).get("parts", [])
                            for part in parts:
                                txt = part.get("text", "")
                                if not txt:
                                    continue
                                if part.get("thought"):
                                    loop.call_soon_threadsafe(
                                        queue.put_nowait, ("thought_delta", {"delta": txt})
                                    )
                                else:
                                    loop.call_soon_threadsafe(
                                        queue.put_nowait, ("text_delta", {"delta": txt})
                                    )
                        usage = chunk.get("usageMetadata")
                        if isinstance(usage, dict):
                            loop.call_soon_threadsafe(
                                queue.put_nowait,
                                (
                                    "usage",
                                    {
                                        "promptTokens": int(usage.get("promptTokenCount", 0)),
                                        "outputTokens": int(usage.get("candidatesTokenCount", 0)),
                                        "thoughtTokens": int(usage.get("thoughtsTokenCount", 0)),
                                    },
                                ),
                            )
            except urllib.error.HTTPError as err:
                err_body = err.read().decode("utf-8", errors="replace")
                loop.call_soon_threadsafe(
                    queue.put_nowait,
                    ("error", {"message": f"Gemini HTTP {err.code}: {err_body[:400]}"}),
                )
            except Exception as err:
                loop.call_soon_threadsafe(queue.put_nowait, ("error", {"message": str(err)}))
            finally:
                loop.call_soon_threadsafe(queue.put_nowait, None)

        fut = loop.run_in_executor(None, worker)
        try:
            while True:
                item = await queue.get()
                if item is None:
                    break
                yield item
        finally:
            await fut

    @staticmethod
    def _list_workspace_files(root: pathlib.Path, max_files: int = 80) -> list[dict[str, Any]]:
        if not root.exists():
            return []
        ignore = {".git", ".gradle", "build", "node_modules", "__pycache__", ".idea"}
        results: list[dict[str, Any]] = []
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [d for d in sorted(dirnames) if d not in ignore]
            for fn in sorted(filenames):
                full = pathlib.Path(dirpath) / fn
                try:
                    rel = full.relative_to(root).as_posix()
                    results.append({"path": rel, "sizeBytes": full.stat().st_size})
                except OSError:
                    continue
                if len(results) >= max_files:
                    return results
        return results

    async def _send_json(
        self, writer: asyncio.StreamWriter, status: int, body: dict[str, Any]
    ) -> None:
        raw = json.dumps(body, ensure_ascii=False).encode("utf-8")
        reason = {
            200: "OK",
            201: "Created",
            400: "Bad Request",
            401: "Unauthorized",
            404: "Not Found",
            500: "Internal Server Error",
        }.get(status, "OK")
        header = (
            f"HTTP/1.1 {status} {reason}\r\n"
            "Content-Type: application/json; charset=utf-8\r\n"
            f"Content-Length: {len(raw)}\r\n"
            "Access-Control-Allow-Origin: *\r\n"
            "Access-Control-Allow-Headers: Content-Type, Authorization, X-Bridge-Token\r\n"
            "Access-Control-Allow-Methods: GET, POST, PATCH, DELETE, OPTIONS\r\n"
            "Connection: close\r\n\r\n"
        )
        writer.write(header.encode("utf-8") + raw)
        await writer.drain()

    async def _send_empty(self, writer: asyncio.StreamWriter, status: int) -> None:
        header = (
            f"HTTP/1.1 {status} No Content\r\n"
            "Access-Control-Allow-Origin: *\r\n"
            "Access-Control-Allow-Headers: Content-Type, Authorization, X-Bridge-Token\r\n"
            "Access-Control-Allow-Methods: GET, POST, PATCH, DELETE, OPTIONS\r\n"
            "Content-Length: 0\r\n"
            "Connection: close\r\n\r\n"
        )
        writer.write(header.encode("utf-8"))
        await writer.drain()


class DiscoveryProtocol(asyncio.DatagramProtocol):
    """Lightweight UDP LAN responder so paired mobile devices can rediscover this PC if its LAN IP changes."""

    def __init__(self, bridge: BridgeServer) -> None:
        self.bridge = bridge
        self.transport: asyncio.DatagramTransport | None = None

    def connection_made(self, transport: asyncio.BaseTransport) -> None:
        self.transport = transport  # type: ignore[assignment]

    def datagram_received(self, data: bytes, addr: tuple[str, int]) -> None:
        if not self.transport or not data.startswith(DISCOVERY_MAGIC):
            return
        # Optional binding filter: "AGY_BRIDGE_DISCOVER:<bindingId>"
        try:
            text = data.decode("utf-8", errors="ignore").strip()
            if ":" in text and self.bridge.binding_id:
                requested = text.split(":", 1)[1].strip()
                if requested and requested != self.bridge.binding_id:
                    return
        except Exception:
            return
        reply = {
            "service": "Antigravity Companion Bridge",
            "hostname": socket.gethostname(),
            "port": self.bridge.port,
            "lanIps": get_lan_ips(),
            "bindingId": self.bridge.binding_id,
            "boundDevice": self.bridge.bound_device_name,
            "authRequired": bool(self.bridge.token),
        }
        try:
            self.transport.sendto(json.dumps(reply, ensure_ascii=False).encode("utf-8"), addr)
        except OSError:
            pass


async def start_discovery_server(
    bridge: BridgeServer, discovery_port: int
) -> asyncio.DatagramTransport | None:
    if discovery_port <= 0:
        return None
    loop = asyncio.get_running_loop()
    try:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
        sock.bind(("0.0.0.0", discovery_port))
        transport, _ = await loop.create_datagram_endpoint(
            lambda: DiscoveryProtocol(bridge),
            sock=sock,
        )
        return transport
    except OSError:
        return None


async def run_server(args: argparse.Namespace) -> None:
    workspace = pathlib.Path(args.workspace).resolve()
    data_dir = pathlib.Path(args.data_dir).resolve()
    binding = load_device_binding(data_dir)
    effective_token = "" if getattr(args, "no_auth", False) else (args.token or str(binding.get("token", "")))
    binding_id = str(binding.get("bindingId", ""))
    bound_device = str(binding.get("deviceName", ""))
    discovery_port = getattr(args, "discovery_port", DEFAULT_DISCOVERY_PORT)

    bridge = BridgeServer(
        host=args.host,
        port=args.port,
        workspace=workspace,
        data_dir=data_dir,
        token=effective_token,
        gemini_api_key=args.api_key,
        binding_id=binding_id,
        bound_device_name=bound_device,
    )
    models = await bridge.fetch_live_models()
    server = await asyncio.start_server(bridge.handle_client, args.host, args.port)
    discovery_transport = await start_discovery_server(bridge, discovery_port)
    lan_ips = get_lan_ips()
    print("=" * 64)
    print("  ANTIGRAVITY COMPANION BRIDGE — ONLINE")
    print("=" * 64)
    print(f"  Local URL   : http://127.0.0.1:{args.port}")
    for ip in lan_ips:
        print(f"  Wi-Fi LAN   : http://{ip}:{args.port}")
    print(f"  UDP Discover: udp://0.0.0.0:{discovery_port} ({'active' if discovery_transport else 'disabled'})")
    print(f"  USB Reverse : adb reverse tcp:{args.port} tcp:{args.port}")
    print(f"  Workspace   : {workspace}")
    print(f"  AGY Engine  : {bridge.agy_bin or 'Not found'} ({len(models)} models loaded)")
    print(f"  Bound Device: {bound_device or 'None'} ({binding_id or '-'})")
    print(f"  Auth Token  : {'Enabled (device-bound)' if effective_token else 'Open (local network)'}")
    print("=" * 64, flush=True)
    try:
        async with server:
            await server.serve_forever()
    finally:
        if discovery_transport is not None:
            discovery_transport.close()


def main() -> None:
    parser = argparse.ArgumentParser(description="Antigravity Android Companion Bridge Server")
    parser.add_argument("--host", default=os.environ.get("AGY_BRIDGE_HOST", DEFAULT_HOST))
    parser.add_argument("--port", type=int, default=int(os.environ.get("AGY_BRIDGE_PORT", DEFAULT_PORT)))
    parser.add_argument(
        "--discovery-port",
        type=int,
        default=int(os.environ.get("AGY_BRIDGE_DISCOVERY_PORT", DEFAULT_DISCOVERY_PORT)),
    )
    parser.add_argument("--workspace", default=os.environ.get("AGY_WORKSPACE", os.getcwd()))
    parser.add_argument(
        "--data-dir",
        default=os.environ.get("AGY_BRIDGE_DATA", str(pathlib.Path(__file__).parent / "data")),
    )
    parser.add_argument("--token", default=os.environ.get("AGY_BRIDGE_TOKEN", ""))
    parser.add_argument("--no-auth", action="store_true", help="Disable token auth even if device_binding.json exists")
    parser.add_argument("--api-key", default=os.environ.get("GEMINI_API_KEY", ""))
    args = parser.parse_args()
    try:
        asyncio.run(run_server(args))
    except KeyboardInterrupt:
        print("\nBridge stopped.")


if __name__ == "__main__":
    main()
