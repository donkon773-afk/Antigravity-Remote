package com.bfailab.antigravity.data

import android.content.Context
import android.os.Build
import com.bfailab.antigravity.BuildConfig
import com.bfailab.antigravity.R
import com.bfailab.antigravity.model.AppSettings
import com.bfailab.antigravity.model.BridgeHealth
import com.bfailab.antigravity.model.ConnectionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

data class DeviceBindingProfile(
    val hostName: String,
    val bindingId: String,
    val deviceName: String,
    val token: String,
    val lanUrl: String,
    val tailscaleUrl: String,
    val magicDnsUrl: String,
    val usbUrl: String,
    val port: Int,
    val discoveryPort: Int,
) {
    val isBound: Boolean
        get() = bindingId.isNotBlank() && (lanUrl.isNotBlank() || tailscaleUrl.isNotBlank())

    val defaultBridgeUrl: String
        get() = listOf(lanUrl, tailscaleUrl, magicDnsUrl, usbUrl)
            .firstOrNull { it.isNotBlank() }
            ?: "http://10.0.2.2:$port"

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    fun isEmulatorPlaceholder(url: String): Boolean {
        val norm = normalizeUrl(url).lowercase()
        return norm.isBlank() || norm.contains("10.0.2.2")
    }

    /**
     * Ordered deduplicated bridge endpoints for automatic failover.
     * Prefer LAN first when on home Wi-Fi, then Tailscale / MagicDNS, then USB adb reverse.
     */
    fun candidateUrls(preferredUrl: String? = null): List<String> {
        val ordered = LinkedHashSet<String>()
        fun addIfValid(raw: String?) {
            if (raw.isNullOrBlank()) return
            val norm = normalizeUrl(raw)
            if (norm.isNotBlank() && !isEmulatorPlaceholder(norm)) {
                ordered.add(norm)
            }
        }
        // Always keep LAN near the top so home Wi-Fi connects immediately even if Tailscale was saved earlier.
        addIfValid(lanUrl)
        addIfValid(preferredUrl)
        addIfValid(tailscaleUrl)
        addIfValid(magicDnsUrl)
        addIfValid(usbUrl)
        return ordered.toList()
    }

    fun routeLabel(url: String): String {
        val norm = normalizeUrl(url)
        return when {
            norm.equals(normalizeUrl(lanUrl), ignoreCase = true) -> "Wi-Fi LAN"
            norm.equals(normalizeUrl(tailscaleUrl), ignoreCase = true) -> "Tailscale"
            norm.equals(normalizeUrl(magicDnsUrl), ignoreCase = true) -> "Tailscale DNS"
            norm.equals(normalizeUrl(usbUrl), ignoreCase = true) -> "USB"
            norm.contains("100.") -> "Tailscale"
            norm.contains("127.0.0.1") -> "USB"
            else -> "LAN Auto"
        }
    }

    /**
     * Upgrades/migrates persisted settings so a bound build always carries the paired PC token
     * and never remains stuck on an emulator address or blank token.
     */
    fun applyPermanentBinding(settings: AppSettings): AppSettings {
        if (!isBound || !settings.permanentDeviceBinding) return settings
        val resolvedUrl = if (isEmulatorPlaceholder(settings.bridgeUrl)) {
            defaultBridgeUrl
        } else {
            normalizeUrl(settings.bridgeUrl)
        }
        val resolvedToken = if (settings.bridgeToken.isBlank() && token.isNotBlank()) {
            token
        } else {
            settings.bridgeToken
        }
        return settings.copy(
            connectionMode = ConnectionMode.PC_BRIDGE,
            bridgeUrl = resolvedUrl,
            bridgeToken = resolvedToken,
            boundHostName = hostName,
            boundDeviceLabel = deviceName,
        )
    }

    /**
     * Hard-resets bridge connection fields back to the permanently bound PC profile.
     */
    fun resetToBoundProfile(settings: AppSettings): AppSettings = settings.copy(
        connectionMode = ConnectionMode.PC_BRIDGE,
        bridgeUrl = defaultBridgeUrl,
        bridgeToken = token,
        permanentDeviceBinding = true,
        boundHostName = hostName,
        boundDeviceLabel = deviceName,
    )
}

object DeviceBinding {
    private fun runtimeDeviceLabel(): String {
        val manufacturer = runCatching { Build.MANUFACTURER }.getOrNull().orEmpty().trim()
        val model = runCatching { Build.MODEL }.getOrNull().orEmpty().trim()
        if (model.isBlank()) return BuildConfig.BOUND_DEVICE_NAME
        return if (manufacturer.isNotBlank() && !model.startsWith(manufacturer, ignoreCase = true)) {
            "$manufacturer $model"
        } else {
            model
        }
    }

    val profile: DeviceBindingProfile = DeviceBindingProfile(
        hostName = BuildConfig.BOUND_HOST_NAME,
        bindingId = BuildConfig.BOUND_BINDING_ID,
        deviceName = runtimeDeviceLabel(),
        token = BuildConfig.BOUND_BRIDGE_TOKEN,
        lanUrl = BuildConfig.BOUND_LAN_URL,
        tailscaleUrl = BuildConfig.BOUND_TAILSCALE_URL,
        magicDnsUrl = BuildConfig.BOUND_MAGIC_DNS_URL,
        usbUrl = BuildConfig.BOUND_USB_URL,
        port = BuildConfig.BOUND_BRIDGE_PORT,
        discoveryPort = BuildConfig.BOUND_DISCOVERY_PORT,
    )

    val isBound: Boolean get() = profile.isBound
    val hostName: String get() = profile.hostName
    val deviceName: String get() = profile.deviceName
    val token: String get() = profile.token
    val defaultBridgeUrl: String get() = profile.defaultBridgeUrl
}

data class ResolvedEndpoint(
    val url: String,
    val routeLabel: String,
    val health: BridgeHealth,
    val discoveredViaUdp: Boolean = false,
)

class BridgeEndpointResolver(
    private val profile: DeviceBindingProfile = DeviceBinding.profile,
    private val appContext: Context? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun resolve(
        settings: AppSettings,
        bridgeClient: AntigravityBridgeClient,
    ): Result<ResolvedEndpoint> = coroutineScope {
        val effectiveToken = settings.bridgeToken.ifBlank { profile.token }
        val candidates = if (settings.permanentDeviceBinding && profile.isBound) {
            profile.candidateUrls(settings.bridgeUrl)
        } else {
            listOf(profile.normalizeUrl(settings.bridgeUrl)).filter { it.isNotBlank() }
        }

        // 1. Probe all static candidates in parallel using fast timeouts
        val probeResults = candidates.mapIndexed { idx, url ->
            async {
                val res = bridgeClient.checkHealthFast(url, effectiveToken)
                Triple(idx, url, res)
            }
        }.awaitAll()

        val healthy = probeResults.mapNotNull { (idx, url, res) ->
            val h = res.getOrNull() ?: return@mapNotNull null
            Triple(idx, url, h)
        }

        if (healthy.isNotEmpty()) {
            // Prefer matching bindingId/hostname first, then priority order (LAN before Tailscale)
            val best = healthy
                .sortedWith(
                    compareByDescending<Triple<Int, String, BridgeHealth>> { (_, _, h) ->
                        profile.bindingId.isNotBlank() && h.bindingId == profile.bindingId
                    }.thenByDescending { (_, _, h) ->
                        profile.hostName.isNotBlank() && h.hostname.equals(profile.hostName, ignoreCase = true)
                    }.thenBy { it.first }
                )
                .first()
            return@coroutineScope Result.success(
                ResolvedEndpoint(
                    url = best.second,
                    routeLabel = profile.routeLabel(best.second),
                    health = best.third,
                    discoveredViaUdp = false,
                )
            )
        }

        // 2. If static routes didn't answer and binding is active, try UDP LAN discovery (handles DHCP IP changes)
        if (settings.permanentDeviceBinding && profile.discoveryPort > 0) {
            val discoveredUrls = discoverViaUdp(profile.discoveryPort, profile.bindingId)
            for (url in discoveredUrls) {
                val h = bridgeClient.checkHealthFast(url, effectiveToken).getOrNull()
                if (h != null) {
                    return@coroutineScope Result.success(
                        ResolvedEndpoint(
                            url = url,
                            routeLabel = "LAN Auto",
                            health = h,
                            discoveredViaUdp = true,
                        )
                    )
                }
            }
        }

        val lastError = probeResults.firstNotNullOfOrNull { it.third.exceptionOrNull() }
            ?: IllegalStateException(
                appContext?.let {
                    LocaleHelper.getString(it, R.string.err_bridge_all_routes_failed, profile.hostName)
                } ?: "PC Bridge ${profile.hostName} is unreachable on all routes"
            )
        Result.failure(lastError)
    }

    private suspend fun discoverViaUdp(discoveryPort: Int, bindingId: String): List<String> =
        withContext(Dispatchers.IO) {
            val discovered = LinkedHashSet<String>()
            val payload = if (bindingId.isNotBlank()) {
                "AGY_BRIDGE_DISCOVER:$bindingId"
            } else {
                "AGY_BRIDGE_DISCOVER"
            }.toByteArray(Charsets.UTF_8)

            val targets = LinkedHashSet<InetAddress>()
            runCatching { targets.add(InetAddress.getByName("255.255.255.255")) }
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces()
                while (ifaces != null && ifaces.hasMoreElements()) {
                    val ni = ifaces.nextElement()
                    if (!ni.isUp || ni.isLoopback) continue
                    for (ia in ni.interfaceAddresses) {
                        val bcast = ia.broadcast
                        if (bcast is Inet4Address) {
                            targets.add(bcast)
                        }
                    }
                }
            }

            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 700
                for (target in targets) {
                    runCatching {
                        socket.send(DatagramPacket(payload, payload.size, target, discoveryPort))
                    }
                }
                val deadline = System.currentTimeMillis() + 1400L
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                        val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                            ?: continue
                        val port = obj["port"]?.jsonPrimitive?.intOrNull ?: profile.port
                        val senderIp = packet.address?.hostAddress
                        if (!senderIp.isNullOrBlank()) {
                            discovered.add("http://$senderIp:$port")
                        }
                        obj["lanIps"]?.jsonArray?.forEach { el ->
                            val ip = el.jsonPrimitive.content.trim()
                            if (ip.isNotBlank()) {
                                discovered.add("http://$ip:$port")
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                        break
                    } catch (_: Exception) {
                        break
                    }
                }
            }
            discovered.toList()
        }
}
