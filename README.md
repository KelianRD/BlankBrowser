# Blank Browser

Personal ARM64 Android browser based on Mozilla Fenix 162.0. The fork uses
GeckoView and a separate package, com.blank.browser. It retains Firefox's native
browser screens and adds Blank defaults for home, search, toolbar and tab groups.
It is an experimental developer build. Sync is unavailable.

## Pixel installation

Transfer BlankBrowser-11.apk to the phone. If you have Build 10, leave it installed
and accept the update prompt to keep your data. Open it in Files, allow installation
from that source when Android prompts, tap Install, then revoke the source
permission. Keep Play Protect enabled. To make it the default, open Settings →
Apps → Default apps → Browser app → Blank Browser. Existing Firefox data stays
separate. Keep the original app installed for future signed updates.

Read [test coverage](TESTING.md), [implementation checklist](ROADMAP.md)
and [build notes](BUILD.md). The repository stores the source changes as an
overlay on pinned Firefox sources. The personal APK and private signing
material are excluded from this public repository.

## Websites on Android and in Blank

Long-press an empty space on the Android home screen, choose **Widgets →
Blank Browser → Website**, and place the 1×1 widget. Enter a web address
or choose one of your pinned sites. Tap **Save widget**. Each tap opens
the saved URL directly in a new tab, even if it is already open. The
browser's private external link setting applies. Add another widget for
each additional site. Launchers that support widget reconfiguration can
change the address later.

In a normal tab choose **⋮ → Pin to Blank home** or use **+ Pin site**
on the Blank homepage. Tap a square to visit it. Long-press to edit its name
or address, or to unpin it. Pins are separate from recent searches and
Android widgets. Removing a pin keeps browsing history and existing widgets.

Only HTTP and HTTPS addresses are accepted. Bare domains use HTTPS. Blank
looks for icons known to the browser and common favicon locations on the
site. If no usable icon is available, the Blank mark appears. A normal
visit can reveal a custom site icon that was unavailable during setup.
The launcher can display the widget and website name outside the browser.

## Build 9

The three-dot menu opens in the upper corner over the current page. Tap outside
it or use Back to dismiss it. The group strip shows a close button on the active
tab. Tap another circle to move the button to that tab.

### Switching modes

Swipe right on normal home to resume incognito, or left for History. On
private home swipe **left** to return to normal browsing. Swiping right
on private home does nothing. Search and web pages keep their own touch
controls. Search uses grey in both themes.

Use **⋮ → Switch to incognito** or **Switch to normal** on a website.
Switching resumes the most recently used open tab in the other mode.
If it has no tabs, Blank opens its first home tab. The new tab command
in the current mode still creates a tab.

### Private groups

Long-press a web link while browsing in incognito, then tap **Open link
in private tab group**. The page stays selected and the link opens in a
background private tab. Both appear in the bottom strip. If the current
tab belongs to a private group, the link joins it. Otherwise Blank
creates a group with both tabs. Tap the new circle to switch to the link.

On a private tab open **⋮ → Private tab groups**, enter a name and tap
**Create group**. Use **+** on the group strip to add a private tab.
Use the same menu on another private tab to add it to an existing group.
Use the expand arrow to rename the group, move or remove the current tab,
open another group or ungroup the tabs. Ungrouping keeps the tabs open.
In the unlocked private tab tray, tap a group name to filter the list.

Private groups stay in memory while switching modes. Closing the final
member removes that group. Closing all private tabs or ending the app
process clears the private groups. Normal groups remain separate.

### Home

Below pinned sites, tap a recent-search square to repeat one of your four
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

## Floating AI Hub

Tap the Blank logo in the lower right on a tab. Drag it to reposition it,
or long-press it to hide it on that tab. Use **Settings → AI Hub** to
restore it, disable it globally or configure a provider. The default works
locally for passage search, source excerpts, supported browser commands
and Gecko page translation. Generative chat, rewriting, cross-language
summaries and selected-text translation need a configured provider.
See [AI Hub setup and privacy](AI-HUB.md) for the controls and limits.
