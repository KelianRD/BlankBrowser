package org.mozilla.fenix.browser

import android.content.res.Resources
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.SessionState
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.HitResult
import mozilla.components.feature.contextmenu.ContextMenuCandidate
import mozilla.components.feature.contextmenu.isHttpLink
import mozilla.components.feature.contextmenu.isUrlSchemeAllowed
import mozilla.components.feature.tabs.TabsUseCases
import org.mozilla.fenix.R
import org.mozilla.fenix.tabgroups.PrivateGroups
import org.mozilla.fenix.tabgroups.privateGroups

/** Mirrors normal link grouping, without using the persistent tab group coordinator. */
internal fun privateGroupLink(
    resources: Resources,
    store: BrowserStore,
    tabs: TabsUseCases,
    groups: PrivateGroups = privateGroups,
    onAdded: () -> Unit = {},
): ContextMenuCandidate {
    fun eligible(tab: SessionState, hit: HitResult): Boolean {
        val url = hit.getUrl()
        return tab is TabSessionState && tab.content.private && hit.isHttpLink() &&
            (url.startsWith("https://") || url.startsWith("http://")) && tab.isUrlSchemeAllowed(url)
    }

    return ContextMenuCandidate(
        id = "blank.contextmenu.open_in_private_tab_group",
        label = resources.getString(R.string.blank_open_in_private_tab_group),
        showFor = ::eligible,
        action = open@{ source, hit ->
            // The context menu can outlive a tab or a mode change. Recheck before loading.
            val parent = store.state.selectedTab ?: return@open
            if (source.id != parent.id || !source.content.private || !eligible(parent, hit)) return@open
            val id = tabs.addTab(
                url = hit.getUrl(),
                private = true,
                selectTab = false,
                startLoading = true,
                textDirectiveUserActivation = true,
                parentId = parent.id,
                contextId = parent.contextId,
            )
            val state = store.state
            val child = state.findTab(id) ?: return@open
            val liveParent = state.findTab(parent.id) ?: return@open
            if (groups.attachLink(liveParent, child) { number ->
                    resources.getString(R.string.create_tab_group_form_default_name, number)
                }) onAdded()
        },
    )
}
