"""Static regression checks for the applied Blank defaults and Android manifest."""
from pathlib import Path
import xml.etree.ElementTree as ET
import re,sys
root=Path(sys.argv[1])
k=root/'mobile/android/fenix/app/src/main/java/org/mozilla/fenix'
settings=(k/'utils/Settings.kt').read_text()
for expected,names in [
 ('true','tabGroupsEnabled tabGroupsStripEnabled tabGroupsDragAndDropEnabled tabGroupsLiveReorderEnabled showTabGroupsInMenu enableHomepageAsNewTab enableHomepageSearchBar gridTabView isDynamicToolbarEnabled isSwipeToolbarToSwitchTabsEnabled isPullToRefreshEnabledInBrowser'),
 ('false','isTelemetryEnabled showContileFeature showPocketSponsoredStories showSponsoredSuggestions showPocketRecommendationsFeature showTopSitesFeature shouldUseBottomToolbar shouldUseExpandedToolbar')]:
    for name in names.split():
        block=settings.split(' '+name+' by',1)[1].split('\n        )',1)[0]
        assert re.search(r'default(?:Value)? = (?:\{ )?'+expected,block),name
assert 'blank-unregistered' in (k/'components/FxaServer.kt').read_text()
assert 'feature.begin' not in (k/'components/accounts/EntrypointTrackingAuthFeature.kt').read_text()
base=root/'obj-android/gradle/build/mobile/android/fenix/app'
manifest=ET.parse(next(base.glob('intermediates/merged_manifests/debug/*/arm64-v8a/AndroidManifest.xml'))).getroot()
attr='{http://schemas.android.com/apk/res/android}'
assert manifest.get('package')=='com.blank.browser'
app=manifest.find('application')
assert app.get(attr+'debuggable','false')=='false'
assert app.get(attr+'allowBackup')=='false'
assert any({'http','https'} <= {x.get(attr+'scheme') for x in f.findall('data')} and
           'android.intent.category.BROWSABLE' in {x.get(attr+'name') for x in f.findall('category')}
           for f in app.iter('intent-filter'))
print('Defaults, sign-in guard and merged manifest passed')
assert manifest.get(attr+'versionCode')=='11'
src=root/'mobile/android/fenix/app/src'
glyph=src/'debug/res/drawable/ic_launcher_foreground.xml'
assert (src/'debug/res/drawable/ic_splash_logo.xml').read_bytes()==glyph.read_bytes()
assert 'StrictModeManager(\n            org.mozilla.fenix.BuildConfig.DEBUG,' in (k/'components/Components.kt').read_text()
assert 'boolean DEBUG = false;' in (base/'generated/source/buildConfig/debug/org/mozilla/fenix/BuildConfig.java').read_text()
print('Build 11 splash and StrictMode settings passed')
report=next(a for a in app.findall('activity') if a.get(attr+'name')=='org.mozilla.fenix.StartupReport')
assert report.get(attr+'process')==':startup_report'
shortcuts=ET.parse(src/'debug/res/xml/shortcuts.xml')
assert all(i.get(attr+'targetPackage')=='com.blank.browser' for i in shortcuts.iter('intent'))
assert next(shortcuts.iter('intent')).get(attr+'targetClass')==report.get(attr+'name')
print('Report process and launcher shortcuts passed')

from zipfile import ZipFile
permissions={p.get(attr+'name') for p in manifest.findall('uses-permission')}
assert {'android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK'} <= permissions
assert any(s.get(attr+'name')=='org.mozilla.fenix.media.MediaSessionService' and
           s.get(attr+'foregroundServiceType')=='mediaPlayback' for s in app.findall('service'))
assert 'MediaSessionFeature(context, MediaSessionService::class.java, this).start()' in (k/'components/Core.kt').read_text()
with ZipFile(base/'outputs/apk/debug/fenix-arm64-v8a-debug.apk') as apk:
    for name in ['manifest.json','playback.js']:
        assert apk.read('assets/extensions/blank-playback/'+name)==(Path(__file__).parent/'playback'/name).read_bytes()
print('Foreground playback service, permissions and bundled extension passed')

assert not any(p.get(attr+'name')=='ch.protonvpn.android' for p in manifest.findall('queries/package'))
assert 'ProtonVpnMenuItemProvider(context, target)' in (k/'components/menu/MenuItemProvidersFactory.kt').read_text()
assert 'settings.isHomepageMiddleSearchEnabled && browsingModeManager.mode.isPrivate' in (k/'home/toolbar/BrowserToolbarMiddleware.kt').read_text()
assert 'background(Color.White).statusBarsPadding()' in (k/'home/HomeFragment.kt').read_text()
print('Proton VPN panel, menu, white header and private-mode shortcut policy passed')
vpn = next(s for s in app.findall('service') if s.get(attr+'name')=='org.mozilla.fenix.components.menu.BlankVpnService')
assert vpn.get(attr+'permission')=='android.permission.BIND_VPN_SERVICE'
assert vpn.get(attr+'exported')=='false'
assert vpn.get(attr+'foregroundServiceType')=='systemExempted'
assert 'android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED' in permissions
assert not any('GoBackend' in s.get(attr+'name','') for s in app.findall('service'))
assert any(a.get(attr+'name')=='org.mozilla.fenix.components.menu.ProtonPanel' and
           a.get(attr+'exported')=='false' for a in app.findall('activity'))
with ZipFile(base/'outputs/apk/debug/fenix-arm64-v8a-debug.apk') as apk:
    for name in ['manifest.json','players.js','players.css','popups.js']:
        assert apk.read('assets/extensions/blank-protection/'+name)==(Path(__file__).parent/'protection'/name).read_bytes()
    assert apk.getinfo('lib/arm64-v8a/libwg-go.so').file_size > 1000000
    assert apk.getinfo('assets/WireGuard-LICENSE.txt').file_size > 0
assert 'offerDefaultProtection(' in (k/'FenixApplication.kt').read_text()
assert 'privateHomeSwipe(appState.mode.isPrivate && !appState.searchState.isSearchActive)' in (k/'home/HomeFragment.kt').read_text()
for path in ['home/toolbar/HomeToolbarComposable.kt','search/awesomebar/AwesomeBarComposable.kt']:
    assert '0xFF252525' in (k/path).read_text() and '0xFFEAEAEA' in (k/path).read_text()
print('VPN service and private panel, extension assets, private gesture and grey search settings passed')
assert 'distance <= -threshold' in (k/'home/ui/BlankHome.kt').read_text()
assert 'resumeMode(private = newMode.isPrivate)' in (k/'home/privatebrowsing/controller/PrivateBrowsingController.kt').read_text()
for name in ['NewPrivateTab', 'NewTab']:
    assert 'resumeMode(' in (k/('browser/menu/'+name+'MenuItemProvider.kt')).read_text()
assert 'PrivateGroupMenu(context)' in (k/'components/menu/MenuItemProvidersFactory.kt').read_text()
assert 'PrivateGroupFilters(groups' in (k/'tabstray/ui/tabpage/PrivateTabsPage.kt').read_text()
assert 'isPrivate = tab.isPrivate' in (k/'tabgroups/strip/TabGroupsStripContent.kt').read_text()
assert 'TabListAction.RemoveAllPrivateTabsAction -> privateGroups.clear()' in (k/'tabgroups/middleware/TabGroupMiddleware.kt').read_text()
print('Mode selection, private group menu, cleanup, tray and strip wiring passed')

application=(k/'FenixApplication.kt').read_text()
assert application.count('StartupReport.install(this)')==1
assert application.count('StartupReport.mark(this, "Engine setup returned")')==1
print('Single startup reporter installation verified')
fragment=(k/'browser/BrowserFragment.kt').read_text()
assert fragment.count('privateGroupLink(')==1
assert fragment.count('additionalTabCandidates = tabGroupCandidates')==2
assert '!tab.content.private' in (k/'browser/TabGroupContextMenuCandidate.kt').read_text()
assert (k/'browser/PrivateGroupLink.kt').read_bytes()==(Path(__file__).parent/'PrivateGroupLink.kt').read_bytes()
print('Private link grouping registered for both context menus, with the normal storage guard intact')
assert 'attachHub(view)' in (k/'browser/BaseBrowserFragment.kt').read_text()
assert 'hub.HubLayer(' in (k/'home/HomeFragment.kt').read_text()
assert 'hub.addHubPreference' in (k/'settings/SettingsFragment.kt').read_text()
with ZipFile(base/'outputs/apk/debug/fenix-arm64-v8a-debug.apk') as apk:
    for name in ['manifest.json','hub.js']:
        assert apk.read('assets/extensions/blank-hub/'+name)==(Path(__file__).parent/'hub/bridge'/name).read_bytes()
print('AI Hub integration and packaged bridge verified')
widget = next(w for w in app.findall('receiver') if w.get(attr+'name')=='org.mozilla.fenix.sites.SiteWidget')
assert widget.get(attr+'exported')=='false'
assert widget.find('meta-data').get(attr+'resource')=='@xml/blank_site_widget'
assert any(a.get(attr+'name')=='android.appwidget.action.APPWIDGET_UPDATE' for a in widget.iter('action'))
definition=ET.parse(src/'main/res/xml/blank_site_widget.xml').getroot()
assert definition.get(attr+'targetCellWidth')==definition.get(attr+'targetCellHeight')=='1'
assert definition.get(attr+'updatePeriodMillis')=='0'
assert any(a.get(attr+'name')==definition.get(attr+'configure') and a.get(attr+'exported')=='true' for a in app.findall('activity'))
assert any(a.get(attr+'name')=='org.mozilla.fenix.sites.SiteWidgetOpen' and a.get(attr+'exported')=='false' for a in app.findall('activity'))
assert 'listOf(Shortcut, Share' in (k/'components/menu/configuration/BrowserMenuConfiguration.kt').read_text()
assert 'PinnedSites(onSite)' in (k/'home/ui/BlankHome.kt').read_text()
assert 'removeTopSites' not in (k/'home/topsites/ShortcutMenuItemProvider.kt').read_text()
print("Direct website widget registration, sizing, normal home pins and unpin checks passed")
core=(k/'components/Core.kt').read_text()
assert all(core.count('id = "'+addon+'@blank.browser"')==1 for addon in ['hub','playback','protection'])
print("Existing built-in extensions registered once each")
