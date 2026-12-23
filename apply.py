"""Apply the Blank overlay to a fresh Firefox 162.0 tree."""
from pathlib import Path
import re,sys,shutil
root=Path(sys.argv[1])
assert '5edea51bc9616b29e820e8c724a5b003c1db90c1' in (root/'sourcestamp.txt').read_text()
src=root/'mobile/android/fenix/app/src'
k=src/'main/java/org/mozilla/fenix'
debug=src/'debug'
leak='java/org/mozilla/fenix/LeakCanarySetup.kt'
shutil.copy(src/'release'/leak,debug/leak)
res=debug/'res'
(res/'values/blank.xml').write_text('<resources><string name="app_name" translatable="false">Blank Browser</string></resources>\n')
def edit(path,old,new):
    s=path.read_text()
    if old in s: path.write_text(s.replace(old,new))
    else: assert new in s,path
edit(res/'values/colors.xml','#9C7AC5','#17191D')
(res/'drawable/ic_launcher_foreground.xml').write_text("""<vector xmlns:android="http://schemas.android.com/apk/res/android"
 android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
 <path android:strokeColor="#FFFFFFFF" android:strokeWidth="6" android:strokeLineCap="round"
 android:pathData="M71,37 A24,24 0,1 0,71 71 L71,54 L54,54"/>
</vector>""".replace('L71,54 L54,54','M71,37 L71,71'))
for path in (res/'mipmap-anydpi').glob('*.xml'):
    if 'monochrome' not in path.read_text():
        edit(path,'</adaptive-icon>','    <monochrome android:drawable="@drawable/ic_launcher_foreground"/>\n</adaptive-icon>')
p=k/'utils/Settings.kt'
s=p.read_text()
for value,names in [
 ('true','tabGroupsEnabled tabGroupsDragAndDropEnabled tabGroupsLiveReorderEnabled tabGroupsStripEnabled showTabGroupsInMenu hideCollectionsUi enableHomepageAsNewTab enableHomepageSearchBar suppressSponsoredTopSitesEnabled'),
 ('false','showTopSitesFeature shouldUseBottomToolbar shouldUseExpandedToolbar isTelemetryEnabled showRecentTabsFeature showPrivacyReportFeature showContileFeature showHomepageWeatherWidget enableHomepageWrexhamWidget enableHomepageTrendingRecentSearch continuousOnboardingFeatureEnabled showPocketRecommendationsFeature showPocketSponsoredStories showSponsoredSuggestions'),
 ('ShortcutType.HOMEPAGE.value','toolbarSimpleShortcutKey')]:
    for name in names.split():
        i=re.search(r' (?:var|val) '+name+r'[: ]',s).start()
        j=s.index('\n        )',i)
        block,n=re.subn(r'(default(?:Value)? = )(.*),',lambda m:m[1]+('{ '+value+' }' if '{' in m[2] else value)+',',s[i:j],count=1)
        assert n,name
        s=s[:i]+block+s[j:]
s=re.sub(r'default = \{\n                FxNimbus.features.setupChecklist.*?\n            \},','default = { false },',s,flags=re.S)
s=s.replace('onboardingFeatureEnabled = FeatureFlags.onboardingFeatureEnabled','onboardingFeatureEnabled = false')
p.write_text(s)
edit(k/'components/FxaServer.kt','"a2270f727f45f648"','"blank-unregistered"')
p=k/'components/accounts/EntrypointTrackingAuthFeature.kt'
s=p.read_text()
s=re.sub(r'        settings.lastAuthFlowEntrypoint = .*\n        feature.begin.*','        android.widget.Toast.makeText(context, "Sync is unavailable in Blank Browser", android.widget.Toast.LENGTH_LONG).show()',s)
p.write_text(s)
p=k/'home/ui/WordmarkAndLogo.kt'
s=p.read_text().split('@Composable\ninternal fun Logo()')[0]
p.write_text(s+'''@Composable
internal fun Logo() {
    androidx.compose.foundation.layout.Spacer(Modifier.height(LOGO_HEIGHT))
}

@Composable
internal fun Wordmark(color: Color?) {
    androidx.compose.foundation.text.BasicText(
        text = "Blank",
        style = androidx.compose.ui.text.TextStyle(
            color = color ?: if (androidx.compose.foundation.isSystemInDarkTheme()) Color.White else Color.Black,
            fontSize = 34.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            letterSpacing = (-1).sp,
        ),
        modifier = Modifier.semantics { testTag = HOMEPAGE_WORDMARK_TEXT },
    )
}
'''.replace('34.sp','34.sp'))
if 'import androidx.compose.ui.unit.sp' not in p.read_text():
    edit(p,'import androidx.compose.ui.unit.dp','import androidx.compose.ui.unit.dp\nimport androidx.compose.ui.unit.sp')
edit(k/'components/search/SearchMigration.kt','defaultSearchEngineName = context.components.settings.defaultSearchEngineName,','defaultSearchEngineName = context.components.settings.defaultSearchEngineName.ifBlank { "Google" },')
p=k/'home/topsites/FenixDefaultTopSitesProvider.kt'
s=p.read_text()
i=s.index('    override suspend fun getDefaultTopSites()')
j=s.index('    private suspend fun topSitesList(',i)
p.write_text(s[:i]+'    override suspend fun getDefaultTopSites(): List<TopSite.Default> = emptyList()\n\n'+s[j:])
edit(k/'FenixApplication.kt','logsDebug = Config.channel.isDebug','logsDebug = false')

# Use same neutral glyph on Android's starting window and launcher.
shutil.copy(res/'drawable/ic_launcher_foreground.xml',res/'drawable/ic_splash_logo.xml')
edit(src/'main/res/values/styles.xml',
     'name="windowSplashScreenBackground">@color/fx_mobile_splashscreen_background',
     'name="windowSplashScreenBackground">@color/ic_launcher_background')
edit(src/'main/res/values/styles.xml',
     'name="windowSplashScreenAnimationDuration">12000',
     'name="windowSplashScreenAnimationDuration">0')
# Follow the app's actual debuggability for developer-only StrictMode enforcement.
edit(k/'components/Components.kt','StrictModeManager(\n            Config.channel.isDebug,',
     'StrictModeManager(\n            org.mozilla.fenix.BuildConfig.DEBUG,')
# Keep Gecko's packaged JS and startup data paired with its native libraries.
import zipfile,io,hashlib
artifact=(root.parent/'target.maven.zip').read_bytes()
assert hashlib.sha256(artifact).hexdigest()==Path(__file__).with_name('inputs.sha256').read_text().splitlines()[1].split()[0]
with zipfile.ZipFile(io.BytesIO(artifact)) as outer:
    with zipfile.ZipFile(io.BytesIO(outer.read('geckoview-arm64-v8a-162.0.20261218144139.aar'))) as engine:
        (debug/'assets').mkdir(exist_ok=True)
        (debug/'assets/omni.ja').write_bytes(engine.read('assets/omni.ja'))
# Check the actual Blank default in the upstream startup metrics test.
edit(src/'test/java/org/mozilla/fenix/FenixApplicationTest.kt',
     'assertEquals(true, Preferences.showSponsorSuggestionsEnabled.testGetValue())',
     'assertEquals(false, Preferences.showSponsorSuggestionsEnabled.testGetValue())')

# A separate process can show the last startup even when the browser process is gone.
shutil.copy(Path(__file__).with_name('StartupReport.java'), k/'StartupReport.java')
# Normalize already-patched trees as well as clean sources. The setup calls
# remain inside the replacement, so a plain substring edit would nest handlers.
p=k/'FenixApplication.kt'
setup='            setupEarlyMain()\n            setupPostMegazord()'
install_line='            StartupReport.install(this)\n'
mark_line='\n            StartupReport.mark(this, "Engine setup returned")'
s=p.read_text().replace(install_line,'').replace(mark_line,'')
assert s.count(setup)==1
p.write_text(s.replace(setup,install_line+setup+mark_line))
p=k/'HomeActivity.kt'
if 'StartupReport.mark(' not in p.read_text():
    for method,stage in [('onResume','Resumed'),('onStop','Stopped'),('onDestroy','Destroyed')]:
        line='        super.'+method+'()'
        edit(p,line,line+'\n        StartupReport.mark(this, "'+stage+' finishing=$isFinishing")')
    edit(p,'if (shouldAddToRecentsScreen(intent)) {',
         'if (intent?.action != Intent.ACTION_MAIN && shouldAddToRecentsScreen(intent)) {')
p=debug/'AndroidManifest.xml'
if 'StartupReport' not in p.read_text():
    edit(p,'    </application>','''        <activity android:name="org.mozilla.fenix.StartupReport"
            android:theme="@android:style/Theme.Material.NoActionBar"
            android:process=":startup_report" android:taskAffinity="com.blank.browser.report"
            android:excludeFromRecents="true" android:exported="true" />
    </application>''')
edit(res/'values/blank.xml','</resources>','<string name="blank_report" translatable="false">Startup report</string></resources>')
p=res/'xml/shortcuts.xml'
if 'blank_report' not in p.read_text():
    edit(p,'org.mozilla.fenix.debug','com.blank.browser')
    edit(p,'    <shortcut\n        android:shortcutId="password_manager"', '''    <shortcut android:shortcutId="blank_report" android:shortcutShortLabel="@string/blank_report"
        android:icon="@mipmap/ic_launcher">
        <intent android:action="android.intent.action.VIEW" android:targetPackage="com.blank.browser"
            android:targetClass="org.mozilla.fenix.StartupReport" />
    </shortcut>
    <shortcut
        android:shortcutId="password_manager"''')
shutil.copy(Path(__file__).with_name('StartupReportTest.kt'), src/'test/java/org/mozilla/fenix/StartupReportTest.kt')

# Use Mozilla's paired bytecode as well as native libraries and omni.ja.
with zipfile.ZipFile(io.BytesIO(artifact)) as outer:
    with zipfile.ZipFile(io.BytesIO(outer.read(outer.namelist()[0]))) as engine:
        (root.parent/'blank-geckoview.jar').write_bytes(engine.read('classes.jar'))
provider=k/'gecko/GeckoProvider.kt'
edit(provider,'.crashHandler(CrashHandlerService::class.java)', '''.crashHandler(null)
                .extras(android.os.Bundle().apply {
                    putString("env0", "MOZ_DISABLE_SIG_HANDLER=1")
                    putString("env1", "MOZ_CRASHREPORTER_DISABLE=1")
                })''')
edit(provider,'.debugLogging(Config.channel.isDebug || context.components.settings.enableGeckoLogs)',
     '.debugLogging(context.components.settings.enableGeckoLogs)')
shutil.copy(Path(__file__).with_name('NativeReport.java'), k/'NativeReport.java')

from interface import install
install(root)
