package org.mozilla.fenix.components.menu

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.Interface
import com.wireguard.config.Peer
import java.net.Inet4Address
import java.net.Inet6Address
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

internal const val PROFILE_ID = "profileId"
internal const val STOP_VPN = "com.blank.browser.DISCONNECT"
private const val KEY_ALIAS = "blank-vpn-profiles-v1"
private const val CHANNEL = "blank-vpn"
private const val NOTICE = 19767

/** Accept a single, full-route WireGuard server. Never import an app routing policy. */
internal fun browserConfig(input: ByteArray, appId: String): Config {
    require(input.size in 1..65536)
    val raw = Config.parse(input.inputStream())
    val network = raw.`interface`
    val remote = raw.peers.single()
    require(network.addresses.isNotEmpty() && network.dnsServers.isNotEmpty())
    require(network.includedApplications.isEmpty() && network.excludedApplications.isEmpty())
    require(network.dnsSearchDomains.isEmpty())
    val endpoint = remote.endpoint.get()
    require(endpoint.host.matches(Regex("[0-9.]+|[0-9a-fA-F:]+:[0-9a-fA-F:]+")))
    val routes = remote.allowedIps
    require(routes.any { it.mask == 0 && it.address is Inet4Address })
    if (network.addresses.any { it.address is Inet6Address } || network.dnsServers.any { it is Inet6Address } ||
        routes.any { it.address is Inet6Address }) {
        require(routes.any { it.mask == 0 && it.address is Inet6Address })
    }
    val local = Interface.Builder().setKeyPair(network.keyPair)
        .addAddresses(network.addresses).addDnsServers(network.dnsServers).includeApplication(appId)
    network.mtu.ifPresent { local.setMtu(it) }
    val peer = Peer.Builder().setPublicKey(remote.publicKey).setEndpoint(endpoint)
        .addAllowedIps(routes).setPersistentKeepalive(25)
    remote.preSharedKey.ifPresent { peer.setPreSharedKey(it) }
    return Config.Builder().setInterface(local.build()).addPeer(peer.build()).build()
}

internal data class Profile(val id: String, val label: String)
internal class VpnProfiles(private val context: Context) {
    private val prefs = context.getSharedPreferences("blank-vpn", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun list() = prefs.all.keys.filter { it.startsWith("name-") }.map {
        Profile(it.removePrefix("name-"), prefs.getString(it, null) ?: "Server")
    }.sortedBy { it.label }

    fun add(label: String, data: ByteArray): Profile {
        browserConfig(data, context.packageName)
        val profile = Profile(UUID.randomUUID().toString(), label)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(profile.id.toByteArray())
        val sealed = Base64.encodeToString(cipher.iv + cipher.doFinal(data), Base64.NO_WRAP)
        check(prefs.edit().putString("name-" + profile.id, label).putString(profile.id, sealed).commit())
        return profile
    }

    fun config(id: String): Config {
        val encrypted = Base64.decode(requireNotNull(prefs.getString(id, null)), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, encrypted, 0, 12))
        cipher.updateAAD(id.toByteArray())
        val plain = cipher.doFinal(encrypted, 12, encrypted.size - 12)
        return try { browserConfig(plain, context.packageName) } finally { plain.fill(0) }
    }

    fun forget(id: String) = prefs.edit().remove(id).remove("name-" + id).apply()
}

internal data class VpnStatus(val id: String? = null, val message: String = "Disconnected", val verified: Boolean = false)
internal val vpnStatus = MutableStateFlow(VpnStatus())

internal fun handshakeStatus(id: String, time: Long, now: Long) = when {
    time <= 0 -> VpnStatus(id, "Waiting for server")
    now - time in 0L..180000L -> VpnStatus(id, "Connected", true)
    else -> VpnStatus(id, "Server not responding")
}

/** The backend uses this VpnService instance to create its Android tunnel. */
class BlankVpnService : GoBackend.VpnService(), Tunnel {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null
    private var stopping = false
    private val manager get() = requireNotNull(getSystemService(NotificationManager::class.java))
    override fun getName() = "BlankVPN"
    override fun onStateChange(newState: Tunnel.State) {
        if (newState == Tunnel.State.DOWN) vpnStatus.value = VpnStatus()
    }

    private fun notification(message: String): Notification {
        val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, ProtonPanel::class.java), immutable)
        val close = PendingIntent.getService(this, 1, Intent(this, BlankVpnService::class.java).setAction(STOP_VPN), immutable)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(org.mozilla.fenix.R.drawable.blank_mark)
            .setContentTitle("Blank Browser VPN").setContentText(message)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Disconnect", close).build()).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP_VPN || intent == null) {
            disconnect()
            return START_NOT_STICKY
        }
        if (running != null || stopping) return START_NOT_STICKY
        val id = intent.getStringExtra(PROFILE_ID) ?: run { stopSelf(); return START_NOT_STICKY }
        try {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Browser VPN", NotificationManager.IMPORTANCE_LOW))
            startForeground(NOTICE, notification("Connecting"))
        } catch (_: RuntimeException) {
            vpnStatus.value = VpnStatus(message = "Android could not start the VPN service")
            stopSelf()
            return START_NOT_STICKY
        }
        vpnStatus.value = VpnStatus(id, "Connecting")
        running = scope.launch {
            var failure = false
            var backend: GoBackend? = null
            try {
                val config = VpnProfiles(applicationContext).config(id)
                ensureActive()
                val engine = GoBackend(applicationContext)
                backend = engine
                engine.setState(this@BlankVpnService, Tunnel.State.UP, config)
                val peer = config.peers.single().publicKey
                while (isActive && engine.getState(this@BlankVpnService) == Tunnel.State.UP) {
                    val last = engine.getStatistics(this@BlankVpnService).peer(peer)?.latestHandshakeEpochMillis() ?: 0L
                    val next = handshakeStatus(id, last, System.currentTimeMillis())
                    if (next != vpnStatus.value) {
                        vpnStatus.value = next
                        manager.notify(NOTICE, notification(next.message))
                    }
                    delay(2000)
                }
            } catch (_: CancellationException) {
                // User requested disconnect or Android revoked VPN authorization.
            } catch (_: Exception) {
                failure = true
            } catch (_: LinkageError) {
                failure = true
            } finally {
                runCatching { backend?.setState(this@BlankVpnService, Tunnel.State.DOWN, null) }
                vpnStatus.value = if (failure) VpnStatus(message = "Connection failed. Check your profile and VPN permission.") else VpnStatus()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun disconnect() {
        stopping = true
        running?.cancel() ?: stopSelf()
    }

    override fun onRevoke() { android.os.Handler(mainLooper).post { disconnect() } }
    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
        if (vpnStatus.value.id != null) vpnStatus.value = VpnStatus()
    }
}
