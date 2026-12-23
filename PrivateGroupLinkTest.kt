package org.mozilla.fenix.browser

import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.mockk
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.HitResult
import mozilla.components.feature.contextmenu.ContextMenuCandidate
import mozilla.components.feature.contextmenu.ContextMenuUseCases
import mozilla.components.feature.tabs.TabsUseCases
import mozilla.components.lib.state.Middleware
import mozilla.components.support.test.robolectric.testContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.tabgroups.PrivateGroups
import org.mozilla.fenix.tabgroups.privateStrip

@RunWith(AndroidJUnit4::class)
class PrivateGroupLinkTest {
    private val source = createTab("https://www.google.com/", private = true, id = "source", contextId = "container")
    private val normal = createTab("https://example.org/", id = "normal")
    private val link = HitResult.UNKNOWN("https://www.google.com/goto?url=https%3A%2F%2Fexample.org", "Result")
    private val loads = mutableListOf<String>()
    private val offline: Middleware<BrowserState, BrowserAction> = { _, next, action ->
        if (action is EngineAction.LoadUrlAction) loads.add(action.url) else next(action)
    }
    private val store = BrowserStore(
        initialState = BrowserState(tabs = listOf(normal, source), selectedTabId = source.id),
        middleware = listOf(offline),
    )
    private val tabs = TabsUseCases(store)
    private val groups = PrivateGroups()
    private var added = 0
    private val item = privateGroupLink(testContext.resources, store, tabs, groups) { added++ }

    @Test fun bothLinkMenusShowOnePrivateGroupingActionAfterOpenInPrivateTab() {
        val standard = TabGroupContextMenuCandidate.createOpenInNewTabInGroupCandidate(
            resources = testContext.resources, tabGroupsEnabled = true, tabGroupsStripEnabled = true,
            tabsUseCases = tabs, tabDataCoordinator = mockk(relaxed = true),
            appStore = mockk(relaxed = true), scope = kotlinx.coroutines.test.TestScope(),
        )
        val extra = listOf(standard, item)
        val menus = listOf(
            ContextMenuCandidate.defaultCandidates(
                context = testContext, tabsUseCases = tabs, contextMenuUseCases = ContextMenuUseCases(store),
                snackBarParentView = View(testContext), downloadsLocation = { "downloads" },
                additionalTabCandidates = extra,
            ),
            NativeShareSheetContextMenuCandidate.defaultCandidates(
                context = testContext, tabsUseCases = tabs, contextMenuUseCases = ContextMenuUseCases(store),
                shareUseCases = mockk(relaxed = true), getShareItems = { emptyList() },
                snackBarParentView = View(testContext), downloadsLocation = { "downloads" },
                navigateToShareFragment = { _, _ -> }, additionalTabCandidates = extra,
            ),
        )
        for (menu in menus) {
            val visible = menu.filter { it.showFor(source, link) }
            assertEquals(listOf("mozac.feature.contextmenu.open_in_private_tab", item.id,
                "mozac.feature.contextmenu.copy_link"), visible.take(3).map { it.id })
            assertEquals("Open link in private tab group", visible.single { it.id == item.id }.label)
            assertFalse(standard in visible)
            assertFalse(item.showFor(normal, link))
            assertTrue(standard.showFor(normal, link))
        }
    }

    @Test fun ungroupedLinkCreatesTwoPrivateCirclesAndKeepsParentSelected() {
        item.action(source, link)
        assertEquals(1, added)
        val strip = requireNotNull(store.state.privateStrip(groups.groups.value))
        assertEquals(2, strip.tabs.size)
        assertEquals(source.id, strip.focusedTabId)
        assertTrue(strip.tabs.all { it.isPrivate })
        val child = requireNotNull(store.state.findTab(strip.tabs.last().id))
        assertTrue(child.content.private)
        assertEquals(source.contextId, child.contextId)
        assertEquals(source.id, child.parentId)
        assertEquals(link.src, child.content.url)
        assertEquals(listOf(link.src), loads)
        assertEquals(listOf(normal), store.state.tabs.filterNot { it.content.private })
        tabs.selectTab(normal.id)
        assertNull(store.state.privateStrip(groups.groups.value))
    }

    @Test fun existingGroupGetsTheLinkedPageAndKeepsItsName() {
        groups.assign(source, name = "Reading")
        val originalId = groups.groups.value.single().id
        item.action(source, HitResult.IMAGE_SRC("https://example.org/image.png", "https://example.org/page"))
        val child = store.state.tabs.single { it.parentId == source.id }
        assertEquals("https://example.org/page", child.content.url)
        tabs.selectTab(child.id)
        item.action(child, link)
        val group = groups.groups.value.single()
        assertEquals(originalId, group.id)
        assertEquals("Reading", group.name)
        assertEquals(3, group.ids.distinct().size)
        assertEquals(child.id, store.state.selectedTabId)
        assertEquals(2, added)
    }

    @Test fun unrelatedPrivateGroupsAreNotMerged() {
        val otherId = tabs.addTab(url = "https://other.example/", private = true, selectTab = false)
        val other = requireNotNull(store.state.findTab(otherId))
        groups.assign(other, name = "Group 1")
        item.action(source, link)
        val all = groups.groups.value
        assertEquals(2, all.size)
        assertEquals(listOf(otherId), all.first().ids)
        assertNotEquals(all.first().name, all.last().name)
        assertEquals(source.id, all.last().ids.first())
    }

    @Test fun normalTabsNonLinksAndStaleSelectionsCannotOpenPrivateGroups() {
        for (hit in listOf(HitResult.IMAGE("https://example.org/p.png"),
                HitResult.UNKNOWN("mailto:test@example.org"), HitResult.UNKNOWN("javascript:void(0)"))) {
            assertFalse(item.showFor(source, hit))
            item.action(source, hit)
        }
        tabs.selectTab(normal.id)
        item.action(source, link)
        item.action(normal, link)
        store.dispatch(TabListAction.RemoveAllPrivateTabsAction)
        item.action(source, link)
        assertTrue(loads.isEmpty())
        assertTrue(groups.groups.value.isEmpty())
        assertEquals(0, added)
        assertEquals(listOf(normal), store.state.tabs)
    }
}
