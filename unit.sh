#!/bin/bash
set -eo pipefail
R=$(cd "$(dirname "$0")" && pwd)
cd /workspace/android
source "$R/activate"
bash "$R/wireguard.sh"
cd firefox-162.0
if [[ "${1:-}" = media ]]; then
    suite=(
        :components:feature-media:testDebugUnitTest
        --tests "mozilla.components.feature.media.MediaSessionFeatureTest"
        --tests "mozilla.components.feature.media.service.MediaSessionServiceDelegateTest"
    )
else
    suite=(
        fenix:testDebugUnitTest
        --tests "org.mozilla.fenix.tabgroups.strip.redux.*"
        --tests "org.mozilla.fenix.splashscreen.*"
        --tests "org.mozilla.fenix.FenixApplicationTest"
        --tests "org.mozilla.fenix.HomeActivityTest"
        --tests "org.mozilla.fenix.StartupReportTest"
        --tests "org.mozilla.fenix.BlankInterfaceTest"
        --tests "org.mozilla.fenix.BlankHomeTest"
        --tests "org.mozilla.fenix.BlankProtectionTest"
        --tests "org.mozilla.fenix.BlankTabsTest"
        --tests "org.mozilla.fenix.hub.HubTest"
        --tests "org.mozilla.fenix.sites.SiteTest"
        --tests "org.mozilla.fenix.browser.PrivateGroupLinkTest"
        --tests "org.mozilla.fenix.browser.TabGroupContextMenuCandidateTest"
        --tests "org.mozilla.fenix.browser.menu.NewTabMenuItemProviderTest"
        --tests "org.mozilla.fenix.browser.menu.NewPrivateTabMenuItemProviderTest"
        --tests "org.mozilla.fenix.home.privatebrowsing.DefaultPrivateBrowsingControllerTest"
        --tests "org.mozilla.fenix.tabgroups.middleware.TabGroupMiddlewareTest"
        --tests "org.mozilla.fenix.home.toolbar.BrowserToolbarMiddlewareTest"
        --tests "org.mozilla.fenix.tabgroups.strip.TabGroupsStripContentTest"
    )
fi
gradle -PbenchmarkTest --offline --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process -Dorg.gradle.jvmargs="-Xmx2700m -Xms512m -XX:+UseG1GC -XX:ActiveProcessorCount=2" --no-configuration-cache -I "$R/blank.gradle" "${suite[@]}"
