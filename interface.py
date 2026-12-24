"""Small Fenix and Android Components changes applied after the base overlay."""
from pathlib import Path
import shutil

def install(root):
    here=Path(__file__).parent
    src=root/'mobile/android/fenix/app/src'
    k=src/'main/java/org/mozilla/fenix'
    ac=root/'mobile/android/android-components/components/compose/menu/src/main/java/mozilla/components/compose/menu'
    def change(path, old, new):
        s=path.read_text()
        if new in s: return
        assert s.count(old)==1, (path,old)
        path.write_text(s.replace(old,new))
    def section(path, left, right, new):
        s=path.read_text()
        if new in s:return
        i=s.index(left)
        path.write_text(s[:i]+new+s[s.index(right,i):])

    shutil.copy(here/'BlankHome.kt', k/'home/ui/BlankHome.kt')
    res=src/'main/res/drawable'
    (res/'blank_mark.xml').write_text((src/'debug/res/drawable/ic_launcher_foreground.xml').read_text()
        .replace('108','56').replace('M71,37 A24,24 0,1 0,71 71 M71,37 L71,71','M45,11 A24,24 0,1 0,45 45 M45,11 L45,45'))
    home=k/'home/HomeFragment.kt'
    change(home,'import org.mozilla.fenix.BrowserDirection','''import mozilla.components.browser.state.state.selectedOrDefaultSearchEngine
import org.mozilla.fenix.BrowserDirection''')
    if 'onSite = { url ->' not in home.read_text() and 'org.mozilla.fenix.home.ui.BlankHome(' in home.read_text():
        # Migrate an already applied Build 10 overlay.
        section(home, '            if (!appState.mode.isPrivate) {\n                org.mozilla.fenix.home.ui.BlankHome(',
                '            } else Homepage(\n                state =', '            // Blank site migration\n')
        home.write_text(home.read_text().replace('            // Blank site migration\n            } else Homepage(', '            Homepage('))
    change(home,'            Homepage(\n                state =','''            if (!appState.mode.isPrivate) {
                org.mozilla.fenix.home.ui.BlankHome(
                    searching = appState.searchState.isSearchActive,
                    onVisibility = { toolbarView.updateAddressBarVisibility(!it) },
                    onSearch = { sessionControlInteractor.onNavigateSearch() },
                    onPrivate = { sessionControlInteractor.onPrivateModeButtonClicked(BrowsingMode.Private) },
                    onHistory = { sessionControlInteractor.onHistoryShowAllClicked() },
                    onSite = { url ->
                        if (!browsingModeManager.mode.isPrivate) {
                            (requireActivity() as HomeActivity).openToBrowser(BrowserDirection.FromHome)
                            requireComponents.useCases.fenixBrowserUseCases.loadUrlOrSearch(
                                searchTermOrURL = url, newTab = !settings.enableHomepageAsNewTab,
                                private = false, searchEngine = null,
                            )
                        }
                    },
                    onRepeat = { term ->
                        val engine = requireComponents.core.store.state.search.selectedOrDefaultSearchEngine
                        if (engine != null && !browsingModeManager.mode.isPrivate) {
                            (requireActivity() as HomeActivity).openToBrowser(BrowserDirection.FromHome)
                            requireComponents.useCases.fenixBrowserUseCases.loadUrlOrSearch(
                                searchTermOrURL = term, newTab = !settings.enableHomepageAsNewTab,
                                forceSearch = true, searchEngine = engine,
                            )
                        }
                    },
                )
            } else Homepage(
                state =''')
    section(home,'            if (microsurveyVisible)', '            SnackbarHost(',
            '            // Keep the home page free of survey prompts.\n')
    # Avoid a second address bar in existing installations too.
    change(k/'utils/Settings.kt','get() = enableHomepageSearchBar && toolbarPosition == ToolbarPosition.TOP',
        'get() = toolbarPosition == ToolbarPosition.TOP')

    menu=k/'components/menu/MenuFragment.kt'
    change(menu,'import androidx.compose.foundation.layout.Box','''import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration''')
    change(menu,'/** A bottom sheet fragment hosting the customizable menu. */\nclass MenuFragment : BottomSheetDialogFragment()',
        '/** Compact anchored menu retaining Fenix navigation and event routing. */\nclass MenuFragment : androidx.fragment.app.DialogFragment()')
    section(menu,'    private var bottomSheetBehavior:', '    override fun onCreateView(','''    private val ipProtectionSnackbarBinding = ViewBoundFeatureWrapper<IPProtectionSnackbarBinding>()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        if (args.accessPoint != MenuAccessPoint.Preview) Events.toolbarMenuVisible.record(NoExtras())
        return androidx.activity.ComponentDialog(requireContext(), android.R.style.Theme_Material_Dialog_NoActionBar).apply {
            setCanceledOnTouchOutside(true)
            window?.apply {
                setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
                setGravity(android.view.Gravity.TOP or android.view.Gravity.END)
                clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                if (requireContext().components.appStore.state.mode.isPrivate) {
                    addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                }
                setWindowAnimations(android.R.style.Animation_Dialog)
            }
            setOnKeyListener { _, key, event ->
                if (key != KeyEvent.KEYCODE_MENU) false else {
                    if (event.action == KeyEvent.ACTION_UP) dismiss()
                    true
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        positionMenu()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        positionMenu()
    }

    private fun positionMenu() {
        val config = resources.configuration
        val metrics = resources.displayMetrics
        dialog?.window?.apply {
            attributes = attributes.apply {
                width = (config.screenWidthDp - 16).coerceIn(1, 296).dpToPx(metrics)
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                x = 8.dpToPx(metrics)
                y = 8.dpToPx(metrics)
            }
        }
    }

''')
    section(menu,'                MenuDialogBottomSheet(', '                CustomizeMenuPopupContainer(','''                Box(
                    Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp - 96).coerceAtLeast(120).dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                ) {
                    Menu(store = menuStore, modifier = Modifier.testTag(MenuTestTag.MAIN_MENU))
                    androidx.compose.material3.SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
                    )
                }

''')
    section(menu,'    private fun calculateMenuSheetWidth()', '    private fun buildMenuItemProvidersFactory()', '    // The popup uses window bounds instead of bottom sheet constraints.\n')
    s=menu.read_text().split('private class MenuBottomSheetDialog(')[0].rstrip()
    s=s.replace('            var isHeaderDark by remember { mutableStateOf(false) }','')
    menu.write_text(s+'\n')
    # Native item providers preserve availability, state and the original navigation.
    config=k/'components/menu/configuration'
    browser=config/'BrowserMenuConfiguration.kt'
    change(browser,'val HIDDEN_BY_DEFAULT_SECTION_IDS = setOf(TABS_CONTROLS_GROUP_ID)',
        'val HIDDEN_BY_DEFAULT_SECTION_IDS = emptySet<String>()')
    change(browser,'items = listOf(Back, Forward, Share, Refresh)', 'items = listOf(Back, Forward, Bookmark, Downloads, Refresh)')
    browser.write_text(browser.read_text().replace('        val rest = listOf(', '        val rest =\n            listOf('))
    section(browser,'        val rest =\n            listOf(', '        return if (shouldShowNavigationItemsAtTheTop)', '''        val rest = listOf(
            MenuSectionConfiguration(TABS_CONTROLS_GROUP_ID, Row, listOf(NewTab, NewPrivateTab, TabGroup),
                name = R.string.browser_menu_section_new_tab),
            MenuSectionConfiguration(VPN_GROUP_ID, Row, listOf(IPProtection)),
            MenuSectionConfiguration(LIBRARY_GROUP_ID, Row, listOf(History, Downloads, Bookmarks, Passwords),
                name = R.string.browser_menu_section_library),
            MenuSectionConfiguration(READER_VIEW_GROUP_ID, Row, listOf(CustomizeReaderView)),
            MenuSectionConfiguration(TOOLS_GROUP_ID, Row,
                listOf(Shortcut, Share, FindInPage, Translate, DesktopSite, AddToHomeScreen, Extensions,
                    More(listOf(SummarizePage, MoveToNormalTabs, ReportBrokenSite, SaveToCollection,
                        OpenInApp, SaveAsPdf, Print))),
                name = R.string.browser_menu_section_tools),
            MenuSectionConfiguration(ACCOUNTS_AND_SETTINGS_GROUP_ID, Row, listOf(Settings),
                name = R.string.browser_menu_section_accounts_and_settings),
            MenuSectionConfiguration(QUIT_GROUP_ID, Row, listOf(Quit)),
        )
''')
    h=config/'HomeMenuConfiguration.kt'
    change(h,'items = listOf(DefaultBrowserBanner)', 'items = listOf(FenixMenuItem.NewTab, FenixMenuItem.NewPrivateTab, FenixMenuItem.TabGroup)')
    change(h,'id = LIBRARY_GROUP_ID,\n                presentationMode = Grid,',
        'id = LIBRARY_GROUP_ID,\n                presentationMode = Row,')
    change(h,'items = listOf(MozillaAccount, CustomizeHomepage, Settings)', 'items = listOf(Settings)')
    # Compact menu rows and a fixed strip of labeled-for-accessibility icon buttons.
    grid=ac/'ui/MenuGridContainer.kt'
    change(grid,'title = item.title.text,\n            contentDescription = item.contentDescription,',
        '''title = if (isSticky) Text.String("") else item.title.text,
            contentDescription = item.contentDescription ?: item.title.text,''')
    change(grid,'modifier = Modifier.weight(1f).fillMaxHeight(),',
        '''modifier = Modifier.weight(1f).then(
                if (isSticky) Modifier.height(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                else Modifier.fillMaxHeight()
            ),''')
    change(ac/'ui/MenuListItem.kt','modifier.background(MaterialTheme.colorScheme.surfaceBright).height(IntrinsicSize.Min)',
        'modifier.background(MaterialTheme.colorScheme.surfaceContainer).height(IntrinsicSize.Min)')
    change(ac/'ui/MenuListItemGroup.kt','modifier.clip(shape = MaterialTheme.shapes.extraLarge).menuListGroupSemantics(items.size)',
           'modifier.menuListGroupSemantics(items.size)')
    change(ac/'Menu.kt','scrollableGroups.forEach { group ->\n            item(key = group.id) {',
        '''scrollableGroups.forEachIndexed { index, group ->
            item(key = group.id) {
                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = AcornTheme.layout.space.static150))''')

    # Selected tab only, with a stale-selection guard before invoking Fenix's close action.
    strip=k/'tabgroups/strip/TabGroupsStripContent.kt'
    host=k/'tabgroups/TabGroupsStrip.kt'
    change(host,'import org.mozilla.fenix.R','import org.mozilla.fenix.R\nimport org.mozilla.fenix.ext.components')
    change(host,'    val visibleStrip = state as? TabGroupsStripState.TabGroupStripVisible ?: return',
        '''    val visibleStrip = state as? TabGroupsStripState.TabGroupStripVisible ?: return
    val context = androidx.compose.ui.platform.LocalContext.current''')
    change(host,'            state = visibleStrip,','''            state = visibleStrip,
            onCloseTab = { id ->
                val components = context.components
                val snapshot = components.core.store.state
                val normal = snapshot.tabs.filterNot { it.content.private }
                if (snapshot.selectedTabId == id && normal.any { it.id == id }) {
                    if (normal.size == 1) {
                        components.useCases.fenixBrowserUseCases.addNewHomepageTab(private = false)
                    }
                    components.useCases.tabsUseCases.removeTab(id)
                    components.appStore.dispatch(org.mozilla.fenix.components.appstate.AppAction.CurrentTabClosed(false))
                }
            },''')
    change(strip,'    showAddButton: Boolean = true,\n) {',
        '    showAddButton: Boolean = true,\n    onCloseTab: (String) -> Unit = {},\n) {')
    change(strip,'                onTabClick = onTabClick,',
        '                onTabClick = onTabClick,\n                onCloseTab = onCloseTab,')
    for prefix in ['    tabs: List<TabGroupsStripState.Tab>,', '    showAddButton: Boolean,']:
        old=prefix+'\n    onTabClick: (String) -> Unit,'
        change(strip,old,old+'\n    onCloseTab: (String) -> Unit,')
    strip.write_text(strip.read_text().replace('tabFaviconItems(state.tabs, onTabClick)',
        'tabFaviconItems(state.tabs, onTabClick, onCloseTab)'))
    change(strip,'TabFaviconCircle(tab = tab, onClick = { onTabClick(tab.id) })',
        'TabFaviconCircle(tab = tab, onClick = { onTabClick(tab.id) }, onClose = { onCloseTab(tab.id) })')
    change(strip,'    tab: TabGroupsStripState.Tab,\n    onClick: () -> Unit,',
        '    tab: TabGroupsStripState.Tab,\n    onClick: () -> Unit,\n    onClose: () -> Unit,')
    section(strip,'    Box(\n        modifier =\n            Modifier.size(FirefoxTheme.layout.size.static600)\n                .clip(CircleShape)\n                .clickable(onClick = onClick, onClickLabel = tab.title',
        '\n}\n\n@Composable\nprivate fun AddTabButton', '''    Box(Modifier.size(FirefoxTheme.layout.size.static600), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier.size(FirefoxTheme.layout.size.static400)
                .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .then(focusedBorder)
                .clickable(onClick = onClick, onClickLabel = tab.title, role = Role.Button)
                .testTag(TabGroupsTestTag.TAB_GROUPS_STRIP_TAB),
            contentAlignment = Alignment.Center,
        ) {
            Favicon(url = tab.url, isPrivate = tab.isPrivate, size = FirefoxTheme.layout.size.static300, shape = CircleShape)
        }
        if (tab.isFocused) {
            Box(
                Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(role = Role.Button, onClick = onClose).padding(2.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
                    .testTag("blank_close_active_tab"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(iconsR.drawable.mozac_ic_cross_20), stringResource(R.string.close_tab),
                    Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }''')
    # Replace the entire group together. Independent insertions at the same anchor
    # previously reinserted both extensions each time the overlay was applied.
    core=k/'components/Core.kt'
    content=core.read_text()
    start=content.index('                WebCompatFeature.install(it)')
    end=content.index('\n            }',start)
    core.write_text(content[:start]+'''                WebCompatFeature.install(it)
                it.installBuiltInWebExtension(
                    id = "hub@blank.browser",
                    url = "resource://android/assets/extensions/blank-hub/",
                    onSuccess = { extension -> org.mozilla.fenix.hub.HubBridge.extension.value = extension },
                    onError = { android.util.Log.w("Blank", "Reading bridge unavailable") },
                )
                it.installBuiltInWebExtension(
                    id = "playback@blank.browser",
                    url = "resource://android/assets/extensions/blank-playback/",
                    onSuccess = {},
                    onError = { android.util.Log.w("Blank", "Playback helper unavailable") },
                )
                it.installBuiltInWebExtension(
                    id = "protection@blank.browser",
                    url = "resource://android/assets/extensions/blank-protection/",
                    onSuccess = {},
                    onError = { android.util.Log.w("Blank", "Player and popup controls unavailable") },
                )'''+content[end:])
    shutil.copytree(here/'playback',src/'main/assets/extensions/blank-playback',dirs_exist_ok=True)

    tests=src/'test/java/org/mozilla/fenix'
    shutil.copy(here/'BlankInterfaceTest.kt', tests/'BlankInterfaceTest.kt')
    count='composeTestRule.onAllNodesWithTag(TabGroupsTestTag.TAB_GROUPS_STRIP_TAB).assertCountEquals(state.tabs.size)'
    change(tests/'tabgroups/strip/TabGroupsStripContentTest.kt', count,
        count+'\n        composeTestRule.onAllNodesWithTag("blank_close_active_tab").assertCountEquals(1)')
    anchor='    private fun setContent(content: @Composable () -> Unit) {'
    change(tests/'tabgroups/strip/TabGroupsStripContentTest.kt',anchor,'''    @Test
    fun `close follows the focused circle and closes only that tab`() {
        val selected = androidx.compose.runtime.mutableStateOf("1")
        val closed = mutableListOf<String>()
        setContent {
            TabGroupsStripContent(
                state = state.copy(tabs = state.tabs.map { it.copy(isFocused = it.id == selected.value) }),
                listState = rememberLazyListState(),
                onTabClick = { selected.value = it },
                onAddTabClick = {},
                onExpandGroupClick = {},
                onCloseTab = { closed.add(it) },
            )
        }
        composeTestRule.onAllNodesWithTag(TabGroupsTestTag.TAB_GROUPS_STRIP_TAB)[1].performClick()
        composeTestRule.onAllNodesWithTag("blank_close_active_tab").assertCountEquals(1)
        composeTestRule.onNodeWithTag("blank_close_active_tab").performClick()
        assertEquals(listOf("2"), closed)
    }

'''+anchor)

    # Keep the header and the status bar behind the camera cutout white in normal home.
    change(home,'import androidx.compose.foundation.layout.systemBarsPadding',
        'import androidx.compose.foundation.layout.systemBarsPadding\nimport androidx.compose.foundation.layout.statusBarsPadding')
    change(home,'                        Scaffold(\n                            modifier = Modifier.fillMaxSize().systemBarsPadding()', '''                        val whiteHeader = !isPrivateMode && searchBackgroundColor == null
                        if (whiteHeader) {
                            Box(Modifier.fillMaxWidth().background(Color.White).statusBarsPadding())
                        }
                        Scaffold(
                            modifier = Modifier.fillMaxSize().systemBarsPadding()''')
    change(home,'modifier = Modifier.onSizeChanged { topBarHeight = it.height },',
        '''modifier = Modifier.fillMaxWidth()
                                        .background(if (whiteHeader) Color.White else Color.Transparent)
                                        .onSizeChanged { topBarHeight = it.height },''')
    change(home,'            windowInsetsController.isAppearanceLightNavigationBars = isLightAppearance\n        }',
        '''            windowInsetsController.isAppearanceLightNavigationBars = isLightAppearance
        }
        if (!isPrivateMode && searchBackgroundColor == null) {
            windowInsetsController.isAppearanceLightStatusBars = true
        }''')
    change(k/'theme/StatusBarColorManager.kt',
        'if (fragment is ExternalAppBrowserFragment || fragment is TabManagementFragment)',
        'if (fragment is ExternalAppBrowserFragment || fragment is TabManagementFragment || fragment is org.mozilla.fenix.home.HomeFragment)')
    change(home,'        // Whenever a tab is selected its last access timestamp',
        '''        if (!browsingModeManager.mode.isPrivate && !components.appStore.state.searchState.isSearchActive) {
            requireActivity().window.createWindowInsetsController().isAppearanceLightStatusBars = true
        }
        // Whenever a tab is selected its last access timestamp''')
    toolbar=k/'home/toolbar'
    change(toolbar/'BrowserToolbarMiddleware.kt',
        '''                HomeToolbarActionConfig(HomeToolbarAction.PrivateMode) {
                    settings.isHomepageMiddleSearchEnabled
                },''',
        '''                HomeToolbarActionConfig(HomeToolbarAction.PrivateMode) {
                    settings.isHomepageMiddleSearchEnabled && browsingModeManager.mode.isPrivate
                },''')
    section(toolbar/'BrowserSimpleToolbar.kt','    // Tint the browser action icons with the wallpaper text color.',
        '    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(onSurface = browserActionsColor))',
        '''    val browserActionsColor = if (isPrivateMode) MaterialTheme.colorScheme.onSurface
        else androidx.compose.ui.graphics.Color(0xFF202124)

''')
    # Reuse the VPN slot in both standard menus and add it to external custom tabs.
    shutil.copy(here/'ProtonVpnMenuItemProvider.kt', k/'components/menu/ProtonVpnMenuItemProvider.kt')
    section(k/'components/menu/MenuItemProvidersFactory.kt',
        '            FenixMenuItem.IPProtection ->', '            FenixMenuItem.Bookmark ->',
        '''            FenixMenuItem.IPProtection -> ProtonVpnMenuItemProvider(context, target)

''')
    change(config/'CustomTabMenuConfiguration.kt','                            OpenInFirefox,',
        '                            OpenInFirefox,\n                            FenixMenuItem.IPProtection,')
    shutil.copy(here/'BlankHomeTest.kt', tests/'BlankHomeTest.kt')
    toolbar_test=tests/'home/toolbar/BrowserToolbarMiddlewareTest.kt'
    change(toolbar_test,'THEN add the stories browser start action and private mode end action',
        'THEN keep normal home free of a private mode button')
    change(toolbar_test,'''            assertEquals(3, endActions.size)
            assertEquals(iconsR.drawable.mozac_ic_private_mode_24, (endActions[0] as ActionButtonRes).drawableResId)
            assertIs<TabCounterAction>(endActions[1])''','''            assertEquals(2, endActions.size)
            assertIs<TabCounterAction>(endActions[0])
            assertTrue(endActions.none { it is ActionButtonRes && it.drawableResId == iconsR.drawable.mozac_ic_private_mode_24 })''')
    change(toolbar_test,'GIVEN homepage middle search is enabled WHEN clicking the private mode button THEN switch to private browsing',
        'GIVEN private home WHEN clicking the active private mode button THEN return to normal browsing')
    change(toolbar_test,'buildMiddlewareAndAddToStore(privateBrowsingController = privateBrowsingController)',
        '''buildMiddlewareAndAddToStore(
            browsingModeManager = SimpleBrowsingModeManager(Private),
            privateBrowsingController = privateBrowsingController,
        )''')
    change(toolbar_test, 'verify { privateBrowsingController.handlePrivateModeButtonClicked(Private) }',
        'verify { privateBrowsingController.handlePrivateModeButtonClicked(Normal) }')

    # Keep private-mode history out of the normal home composable.
    change(home,'import org.mozilla.fenix.home.ui.WallpaperBackground',
        'import org.mozilla.fenix.home.ui.WallpaperBackground\nimport org.mozilla.fenix.home.ui.privateHomeSwipe')
    change(home,'Modifier.fillMaxSize().padding(innerPadding).onGloballyPositioned { coordinates ->',
        '''Modifier.fillMaxSize().padding(innerPadding)
                    .privateHomeSwipe(appState.mode.isPrivate && !appState.searchState.isSearchActive) {
                        sessionControlInteractor.onPrivateModeButtonClicked(BrowsingMode.Normal)
                    }.onGloballyPositioned { coordinates ->''')
    change(home,'val showToolbarScrim = shouldShowToolbarScrim(appState.value)',
        'val showToolbarScrim = !appState.value.searchState.isSearchActive && shouldShowToolbarScrim(appState.value)')
    change(toolbar/'HomeToolbarComposable.kt','        val queryWasPrefilled =',
        '''        if (isSearching) {
            val scheme = MaterialTheme.colorScheme
            val grey = if (scheme.surface.luminance() < 0.5f) Color(0xFF252525) else Color(0xFFEAEAEA)
            return scheme.copy(surface = grey, background = grey)
        }
        val queryWasPrefilled =''')
    change(toolbar/'HomeToolbarComposable.kt','import androidx.compose.ui.graphics.Color\n',
        'import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.luminance\n')
    suggestions=k/'search/awesomebar/AwesomeBarComposable.kt'
    change(suggestions,'import androidx.compose.ui.graphics.Color\n',
        'import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.luminance\n')
    change(suggestions,'val clipboardBarBackground = MaterialTheme.colorScheme.surface',
        '''val clipboardBarBackground = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
            Color(0xFF252525) else Color(0xFFEAEAEA)''')
    for background in ['MaterialTheme.colorScheme.surface','Color(MATERIAL_DESIGN_SCRIM.toColorInt())']:
        old='modifier.background('+background+').fillMaxSize().pointerInput('
        suggestions.write_text(suggestions.read_text().replace(old,'modifier.background(clipboardBarBackground).fillMaxSize().pointerInput('))

    shutil.copy(here/'DefaultProtection.kt',k/'DefaultProtection.kt')
    shutil.copytree(here/'protection',src/'main/assets/extensions/blank-protection',dirs_exist_ok=True)
    change(k/'FenixApplication.kt','                    subscribeForNewAddonsIfNeeded(components.supportedAddonsChecker, extensions)',
        '''                    subscribeForNewAddonsIfNeeded(components.supportedAddonsChecker, extensions)
                    applicationScope.launch {
                        kotlinx.coroutines.delay(2500L)
                        offerDefaultProtection(applicationContext, components.addonManager, extensions.any { it.id == UBO_ID })
                    }''')

    for name in ['BlankVpn.kt','ProtonPanel.kt']:
        shutil.copy(here/name,k/'components/menu'/name)
    shutil.copy(here/'WireGuard-LICENSE.txt',src/'main/assets/WireGuard-LICENSE.txt')
    manifest=src/'debug/AndroidManifest.xml'
    manifest.write_text(manifest.read_text().replace('''    <queries>
        <package android:name="ch.protonvpn.android" />
    </queries>

''',''))
    change(manifest,'    <application\n        tools:replace="android:name"',
        '''    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED" />
    <application
        tools:replace="android:name"''')
    change(manifest,'        <activity android:name="androidx.activity.ComponentActivity" />',
        '''        <activity android:name="androidx.activity.ComponentActivity" />
        <activity android:name="org.mozilla.fenix.components.menu.ProtonPanel"
            android:exported="false" android:launchMode="singleTop"
            android:theme="@android:style/Theme.Material.Dialog.NoActionBar" />
        <service android:name="com.wireguard.android.backend.GoBackend$VpnService" tools:node="remove" />
        <service android:name="org.mozilla.fenix.components.menu.BlankVpnService"
            android:permission="android.permission.BIND_VPN_SERVICE" android:exported="false"
            android:foregroundServiceType="systemExempted">
            <intent-filter><action android:name="android.net.VpnService" /></intent-filter>
            <meta-data android:name="android.net.VpnService.SUPPORTS_ALWAYS_ON" android:value="false" />
        </service>''')
    shutil.copy(here/'BlankProtectionTest.kt', tests/'BlankProtectionTest.kt')

    # Mode changes select the most recently used tab. Only an empty destination needs a first tab.
    for name in ['PrivateGroups.kt', 'PrivateGroupControls.kt']:
        shutil.copy(here/name, k/'tabgroups'/name)
    shutil.copy(here/'BlankTabsTest.kt', tests/'BlankTabsTest.kt')
    use=k/'components/usecases/FenixBrowserUseCases.kt'
    change(use,'import mozilla.components.concept.engine.utils.ABOUT_HOME_URL',
        'import mozilla.components.concept.engine.utils.ABOUT_HOME_URL\nimport org.mozilla.fenix.tabgroups.lastTabForMode')
    change(use,'    private val profiler: Profiler?,\n) {','''    private val profiler: Profiler?,
    private val browserStore: mozilla.components.browser.state.store.BrowserStore? = null,
) {
    internal fun resumeMode(private: Boolean) {
        val existing = browserStore?.state?.lastTabForMode(private)
        if (existing != null) tabsUseCases.selectTab(existing.id)
        else addNewHomepageTab(private = private)
    }
''')
    change(k/'components/UseCases.kt','FenixBrowserUseCases(\n            appStore = appStore.value,',
        'FenixBrowserUseCases(\n            browserStore = store.value,\n            appStore = appStore.value,')
    change(k/'home/privatebrowsing/controller/PrivateBrowsingController.kt',
        'fenixBrowserUseCases.addNewHomepageTab(private = newMode.isPrivate)',
        'fenixBrowserUseCases.resumeMode(private = newMode.isPrivate)')
    for suffix,mode,label in [('NewPrivateTab','Private','Switch to incognito'),('NewTab','Normal','Switch to normal')]:
        path=k/('browser/menu/'+suffix+'MenuItemProvider.kt')
        change(path,'    override val itemsFlow:', '''    private val switchingMode = (target == MenuTarget.Home || target == MenuTarget.BrowserTab) &&
        browsingModeManager.mode != BrowsingMode.'''+mode+'''
    override val itemsFlow:''')
        change(path,'DEFAULT_MENU_ITEM.copy(onClickEvent = MenuAction.Navigate.'+suffix,
            '''DEFAULT_MENU_ITEM.copy(
                title = if (switchingMode) MenuItemTitle(Text.String("'''+label+'''")) else DEFAULT_MENU_ITEM.title,
                onClickEvent = MenuAction.Navigate.'''+suffix)
        change(path, '        browsingModeManager.mode = BrowsingMode.'+mode+'\n\n        if (settings.enableHomepageAsNewTab)',
            '''        if (switchingMode && settings.enableHomepageAsNewTab) {
            menu.dismiss()
            fenixBrowserUseCases.resumeMode(private = BrowsingMode.'''+mode+'''.isPrivate)
            browsingModeManager.mode = BrowsingMode.'''+mode+'''
            return
        }
        browsingModeManager.mode = BrowsingMode.'''+mode+'''

        if (settings.enableHomepageAsNewTab)''')

    # Private grouping never sends labels, IDs or membership to the normal tab group repository.
    change(h,'items = listOf(FenixMenuItem.NewTab, FenixMenuItem.NewPrivateTab),',
        'items = listOf(FenixMenuItem.NewTab, FenixMenuItem.NewPrivateTab, FenixMenuItem.TabGroup),')
    change(k/'components/menu/MenuItemProvidersFactory.kt',
        '            FenixMenuItem.TabGroup ->\n                TabGroupMenuItemProvider(',
        '''            FenixMenuItem.TabGroup ->
                if ((target == MenuTarget.Home || target == MenuTarget.BrowserTab) && appStore.state.mode.isPrivate)
                    org.mozilla.fenix.tabgroups.PrivateGroupMenu(context)
                else TabGroupMenuItemProvider(''')
    change(k/'tabgroups/strip/redux/TabGroupsStripState.kt','        val isFocused: Boolean,',
        '        val isFocused: Boolean,\n        val isPrivate: Boolean = false,')
    change(strip,'Favicon(url = tab.url, size = FirefoxTheme.layout.size.static300, shape = CircleShape)',
        'Favicon(url = tab.url, isPrivate = tab.isPrivate, size = FirefoxTheme.layout.size.static300, shape = CircleShape)')
    change(host,'import org.mozilla.fenix.theme.FirefoxTheme',
        'import org.mozilla.fenix.theme.FirefoxTheme\nimport mozilla.components.lib.state.ext.observeAsComposableState\nimport mozilla.components.browser.state.selector.selectedTab')
    change(host, '    val state by store.stateFlow.collectAsState()', '''    if (!androidx.compose.ui.platform.LocalInspectionMode.current) {
        val hostContext = androidx.compose.ui.platform.LocalContext.current
        val mode by hostContext.components.appStore.observeAsComposableState { it.mode.isPrivate }
        val selectedPrivate by hostContext.components.core.store.observeAsComposableState {
            it.selectedTab?.content?.private
        }
        if (mode != selectedPrivate) return
        if (mode) {
            PrivateStrip(hostContext, listState, modifier, containerColor)
            return
        }
    }
    val state by store.stateFlow.collectAsState()''')
    middleware=k/'tabgroups/middleware/TabGroupMiddleware.kt'
    change(middleware,'import mozilla.components.lib.state.Store',
        'import mozilla.components.lib.state.Store\nimport org.mozilla.fenix.tabgroups.privateGroups')
    change(middleware,'        next(action)\n\n        when (action) {\n            is TabListAction -> processAction(action)',
        '''        val before = store.state
        next(action)

        when (action) {
            is TabListAction.RemoveTabAction -> {
                privateGroups.remove(setOf(action.tabId))
                if (before.tabs.none { it.id == action.tabId && it.content.private }) processAction(action)
            }
            is TabListAction.RemoveTabsAction -> {
                val removed = action.tabIds.toSet()
                privateGroups.remove(removed)
                val privateIds = before.tabs.filter { it.content.private }.map { it.id }.toSet()
                val normal = action.tabIds.filterNot { it in privateIds }
                if (normal.isNotEmpty()) processAction(action.copy(tabIds = normal))
            }
            TabListAction.RemoveAllPrivateTabsAction -> privateGroups.clear()
            is TabListAction.RemoveAllTabsAction -> {
                privateGroups.clear()
                processAction(action)
            }
            is TabListAction -> processAction(action)''')
    middleware.write_text(middleware.read_text().replace(' // Tab groups are not supported in Private browsing',''))
    tray=k/'tabstray/ui/tabpage/PrivateTabsPage.kt'
    change(tray,'import androidx.compose.runtime.Composable', '''import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import org.mozilla.fenix.tabgroups.privateGroups
import org.mozilla.fenix.tabgroups.PrivateGroupFilters''')
    change(tray,'''            TabLayout(
                tabs = state.tabs,''','''            val groups = privateGroups.groups.collectAsState().value
            val filter = remember { mutableStateOf<String?>(null) }
            val group = groups.find { it.id == filter.value }
            val members = if (group == null) state.tabs else state.tabs.filter { it.id in group.ids }
            Column {
                if (groups.isNotEmpty()) PrivateGroupFilters(groups, group?.id) { filter.value = it }
                TabLayout(
                tabs = members,''')
    change(tray,'selectedItemIndex = state.selectedItemIndex,',
        'selectedItemIndex = if (group == null) state.selectedItemIndex else members.indexOfFirst { it.isFocused }.coerceAtLeast(0),')
    change(tray,'            )\n        }\n    }\n}\n\n/**\n * UI for displaying the empty state',
        '                )\n            }\n        }\n    }\n}\n\n/**\n * UI for displaying the empty state')
    controllerTest=tests/'home/privatebrowsing/DefaultPrivateBrowsingControllerTest.kt'
    for mode in ['true','false']:
        change(controllerTest, 'fenixBrowserUseCases.addNewHomepageTab(private = '+mode+')',
            'fenixBrowserUseCases.resumeMode(private = '+mode+')')
    controllerTest.write_text(controllerTest.read_text().replace(
        'THEN open a new homepage tab in private browsing mode', 'THEN resume normal browsing').replace(
        'THEN open a new homepage tab in normal browsing mode', 'THEN resume private browsing'))
    for suffix,mode in [('NewPrivateTab','Private'),('NewTab','Normal')]:
        change(tests/('browser/menu/'+suffix+'MenuItemProviderTest.kt'),
            'private val browsingModeManager: BrowsingModeManager = mockk(relaxed = true)',
            'private val browsingModeManager: BrowsingModeManager = mockk(relaxed = true) { every { mode } returns BrowsingMode.'+mode+' }')

    # The long-press menu uses a separate candidate list from the three-dot menu.
    # Keep the upstream normal candidate's private-mode guard in place.
    shutil.copy(here/'PrivateGroupLink.kt',k/'browser/PrivateGroupLink.kt')
    shutil.copy(here/'PrivateGroupLinkTest.kt',tests/'browser/PrivateGroupLinkTest.kt')
    (src/'main/res/values/blank_private_groups.xml').write_text('''<resources>
    <string name="blank_open_in_private_tab_group">Open link in private tab group</string>
    <string name="blank_link_added_to_private_group">Link added to private tab group</string>
</resources>
''')
    change(k/'browser/BrowserFragment.kt',
        '        val tabGroupCandidates = listOf(createOpenInNewTabInGroupCandidate(context))',
        '''        val tabGroupCandidates = listOf(
            createOpenInNewTabInGroupCandidate(context),
            privateGroupLink(
                resources = context.resources,
                store = context.components.core.store,
                tabs = context.components.useCases.tabsUseCases,
            ) {
                if (!context.components.settings.shouldShowTabGroupsStrip) {
                    android.widget.Toast.makeText(
                        context, R.string.blank_link_added_to_private_group, android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )''')

    # The Hub is a sibling of the engine view. It must not reparent the engine or change the page layout.
    hub=k/'hub'
    hub.mkdir(exist_ok=True)
    for path in (here/'hub').glob('Hub*.kt'):
        dest=tests/'hub' if path.name.endswith('Test.kt') else hub
        dest.mkdir(exist_ok=True)
        shutil.copy(path,dest/path.name)
    shutil.copytree(here/'hub/bridge',src/'main/assets/extensions/blank-hub',dirs_exist_ok=True)
    change(k/'browser/BaseBrowserFragment.kt','        initializeUI(view)\n\n        appLinksFeature.set(',
        '''        initializeUI(view)
        if (this is BrowserFragment && customTabSessionId == null) {
            org.mozilla.fenix.hub.attachHub(view) { probeToolbarHeights() }
        }

        appLinksFeature.set(''')
    change(home,'''                                microsurvey = appState.value.microsurvey.current,
                            )
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    onFirstHomepageFrameDrawn()''',
        '''                                microsurvey = appState.value.microsurvey.current,
                            )
                        }
                        org.mozilla.fenix.hub.HubLayer(topBarHeight, bottomBarHeight)
                    }
                }

                LaunchedEffect(Unit) {
                    onFirstHomepageFrameDrawn()''')
    change(k/'settings/SettingsFragment.kt','        setPreferencesFromResource(R.xml.preferences, rootKey)',
        '''        setPreferencesFromResource(R.xml.preferences, rootKey)
        org.mozilla.fenix.hub.addHubPreference(this)''')
    change(middleware,'''            else -> {}
        }
    }

    internal fun processAction(action: TabListAction) {''',
        '''            else -> {}
        }
        if (action is TabListAction && before.tabs.size > store.state.tabs.size) {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                org.mozilla.fenix.hub.Hub.prune(store.state.tabs.map { it.id }.toSet())
            }
        }
    }

    internal fun processAction(action: TabListAction) {''')

    sites = here/'sites'
    for path in sites.glob('*.kt'):
        dest = (tests if path.name.endswith('Test.kt') else k)/'sites'
        dest.mkdir(exist_ok=True)
        shutil.copy(path, dest/path.name)
    for name in ['xml', 'layout', 'values']:
        dest = src/'main/res'/name/'blank_site_widget.xml'
        shutil.copy(sites/({'xml':'widget','values':'strings'}.get(name,name)+'.xml'), dest)
    change(manifest, '    </application>', '''        <receiver android:name="org.mozilla.fenix.sites.SiteWidget"
            android:exported="false" android:label="@string/blank_widget_label">
            <intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE" /></intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/blank_site_widget" />
        </receiver>
        <activity android:name="org.mozilla.fenix.sites.SiteWidgetConfig"
            android:exported="true" android:theme="@style/NormalTheme"
            android:windowSoftInputMode="adjustResize" android:label="@string/blank_widget_label">
            <intent-filter><action android:name="android.appwidget.action.APPWIDGET_CONFIGURE" /></intent-filter>
        </activity>
        <activity android:name="org.mozilla.fenix.sites.SiteWidgetOpen"
            android:exported="false" android:theme="@style/Theme.Transparent"
            android:excludeFromRecents="true" android:taskAffinity="" />
    </application>''')
    change(k/'components/menu/MenuItemProvidersFactory.kt',
        '                    areShortcutsEnabled = settings.showTopSitesFeature,',
        '''                    areShortcutsEnabled = target == MenuTarget.BrowserTab && !appStore.state.mode.isPrivate,''')
    pin=k/'home/topsites/ShortcutMenuItemProvider.kt'
    change(pin, '                        areShortcutsEnabled && target.browserSessionFrom(browserStore.state) != null',
        '''                        areShortcutsEnabled && target.browserSessionFrom(browserStore.state)?.let { tab ->
                            !tab.content.private && tab.getTabUrl()?.let { org.mozilla.fenix.sites.siteUrl(it) } != null
                        } == true''')
    change(pin,'        val title = tab.content.title',
        '''        if (tab.content.private || org.mozilla.fenix.sites.siteUrl(url) == null) return
        val title = tab.content.title''')
    change(pin,'R.string.browser_menu_add_to_shortcuts','R.string.blank_pin_site')
    change(pin,'R.string.browser_menu_remove_from_shortcuts','R.string.blank_unpin_site')
    section(pin,'        // Removing a shortcut also deletes','        menu.dismiss()', '''        // Unpin only the saved entry. Keep browsing history intact.
        val storage = pinnedSiteStorage
        applicationScope.async { storage.removePinnedSite(shortcut) }.await()

''')
