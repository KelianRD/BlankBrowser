package org.mozilla.fenix.tabgroups

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.TabSessionState
import org.mozilla.fenix.tabgroups.strip.redux.TabGroupsStripState

/** LastAccessMiddleware records selection time independently of tab order and creation time. */
internal fun BrowserState.lastTabForMode(private: Boolean): TabSessionState? =
    selectedTab?.takeIf { it.content.private == private }
        ?: tabs.asSequence().filter { it.content.private == private }
            .maxWithOrNull(compareBy<TabSessionState> { it.lastAccess }.thenBy { it.createdAt })

internal data class PrivateGroup(val id: String, val name: String, val ids: List<String>)

/** Kept outside the persistent tab coordinator. Only IDs and user labels live here. */
internal class PrivateGroups {
    private val data = MutableStateFlow<List<PrivateGroup>>(emptyList())
    val groups = data.asStateFlow()

    private fun List<PrivateGroup>.without(ids: Set<String>) = mapNotNull { group ->
        val remaining = group.ids.filterNot { it in ids }
        if (remaining.isEmpty()) null else group.copy(ids = remaining)
    }

    fun remove(ids: Set<String>) = data.update { it.without(ids) }
    fun clear() { data.value = emptyList() }

    fun assign(tab: TabSessionState, groupId: String? = null, name: String = "") {
        if (!tab.content.private) return
        val label = name.trim().take(40)
        val newId = UUID.randomUUID().toString()
        data.update { all ->
            if (groupId == null) {
                if (label.isEmpty()) return@update all
                all.without(setOf(tab.id)) + PrivateGroup(newId, label, listOf(tab.id))
            } else {
                val target = all.find { it.id == groupId } ?: return@update all
                if (tab.id in target.ids) return@update all
                all.without(setOf(tab.id)).map {
                    if (it.id == groupId) it.copy(ids = it.ids + tab.id) else it
                }
            }
        }
    }

    /** Publish both members together so a new group never appears with just the parent. */
    fun attachLink(parent: TabSessionState, child: TabSessionState, name: (Int) -> String): Boolean {
        if (!parent.content.private || !child.content.private ||
            child.parentId != parent.id || child.id == parent.id) return false
        data.update { all ->
            if (all.any { child.id in it.ids }) return false
            val current = all.find { parent.id in it.ids }
            if (current != null) {
                all.map { if (it.id == current.id) it.copy(ids = it.ids + child.id) else it }
            } else {
                val taken = all.map { it.name }.toSet()
                val label = (1..(all.size + 1)).asSequence().map(name).first { it !in taken }
                all + PrivateGroup(UUID.randomUUID().toString(), label, listOf(parent.id, child.id))
            }
        }
        return true
    }

    fun addPrivateHome(id: String, useCases: org.mozilla.fenix.components.usecases.FenixBrowserUseCases) {
        if (data.value.none { it.id == id }) return
        val newId = useCases.addNewHomepageTab(private = true)
        data.update { all -> all.map { if (it.id == id) it.copy(ids = it.ids + newId) else it } }
    }

    fun rename(id: String, name: String) {
        val label = name.trim().take(40)
        if (label.isNotEmpty()) data.update { all ->
            all.map { if (it.id == id) it.copy(name = label) else it }
        }
    }

    fun ungroup(id: String) = data.update { all -> all.filterNot { it.id == id } }
}

internal val privateGroups = PrivateGroups()

internal fun BrowserState.privateStrip(groups: List<PrivateGroup>): TabGroupsStripState.TabGroupStripVisible? {
    val active = selectedTab?.takeIf { it.content.private } ?: return null
    val current = groups.find { active.id in it.ids } ?: return null
    val byId = tabs.filter { it.content.private }.associateBy { it.id }
    return TabGroupsStripState.TabGroupStripVisible(current.id, current.name,
        current.ids.mapNotNull { id ->
            val member = byId[id] ?: return@mapNotNull null
            TabGroupsStripState.Tab(id, member.content.url, member.content.title, id == active.id, isPrivate = true)
        })
}
