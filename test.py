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
assert manifest.get(attr+'versionCode')=='6'
src=root/'mobile/android/fenix/app/src'
glyph=src/'debug/res/drawable/ic_launcher_foreground.xml'
assert (src/'debug/res/drawable/ic_splash_logo.xml').read_bytes()==glyph.read_bytes()
assert 'StrictModeManager(\n            org.mozilla.fenix.BuildConfig.DEBUG,' in (k/'components/Components.kt').read_text()
assert 'boolean DEBUG = false;' in (base/'generated/source/buildConfig/debug/org/mozilla/fenix/BuildConfig.java').read_text()
print('Build 6 splash and StrictMode settings passed')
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

assert any(p.get(attr+'name')=='ch.protonvpn.android' for p in manifest.findall('queries/package'))
assert 'ProtonVpnMenuItemProvider(context, target)' in (k/'components/menu/MenuItemProvidersFactory.kt').read_text()
assert 'settings.isHomepageMiddleSearchEnabled && browsingModeManager.mode.isPrivate' in (k/'home/toolbar/BrowserToolbarMiddleware.kt').read_text()
assert 'background(Color.White).statusBarsPadding()' in (k/'home/HomeFragment.kt').read_text()
print('Proton VPN visibility, menu, white header and private-mode shortcut policy passed')
