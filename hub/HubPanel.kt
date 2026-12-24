package org.mozilla.fenix.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import mozilla.components.ui.icons.R as icons
import java.net.URI

@Composable
internal fun Small(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable
internal fun ActionRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp),
        verticalAlignment=Alignment.CenterVertically,content=content)
}
@Composable
internal fun Toggle(title: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=50.dp).clickable { change(!on) },
        verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
        Switch(checked=on, onCheckedChange=change)
    }
}
@Composable
internal fun Choice(name: String, current: String, values: List<String>, choose: (String) -> Unit) {
    var shown by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick={ shown=true },modifier=Modifier.heightIn(min=48.dp)) {
            Text("$name · $current")
            Icon(painterResource(icons.drawable.mozac_ic_chevron_down_16),null)
        }
        DropdownMenu(expanded=shown,onDismissRequest={shown=false},modifier=Modifier.heightIn(max=320.dp)) {
            values.forEach { item ->
                DropdownMenuItem(text={Text(item)},onClick={shown=false; choose(item)})
            }
        }
    }
}

internal fun copyText(ctx: Context, text: String, private: Boolean) {
    val clip = ClipData.newPlainText("Blank",text)
    if (private) clip.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE",true) }
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(ctx,"Copied",Toast.LENGTH_SHORT).show()
}

internal fun inlineText(raw: String): AnnotatedString = buildAnnotatedString {
    var end = 0
    Regex("""\*\*([^*\n]+)\*\*|`([^`\n]+)`|\*([^*\n]+)\*""").findAll(raw).forEach { m ->
        append(raw.substring(end,m.range.first))
        when {
            m.groups[1] != null -> withStyle(SpanStyle(fontWeight=FontWeight.Bold)) { append(m.groupValues[1]) }
            m.groups[2] != null -> withStyle(SpanStyle(fontFamily=FontFamily.Monospace)) { append(m.groupValues[2]) }
            else -> withStyle(SpanStyle(fontStyle=androidx.compose.ui.text.font.FontStyle.Italic)) { append(m.groupValues[3]) }
        }
        end = m.range.last + 1
    }
    append(raw.substring(end))
}
@Composable
internal fun Markdown(text: String) {
    SelectionContainer {
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            text.split("```",limit=50).forEachIndexed { index, part ->
                if (index % 2 == 1) {
                    val code = part.replaceFirst(Regex("""^[a-zA-Z0-9+#.-]{0,20}\n"""),"")
                    Surface(color=MaterialTheme.colorScheme.surfaceContainerHighest,shape=RoundedCornerShape(14.dp)) {
                        Text(code.trimEnd(), Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp),
                            fontFamily=FontFamily.Monospace,style=MaterialTheme.typography.bodySmall)
                    }
                } else if (part.isNotBlank()) {
                    val rich = remember(part) { buildAnnotatedString {
                        part.trim().lines().forEachIndexed { i, line ->
                            if (i > 0) append('\n')
                            if (line.startsWith("#")) withStyle(SpanStyle(fontWeight=FontWeight.Bold)) {
                                append(inlineText(line.trimStart('#',' ')))
                            } else append(inlineText(line.replaceFirst(Regex("""^[-*] """),"• ")))
                        }
                    } }
                    Text(rich,style=MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
@Composable
private fun ResultBlock(text: String, s: TabHub, share: Boolean = false) {
    val ctx = LocalContext.current
    Surface(color=MaterialTheme.colorScheme.surfaceContainer,shape=RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Markdown(text)
            ActionRow {
                TextButton(onClick = { copyText(ctx,text,s.incognito) }) { Text("Copy") }
                if (share) TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text)
                    runCatching { ctx.startActivity(Intent.createChooser(send,"Share summary")) }
                        .onFailure { s.status = "Sharing is unavailable." }
                }) { Text("Share") }
                if (share && !s.incognito) TextButton(onClick = { s.savedSummaries(true) },enabled=!s.busy) { Text("Save") }
            }
        }
    }
}

@Composable
internal fun HubPanel(s: TabHub, live: Live) {
    val tool = s.panel ?: return
    fun minimize() { s.minimized = true; s.settings = false }
    fun close() { s.stopPlan(); s.panel = null; s.minimized = false; s.settings = false; s.status = "" }
    Dialog(onDismissRequest={ if (s.settings) s.settings=false else minimize() },
        properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false,securePolicy=SecureFlagPolicy.SecureOn)) {
        val appear = remember { Animatable(0f) }
        LaunchedEffect(Unit) { appear.animateTo(1f,spring(stiffness=470f,dampingRatio=0.9f)) }
        val keyboard = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        val height by animateFloatAsState(if (s.large || s.settings || keyboard) 1f else .78f, spring(stiffness=450f),label="Hub height")
        val provider = s.app.provider()
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),contentAlignment=Alignment.BottomCenter) {
            Box(Modifier.fillMaxSize().clickable(onClickLabel="Minimize AI Hub") { minimize() })
            Surface(modifier=Modifier.widthIn(max=640.dp).fillMaxWidth().fillMaxHeight(height).graphicsLayer {
                translationY=(1-appear.value)*size.height; alpha=appear.value.coerceIn(0f,1f)
            }, color=MaterialTheme.colorScheme.surface,
                shape=RoundedCornerShape(topStart=26.dp,topEnd=26.dp), shadowElevation=14.dp) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(start=16.dp,end=4.dp,top=6.dp,bottom=4.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Icon(painterResource(if (s.settings) icons.drawable.mozac_ic_settings_24 else tool.icon),
                            null,Modifier.size(24.dp),tint=MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(if(s.settings) "AI Hub settings" else tool.title,Modifier.weight(1f).semantics { heading() },
                            style=MaterialTheme.typography.titleMedium,maxLines=3,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (!s.settings) {
                            IconButton(onClick={s.settings=true},enabled=!s.busy && s.review==null) {
                                Icon(painterResource(icons.drawable.mozac_ic_settings_24),"AI settings")
                            }
                            IconButton(onClick={s.large=!s.large}) {
                                Icon(painterResource(if(s.large) icons.drawable.mozac_ic_chevron_down_24 else icons.drawable.mozac_ic_chevron_up_24),
                                    if (s.large) "Reduce" else "Expand")
                            }
                            IconButton(onClick={minimize()}) { Text("—",Modifier.semantics { contentDescription="Minimize" }) }
                        }
                        IconButton(onClick={ if (s.settings) s.settings=false else close() }) {
                            Icon(painterResource(icons.drawable.mozac_ic_cross_24),"Close")
                        }
                    }
                    HorizontalDivider()
                    if (s.settings) {
                        HubSettings(s.app,s.id,s.incognito) { s.settings=false }
                    } else {
                        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        val scroll = rememberScrollState()
                        val pending = s.review
                        LaunchedEffect(pending != null, tool) { scroll.scrollTo(0) }
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal=18.dp, vertical=12.dp),
                            verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            Small((if (s.incognito) "Private · " else "") + when {
                                tool == Tool.Translate -> "Gecko page translation · ${provider.name} for selected text"
                                tool == Tool.Agent -> "Local planner · approval required for each action"
                                provider.name == LOCAL -> "On device · extracts source passages without a cloud model"
                                else -> "External · ${provider.name} · ${provider.model} · review before sending"
                            })
                            if (pending != null) {
                                Text("Review before sending",style=MaterialTheme.typography.titleMedium)
                                Text("${URI(pending.provider.url).host} will receive the text below. Remove any personal or confidential details. Responses cannot run actions.")
                                OutlinedTextField(pending.text,{ s.review = pending.copy(text=it.take(48000)) },
                                    label={Text("Outgoing text")},modifier=Modifier.fillMaxWidth(),minLines=4,maxLines=12)
                                ActionRow {
                                    Button(onClick={s.send()},enabled=pending.text.isNotBlank()) { Text("Send to ${pending.provider.name}") }
                                    TextButton(onClick={s.review=null}) { Text("Cancel") }
                                }
                            } else when (tool) {
                                Tool.Chat -> ChatPane(s,live)
                                Tool.Summary -> SummaryPane(s,live)
                                Tool.Agent -> AgentPane(s,live)
                                Tool.Translate -> TranslationPane(s,live)
                            }
                        }
                        if (s.busy || s.status.isNotBlank()) Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=5.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Text(s.status, Modifier.weight(1f).semantics { liveRegion=LiveRegionMode.Polite },
                                style=MaterialTheme.typography.bodySmall,maxLines=4)
                            if (s.busy) TextButton(onClick={ if (tool==Tool.Agent) s.stopPlan() else s.stop() }) { Text("Stop") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatPane(s: TabHub, live: Live) {
    val local = s.app.provider().name == LOCAL
    val hasPage = live.url.startsWith("http") || live.pdf
    Toggle("Include current page and recent chat",s.contextOn) { s.contextOn=it }
    if (!hasPage) Small("Open a website to share context. You can still chat with a configured model.")
    if (s.turns.isEmpty()) {
        Text(if(local) "Find a passage" else "What would you like to explore?", style=MaterialTheme.typography.headlineSmall)
        if (hasPage) {
            val prompts = if(live.pdf) listOf("What are the main findings?", "Which pages discuss limitations?")
                else listOf("What is the main claim?", "List supporting evidence", "Which sources should I check?")
            ActionRow { prompts.forEach { p -> SuggestionChip(onClick={s.draft=p},label={Text(p)}) } }
        }
    }
    s.turns.forEach { turn ->
        Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.secondaryContainer) {
            Text(turn.question,Modifier.padding(12.dp),style=MaterialTheme.typography.bodyMedium)
        }
        ResultBlock(turn.answer,s)
    }
    if (s.turns.isNotEmpty()) ActionRow {
        TextButton(onClick={
            val last = s.turns.last()
            s.ask(Input(Tool.Chat,last.question,selection=s.lastInput?.selection == true,regenerate=true))
        },enabled=!s.busy) { Text("Regenerate") }
        TextButton(onClick={s.newChat()}) { Text("New chat") }
    }
    OutlinedTextField(s.draft,{s.draft=it.take(4000)},Modifier.fillMaxWidth(),enabled=!s.busy,
        label={Text(if(local) "Keywords or question" else "Ask Blank")},maxLines=6)
    ActionRow {
        Button(onClick={s.ask(Input(Tool.Chat,s.draft))},enabled=!s.busy && s.draft.isNotBlank()) {
            Text(if(local) "Find" else "Review")
        }
        if (hasPage) OutlinedButton(enabled=!s.busy,onClick={s.ask(Input(Tool.Chat,"Explain this selected passage in plain language.",true))}) {
            Text(if(local) "Read selection" else "Explain selection")
        }
    }
}
@Composable
private fun SummaryPane(s: TabHub, live: Live) {
    Text(if(live.pdf) "PDF document" else "Current webpage",style=MaterialTheme.typography.titleMedium)
    Small("Large documents may be excerpted. PDF reading covers up to 200 pages or 32 MB. Scanned pages need OCR.")
    Choice("Format",s.format,formats) { s.format=it }
    Choice("Language",s.language,listOf("Source")+languages.values) { s.language=it }
    ActionRow {
        Button(enabled=!s.busy,onClick={s.ask(Input(Tool.Summary,""))}) { Text("Summarize") }
        if (!s.incognito) TextButton(enabled=!s.busy,onClick={ if (s.showSaved) s.showSaved=false else s.savedSummaries(false) }) {
            Text(if(s.showSaved) "Back" else "Saved")
        }
    }
    if (s.showSaved) s.saved.forEach { ResultBlock(it,s) }
    else if (s.summary.isNotBlank()) {
        ResultBlock(s.summary,s,true)
        OutlinedTextField(s.follow,{s.follow=it.take(1500)},Modifier.fillMaxWidth(),label={Text("Ask about the source")})
        OutlinedButton(onClick={s.ask(Input(Tool.Summary,s.follow))},enabled=!s.busy && s.follow.isNotBlank()) { Text("Ask follow-up") }
    }
}
@Composable
private fun AgentPane(s: TabHub,live: Live) {
    Text("Plan a task",style=MaterialTheme.typography.titleLarge)
    Small("Use “then” between steps. Supports searching, opening HTTPS pages, finding text, extracting data, comparing open tabs, grouping and switching tabs. Never submits forms or makes purchases.")
    if (s.plan.isEmpty()) {
        OutlinedTextField(s.task,{s.task=it.take(2000)},Modifier.fillMaxWidth(),label={Text("What should Blank do?")},minLines=2,maxLines=6)
        ActionRow {
            listOf("research solar panels then find prices","compare tabs 1 and 2","extract data","group tabs as Reading",
                "fill \"City\" with \"Paris\"","switch to tab 2").forEach { example ->
                SuggestionChip(onClick={s.task=example},label={Text(example)})
            }
        }
        Button(onClick={s.makePlan()},enabled=!s.busy && s.task.isNotBlank()) { Text("Preview plan") }
    } else {
        Text("Step ${s.index+1} of ${s.plan.size}",style=MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(progress={s.index.toFloat()/s.plan.size.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth())
        s.plan.forEachIndexed { n, step ->
            Text("${if(n<s.index) "✓" else (n+1).toString()+"."} ${step.label}",
                fontWeight=if(n==s.index) FontWeight.Bold else FontWeight.Normal)
        }
        val next = s.plan.getOrNull(s.index)
        if (next != null) {
            val allowed = s.prefs.getBoolean("allow-${next.ability}",false)
            Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.secondaryContainer) {
                Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Approve this step?",fontWeight=FontWeight.Bold)
                    Text(next.label)
                    if (next.ability == Ability.Fill) Text("The site can read this field immediately. Never use private or payment details.")
                    if (next.ability == Ability.Navigate) Text("Replaces the current page. Your search engine or the destination will receive the request.")
                    if (next.ability in listOf(Ability.Compare,Ability.Tabs)) {
                        s.modeTabs().take(40).forEachIndexed { i, tab -> Text("${i+1} · ${tab.content.title.take(58)}") }
                    }
                    if (!allowed) Text("Enable “${next.ability.label}” in settings to use this action.")
                    Button(onClick={s.advance()}, enabled=allowed && !s.busy && !s.paused && !live.loading) { Text("Approve & run") }
                }
            }
        }
        ActionRow {
            OutlinedButton(onClick={ s.paused = !s.paused }) { Text(if(s.paused) "Resume" else "Pause after current step") }
            TextButton(onClick={s.stopPlan()}) { Text("Stop task") }
        }
    }
    if (s.log.isNotEmpty()) {
        Text("Activity",style=MaterialTheme.typography.titleMedium)
        s.log.forEach { Small(it) }
        ResultBlock(s.report,s)
        if (s.plan.isEmpty() && s.app.provider().name != LOCAL)
            OutlinedButton(onClick={s.ask(Input(Tool.Agent,"Compare the findings, flag uncertainty and cite sources."))},enabled=!s.busy) {
                Text("Review for AI analysis")
            }
    }
}
@Composable
private fun TranslationPane(s: TabHub, live: Live) {
    val prefs = s.prefs
    val source = if (s.from=="auto") live.language else s.from
    val auto = "Detect automatically" + (languages[live.language]?.let { " · $it" } ?: "")
    fun code(label: String) = languages.entries.firstOrNull { it.value==label }?.key ?: "auto"
    Choice("From",languages[s.from] ?: auto,listOf(auto)+languages.values) {
        s.from=code(it); s.translated=""
        if(!s.incognito) prefs.edit().putString("from",s.from).apply()
    }
    Choice("To",languages[s.to] ?: s.to,languages.values.toList()) {
        s.to=code(it); s.translated=""
        if(!s.incognito) prefs.edit().putString("to",s.to).apply()
    }
    Small("Gecko may download language files. Availability depends on the language pair. Web layout and dynamic content are handled by the browser engine.")
    if (live.processing) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (live.error) Text("Translation unavailable for this page or language pair.",color=MaterialTheme.colorScheme.error)
    ActionRow {
        Button(onClick={s.translate(source,s.to)},enabled=!live.processing) { Text("Translate page") }
        OutlinedButton(onClick={s.original()},enabled=live.translated && !live.processing) { Text("Original") }
    }
    if (!s.incognito) {
        var changed by remember { mutableIntStateOf(0) }
        key(changed,source,s.to) {
            if (source.isNotBlank() && source != s.to) Toggle("Always translate ${languages[source] ?: source} to ${languages[s.to]}",
                prefs.getString("auto-$source",null)==s.to) {
                prefs.edit().putString("auto-$source",if(it) s.to else null).apply(); changed++
            }
            if (live.url.startsWith("http")) Choice("This site", when (prefs.getString(s.siteKey(),null)) {
                null -> "Default"; "never" -> "Never"; else -> "Always"
            },listOf("Default","Always","Never")) {
                prefs.edit().putString(s.siteKey(),when (it) { "Never"->"never"; "Always"->s.to; else->null }).apply()
                changed++
            }
        }
    }
    HorizontalDivider()
    OutlinedTextField(s.selected,{s.selected=it.take(10000); s.translated=""},Modifier.fillMaxWidth(),
        label={Text("Selection or pasted text")},maxLines=6,enabled=!s.busy)
    ActionRow {
        OutlinedButton(enabled=!s.busy,onClick={s.runTask("Reading selection…") {
            s.selected=readDocument(s.tab(),true); s.translated=""; s.status=""
        }}) { Text("Get selection") }
        Button(enabled=!s.busy,onClick={s.ask(Input(Tool.Translate,"Translate selection",true))}) { Text("Translate text") }
    }
    if (s.translated.isNotBlank()) ResultBlock(s.translated,s)
}
