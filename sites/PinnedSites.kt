package org.mozilla.fenix.sites

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import mozilla.components.feature.top.sites.TopSite
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components

@Composable
internal fun SiteMark(url: String, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val icon by produceState<Bitmap?>(null, url) {
        value = context.siteIcon(url)
    }
    val image = icon
    if (image != null) Image(image.asImageBitmap(), null, modifier)
    else Icon(painterResource(R.drawable.blank_mark), null, modifier)
}

@Composable
internal fun AddressField(value: String, change: (String) -> Unit, enabled: Boolean = true) {
    val invalid = value.isNotBlank() && siteUrl(value) == null
    OutlinedTextField(
        value, { change(it.take(8193)) }, Modifier.fillMaxWidth(), enabled = enabled,
        label = { Text("Website address") }, placeholder = { Text("example.com") },
        singleLine = true, isError = invalid,
        supportingText = { if (invalid) Text("Enter a valid website address.") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
    )
}

@Composable
internal fun PinnedSites(open: (String) -> Unit) {
    val storage = LocalContext.current.components.core.pinnedSiteStorage
    val scope = rememberCoroutineScope()
    var pins by remember { mutableStateOf(emptyList<TopSite.Pinned>()) }
    var editing by remember { mutableStateOf<TopSite.Pinned?>(null) }
    var dialog by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        revision++
        onPauseOrDispose { }
    }
    LaunchedEffect(revision) {
        try {
            pins = storage.userPins()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = "Could not read pinned sites."
        }
    }
    PinGrid(pins, open, onEdit = { editing = it; message = ""; dialog = true })
    if (!dialog) {
        if (message.isNotBlank()) Text(message)
        return
    }
    val pin = editing
    var address by rememberSaveable(pin?.id) { mutableStateOf(pin?.url.orEmpty()) }
    var label by rememberSaveable(pin?.id) { mutableStateOf(pin?.title.orEmpty().take(80)) }
    val url = siteUrl(address)
    fun save(remove: Boolean) {
        if (saving) return
        saving = true
        scope.launch {
            try {
                if (remove && pin != null) {
                    storage.removePinnedSite(pin)
                } else if (url != null) {
                    if (storage.userPins().any { it.id != pin?.id && siteUrl(it.url) == url }) {
                        message = "This site is already pinned."
                        return@launch
                    }
                    val title = label.trim().ifBlank { siteHost(url) }
                    if (pin == null) storage.addPinnedSite(title, url)
                    else storage.updatePinnedSite(pin, title, url)
                }
                message = ""
                dialog = false
                revision++
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Could not update pinned sites."
            } finally {
                saving = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) dialog = false },
        title = { Text(if (pin == null) "Pin site" else "Edit pinned site") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AddressField(address, { address = it; message = "" }, !saving)
                OutlinedTextField(label, { label = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true,
                    enabled = !saving, label = { Text("Name (optional)") })
                if (pin != null) TextButton(onClick = { save(true) }, enabled = !saving) {
                    Text("Unpin from home", color = MaterialTheme.colorScheme.error)
                }
                if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = { save(false) }, enabled = !saving && url != null) {
                Text(if (pin == null) "Pin" else "Save")
            }
        },
        dismissButton = { TextButton(onClick = { dialog = false; message = "" }) { Text("Cancel") } },
    )
}

@Composable
internal fun PinGrid(
    pins: List<TopSite.Pinned>,
    open: (String) -> Unit,
    onEdit: (TopSite.Pinned?) -> Unit,
    mark: @Composable (String) -> Unit = { SiteMark(it, Modifier.size(32.dp)) },
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (start in 0..pins.size step 4) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4) { offset ->
                    val index = start + offset
                    val pin = pins.getOrNull(index)
                    if (index > pins.size) {
                        Spacer(Modifier.weight(1f))
                    } else key(pin?.url) {
                        val label = pin?.let { it.title?.takeIf(String::isNotBlank) ?: siteHost(it.url) } ?: "Pin site"
                        Column(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                                .background(if (pin == null) colors.surfaceContainer else colors.surfaceContainerHigh)
                                .combinedClickable(
                                    role = Role.Button,
                                    onClick = { if (pin == null) onEdit(null) else open(pin.url) },
                                    onLongClickLabel = if (pin == null) null else "Edit or unpin",
                                    onLongClick = if (pin == null) null else ({ onEdit(pin) }),
                                ).padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (pin != null) mark(pin.url)
                            else Text("+", style = MaterialTheme.typography.headlineSmall, color = colors.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = colors.onSurface, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
