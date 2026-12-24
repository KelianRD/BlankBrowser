package org.mozilla.fenix.hub

import android.content.Context
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.theme.FirefoxTheme

internal fun addHubPreference(fragment: PreferenceFragmentCompat) {
    val context = fragment.requireContext()
    val preference = Preference(context).apply {
        title = "AI Hub"
        summary = "Bubble, models, privacy and permissions"
        key = "blank_hub_settings"
        order = 3
        setOnPreferenceClickListener {
            val dialog = ComponentDialog(context,android.R.style.Theme_Material_Dialog_NoActionBar)
            dialog.window?.apply {
                addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                setBackgroundDrawableResource(android.R.color.transparent)
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(this,false)
            }
            dialog.setContentView(ComposeView(context).apply {
                setContent {
                    FirefoxTheme {
                        Surface(Modifier.fillMaxWidth().safeDrawingPadding().imePadding(),shape=RoundedCornerShape(24.dp)) {
                            val components = context.components
                            HubSettings(context,components.core.store.state.selectedTabId,components.appStore.state.mode.isPrivate) {
                                dialog.dismiss()
                            }
                        }
                    }
                }
            })
            dialog.show()
            dialog.window?.setLayout((context.resources.displayMetrics.widthPixels*.94f).toInt(),
                (context.resources.displayMetrics.heightPixels*.88f).toInt())
            true
        }
    }
    fragment.preferenceScreen.addPreference(preference)
}

@Composable
internal fun HubSettings(context: Context,tabId: String?,incognito: Boolean,done: () -> Unit) {
    val p = context.hubPrefs
    val vault = remember { Vault(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var choice by remember { mutableStateOf(context.provider()) }
    var keyText by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(p.getInt("limit",16000)) }
    val toggles = remember { mutableStateMapOf<String,Boolean>() }
    fun checked(key:String, default:Boolean) = toggles[key] ?: p.getBoolean(key,default)
    @Composable fun flag(key:String, label:String, default:Boolean=false) {
        Toggle(label,checked(key,default)) { toggles[key]=it }
    }
    val enabled = checked("enabled",true)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("AI Hub", style=MaterialTheme.typography.headlineSmall)
        flag("enabled","Show floating AI Hub",true)
        if (tabId != null) OutlinedButton(onClick={
            Hub.restore(tabId); message="Bubble restored. Enable the Hub and save if disabled."
        }) { Text("Restore bubble on this tab") }
        Small("Drag to move. Tap to open or resume. Long-press to hide on this tab. Settings apply to the browser.")
        HorizontalDivider()
        Text("Intelligence",style=MaterialTheme.typography.titleMedium)
        Choice("Provider",choice.name,providers.map { it.name }) {
            choice=providers.first { provider -> provider.name==it }
            keyText=""; message=""
        }
        if (choice.name == LOCAL) Small("Offline passage search and extractive summaries. Whole-page translation runs in Gecko. Choose a provider for generative answers and selection translation.")
        else {
            if (choice.name == "Custom") OutlinedTextField(choice.url,{
                choice=choice.copy(url=it.trim().take(500)); keyText=""
            },label={Text("HTTPS chat completions URL")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            else Small(choice.url)
            OutlinedTextField(choice.model,{choice=choice.copy(model=it.trim().take(120))},label={Text("Model ID")},
                modifier=Modifier.fillMaxWidth(),singleLine=true)
            OutlinedTextField(keyText,{keyText=it.trim().take(512)}, label={
                Text(if(vault.has(choice.slot)) "Key saved · enter to replace" else "API key")
            },singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,autoCorrectEnabled=false),visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            Small("Use a trusted endpoint. Keys are encrypted with Android Keystore and bound to the exact endpoint. A custom server may accept no key.")
            Choice("Context characters",limit.toString(),listOf("8000","16000","32000")) { limit=it.toInt() }
        }
        HorizontalDivider()
        Text("Privacy",style=MaterialTheme.typography.titleMedium)
        Small("External requests always require review. Local processing does not send pages to a provider. Private chats are never saved.")
        flag("history","Keep encrypted chat history on device")
        flag("privateNetwork","Allow reviewed provider requests in incognito")
        Text("Features",style=MaterialTheme.typography.titleMedium)
        Tool.entries.forEach { flag("feature-$it",it.title,true) }
        Text("Agent permissions",style=MaterialTheme.typography.titleMedium)
        Small("Every enabled action still requires approval. Form entry never submits a form.")
        Ability.entries.forEach { flag("allow-$it",it.label) }
        HorizontalDivider()
        TextButton(onClick={confirm="Clear chats, saved summaries, site rules and translation cache?"}) { Text("Clear Hub data") }
        TextButton(onClick={confirm="Remove all saved API keys?"}) { Text("Remove API keys") }
        if (message.isNotBlank()) Text(message,color=MaterialTheme.colorScheme.primary)
        Button(onClick={
            val config = choice
            val secret = keyText
            if (config.name != LOCAL && (endpoint(config.url)==null || config.model.isBlank() || secret.any { it.code < 32 })) {
                message="Enter a valid HTTPS endpoint and a model ID."; return@Button
            }
            saving=true
            scope.launch {
                try {
                    if (secret.isNotBlank() && config.name != LOCAL) withContext(Dispatchers.IO) { vault.put(config.slot,secret) }
                    keyText=""
                    Hub.beforeSettingsChange()
                    val edit=p.edit().putString("provider",config.name).putString("model",config.model)
                        .putString("url",config.url).putInt("limit",limit)
                    toggles.forEach { (key,value)->edit.putBoolean(key,value) }
                    edit.apply()
                    if (!enabled) Hub.reset() else Hub.revision++
                    done()
                } catch (_:Exception) { message="Unable to save securely. Check device security." }
                finally { saving=false }
            }
        },enabled=!saving,modifier=Modifier.fillMaxWidth()) { Text(if(saving) "Saving…" else "Save settings") }
        TextButton(onClick=done) { Text("Cancel") }
    }
    if (confirm.isNotBlank()) AlertDialog(onDismissRequest={confirm=""},title={Text(confirm)},
        confirmButton={TextButton(onClick={
            val keys=confirm.startsWith("Remove")
            confirm=""
            scope.launch {
                Hub.beforeSettingsChange()
                if (keys) { vault.forgetKeys(); keyText=""; message="Keys removed." }
                else {
                    val edit=p.edit()
                    p.all.keys.filter {it.startsWith("auto-") || it.startsWith("site-")}.forEach { edit.remove(it) }
                    edit.apply()
                    Hub.reset()
                    withContext(NonCancellable) { Hub.lock.withLock { vault.clearHistory() } }
                    done()
                }
            }
        }) {Text("Confirm")}},dismissButton={TextButton(onClick={confirm=""}) {Text("Cancel")}})
}
