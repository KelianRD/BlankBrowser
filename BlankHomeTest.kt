package org.mozilla.fenix

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.components.menu.MenuTarget
import org.mozilla.fenix.components.menu.ProtonVpnMenuItemProvider
import org.mozilla.fenix.components.menu.fake.FakeMenuHost
import org.mozilla.fenix.home.ui.BlankHomeContent
import org.mozilla.fenix.home.ui.privateHomeSwipe
import org.mozilla.fenix.components.menu.ProtonPanel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class BlankHomeTest {
    @get:Rule val compose = createComposeRule()
    private val events = mutableListOf<String>()

    private fun showHome() {
        compose.setContent {
            BlankHomeContent(
                engineName = "Google",
                terms = listOf("weather", "music", "maps", "cinema"),
                onSearch = { events.add("search") },
                onRepeat = { events.add(it) },
                onPrivate = { events.add("private") },
                onHistory = { events.add("history") },
            )
        }
    }

    @Test fun swipesFollowFingerDirection() {
        showHome()
        val home = compose.onNodeWithTag("blank_home")
        home.performTouchInput { swipeRight() }
        home.performTouchInput { swipeLeft() }
        assertEquals(listOf("private", "history"), events)
    }

    @Test fun verticalAndShortDragsDoNotNavigate() {
        showHome()
        val home = compose.onNodeWithTag("blank_home")
        home.performTouchInput { swipeUp() }
        home.performTouchInput { swipe(center, center + Offset(35f, 0f)) }
        assertTrue(events.isEmpty())
    }

    @Test fun tilesAreSquareAndRepeatTheSelectedTerm() {
        showHome()
        for (term in listOf("weather", "music", "maps", "cinema")) {
            val tile = compose.onNodeWithText(term).assertIsDisplayed()
            val bounds = tile.getUnclippedBoundsInRoot()
            assertEquals((bounds.right - bounds.left).value, (bounds.bottom - bounds.top).value, 0.1f)
            tile.performClick()
        }
        compose.onNodeWithText("Search Google or type a URL").performClick()
        assertEquals(listOf("weather", "music", "maps", "cinema", "search"), events)
    }

    @Test fun rightSwipeOnPrivateHomeReturnsToNormalButLeftSwipeDoesNothing() {
        compose.setContent {
            Box(Modifier.fillMaxSize().testTag("privateHome").privateHomeSwipe(true) { events.add("normal") })
        }
        val home = compose.onNodeWithTag("privateHome")
        home.performTouchInput { swipeLeft() }
        home.performTouchInput { swipeUp() }
        assertTrue(events.isEmpty())
        home.performTouchInput { swipeRight() }
        assertEquals(listOf("normal"), events)
    }

    @Test fun privateSwipeDisabledDuringSearch() {
        compose.setContent {
            Box(Modifier.fillMaxSize().testTag("privateSearch").privateHomeSwipe(false) { events.add("normal") })
        }
        compose.onNodeWithTag("privateSearch").performTouchInput { swipeRight() }
        assertTrue(events.isEmpty())
    }

    @Test fun menusOpenInternalPanelWithoutPassingPageData() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        for (target in listOf(MenuTarget.Home, MenuTarget.BrowserTab)) {
            val provider = ProtonVpnMenuItemProvider(app, target)
            val action = requireNotNull(provider.itemsFlow.value.single().onClickEvent)
            assertTrue(provider.handles(action))
            val host = FakeMenuHost()
            provider.onEvent(action, host)
            assertTrue(host.isDismissed)
            val intent = shadowOf(app).nextStartedActivity
            assertEquals(ProtonPanel::class.java.name, intent.component?.className)
            assertEquals(app.packageName, intent.component?.packageName)
            assertNull(intent.action)
            assertNull(intent.data)
            assertNull(intent.extras)
        }
    }
}
