"""Static regression checks for the applied Blank defaults and Android manifest."""
from pathlib import Path
import xml.etree.ElementTree as ET
import re,sys
root=Path(sys.argv[1])
k=root/'mobile/android/fenix/app/src/main/java/org/mozilla/fenix'
settings=(k/'utils/Settings.kt').read_text()
for expected,names in [
 ('true','tabGroupsEnabled tabGroupsStripEnabled tabGroupsDragAndDropEnabled tabGroupsLiveReorderEnabled showTabGroupsInMenu enableHomepageAsNewTab gridTabView enableHomepageSearchBar isDynamicToolbarEnabled isSwipeToolbarToSwitchTabsEnabled isPullToRefreshEnabledInBrowser'),
 ('false','isTelemetryEnabled showContileFeature showPocketSponsoredStories showSponsoredSuggestions showPocketRecommendationsFeature shouldUseBottomToolbar shouldUseExpandedToolbar')]:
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
