package org.mozilla.fenix.sites

import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.*
import kotlinx.coroutines.*
import mozilla.components.browser.icons.Icon
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.feature.tabs.TabsUseCases
import mozilla.components.feature.top.sites.PinnedSiteStorage
import mozilla.components.feature.top.sites.TopSite
import mozilla.components.feature.top.sites.TopSitesUseCases
import mozilla.components.lib.state.Middleware
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.components.menu.MenuTarget
import org.mozilla.fenix.components.menu.fake.FakeMenuHost
import org.mozilla.fenix.home.topsites.ShortcutMenuItemProvider
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class SiteTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val page = "https://example.org/a%20b?x=5&view=recent#section"
    private val item = TopSite.Pinned(8L,"Example",page,10L)
    private val bitmap get() = Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888)

    @Test fun directWebAddressesOnly() {
        assertEquals(page,siteUrl(page))
        assertEquals("https://example.org/maps",siteUrl(" example.org/maps "))
        assertEquals("http://localhost:8000/test",siteUrl("http://localhost:8000/test"))
        assertEquals("https://xn--bcher-kva.example/",siteUrl("bücher.example/"))
        listOf("", "site name", "search", "file:///test", "https://user:pass@example.org",
            "javascript:alert(1)", "https://", "data:text/html,test", "https://example.org:90000",
            "intent://example.org", "about:home").forEach { assertNull(it,siteUrl(it)) }
    }

    @Test fun tapsAlwaysAddSelectAndLoadEvenIfThePageIsAlreadyOpen() {
        val loads = mutableListOf<EngineAction.LoadUrlAction>()
        val middleware: Middleware<BrowserState,BrowserAction> = { _,next,action ->
            if (action is EngineAction.LoadUrlAction) loads.add(action) else next(action)
        }
        val original = createTab(page, id="first")
        val store = BrowserStore(BrowserState(tabs=listOf(original),selectedTabId=original.id),listOf(middleware))
        val tabs = TabsUseCases(store)
        repeat(2) { i ->
            val id = openSiteTab(tabs,page,false)
            assertEquals(id,store.state.selectedTabId)
            assertEquals(i+2,store.state.tabs.size)
            assertEquals(page,store.state.selectedTab?.content?.url)
            assertEquals("",store.state.selectedTab?.content?.searchTerms)
        }
        assertEquals(2,loads.size)
        assertTrue(loads.all { it.url == page })
        openSiteTab(tabs,page,true)
        assertTrue(store.state.selectedTab!!.content.private)
        assertEquals(4,store.state.tabs.map { it.id }.distinct().size)
    }

    @Test fun widgetRecordsRemainIndependentAndSurviveRecreation() {
        val first = WidgetSites(app)
        assertTrue(first.save(42,page,bitmap))
        assertTrue(first.save(43,"https://other.test",null))
        assertFalse(first.save(43,"example search",null))
        val reopened = WidgetSites(app)
        assertEquals(page,reopened.read(42)?.url)
        assertNotNull(reopened.read(42)?.image)
        assertNull(reopened.read(43)?.image)
        assertTrue(reopened.save(42,"https://changed.test",null))
        assertEquals("https://changed.test",first.read(42)?.url)
        assertNull(first.read(42)?.image)
        first.remove(42)
        assertNull(reopened.read(42))
        assertEquals("https://other.test",reopened.read(43)?.url)
        first.remove(43)
    }

    @Test fun widgetUsesExplicitActivityAndBlankFallback() {
        assertNull(realIcon(Icon(bitmap,source=Icon.Source.GENERATOR)))
        for (source in listOf(Icon.Source.DOWNLOAD,Icon.Source.DISK,Icon.Source.MEMORY,Icon.Source.INLINE)) {
            val icon = bitmap
            assertSame(icon,realIcon(Icon(icon,source=source)))
        }
        listOf(10,11).forEach { id ->
            val views = siteViews(app,id,WidgetSite(page,if (id == 10) null else bitmap))
            val icon = views.apply(app,FrameLayout(app)).findViewById<ImageView>(R.id.blank_site_icon)
            assertNotNull(icon.drawable)
            assertTrue(icon.contentDescription.contains("example.org"))
            assertTrue(icon.performClick())
            val intent = shadowOf(app).nextStartedActivity
            assertEquals(SiteWidgetOpen::class.java.name,intent.component?.className)
            assertEquals(id,intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1))
            assertNull(intent.data)
        }
    }

    @Test fun pinGridOpensEditsAndAdds() {
        var opened = ""
        var edited: TopSite.Pinned? = null
        compose.setContent {
            MaterialTheme { PinGrid(listOf(item),{opened=it},{edited=it},mark={}) }
        }
        val tile = compose.onNodeWithText("Example").assertIsDisplayed()
        val bounds = tile.getUnclippedBoundsInRoot()
        assertEquals((bounds.right-bounds.left).value,(bounds.bottom-bounds.top).value,0.1f)
        tile.performClick()
        assertEquals(page,opened)
        tile.performTouchInput { longClick() }
        assertEquals(item,edited)
        compose.onNodeWithText("Pin site").performClick()
        assertNull(edited)
    }

    @Test fun homepageExcludesDefaultsAndDuplicates() = runBlocking {
        val pins = mockk<PinnedSiteStorage>()
        coEvery { pins.getPinnedSites() } returns listOf(
            TopSite.DefaultPinned(1L,"Stock","https://stock.test",1L),item,item.copy(id=9L),
            item.copy(id=20L,url="about:home"),
        )
        assertEquals(listOf(item),pins.userPins())
    }

    @Test fun menuDoesNotDeleteHistoryOrExposePrivateSites() {
        val storage = mockk<PinnedSiteStorage>(relaxed=true)
        coEvery { storage.getPinnedSites() } returns listOf(item)
        val cases = mockk<TopSitesUseCases>(relaxed=true)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        fun provider(private: Boolean): ShortcutMenuItemProvider {
            val tab = createTab(page,private=private)
            val store = BrowserStore(BrowserState(tabs=listOf(tab),selectedTabId=tab.id))
            return ShortcutMenuItemProvider(store,MenuTarget.BrowserTab,storage,true,cases,mockk(relaxed=true),scope,scope)
        }
        assertTrue(provider(true).itemsFlow.value.isEmpty())
        val menu = provider(false)
        menu.onEvent(requireNotNull(menu.itemsFlow.value.single().onClickEvent),FakeMenuHost())
        coVerify(exactly=1) { storage.removePinnedSite(item) }
        verify(exactly=0) { cases.removeTopSites }
        scope.cancel()
    }

    @Test fun databaseRetainsOnlyUserSitesAcrossEdits() = runBlocking {
        val storage = PinnedSiteStorage(app)
        storage.addPinnedSite("Stock","https://default.test",isDefault=true)
        storage.addPinnedSite("Example",page)
        val reopened = PinnedSiteStorage(app)
        val pin = reopened.userPins().single()
        assertEquals(page,pin.url)
        reopened.updatePinnedSite(pin,"Updates","https://example.org/news")
        val edited = storage.userPins().single()
        assertEquals("Updates",edited.title)
        storage.removePinnedSite(edited)
        assertTrue(reopened.userPins().isEmpty())
    }

    @Test fun homeEditorRejectsSearchAndCreatesWebsitePin() {
        val storage = mockk<PinnedSiteStorage>(relaxed=true)
        every { app.components.core.pinnedSiteStorage } returns storage
        coEvery { storage.getPinnedSites() } returns emptyList()
        compose.setContent { MaterialTheme { PinnedSites {} } }
        compose.onNodeWithText("Pin site").performClick()
        val field=compose.onNodeWithText("Website address")
        field.performTextInput("example search")
        compose.onNodeWithText("Pin").assertIsNotEnabled()
        field.performTextReplacement("example.org")
        compose.onNodeWithText("Pin").assertIsEnabled().performClick()
        compose.waitForIdle()
        coVerify(exactly=1) { storage.addPinnedSite("example.org","https://example.org",false) }
    }
}
