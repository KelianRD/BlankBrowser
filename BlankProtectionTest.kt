package org.mozilla.fenix

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.*
import mozilla.components.concept.engine.webextension.WebExtensionInstallException
import mozilla.components.feature.addons.AddonManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.components.menu.browserConfig
import org.mozilla.fenix.components.menu.handshakeStatus

@RunWith(AndroidJUnit4::class)
class BlankProtectionTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = app.getSharedPreferences("blank-protection", Context.MODE_PRIVATE)
    private val appId = "com.blank.browser"
    private val profile = """
        [Interface]
        PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
        Address = 10.2.0.2/32
        DNS = 10.2.0.1
        [Peer]
        PublicKey = CQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
        AllowedIPs = 0.0.0.0/0, ::/0
        Endpoint = 192.0.2.1:51820
    """.trimIndent()

    @Test fun fullRoutesAndDnsScopedToBrowser() {
        val config = browserConfig(profile.toByteArray(), appId)
        assertEquals(setOf(appId), config.`interface`.includedApplications)
        assertEquals("10.2.0.1", config.`interface`.dnsServers.single().hostAddress)
        assertEquals(2, config.peers.single().allowedIps.size)
        assertEquals(25, config.peers.single().persistentKeepalive.get())
    }

    @Test fun rejectPartialRoutesMissingDnsAndAppOverrides() {
        for (unsafe in listOf(profile.replace("0.0.0.0/0", "10.0.0.0/8"),
            profile.replace("DNS = 10.2.0.1", ""),
            profile.replace("DNS =", "IncludedApplications = other.app\nDNS ="),
            profile.replace("192.0.2.1", "example.org"), "invalid")) {
            assertTrue(runCatching { browserConfig(unsafe.toByteArray(), appId) }.isFailure)
        }
    }

    @Test fun connectedRequiresRecentHandshake() {
        assertFalse(handshakeStatus("id", 0L, 400000L).verified)
        assertFalse(handshakeStatus("id", 100000L, 400000L).verified)
        assertFalse(handshakeStatus("id", 500000L, 400000L).verified)
        assertTrue(handshakeStatus("id", 399999L, 400000L).verified)
    }

    @Test fun existingOrLaterRemovedBlockerIsNotReinstalled() {
        val manager = mockk<AddonManager>(relaxed = true)
        offerDefaultProtection(app, manager, true)
        offerDefaultProtection(app, manager, false)
        verify { manager wasNot Called }
    }

    @Test fun defaultInstallHonorsCancellation() {
        val manager = mockk<AddonManager>(relaxed = true)
        val fail = slot<(Throwable) -> Unit>()
        every { manager.installAddon(UBO_SOURCE, null, any(), capture(fail)) } returns mockk(relaxed = true)
        offerDefaultProtection(app, manager, false)
        fail.captured(WebExtensionInstallException.UserCancelled(throwable = Exception()))
        prefs.edit().remove("retryAfter").apply()
        offerDefaultProtection(app, manager, false)
        verify(exactly = 1) { manager.installAddon(UBO_SOURCE, null, any(), any()) }
    }
}
