package org.mozilla.fenix.hub

import android.app.Application
import io.mockk.*
import org.mozilla.fenix.ext.components
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.concept.engine.EngineSession
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.state.state.createTab
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HubTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val tab = createTab("https://normal.test", id="n")
    private val privateTab = createTab("https://private.test",id="p",private=true)
    private val live = Live("n", "https://normal.test",false,false,false,null,"fr",false,false,false,false)

    @Before fun init() { app.hubPrefs.edit().clear().commit(); Hub.reset() }
    @After fun reset() { Hub.reset() }

    @Test fun snapClampsToAllFourEdges() {
        val inputs = listOf(Offset(-20f,50f),Offset(97f,50f),Offset(45f,4f),Offset(60f,110f))
        val expected = listOf(Offset(0f,50f),Offset(100f,50f),Offset(45f,0f),Offset(60f,100f))
        assertEquals(expected,inputs.map { snapPoint(it,100f,100f) })
        assertEquals(Offset.Zero,snapPoint(Offset(8f,4f),0f,0f))
    }

    @Test fun menuTapDragLongPressAndRestore() {
        val s = Hub.session(app,tab)
        compose.setContent { MaterialTheme { Bubble(s) } }
        val bubble = compose.onNodeWithTag("hub_bubble")
        bubble.performTouchInput { click() }
        Tool.entries.forEach { compose.onNodeWithText(it.title).assertExists() }
        bubble.performTouchInput { click() }
        compose.waitForIdle()
        Tool.entries.forEach { compose.onNodeWithText(it.title).assertDoesNotExist() }
        bubble.performTouchInput { swipe(center,center - Offset(width*3f,height*1.5f),300) }
        compose.waitForIdle()
        assertTrue(s.prefs.getFloat("x",1f)<1f)
        assertFalse(s.hidden)
        assertNull(s.panel)
        bubble.performTouchInput { longClick() }
        compose.waitForIdle()
        assertTrue(s.hidden)
        assertFalse(Hub.session(app,privateTab).hidden)
        Hub.restore("n")
        assertFalse(s.hidden)
    }

    @Test fun adaptsToConstrainedViewportAndTheme() {
        val s = Hub.session(app,tab)
        var small by mutableStateOf(false)
        compose.setContent {
            MaterialTheme(colorScheme=if(small) darkColorScheme() else lightColorScheme()) {
                Box(if(small) Modifier.size(240.dp,125.dp) else Modifier.size(195.dp,300.dp)) { Bubble(s) }
            }
        }
        val button = compose.onNodeWithTag("hub_bubble")
        button.assertIsDisplayed().assertTopPositionInRootIsEqualTo(246.dp)
        compose.runOnIdle { small=true }
        button.assertIsDisplayed().assertTopPositionInRootIsEqualTo(71.dp)
        button.performClick()
        compose.onNodeWithText(Tool.Chat.title).performClick()
        compose.runOnIdle { assertEquals(Tool.Chat,s.panel) }
    }

    @Test fun panelsExpandMinimizeAndRetainDraft() {
        val s = Hub.session(app,tab)
        s.draft="retain me"
        compose.setContent { MaterialTheme { if (!s.minimized) HubPanel(s,live) } }
        Tool.entries.forEachIndexed { index, tool ->
            compose.runOnIdle { s.open(tool) }
            compose.onNodeWithText(tool.title).assertExists()
            compose.onNodeWithText(listOf("Find a passage","Summarize","Preview plan","Translate page")[index]).assertExists()
            compose.onNodeWithContentDescription(if(s.large) "Reduce" else "Expand").performClick()
            compose.onNodeWithContentDescription("Minimize").performClick()
            compose.runOnIdle { assertTrue(s.minimized); assertEquals("retain me",s.draft) }
        }
    }

    @Test fun isolatedTabsNavigationAndPrune() {
        val n = Hub.session(app,tab)
        val p = Hub.session(app,privateTab)
        n.pageChanged("https://one.test")
        n.contextOn=true
        n.summary="first"; n.translationCache["first"]="premier"
        p.hidden=true; p.turns.add(Turn("secret","answer")); p.savedSummaries(true)
        assertTrue(n.turns.isEmpty()); assertFalse(n.hidden)
        assertTrue(p.saved.isEmpty()); assertFalse(p.prefs.getBoolean("privateNetwork",false))
        n.pageChanged("https://two.test")
        assertTrue(n.summary.isEmpty()); assertTrue(n.translationCache.isEmpty()); assertFalse(n.contextOn)
        assertSame(p,Hub.session(app,privateTab))
        Hub.prune(setOf("n"))
        assertTrue(p.turns.isEmpty())
        assertNotSame(p,Hub.session(app,privateTab))
        assertSame(n,Hub.session(app,tab))
    }

    @Test fun allowedAndRejectedPlans() {
        assertEquals(listOf("research","find"),parsePlan("Research water then find data").map { it.verb })
        assertEquals("Paris",parsePlan("fill \"City\" with \"Paris\"").single().extra)
        assertEquals(Ability.Compare,parsePlan("compare tabs 1 and 2").single().ability)
        assertEquals(Ability.Tabs,parsePlan("group tabs as Reading").single().ability)
        listOf("delete tabs","buy tickets","send email","submit form","open javascript:alert(1)",
            "visit https://u:p@site.com","open http://site.com","fill \"Password\" with \"abc\"",
            "bypass captcha","switch to tab 2 then find prices").forEach {
            assertTrue(it,runCatching { parsePlan(it) }.exceptionOrNull() is HubError)
        }
        Ability.entries.forEach { assertFalse(app.hubPrefs.getBoolean("allow-$it",false)) }
    }

    @Test fun groundedExcerptsAndLargeDocuments() {
        val source = "[Page 1] First sentence.\n[Page 9] Apples grow on trees."
        formats.forEach { assertTrue(excerpts(source,"",it).contains("[Page 9] Apples")) }
        assertFalse(excerpts(source,"apples",formats.first()).contains("First sentence"))
        assertTrue(runCatching { excerpts(" ","",formats.first()) }.isFailure)
        val bounded = bounded("start"+" abc ".repeat(10000)+"end",8000)
        assertTrue(bounded.startsWith("start") && bounded.endsWith("end") && bounded.length<=8000)
    }

    @Test fun providerAndStream() {
        assertEquals(LOCAL,app.provider().name)
        listOf("http://server.test/path","https://secret@server.test/x","https://server.test/x?key=y").forEach {
            assertNull(endpoint(it))
        }
        val json = requestJson(providers[1],"hello")
        assertEquals("hello",json.getJSONArray("messages").getJSONObject(1).getString("content"))
        assertTrue(json.getBoolean("stream"))
        assertEquals("one",streamText("""data: {"choices":[{"delta":{"content":"one"}}]}"""))
        assertEquals("",streamText("data: [DONE]"))
        assertTrue(runCatching { streamText("""data: {"error":{}}""") }.isFailure)
        assertNotEquals(httpFailure(429),httpFailure(401))
        val cleaned = scrub("Bearer test-value\nperson@example.test\n1234 5678 9012 3456\nhttps://private.test/?s=x")
        listOf("test-value","person","5678","private.test").forEach { assertFalse(cleaned.contains(it)) }
        assertEquals("bold with code",inlineText("**bold** with `code`").text)
    }

    // Compose virtual time alone does not drain Android main-looper posts
    // from the background reader and ranking coroutines in Robolectric.
    private fun awaitHub(s: TabHub) {
        compose.waitUntil(10000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            !s.busy
        }
    }

    private fun fixture(): Pair<TabHub,BrowserStore> {
        val engine = mockk<EngineSession>(relaxed=true)
        every { engine.getPageContent(any(),any(),any()) } answers {
            secondArg<(String) -> Unit>().invoke("Lemons grow on trees.\nThe harvest begins in March.")
        }
        val page = createTab("https://normal.test",id="n",engineSession=engine)
        val store = BrowserStore(BrowserState(tabs=listOf(page,privateTab),selectedTabId=page.id))
        every { app.components.core.store } returns store
        val s=Hub.session(app,page)
        s.pageChanged(page.content.url)
        return s to store
    }

    @Test fun readerChatSummaryAndProviderReview() {
        val (s,_) = fixture()
        s.open(Tool.Chat)
        s.contextOn=true
        s.ask(Input(Tool.Chat,"lemons"))
        awaitHub(s)
        assertTrue(s.status,s.turns.single().answer.contains("Lemons"))
        s.open(Tool.Summary)
        s.ask(Input(Tool.Summary,""))
        awaitHub(s)
        assertTrue(s.status,s.summary.contains("[Section 2]"))
        s.prefs.edit().putString("provider","OpenAI").apply()
        s.open(Tool.Chat); s.contextOn=false
        s.ask(Input(Tool.Chat,"hello"))
        awaitHub(s)
        assertTrue(s.status,s.review!!.text.contains("hello"))
        assertFalse(s.review!!.text.contains("harvest"))
        assertNull(s.request)
        s.pageChanged("https://another.test")
        assertNull(s.review)
    }

    @Test fun approvalGatesAndRealAgentRead() {
        val (s,_) = fixture()
        s.open(Tool.Agent)
        assertEquals(listOf("n"),s.modeTabs().map { it.id })
        s.task="extract data"
        s.makePlan()
        s.advance()
        assertTrue(s.report.isEmpty())
        s.prefs.edit().putBoolean("allow-Read",true).apply()
        s.paused=true; s.advance()
        assertTrue(s.report.isEmpty())
        s.paused=false; s.advance()
        awaitHub(s)
        assertTrue(s.status,s.report.contains("Lemons"))
        assertEquals(1,s.log.size)
        s.stopPlan()
        assertFalse(s.busy)
    }

    @Test fun translationDispatchRestoreAndSelectionReview() {
        val (s,store) = fixture()
        s.open(Tool.Translate)
        s.prefs.edit().putString("auto-fr","en").putString(s.siteKey(),"never").apply()
        s.autoTranslate("fr")
        assertFalse(store.state.tabs.first().translationsState.isTranslateProcessing)
        s.translate("fr","en")
        compose.waitUntil(10000) { store.state.tabs.first().translationsState.isTranslateProcessing }
        assertFalse(store.state.tabs.last().translationsState.isTranslateProcessing)
        s.original()
        compose.waitUntil(10000) { store.state.tabs.first().translationsState.isRestoreProcessing }
        s.prefs.edit().putString("provider","Mistral").apply()
        s.selected="Bonjour"
        s.ask(Input(Tool.Translate,"Translate selection",true))
        awaitHub(s)
        assertTrue(s.status,s.review!!.text.contains("Bonjour"))
        assertNull(s.request)
    }

    @Test fun accessibilityRestoreAndGlobalDisable() {
        val s=Hub.session(app,tab)
        s.hidden=true
        var saved=false
        compose.setContent {
            MaterialTheme { HubSettings(app,tab.id,false) { saved=true } }
        }
        compose.onNodeWithText("Restore bubble on this tab").performScrollTo().performClick()
        compose.runOnIdle { assertFalse(s.hidden) }
        compose.onNodeWithText("Show floating AI Hub").performScrollTo().performClick()
        compose.onNodeWithText("Save settings").performScrollTo().performClick()
        compose.waitUntil(10000) { saved }
        assertFalse(app.hubPrefs.getBoolean("enabled",true))
    }
}
