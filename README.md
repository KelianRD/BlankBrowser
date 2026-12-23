# Blank Browser

Personal ARM64 Android browser based on Mozilla Fenix 162.0. The fork uses
GeckoView and a separate package, com.blank.browser. It retains Firefox's native
browser screens and adds Blank defaults for home, search, toolbar and tab groups.
It is an experimental developer build. Sync is unavailable.

## Pixel installation

Transfer BlankBrowser-7.apk to the phone. If you have Build 6, leave it installed
and accept the update prompt to keep your data. Open it in Files, allow installation
from that source when Android prompts, tap Install, then revoke the source
permission. Keep Play Protect enabled. To make it the default, open Settings →
Apps → Default apps → Browser app → Blank Browser. Existing Firefox data stays
separate. Keep the original app installed for future signed updates.

Read [test coverage](TESTING.md), [implementation checklist](ROADMAP.md)
and [build notes](BUILD.md). The repository stores the source changes as an
overlay on pinned Firefox sources. The personal APK and private signing
material are excluded from this public repository.

## Build 7

The three-dot menu opens in the upper corner over the current page. Tap outside
it or use Back to dismiss it. The group strip shows a close button on the active
tab. Tap another circle to move the button to that tab.

The normal home page has a white header with dark controls. Swipe right across
the home page to open a private tab or left to see History. Swipe right again on the
private home page to return to normal browsing. These gestures are inactive
while searching. Search uses a neutral grey background in both themes.

Below the Blank mark and search bar, tap a square to repeat one of your four
most recent distinct searches from the last 30 days. Google is the initial preference where available.
Your selected engine and history suggestion preferences still apply. The private
home page keeps its own controls and never displays this list.

### Browser VPN

Open **⋮ → Proton VPN** and select **Get a profile from Proton**. Sign in
on Proton's official website. Follow [Proton's WireGuard instructions](https://protonvpn.com/support/wireguard-configurations)
to download a full-route Android profile. Return to the panel, tap **Import
.conf file**, select it, then tap **Connect** and approve Android's prompt.
Each profile represents a server. Disconnect before switching or removing
profiles. Use the panel or the ongoing notification to disconnect.

Only import configurations you obtained directly from Proton. The panel
accepts WireGuard profiles and cannot verify who operates the named server.
The file contains a private key. Keep it off shared drives, never send it in
a chat and remove the downloaded copy after import. Blank encrypts profiles
using an Android Keystore key. Local profile names are stored as plain text.

This is an independent WireGuard client for Blank's traffic. Android can
replace another VPN, leaving other apps outside the tunnel. There is no
kill switch. A recent handshake indicates contact with the configured server.
Verify your public IP and DNS before relying on the connection. Proton's
native account manager, Smart Protocol and automatic server list are absent.

### Web protections

The first online launch starts uBlock Origin installation from Mozilla
Add-ons. Review the browser's permission prompt. You can manage the add-on
and its private-mode access under Extensions. After a declined installation
or removal, use Extensions if you want to install it again.

A separate bundled extension blocks unsolicited script windows and hides
common web player Cast controls. Websites can implement their own controls.
Android's system output picker remains available.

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
