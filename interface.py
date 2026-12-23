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
    change(home,'            Homepage(\n                state =','''            if (!appState.mode.isPrivate) {
                org.mozilla.fenix.home.ui.BlankHome(
                    searching = appState.searchState.isSearchActive,
                    onVisibility = { toolbarView.updateAddressBarVisibility(!it) },
                    onSearch = { sessionControlInteractor.onNavigateSearch() },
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
    change(home,'            if (microsurveyVisible) {\n                MicrosurveyPrompt(','''            if (microsurveyVisible && appState.mode.isPrivate) {
                MicrosurveyPrompt(''')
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
    section(browser,'        val rest =\n            listOf(', '        return if (shouldShowNavigationItemsAtTheTop)', '''        val rest = listOf(
            MenuSectionConfiguration(TABS_CONTROLS_GROUP_ID, Row, listOf(NewTab, NewPrivateTab, TabGroup),
                name = R.string.browser_menu_section_new_tab),
            MenuSectionConfiguration(LIBRARY_GROUP_ID, Row, listOf(History, Downloads, Bookmarks, Passwords),
                name = R.string.browser_menu_section_library),
            MenuSectionConfiguration(READER_VIEW_GROUP_ID, Row, listOf(CustomizeReaderView)),
            MenuSectionConfiguration(TOOLS_GROUP_ID, Row,
                listOf(Share, FindInPage, Translate, DesktopSite, AddToHomeScreen, Extensions,
                    More(listOf(SummarizePage, MoveToNormalTabs, ReportBrokenSite, Shortcut, SaveToCollection,
                        OpenInApp, SaveAsPdf, Print))),
                name = R.string.browser_menu_section_tools),
            MenuSectionConfiguration(VPN_GROUP_ID, Row, listOf(IPProtection)),
            MenuSectionConfiguration(ACCOUNTS_AND_SETTINGS_GROUP_ID, Row, listOf(Settings),
                name = R.string.browser_menu_section_accounts_and_settings),
            MenuSectionConfiguration(QUIT_GROUP_ID, Row, listOf(Quit)),
        )
''')
    h=config/'HomeMenuConfiguration.kt'
    change(h,'items = listOf(DefaultBrowserBanner)', 'items = listOf(FenixMenuItem.NewTab, FenixMenuItem.NewPrivateTab)')
    change(h,'presentationMode = Grid,','presentationMode = Row,')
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
    change(strip,'import org.mozilla.fenix.compose.Favicon','''import org.mozilla.fenix.ext.components
import org.mozilla.fenix.compose.Favicon''')
    section(strip,'    Box(\n        modifier =\n            Modifier.size(FirefoxTheme.layout.size.static600)\n                .clip(CircleShape)\n                .clickable(onClick = onClick, onClickLabel = tab.title',
        '\n}\n\n@Composable\nprivate fun AddTabButton', '''    val context = androidx.compose.ui.platform.LocalContext.current
    Box(Modifier.size(FirefoxTheme.layout.size.static600), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier.size(FirefoxTheme.layout.size.static400)
                .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .then(focusedBorder)
                .clickable(onClick = onClick, onClickLabel = tab.title, role = Role.Button)
                .testTag(TabGroupsTestTag.TAB_GROUPS_STRIP_TAB),
            contentAlignment = Alignment.Center,
        ) {
            Favicon(url = tab.url, size = FirefoxTheme.layout.size.static300, shape = CircleShape)
        }
        if (tab.isFocused) {
            Box(
                Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(role = Role.Button) {
                        val components = context.components
                        if (components.core.store.state.selectedTabId == tab.id) {
                            components.useCases.tabsUseCases.removeTab(tab.id)
                            components.appStore.dispatch(org.mozilla.fenix.components.appstate.AppAction.CurrentTabClosed(false))
                        }
                    }.padding(2.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
                    .testTag("blank_close_active_tab"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(iconsR.drawable.mozac_ic_cross_20), stringResource(R.string.close_tab),
                    Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }''')
    change(k/'components/Core.kt','                WebCompatFeature.install(it)','''                WebCompatFeature.install(it)
                it.installBuiltInWebExtension(
                    id = "playback@blank.browser",
                    url = "resource://android/assets/extensions/blank-playback/",
                    onSuccess = {},
                    onError = { android.util.Log.w("Blank", "Playback helper unavailable") },
                )''')
    shutil.copytree(here/'playback',src/'main/assets/extensions/blank-playback',dirs_exist_ok=True)
