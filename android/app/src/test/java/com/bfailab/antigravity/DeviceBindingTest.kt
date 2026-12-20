package com.bfailab.antigravity

import com.bfailab.antigravity.data.DeviceBindingProfile
import com.bfailab.antigravity.model.AppSettings
import com.bfailab.antigravity.model.ConnectionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceBindingTest {

    private val profile = DeviceBindingProfile(
        hostName = "MY-PC",
        bindingId = "a17-XXXXXXXXXXX",
        deviceName = "Samsung Galaxy A17 (SM-A175F)",
        token = "secret-bound-token",
        lanUrl = "http://192.168.0.20:8787",
        tailscaleUrl = "http://100.64.0.20:8787",
        magicDnsUrl = "http://my-pc.example-tailnet.ts.net:8787",
        usbUrl = "http://127.0.0.1:8787",
        port = 8787,
        discoveryPort = 8788,
    )

    @Test
    fun candidateUrls_prioritizesLanAndDeduplicates() {
        val candidates = profile.candidateUrls("100.64.0.20:8787")
        assertEquals(
            listOf(
                "http://192.168.0.20:8787",
                "http://100.64.0.20:8787",
                "http://my-pc.example-tailnet.ts.net:8787",
                "http://127.0.0.1:8787",
            ),
            candidates,
        )
    }

    @Test
    fun candidateUrls_filtersEmulatorAddress() {
        val candidates = profile.candidateUrls("http://10.0.2.2:8787")
        assertFalse(candidates.any { it.contains("10.0.2.2") })
        assertEquals("http://192.168.0.20:8787", candidates.first())
    }

    @Test
    fun applyPermanentBinding_migratesExistingInstallWithBlankToken() {
        val legacy = AppSettings(
            connectionMode = ConnectionMode.PC_BRIDGE,
            bridgeUrl = "100.64.0.20:8787",
            bridgeToken = "",
            permanentDeviceBinding = true,
            boundHostName = "",
            boundDeviceLabel = "",
        )
        val migrated = profile.applyPermanentBinding(legacy)
        assertEquals("http://100.64.0.20:8787", migrated.bridgeUrl)
        assertEquals("secret-bound-token", migrated.bridgeToken)
        assertEquals("MY-PC", migrated.boundHostName)
        assertEquals("Samsung Galaxy A17 (SM-A175F)", migrated.boundDeviceLabel)
    }

    @Test
    fun applyPermanentBinding_replacesEmulatorUrlWithLanUrl() {
        val fresh = AppSettings(
            connectionMode = ConnectionMode.PC_BRIDGE,
            bridgeUrl = "http://10.0.2.2:8787",
            bridgeToken = "",
            permanentDeviceBinding = true,
        )
        val migrated = profile.applyPermanentBinding(fresh)
        assertEquals("http://192.168.0.20:8787", migrated.bridgeUrl)
        assertEquals("secret-bound-token", migrated.bridgeToken)
        assertTrue(profile.isBound)
    }

    @Test
    fun routeLabel_classifiesAllRoutes() {
        assertEquals("Wi-Fi LAN", profile.routeLabel("http://192.168.0.20:8787"))
        assertEquals("Tailscale", profile.routeLabel("100.64.0.20:8787"))
        assertEquals("Tailscale DNS", profile.routeLabel("http://my-pc.example-tailnet.ts.net:8787"))
        assertEquals("USB", profile.routeLabel("http://127.0.0.1:8787"))
        assertEquals("LAN Auto", profile.routeLabel("http://192.168.0.222:8787"))
    }
}
