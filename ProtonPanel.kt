package org.mozilla.fenix.components.menu

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*

class ProtonPanel : ComponentActivity() {
    private val profiles by lazy { VpnProfiles(this) }
    private var servers by mutableStateOf(emptyList<Profile>())
    private var selected by mutableStateOf<String?>(null)
    private var pending by mutableStateOf<String?>(null)
    private var message by mutableStateOf("")
    private var importing by mutableStateOf(false)

    private val permission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = pending
        pending = null
        if (result.resultCode == Activity.RESULT_OK && id != null) {
            startTunnel(id)
        } else message = "VPN permission was not granted."
    }

    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == "content") importProfile(uri)
    }

    private fun importProfile(uri: Uri) {
        importing = true
        lifecycleScope.launch {
            try {
                val added = withContext(Dispatchers.IO) {
                    val label = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                        ?.substringBeforeLast('.')?.replace(Regex("[^A-Za-z0-9._ -]"), "")?.take(48)
                        ?.takeIf { it.isNotBlank() } ?: "Server ${servers.size + 1}"
                    val data = requireNotNull(contentResolver.openInputStream(uri)).use { input ->
                        val buffer = ByteArray(65537)
                        try {
                            var n = 0
                            while (n < buffer.size) {
                                val read = input.read(buffer, n, buffer.size - n)
                                if (read <= 0) break
                                n += read
                            }
                            require(n < buffer.size)
                            buffer.copyOf(n)
                        } finally { buffer.fill(0) }
                    }
                    try { profiles.add(label, data) } finally { data.fill(0) }
                }
                servers = profiles.list()
                selected = added.id
                message = "Saved securely. You can delete the downloaded .conf file."
            } catch (_: Exception) {
                message = "Could not import this file. Choose a full-route Proton WireGuard .conf with DNS."
            } finally { importing = false }
        }
    }

    private fun connect(id: String) {
        message = ""
        try {
            val request = VpnService.prepare(this)
            if (request == null) startTunnel(id) else {
                pending = id
                permission.launch(request)
            }
        } catch (_: RuntimeException) {
            pending = null
            message = "Android could not authorize this VPN."
        }
    }

    private fun startTunnel(id: String) {
        try {
            startForegroundService(Intent(this, BlankVpnService::class.java).putExtra(PROFILE_ID, id))
        } catch (_: RuntimeException) {
            message = "Could not start VPN. Check Android VPN settings."
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("selected", selected)
        outState.putString("pending", pending)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        servers = profiles.list()
        selected = vpnStatus.value.id ?: savedInstanceState?.getString("selected") ?: servers.firstOrNull()?.id
        pending = savedInstanceState?.getString("pending")
        setContent {
            val dark = isSystemInDarkTheme()
            val accent = if (dark) Color(0xFFC6B7FF) else Color(0xFF5C36C4)
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = accent) else lightColorScheme(primary = accent)) {
                val state by vpnStatus.collectAsState()
                val active = state.id != null
                val choice = state.id ?: selected
                val colors = MaterialTheme.colorScheme
                Surface(shape = RoundedCornerShape(24.dp), color = colors.surface) {
                    Column(Modifier.widthIn(max = 400.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Proton VPN", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                            TextButton(onClick = { finish() }) { Text("Done") }
                        }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainerHigh)
                            .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(
                                if (state.verified) Color(0xFF20AC79) else if (active) Color(0xFFE9A134) else colors.outline))
                            Spacer(Modifier.width(10.dp))
                            Text(state.message, style = MaterialTheme.typography.titleSmall)
                        }
                        Text("Blank Browser only · WireGuard", color = colors.onSurfaceVariant)
                        if (servers.isEmpty()) {
                            Text("Sign in to Proton and download a WireGuard profile for your preferred server. Import only files from your Proton account.")
                        }
                        servers.forEach { server ->
                            Surface(onClick = { selected = server.id; message = "" }, enabled = !active,
                                color = if (choice == server.id) colors.secondaryContainer else colors.surfaceContainer,
                                shape = RoundedCornerShape(14.dp)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = choice == server.id, onClick = null)
                                    Spacer(Modifier.width(12.dp))
                                    Text(server.label, Modifier.weight(1f))
                                }
                            }
                        }
                        if (active) {
                            Button(onClick = {
                                message = ""
                                startService(Intent(this@ProtonPanel, BlankVpnService::class.java).setAction(STOP_VPN))
                            }, modifier = Modifier.fillMaxWidth()) { Text("Disconnect") }
                        } else {
                            if (choice != null) {
                                Text("Connecting may replace another VPN on this device. Other apps will use their normal network. No kill switch.",
                                    style = MaterialTheme.typography.bodySmall)
                                Button(onClick = { connect(choice) }, enabled = !importing && pending == null,
                                    modifier = Modifier.fillMaxWidth()) { Text("Connect") }
                            }
                            OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) },
                                enabled = !importing, modifier = Modifier.fillMaxWidth()) { Text("Import .conf file") }
                            TextButton(onClick = {
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://account.protonvpn.com/downloads#wireguard"))
                                        .setPackage(packageName))
                                    finish()
                                } catch (_: RuntimeException) { message = "Open account.protonvpn.com/downloads in Blank." }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Get a profile from Proton") }
                            if (choice != null) {
                                var confirm by remember { mutableStateOf(false) }
                                TextButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Remove profile", color = colors.error)
                                }
                                if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                                    title = { Text("Remove this profile from Blank?") },
                                    confirmButton = { TextButton(onClick = {
                                        profiles.forget(choice)
                                        servers = profiles.list()
                                        selected = servers.firstOrNull()?.id
                                        message = ""
                                        confirm = false
                                    }) { Text("Remove") } },
                                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
                            }
                        }
                        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        window.setLayout((resources.displayMetrics.widthPixels * 0.94f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
        window.setBackgroundDrawableResource(android.R.color.transparent)
    }
}
