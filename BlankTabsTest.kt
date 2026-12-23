package org.mozilla.fenix

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.*
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.lib.state.Middleware
import mozilla.components.feature.session.middleware.LastAccessMiddleware
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.feature.tabs.TabsUseCases
import mozilla.components.feature.tabgroups.storage.repository.TabGroupRepository
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.browser.browsingmode.BrowsingMode
import org.mozilla.fenix.browser.browsingmode.BrowsingModeManager
import org.mozilla.fenix.browser.menu.NewPrivateTabMenuItemProvider
import org.mozilla.fenix.browser.menu.NewTabMenuItemProvider
import org.mozilla.fenix.components.menu.MenuTarget
import org.mozilla.fenix.components.menu.fake.FakeMenuHost
import org.mozilla.fenix.components.usecases.FenixBrowserUseCases
import org.mozilla.fenix.tabgroups.*
import org.mozilla.fenix.tabgroups.middleware.TabGroupMiddleware
import org.mozilla.fenix.utils.Settings

@RunWith(AndroidJUnit4::class)
class BlankTabsTest {
    @get:Rule val compose = createComposeRule()
    private val normal = createTab("https://normal.test", id = "n", lastAccess = 900)
    private val older = createTab("about:home", id = "old", lastAccess = 2)
    private val first = createTab("https://private.test", private = true, id = "p", lastAccess = 80)
    private val second = createTab("about:home", private = true, id = "q", lastAccess = 40)
    private val all = BrowserState(tabs = listOf(first, normal, second, older), selectedTabId = normal.id)

    // Stop at the engine boundary. Adds, selections and removals use the real reducer.
    private val offline: Middleware<BrowserState, BrowserAction> = { _, next, action ->
        if (action !is EngineAction.LoadUrlAction) next(action)
    }

    @After fun resetGroups() { privateGroups.clear() }

    private fun useCases(store: BrowserStore) = FenixBrowserUseCases(
        appStore = mockk(relaxed = true), tabsUseCases = TabsUseCases(store),
        loadUrlUseCase = mockk(relaxed = true), searchUseCases = mockk(relaxed = true),
        homepageTitle = "Home", profiler = null, browserStore = store,
    )

    @Test fun changingModesReusesLastSelectedTabsWithoutChangingCount() {
        val store = BrowserStore(initialState = all)
        val use = useCases(store)
        repeat(3) {
            use.resumeMode(true)
            assertEquals(first.id, store.state.selectedTabId)
            use.resumeMode(false)
            assertEquals(normal.id, store.state.selectedTabId)
        }
        assertEquals(all.tabs.map { it.id }, store.state.tabs.map { it.id })
    }

    @Test fun selectingAnotherTabChangesTheReturnTarget() {
        var clock = 2000L
        val store = BrowserStore(initialState = all, middleware = listOf(LastAccessMiddleware { ++clock }))
        val use = useCases(store)
        store.dispatch(TabListAction.SelectTabAction(second.id))
        use.resumeMode(false)
        assertEquals(normal.id, store.state.selectedTabId)
        use.resumeMode(true)
        assertEquals(second.id, store.state.selectedTabId)
        assertEquals(4, store.state.tabs.size)
    }

    @Test fun missingModeGetsOnlyOneHomeTabAndClosedTabsAreIgnored() {
        val store = BrowserStore(initialState = all.copy(tabs = listOf(normal)), middleware = listOf(offline))
        val use = useCases(store)
        assertNull(store.state.lastTabForMode(true))
        use.resumeMode(true)
        val home = requireNotNull(store.state.selectedTab)
        assertTrue(home.content.private)
        assertEquals("about:home", home.content.url)
        use.resumeMode(false)
        use.resumeMode(true)
        assertEquals(home.id, store.state.selectedTabId)
        assertEquals(2, store.state.tabs.size)
        assertEquals(second.id, all.copy(tabs = listOf(normal, second)).lastTabForMode(true)?.id)
    }

    @Test fun bothMenusResumeTheOppositeMode() {
        val store = BrowserStore(initialState = all)
        val use = useCases(store)
        val settings = mockk<Settings> { every { enableHomepageAsNewTab } returns true }
        val mode = mockk<BrowsingModeManager>(relaxed = true)
        for (target in listOf(MenuTarget.Home, MenuTarget.BrowserTab)) {
            every { mode.mode } returns BrowsingMode.Normal
            val enter = NewPrivateTabMenuItemProvider(target, use, settings, mode)
            val host = FakeMenuHost()
            enter.onEvent(requireNotNull(enter.itemsFlow.value.single().onClickEvent), host)
            assertTrue(host.isDismissed)
            assertEquals(first.id, store.state.selectedTabId)
            every { mode.mode } returns BrowsingMode.Private
            val leave = NewTabMenuItemProvider(target, use, settings, mode)
            leave.onEvent(requireNotNull(leave.itemsFlow.value.single().onClickEvent), FakeMenuHost())
            assertEquals(normal.id, store.state.selectedTabId)
            assertEquals(4, store.state.tabs.size)
        }
    }

    @Test fun privateMembershipIsExclusiveAndInvisibleFromNormalTabs() {
        val model = PrivateGroups()
        model.assign(normal, name = "Forbidden")
        model.assign(first, name = "   ")
        assertTrue(model.groups.value.isEmpty())
        model.assign(first, name = "One")
        val id = model.groups.value.single().id
        model.assign(second, name = "Two")
        model.assign(normal, id)
        model.assign(second, id)
        model.assign(second, id)
        model.rename(id, "Updated")
        assertNull(all.privateStrip(model.groups.value))
        val strip = requireNotNull(all.copy(selectedTabId = first.id).privateStrip(model.groups.value))
        assertEquals("Updated", strip.groupTitle)
        assertEquals(listOf(first.id, second.id), strip.tabs.map { it.id })
        assertTrue(strip.tabs.all { it.isPrivate })
        assertEquals(first.id, strip.focusedTabId)
        model.remove(setOf(first.id))
        assertEquals(listOf(second.id), model.groups.value.single().ids)
        model.ungroup(id)
        assertTrue(model.groups.value.isEmpty())
    }

    @Test fun privatePlusCreatesOnlyAPrivateMemberAndClosingLastTabDropsGroup() {
        val repository = mockk<TabGroupRepository>(relaxed = true)
        val store = BrowserStore(initialState = all.copy(selectedTabId = first.id),
            middleware = listOf(offline, TabGroupMiddleware(repository)))
        privateGroups.assign(first, name = "Test")
        privateGroups.addPrivateHome(privateGroups.groups.value.single().id, useCases(store))
        val added = requireNotNull(store.state.selectedTab)
        assertTrue(added.content.private)
        assertEquals(listOf(first.id, added.id), privateGroups.groups.value.single().ids)
        store.dispatch(TabListAction.RemoveTabAction(added.id))
        assertEquals(listOf(first.id), privateGroups.groups.value.single().ids)
        store.dispatch(TabListAction.RemoveTabsAction(listOf(first.id)))
        assertTrue(privateGroups.groups.value.isEmpty())
        verify { repository wasNot Called }
    }

    @Test fun closingAllPrivateTabsClearsOnlyVolatileGroups() {
        val repository = mockk<TabGroupRepository>(relaxed = true)
        val store = BrowserStore(initialState = all, middleware = listOf(offline, TabGroupMiddleware(repository)))
        privateGroups.assign(first, name = "One")
        privateGroups.assign(second, name = "Two")
        store.dispatch(TabListAction.RemoveAllPrivateTabsAction)
        assertTrue(privateGroups.groups.value.isEmpty())
        assertEquals(listOf(normal.id, older.id), store.state.tabs.map { it.id })
        verify { repository wasNot Called }
    }

    @Test fun trayFiltersCanChooseAGroupAndShowAllAgain() {
        val group = PrivateGroup("id", "Reading", listOf(first.id))
        val choices = mutableListOf<String?>()
        compose.setContent {
            MaterialTheme { PrivateGroupFilters(listOf(group), null) { choices.add(it) } }
        }
        compose.onNodeWithText("Reading · 1").performClick()
        compose.onNodeWithText("All private tabs").performClick()
        assertEquals(listOf("id", null), choices)
    }

    @Test fun editorCreatesAndMovesPrivateTab() {
        val model = PrivateGroups()
        model.assign(second, name = "Other")
        compose.setContent {
            MaterialTheme {
                PrivateGroupEditor(first.id, model.groups.collectAsState().value, {}) {
                    it(model, first) {}
                }
            }
        }
        compose.onNodeWithText("Create group").assertIsNotEnabled()
        compose.onNodeWithText("New group name").performTextInput("Reading")
        compose.onNodeWithText("Create group").performClick()
        compose.onNodeWithText("Rename").assertExists()
        compose.onNodeWithText("Move").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf(second.id, first.id), model.groups.value.single().ids)
    }
}
