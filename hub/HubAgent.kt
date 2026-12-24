package org.mozilla.fenix.hub

import java.net.URI
import kotlinx.coroutines.*
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.browser.state.state.selectedOrDefaultSearchEngine
import mozilla.components.feature.tabdata.coordinator.data.findTab
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.fenix.tabgroups.privateGroups
import org.mozilla.fenix.tabstray.data.TabGroupTheme

internal enum class Ability(val label: String) {
    Read("Read this page"), Navigate("Open sites and search"), Tabs("Manage tabs"),
    Compare("Read two named tabs"), Fill("Fill a plain text field")
}
internal data class Step(val verb: String, val value: String, val ability: Ability, val extra: String = "") {
    val label get() = when (verb) {
        "compare" -> "Compare tabs $value and $extra"
        "fill" -> "Fill “$value” with “$extra”"
        "switch" -> "Switch to tab $value"
        "group" -> "Group ungrouped tabs as “$value”"
        else -> verb.replaceFirstChar { it.uppercase() } + " " + value
    }
}
private val unsafe = Regex("""(?i)\b(pay|checkout|purchase|buy|delete|send|submit|order|captcha|log ?in|authorize|password|token|bypass|transfer|unsubscribe|sign ?in|publish|upload|download|book|cancel)\b""")

/** Only user-entered instructions reach this closed vocabulary. Web and model output are data. */
internal fun parsePlan(input: String): List<Step> {
    if (input.length > 2000 || input.isBlank()) throw HubError("Enter a short task.")
    val parts = input.trim().split(Regex("""(?i)\s+then\s+|\n+""")).filter { it.isNotBlank() }
    if (parts.size > 6) throw HubError("Use up to six steps.")
    val steps = parts.map { clause ->
        val s = clause.trim().replace(Regex("""(?i)^please\s+"""),"")
        if (unsafe.containsMatchIn(s)) throw HubError("I cannot perform account, security or consequential actions. Complete those yourself.")
        val matches = { pattern: String -> Regex(pattern,RegexOption.IGNORE_CASE).matchEntire(s)?.groupValues }
        val open = matches("""(?:go to|navigate to|open|visit)\s+(\S+)""")
        val research = matches("""(?:research|search(?: for)?|look up)\s+(.+)""")
        val find = matches("""(?:find(?: in page)?|locate|show me)\s+(.+)""")
        val fill = matches("""fill(?: in)?\s+"([^"]{1,60})"\s+with\s+"([^"]{1,200})""" + "\"")
        val compare = matches("""compare(?: products (?:on|in))? tabs? (\d+) (?:and|with|vs) (?:tab )?(\d+)""")
        val group = matches("""(?:organize|group)(?: open)? tabs(?: as| into)?\s+(.{1,40})""")
        val switch = matches("""(?:switch to|open) tab (\d+)""")
        when {
            switch != null -> Step("switch",switch[1],Ability.Tabs)
            compare != null -> Step("compare",compare[1],Ability.Compare,compare[2])
            group != null -> Step("group",group[1],Ability.Tabs)
            fill != null && scrub(fill[2]) == fill[2] -> Step("fill",fill[1],Ability.Fill,fill[2])
            open != null -> {
                val url = open[1].let { if ("://" in it) it else "https://$it" }
                val uri = runCatching { URI(url) }.getOrNull()
                if (uri == null || uri.scheme != "https" || uri.host?.contains('.') != true ||
                    uri.rawQuery != null || uri.userInfo != null || uri.fragment != null || uri.port != -1)
                    throw HubError("Use a public HTTPS page without credentials or query parameters.")
                Step("open",url,Ability.Navigate)
            }
            research != null && scrub(research[1]) == research[1] -> Step("research",research[1],Ability.Navigate)
            find != null -> Step("find",find[1],Ability.Read)
            matches("""(?:extract|list)(?: structured)? (?:information|data|prices|facts|details)""") != null ->
                Step("extract","structured details",Ability.Read)
            matches("""(?:summarize|read|analyze)(?: this| the)?(?: page| document)?""") != null ->
                Step("summarize","this page",Ability.Read)
            else -> throw HubError("Unsupported step. Try “research solar panels then find prices” or “compare tabs 1 and 2”.")
        }
    }
    if (steps.dropLast(1).any { it.verb == "switch" }) throw HubError("Switch tabs only as the last step.")
    return steps
}

internal fun TabHub.modeTabs() = store.state.tabs.filter { it.content.private == incognito }
internal fun TabHub.makePlan() {
    try {
        val steps = parsePlan(task)
        plannedPage = tab().content.url
        plan.clear(); plan.addAll(steps); index = 0; paused = false
        log.clear(); report = ""; status = "Review each step. No actions run automatically."
    } catch (e: HubError) { status = e.message.orEmpty() }
}
internal fun TabHub.stopPlan() {
    stop(); plan.clear(); index = 0; paused = false; status = "Agent stopped. Completed changes remain."
}
internal fun TabHub.advance() {
    val step = plan.getOrNull(index) ?: return
    if (paused || busy) return
    if (!prefs.getBoolean("allow-${step.ability}",false)) { status = "Enable this capability in Hub settings first."; return }
    runTask("Running · ${step.label}") {
        val active = tab()
        if (active.content.url != plannedPage || active.content.loading)
            throw HubError("The page changed or is still loading. Wait, then make a new plan.")
        fun numbered(n: String): TabSessionState = modeTabs().getOrNull((n.toIntOrNull() ?: 0)-1)
            ?: throw HubError("That tab is unavailable.")
        val result = when (step.verb) {
            "research", "open" -> {
                if (step.verb == "research" && store.state.search.selectedOrDefaultSearchEngine == null)
                    throw HubError("Choose a search engine first.")
                components.useCases.fenixBrowserUseCases.loadUrlOrSearch(
                    searchTermOrURL = step.value, newTab = false, private = incognito,
                    forceSearch = step.verb == "research", searchEngine = store.state.search.selectedOrDefaultSearchEngine,
                )
                withTimeout(30000) {
                    do { delay(250) } while (tab().content.url == plannedPage || tab().content.loading)
                }
                val destination = tab().content.url
                if (!destination.startsWith("http")) throw HubError("Navigation did not reach a website.")
                plannedPage = destination
                "Navigated to " + android.net.Uri.parse(destination).host.orEmpty()
            }
            "switch" -> {
                val next = numbered(step.value)
                components.useCases.tabsUseCases.selectTab(next.id)
                withTimeout(3000) { while (store.state.selectedTabId != next.id) delay(50) }
                "Switched to tab ${step.value}."
            }
            "fill" -> HubBridge.ask(active, "fill",step.value,step.extra)
            "find" -> {
                active.engineState.engineSession?.findAll(step.value)
                val source = readDocument(active)
                withContext(Dispatchers.Default) { excerpts(source,step.value,formats[2]) }
            }
            "summarize" -> {
                val source = readDocument(active)
                withContext(Dispatchers.Default) { excerpts(source,"",formats.first()) }
            }
            "extract" -> {
                val source = readDocument(active)
                withContext(Dispatchers.Default) {
                    val rows = JSONArray()
                    source.lineSequence().filter { it.isNotBlank() }.take(30).forEach {
                        rows.put(JSONObject().put("source", it.substringBefore("] ","").removePrefix("["))
                            .put("text",it.substringAfter("] ").take(420)))
                    }
                    "```json\n" + rows.toString(2) + "\n```"
                }
            }
            "compare" -> {
                val a = numbered(step.value)
                val b = numbered(step.extra)
                if (a.id == b.id) throw HubError("Choose two different tabs.")
                val evidence = listOf(a,b).map { doc ->
                    val text = readDocument(doc)
                    withContext(Dispatchers.Default) {
                        val lines = text.lines().filter { it.any(Char::isDigit) && it.substringAfter("] ").any(Char::isDigit) }
                        "**${doc.content.title.take(80)}**\n" +
                            (if (lines.isEmpty()) excerpts(text,"",formats.first())
                            else lines.take(8).joinToString("\n") { "• " + it.take(300) })
                    }
                }
                evidence.joinToString("\n\n")
            }
            "group" -> {
                val open = modeTabs()
                if (incognito) {
                    val members = privateGroups.groups.value.flatMap { it.ids }.toSet()
                    val loose = open.filterNot { it.id in members }
                    if (loose.size < 2) throw HubError("Open two ungrouped tabs first.")
                    privateGroups.assign(loose.first(), name = step.value)
                    val group = privateGroups.groups.value.first { loose.first().id in it.ids }
                    loose.drop(1).forEach { privateGroups.assign(it, group.id) }
                    "Grouped ${loose.size} private tabs."
                } else {
                    val data = components.tabDataCoordinator
                    val snapshot = data.tabsSnapshot.value ?: throw HubError("Tabs are still loading.")
                    val loose = open.filter { snapshot.findTab(id = it.id)?.let { t -> t.tabGroupId == null } == true }
                    if (loose.size < 2) throw HubError("Open two ungrouped tabs first.")
                    data.createTabGroup(title = step.value, theme = TabGroupTheme.default.toStorageValue(),
                        tabIds = loose.map { it.id }, anchorTabId = loose.first().id)
                    "Grouped ${loose.size} tabs."
                }
            }
            else -> throw HubError("Unsupported action.")
        }
        log.add("${index+1}. ${step.verb} · ${result.take(72)}")
        report = (report + "\n\n" + result).trim().takeLast(30000)
        index++
        status = if (index == plan.size) "Task finished." else "Waiting for your approval."
        if (index == plan.size) { plan.clear(); index = 0 }
    }
}
