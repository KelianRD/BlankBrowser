# Blank Browser

Personal ARM64 Android browser based on Mozilla Fenix 162.0. The fork uses
GeckoView and a separate package, com.blank.browser. It retains Firefox's native
browser screens and adds Blank defaults for home, search, toolbar and tab groups.
It is an experimental developer build. Sync is unavailable.

## Pixel installation

Transfer BlankBrowser-6.apk to the phone. If you have Build 5, leave it installed
and accept the update prompt to keep your data. Open it in Files, allow installation
from that source when Android prompts, tap Install, then revoke the source
permission. Keep Play Protect enabled. To make it the default, open Settings →
Apps → Default apps → Browser app → Blank Browser. Existing Firefox data stays
separate. Keep the original app installed for future signed updates.

Read [test coverage](TESTING.md), [implementation checklist](ROADMAP.md)
and [build notes](BUILD.md). The repository stores the source changes as an
overlay on pinned Firefox sources. The personal APK and private signing
material are excluded from this public repository.

## Build 6

The three-dot menu opens in the upper corner over the current page. Tap outside
it or use Back to dismiss it. The group strip shows a close button on the active
tab. Tap another circle to move the button to that tab.

The normal home page has a white header with dark controls. Swipe right across
the home page to open a private tab or left to see History. Use the private
mode button on the private home page to return. Website gestures and toolbar
tab switching remain separate.

Below the Blank mark and search bar, tap a square to repeat one of your four
most recent distinct searches from the last 30 days. Google is the initial preference where available.
Your selected engine and history suggestion preferences still apply. The private
home page keeps its own controls and never displays this list.

Tap **Proton VPN** in the three-dot menu to open the installed Android app.
The shortcut sends no page or search data and leaves connection choices to
Proton VPN. If the app is unavailable, Blank shows an installation reminder.

For compatible sites, start playback before switching apps or locking the phone.
Use Android media controls to pause or resume. A bundled helper handles page
visibility during playback on YouTube mobile, desktop and Music. Sites can still
stop playback for account restrictions, DRM or inactivity. Closing a picture-in-
picture window is treated as stopping playback.

## If the home page disappears

Long-press the Blank Browser launcher icon and choose **Startup report** before
opening the browser again. The separate report process displays the last launch
markers and recent Android main-process exit codes on Android 11 or later. A
package update or manual force stop may also appear. The report does not send
anything. The next main-process start replaces the private startup record.
