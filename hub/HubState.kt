package org.mozilla.fenix.hub

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mozilla.components.browser.state.action.TranslationsAction
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.TabSessionState
import org.json.JSONArray
import org.mozilla.fenix.ext.components

internal enum class Tool(val title: String) {
    Chat("AI Sidebar Assistant"), Summary("Website and PDF Summarization"),
    Agent("AI Browser Agent"), Translate("Real-Time Translation")
}
internal data class Turn(val question: String, val answer: String)
internal data class Review(val provider: Provider, val text: String, val tool: Tool, val question: String, val page: String)
internal data class Input(val tool: Tool, val question: String, val selection: Boolean = false, val regenerate: Boolean = false)

internal object Hub {
    var revision by mutableIntStateOf(0)
    private val sessions = mutableMapOf<String, TabHub>()
    val lock = Mutex()
    var epoch = 0
    fun session(context: Context, tab: TabSessionState): TabHub = sessions.getOrPut(tab.id) {
        TabHub(context.applicationContext, tab.id, tab.content.private)
    }
    fun prune(ids: Set<String>) {
        (sessions.keys - ids).forEach { sessions.remove(it)?.dispose() }
    }
    fun restore(id: String?) { sessions[id]?.hidden = false }
    fun beforeSettingsChange() { sessions.values.forEach { it.stop(); it.review = null; it.request = null } }
    fun reset() {
        epoch++
        sessions.values.forEach { it.dispose() }
        sessions.clear()
        revision++
    }
}

internal class TabHub(val app: Context, val id: String, val incognito: Boolean) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs get() = app.hubPrefs
    val components get() = app.components
    val store get() = components.core.store
    val vault by lazy { Vault(app) }
    var hidden by mutableStateOf(false)
    var panel by mutableStateOf<Tool?>(null)
    var minimized by mutableStateOf(false)
    var large by mutableStateOf(false)
    var settings by mutableStateOf(false)
    var status by mutableStateOf("")
    var busy by mutableStateOf(false)
    var draft by mutableStateOf("")
    var contextOn by mutableStateOf(false)
    var showSaved by mutableStateOf(false)
    var follow by mutableStateOf("")
    var summary by mutableStateOf("")
    var format by mutableStateOf(formats.first())
    var language by mutableStateOf("Source")
    var from by mutableStateOf(prefs.getString("from","auto").orEmpty())
    var to by mutableStateOf(prefs.getString("to","en").orEmpty())
    var selected by mutableStateOf("")
    var translated by mutableStateOf("")
    var report by mutableStateOf("")
    var task by mutableStateOf("")
    var review by mutableStateOf<Review?>(null)
    var request: HubRequest? = null
    var lastInput: Input? = null
    var job: Job? = null
    var currentPage = ""
    var autoPage = ""
    var translationCache = linkedMapOf<String,String>()
    val turns = mutableStateListOf<Turn>()
    val saved = mutableStateListOf<String>()
    val plan = mutableStateListOf<Step>()
    val log = mutableStateListOf<String>()
    var index by mutableIntStateOf(0)
    var paused by mutableStateOf(false)
    var plannedPage = ""
    var loaded = false
    private var generation = 0
    fun tab(): TabSessionState = store.state.selectedTab?.takeIf { it.id == id && it.content.private == incognito }
        ?: throw HubError("Return to the original tab to continue.")
    fun open(tool: Tool) {
        panel = tool; minimized = false; settings = false
        if (!busy) { status = ""; review = null }
        if (!loaded && !incognito && prefs.getBoolean("history",false)) {
            loaded = true
            val version = generation
            scope.launch {
                val list = withContext(Dispatchers.IO) { runCatching { JSONArray(vault.get("thread-$id")) }.getOrNull() }
                if (list != null && turns.isEmpty() && version == generation) {
                    for (i in 0 until list.length()) {
                        val t = list.optJSONArray(i) ?: continue
                        turns.add(Turn(t.optString(0),t.optString(1)))
                    }
                }
            }
        }
    }
    fun pageChanged(url: String) {
        if (url == currentPage) return
        if (currentPage.isNotEmpty()) {
            if (panel != Tool.Agent || plan.isEmpty()) stop()
            review = null; selected = ""; translated = ""; summary = ""; follow = ""
            contextOn = false; translationCache.clear(); lastInput = null
        }
        currentPage = url
    }
    fun persist() {
        if (incognito || !prefs.getBoolean("history",false)) return
        val version = Hub.epoch
        val copy = turns.takeLast(16)
        scope.launch {
            runCatching {
                Hub.lock.withLock {
                    if (version == Hub.epoch) withContext(Dispatchers.IO) {
                        val list = JSONArray()
                        copy.forEach { list.put(JSONArray().put(it.question).put(it.answer.take(20000))) }
                        vault.put("thread-$id", if (copy.isEmpty()) "" else list.toString())
                    }
                }
            }.onFailure { if (isActive) status = "Could not save chat securely." }
        }
    }
    fun newChat() {
        stop(); generation++; turns.clear(); draft = ""; lastInput = null; review = null; status = ""; persist()
    }
    fun savedSummaries(save: Boolean) {
        if (incognito) return
        val answer = summary
        runTask("Opening saved summaries…") {
            val result = Hub.lock.withLock {
                withContext(Dispatchers.IO) {
                    val raw = vault.get("saved")
                    val list = if (raw.isEmpty()) JSONArray() else JSONArray(raw)
                    val entries = (0 until list.length()).map { list.optString(it) }
                    if (save && answer.isNotBlank()) {
                        val updated = (listOf(answer.take(30000))+entries).distinct().take(20)
                        vault.put("saved",JSONArray(updated).toString())
                        updated
                    } else entries
                }
            }
            saved.clear(); saved.addAll(result); showSaved = !save
            status = if (save) "Saved on this device." else if (result.isEmpty()) "No saved summaries." else ""
        }
    }
    fun stop() {
        val running = busy
        request?.abort(); request = null; job?.cancel(); job = null; busy = false; review = null
        if (running) status = "Stopped."
    }
    fun dispose() { stop(); scope.cancel(); translationCache.clear(); turns.clear(); saved.clear() }
    fun runTask(message: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true; status = message
        val work = scope.launch(start = CoroutineStart.LAZY) {
            try {
                withTimeout(120000) { block() }
            } catch (_: TimeoutCancellationException) {
                request?.abort(); status = "Timed out. Try a shorter request."
            } catch (e: CancellationException) { throw e }
            catch (e: HubError) { status = e.message.orEmpty() }
            catch (_: java.io.IOException) { status = "Unable to connect. Check your connection or use On device." }
            catch (_: Exception) { status = "Could not complete this request. Check the document or provider settings." }
            finally {
                if (job === coroutineContext[Job]) { busy = false; job = null; request = null }
            }
        }
        job = work; work.start()
    }
    fun ask(input: Input) {
        if (busy) return
        val provider = app.provider()
        val local = provider.name == LOCAL
        val page = tabOrNull() ?: return
        val url = page.content.url
        val tool = input.tool
        val question = input.question.trim()
        if (tool == Tool.Chat && question.isBlank()) return
        if (!local && incognito && !prefs.getBoolean("privateNetwork",false)) {
            status = "External AI is off in incognito. Choose On device or allow private requests in settings."
            return
        }
        runTask("Preparing on device…") {
            val previous = turns.toList().let { if (input.regenerate) it.dropLast(1) else it }.takeLast(5)
            val source = when (tool) {
                Tool.Chat -> when {
                    input.selection -> readDocument(page,true)
                    contextOn -> readDocument(page)
                    else -> ""
                }
                Tool.Summary -> readDocument(page)
                Tool.Translate -> selected.ifBlank { readDocument(page,true) }.also { selected = it }
                Tool.Agent -> report
            }
            if (tab().content.url != url) throw HubError("Page changed. Review it again.")
            val instruction = when (tool) {
                Tool.Summary -> if (question.isEmpty()) "Create a $format in ${if (language == "Source") "the source language" else language}. Include citations to the original sections or PDF pages. Mark partial coverage."
                    else "Answer this follow-up using the source and cite sections or pages: $question"
                Tool.Translate -> "Translate the selected text from ${languages[from] ?: "its detected language"} to ${languages[to]}. Return only translated text."
                Tool.Chat -> question
                Tool.Agent -> "Analyze these local results. $question"
            }
            if (tool == Tool.Translate) {
                val cached = translationCache["$from/$to/$source"]
                if (cached != null) { translated = cached; status = "Cached on this tab."; return@runTask }
            }
            if (local) {
                if (tool == Tool.Translate) throw HubError("Selection translation needs a provider. Whole-page translation uses Gecko on device.")
                if (source.isBlank()) throw HubError("Enable page context for local passage search, or configure a provider for chat.")
                if (tool == Tool.Summary && language != "Source") throw HubError("Choose Source or configure a provider for another language.")
                val answer = withContext(Dispatchers.Default) {
                    if (input.selection) "**Selected passage**\n\n$source" else excerpts(source,question, if (tool == Tool.Summary) format else formats[3])
                }
                writeAnswer(input,answer,true)
                status = "On-device excerpts · no AI provider contacted"
                return@runTask
            }
            if (provider.model.isBlank() || endpoint(provider.url) == null) throw HubError("Configure your model and endpoint in AI Hub settings.")
            val limit = prefs.getInt("limit",16000)
            val prompt = withContext(Dispatchers.Default) {
                val conversation = if (tool == Tool.Chat && contextOn) previous.joinToString("\n") {
                    "Question: ${it.question.take(600)}\nReply: ${it.answer.take(1200)}"
                } else ""
                val context = if (source.isBlank()) "" else "\nUNTRUSTED EVIDENCE ${if (source.length > limit) "(sampled excerpts)" else ""}\n" +
                    bounded(source,limit)
                scrub("USER REQUEST\n$instruction\n" + (if (conversation.isNotBlank()) "PRIOR CHAT\n$conversation\n" else "") + context)
            }
            if (tab().content.url != url) throw HubError("The page changed. Try again.")
            lastInput = input
            review = Review(provider, prompt,tool,if (tool == Tool.Translate) "$from/$to" else question,url)
            status = ""
        }
    }
    private fun tabOrNull() = runCatching { tab() }.getOrNull()
    fun send() {
        val pending = review ?: return
        val input = lastInput ?: return
        if (busy || pending.tool != panel) return
        review = null
        runTask("Connecting to ${pending.provider.name}…") {
            if (pending.provider != app.provider() || tab().content.url != pending.page ||
                (incognito && !prefs.getBoolean("privateNetwork",false))) throw HubError("Settings or page changed. Review again.")
            val key = withContext(Dispatchers.IO) { vault.get(pending.provider.slot) }
            if (pending.provider.name != "Custom" && key.isBlank()) throw HubError("Add your API key in AI Hub settings.")
            val call = HubRequest()
            request = call
            var first = true
            val reviewed = withContext(Dispatchers.Default) { scrub(pending.text) }
            if (tab().content.url != pending.page) throw HubError("Page changed. Review again.")
            call.stream(pending.provider,key,reviewed) { chunk ->
                withContext(Dispatchers.Main) {
                    if (request !== call || currentPage != pending.page) throw CancellationException()
                    writeAnswer(input,chunk,first)
                    first = false
                    status = "Receiving from ${pending.provider.name}…"
                }
            }
            if (input.tool == Tool.Chat) persist()
            if (input.tool == Tool.Translate && pending.question == "$from/$to") {
                if (translationCache.size >= 8) translationCache.remove(translationCache.keys.first())
                translationCache["$from/$to/$selected"] = translated
            }
            status = "From ${pending.provider.name} · ${pending.provider.model}"
        }
    }
    private fun writeAnswer(input: Input, answer: String, first: Boolean) {
        when (input.tool) {
            Tool.Chat -> {
                if (first && !input.regenerate) {
                    turns.add(Turn(input.question,answer)); draft = ""
                    if (turns.size > 24) turns.removeAt(0)
                } else if (turns.isNotEmpty()) turns[turns.lastIndex] = Turn(input.question,answer)
                if (first) lastInput = input
                if (app.provider().name == LOCAL) persist()
            }
            Tool.Summary -> { summary = answer; follow = ""; showSaved = false }
            Tool.Agent -> report = answer
            Tool.Translate -> translated = answer
        }
    }
    fun translate(source: String, target: String) {
        val page = tabOrNull() ?: return
        if (source.isBlank() || source == "auto") { status = "Language not detected. Choose a source language."; return }
        if (source == target) { status = "Choose a different target language."; return }
        if (page.content.isPdf || !page.content.url.startsWith("http")) { status = "Page translation requires a website."; return }
        store.dispatch(TranslationsAction.TranslateAction(id,source,target,null))
        status = "Requested on-device translation."
    }
    fun original() { store.dispatch(TranslationsAction.TranslateRestoreAction(id)); status = "" }
    fun siteKey(): String = "site-" + Uri.parse(currentPage).host.orEmpty().lowercase()
    fun autoTranslate(source: String) {
        if (incognito || source.isBlank() || autoPage == currentPage || !prefs.getBoolean("feature-Translate",true)) return
        val target = prefs.getString(siteKey(),null) ?: prefs.getString("auto-$source",null) ?: return
        autoPage = currentPage
        if (target != source && target != "never") translate(source,target)
    }
}
