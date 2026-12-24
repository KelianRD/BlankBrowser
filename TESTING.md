# Verification report

## Source and merged manifest

The Python regression checks cover 18 browser defaults, the sign-in guard,
application ID, backup flag, debugging flag and HTTP/HTTPS browser filters.
The Gradle variant uses a debug source set with debugging disabled. Android
resource linking warned about translations without default values. The offline
cache lacked lint-gradle 32.5.1, so release lint is disabled for this build.

## Device validation pending

There was no device attached to adb, no AVD or system image, and no /dev/kvm.
The packaged native engine is ARM64 only. No UI, instrumentation, network,
battery, memory, or runtime security tests have been completed. Do not rely
on this build for sensitive credentials before testing.

1. Install on Pixel, cold start and follow web links from another app. Check
   first search, history/bookmark suggestions, alternate engines and themes.
2. Install uBlock Origin from AMO, change settings, disable, enable, update and
   remove. Repeat with Video Background Play Fix. Test playing video, app
   switching, lock screen, Bluetooth controls and PiP. Website policy and DRM
   can prevent playback even with an extension.
3. Test generated dummy credentials, fill, authentication, edits and deletion.
   Check HTTPS-only warnings, invalid certificates, ETP, permission revocation,
   cookie clearing and private browsing isolation.
4. Drag tabs into groups, rename, recolor, move, reorder and undo close.
   Exercise strip scrolling and add/expand with keyboard, rotation and fullscreen.
   Force stop, restart, reboot and update. Check that normal groups survive
   and private content does not leak into restored state or recents.
5. Exercise downloads, file upload, notifications, reader, PDF, share, translation,
   desktop mode and find. Measure cold start, frame timing, TalkBack navigation,
   large fonts, memory pressure and sustained playback battery use.

## Build 1 APK checks

Gradle fenix:assembleDebug succeeded in 5m45s on the staged builder after
switching to in-process Kotlin compilation and a bounded heap. The initial
certificate parser expected a different Android build-tools label. After
correcting the parser, verify.sh passed against the signed Gradle output.

- File size 155,830,877 bytes. SHA-256
  `a9a754e0805840bdda7fcde45fdb9cd4c043ccd145e0bf93a64793ecebaed109`.
- Android package com.blank.browser, label Blank Browser, code 1, min SDK 26,
  target SDK 37. No application-debuggable flag reported by aapt.
- One APK v2 signer. Certificate matches certificate.sha256. A simulated missing
  signing key stopped key.sh without creating a replacement.
- ZIP CRC check, zipalign -P 16, ARM64 ELF headers and 16 KiB LOAD alignment
  passed for all 20 libraries. Includes libxul.so, libmegazord.so and omni.ja.
- DEX contained GeckoRuntime, WebExtensionController, FenixApplication,
  TabGroupsStrip and the disabled Sync message. Firefox's production client
  identifier was absent from the DEX scan. These are static checks only.

## JVM tests

After resolving missing test libraries online, all 25 tests under
org.mozilla.fenix.tabgroups.strip.redux passed with zero failures, errors
or skips. These include 13 middleware tests, 9 reducer tests and 3 telemetry
middleware tests. They do not measure telemetry traffic. Run bash unit.sh
on the provisioned builder. A separate bash strip-test.sh run passed seven
assertions on the compiled reducer including title, selection, immutability,
clearing and hidden state.

## Build 2 startup investigation

Build 1 closed on launch on the user's device. No connected ARM64 device or crash
trace was available to reproduce it. The debug channel previously enabled
StrictMode with a fatal thread policy despite a non-debuggable APK. The new
configuration follows BuildConfig.DEBUG. Build 1 also combined a locally
generated omni.ja with a different Gecko build's native libraries. Build 2
passes byte comparisons against the pinned AAR for both the engine resources
and all supplied native libraries. Neither change establishes the crash cause.

APK SHA-256 0559bb12e8b8cc471ae17dfb375f66ff44c946a370bf0f32ab46f70047a80357.
APK signature and certificate comparison with Build 1 passed. Package unchanged,
versionCode 2, versionName 1.0.2, 20 ARM64 libraries and 16 KB alignment verified.
The compiled splash vector and launcher foreground have identical SHA-256
digests. The compiled theme uses the launcher background and zero animation duration.

The initial JVM run exhausted host memory. With a smaller heap 90 of 91
tests passed. The remaining upstream metrics test expected sponsored suggestions
on by default. After changing that assertion to verify Blank's disabled default,
all 91 passed (12 application, 38 HomeActivity, 16 splash and 25 strip tests).
These simulated tests do not launch the native ARM64 browser on a Pixel.

## Build 3

The supplied recording shows the home UI at 3.3 seconds and a return to the
app drawer around 4.0 seconds. A process exit and activity backgrounding can
look identical. The normal launcher action now bypasses the Recents-only
background path. Its extra is normally sent by the private notification service,
so the video alone does not establish that this path ran. The optional center
search layout now defaults off. No phone-side confirmation is available.

Package version 3 (1.0.3), signing certificate continuity with Build 2, native
alignment, engine resource matching, manifest and static shortcut checks passed.
SHA-256 2c961a7cf43119c8332a824d8a72983ea8e53306d1046ac343d0b7451ac488ae.

All 93 selected JVM tests passed, including opening the separate report activity
in Robolectric and verifying that a synthetic exception is delegated, its message
excluded and the record replaced on the next launch. These tests do not establish
whether the device exit is fixed.

## Build 4

Build 3 reported REASON_EXIT_SELF with status 11 after onResume. Gecko's
toolkit/profile/nsProfileLock.cpp installs a SIGSEGV handler with a fallback
_exit(signo). The observed status is consistent with that code path, but it
does not identify the faulting instruction or establish a cause.

Build 4 aligns browser-engine Java, native and resource inputs. All 1281
runtime class files match the pinned GeckoView AAR. DEX markers, native
libraries, resource bytes, ZIP integrity, signature continuity with Build 3
and 16 KiB alignment passed. APK SHA-256
b12f10ef16b752f1f0ead241fbb1a7f0b97fe31a0ac105bcef21eb62d5ec2ee8.
No connected device, so native launch and Android tombstone availability
remain unverified. If it exits again, open Startup report before relaunch.

94 selected JVM tests passed, including a simulated Android native trace with
two threads, a private path and an abort message. Only the faulting thread's
library basename, relative offset and numeric signal data appeared.

## Build 5

The user confirmed that Build 4 stayed open. Build 5 retains the paired engine,
startup handling and signing certificate. No Android device was available to adb
and the builder had no KVM device. The device checks below remain open.

The final 1.0.5 APK has versionCode 5, package com.blank.browser and the
same signer as Build 4. File size is 158,735,560 bytes. SHA-256 is
`9c6e4b4f5e4669666fc1d8a656124f718163ea45d237de8f25dcf19ab865cb64`.
Verification passed for the APK signature, ZIP, 16 KiB alignment, 20 ARM64
libraries, engine resources, 1,281 paired runtime classes, launcher, manifest,
media foreground service, playback extension assets and DEX markers.

All 108 selected Fenix JVM tests passed across 11 suites with zero errors,
failures or skips. This includes Compose tests that verify one close button
across three tabs and click it after switching to the second tab. The callback
received only the second tab ID. Tests also checked navigation item order, tab
actions on both menus, search ordering, trimming, deduplication and the
five-item limit.

The media tests initially lacked offline dependencies. After resolving them
online, all 85 tests in MediaSessionFeatureTest and MediaSessionServiceDelegateTest
passed with zero errors, failures or skips. They exercise foreground service
startup, media notifications, audio focus, play/pause commands and cleanup.

The Node playback simulation checked the origin list, visibility handling for
playing, paused and ended media, returning to the foreground, closing PiP
and deferring to an existing Mozilla intervention. It uses a simulated document
and cannot verify Gecko content-script injection or actual sound.

### Pixel checks still needed

1. Update over Build 4. Check the home page in both themes and verify repeat
   search, clearing history and private-mode isolation.
2. Open the menu on home and on a website. Check outside dismissal, Back,
   pinned buttons, scrolling, landscape and larger fonts.
3. Switch between grouped tabs, close one with the ×, undo and close the last
   normal tab. Verify the fresh home tab and that other groups survive.
4. Play audio on a standard HTML media page and on YouTube. Minimize and lock
   the phone, then try pause and resume from the lock screen and Bluetooth.
   Verify that closing PiP stops playback. Sites may enforce their own limits.

## Build 6

The signed ARM64 APK is com.blank.browser 1.0.6, versionCode 6. The download
matches the verified output byte for byte and uses Build 5's certificate.
Size is 158,742,072 bytes. SHA-256 is
`03e00d3b8c8d286447f4179b5d32c15a8398b48148babe48f475a7efe17385c3`.
The signature, ZIP, 16 KiB alignment, 20 ARM64 libraries, engine resources,
1,281 paired runtime classes, launch markers, foreground playback assets and
Proton VPN package query passed verification. The Node playback simulation
also passed.

All 185 selected Fenix JVM tests passed across 13 suites with zero errors,
failures or skips. Compose tests measured the four square tiles, tapped each,
checked both swipe directions and rejected short and vertical drags. Toolbar
tests checked the normal header and the private return action. Robolectric
registered a simulated launcher activity for ch.protonvpn.android. Both menus
opened that activity with no URL or extras. The missing-package test recorded
no external activity. These tests do not establish an actual VPN connection.

No phone was connected to adb. On the Pixel, check the white status area and
icon contrast in light and dark themes. Check that the normal home page hides
the private shortcut, and the private home page retains its return control.
Try both swipe directions above the gesture navigation area and verify that
a horizontal drag on a website still belongs to the site. Check that tapping
Proton VPN in both menus brings the installed app to the foreground without
passing a page URL. Confirm the missing-app notice with the app disabled.

## Build 7

The signed com.blank.browser 1.0.7 ARM64 APK is 160,194,371 bytes.
Its SHA-256 is
`10b9ca5077787137a797ed0a8434de82a3cba3d36b3415515f8c69f5bd26168c`.
The download is byte-identical to the output of build.sh. Its signing
certificate matches the Build 6 APK and the pinned certificate. The ZIP,
16 KiB alignment, all 23 ARM64 libraries, 1,281 paired runtime classes,
Gecko resources, app defaults, merged VPN declarations, bundled playback
and protection assets, and startup markers passed verification.

All 191 selected Fenix JVM tests passed across 14 suites with zero errors,
failures or skips. Compose and Robolectric covered the private home swipe,
disabled gestures in search and both menu launch intents. Synthetic profile
tests checked browser-only routes, DNS, rejection of partial routes and
handshake freshness. Mocked add-on installation tests checked cancellation
and the decision to leave a removed extension uninstalled. These tests do
not contact Proton or Mozilla. Both Android Components media suites were
rerun and all 85 tests passed with no errors, failures or skips.

The Node playback simulation passed. The local Playwright Chromium fixture
passed for unsolicited windows, user-initiated sign-in, same-frame navigation,
dynamic video, embedded audio and common Cast controls including an open
shadow root. The fixture injects the scripts and records window.open calls.
It cannot verify installation in Android GeckoView or site-specific behavior.
No Android device was attached to adb.

### Pixel checks still needed

1. Update over Build 6. In both themes open a fresh private tab and swipe
   right to normal home. Check that the private tabs remain available and
   their searches never appear in normal history. Open search on both home
   pages and over a website. Check the grey background and text contrast.
2. On the first online launch review the uBlock Origin installation prompt.
   Check its status and private browsing permission under Extensions. After
   removing it, restart and verify that it stays removed.
3. On real Gecko pages check that unsolicited pop-ups are blocked, sign-in
   links work and Cast buttons disappear on embedded and full-screen players.
   Check background audio and Bluetooth. Android's system output picker and
   custom player controls may remain.
4. Use a test device without an existing VPN. Compare public IP and DNS from
   Blank and a second app before connecting. From both three-dot menus check
   the internal panel. Import your own full-route Proton WireGuard profile.
   Deny permission once, retry, then approve. Check that a recent handshake
   precedes Connected and only Blank changes IP. Check DNS and IPv6 routing,
   changing networks, airplane mode, server switching, Android VPN revocation,
   both disconnect controls and profile removal. Do not rely on the VPN
   until routing is confirmed. There is no kill switch.

## Build 8

The 225 selected Fenix JVM tests passed across 19 suites with no errors,
failures or skips. Tests exercised both swipe directions, search suppression,
home and website menu switches, reselecting a different tab, an empty mode,
unchanged tab counts and fallback after a tab closes. The tests used real
BrowserStore reducers and intercepted engine page loads.

Private group checks covered creating and moving groups in Compose, tray
filter actions, exclusive membership, group plus, last-member cleanup,
clearing all private tabs and withholding private IDs from the persistent
normal group repository. The tests did not exercise a live phone window.
Applying the overlay twice produced the same FenixApplication source with
one startup report installation. The final overlay matched the tested
versions of all 17 Kotlin files affected by this build.

The signed ARM64 APK is com.blank.browser 1.0.8, versionCode 8. The
download matches the build output byte for byte. It is 160,218,643 bytes
and its SHA-256 is
`65173643b5ba83c365df2b1bc151ad2744439ce2acd1963a28788cde6a77e7e5`.
The signing certificate matches Build 7. ZIP integrity, 16 KiB alignment,
23 native libraries, 1,281 paired GeckoView classes, engine assets, launch
markers, manifest and mode/group wiring checks passed. The playback script
simulation and Playwright protection fixtures also passed. No device was
attached to adb.

### Pixel checks still needed

1. Update over Build 7. Open two different sites in each mode. Choose an
   older tab, then use the three-dot menu to switch modes several times.
   Check the selected pages, their Back histories and the tab count.
2. On normal home swipe right into incognito. On private home swipe right
   and check that nothing changes, then swipe left to return to normal.
   Try again after closing all private tabs. The first entry into an empty
   mode should open a single home tab.
3. In incognito open Private tab groups on home and on a website. Create
   two groups, add a new tab with the strip plus, move a tab between groups,
   rename a group and filter the private tray. Verify the active close
   button, group selection and the All private tabs filter.
4. Switch to normal and check that private group names are absent from
   the strip, tab groups page and group picker. Ensure the private tray
   reveals no labels while locked. Return to incognito and check that
   both groups remain. Close all private tabs and verify that no private
   groups reappear. Check that normal groups survive these operations.

## Build 9

All 239 selected Fenix JVM tests across 21 suites passed with zero
failures, errors or skips. Five new tests checked both Android context
menu lists, private and normal visibility, a Google-style redirect URL,
two private strip circles with the original tab selected, adding a linked
image's destination to a named group, unrelated groups and stale menus.
They used the real browser reducer and intercepted engine loads. The
existing nine normal group context menu tests passed as well.

The com.blank.browser 1.0.9 ARM64 APK is 160,222,735 bytes and matches
the verified Gradle output. Its signing certificate matches Build 8.
SHA-256 is `31877b4e37359c30a42e11a774ecd445ee684a93a553c5400789bb6628b9dba6`.
APK signature, ZIP, 16 KiB alignment, 23 native libraries, 1,281 paired
GeckoView classes, engine assets and manifest checks passed. The private
link action ID is present in the DEX files and aapt2 confirmed the menu
label in the packaged resources. No device was attached to adb.

### Pixel checks still needed

1. Install over Build 8 and long-press a Google result in an ungrouped
   incognito tab. Check that **Open link in private tab group** appears
   between **Open link in private tab** and **Copy link**.
2. Tap it. The original page should stay selected and a second circle
   should appear in the bottom strip. Tap that circle to check the link.
3. Long-press another link in either member. Verify that a third tab
   joins the same group. Try a linked image and confirm its target opens.
4. Switch to normal browsing and check that the private group is absent.
   Verify the original normal grouping command. Return to incognito and
   close all private tabs. The private group should disappear.

## Build 10 (1.0.10)

The overlay applied twice to the staged Firefox tree. Gradle
`fenix:assembleDebug` succeeded in 4m57s on the incremental run. Kotlin
warnings are fatal here. The deprecated IME flag was replaced. Android DEX
conversion also uncovered two invalid compiler markers from labeled returns
in a Compose key block. Moving the checks out of that block fixed packaging.

The signed ARM64 APK contains 160,343,282 bytes. SHA-256
`59f42195f0dd7a47298b64203f0da33d365c79febdbdfb595c38538289404794`.
The app ID is com.blank.browser. Build 9 and 10 had identical signing
certificate SHA-256 digests. The source, manifest, APK signature, CRC,
16 KiB alignment, 23 ARM64 libraries, engine assets, 1,281 paired GeckoView
classes and packaged Hub script checks passed. There is no new runtime
dependency or credential in the APK.

- The Chromium fixture in hub-test.cjs passed with intercepted requests and
  a test native port. It checked article sections, filtering, selection, stale
  URLs, dynamic changes, an empty text input, refusal to overwrite, no submit,
  and refusal on password, payment and CAPTCHA pages.
- The compiled HubRequest client ran against a temporary HTTPS loopback
  fixture with synthetic text. It received streamed chunks, handled HTTP 429,
  blocked an HTTP 307 redirect and canceled before connecting. No real
  provider account, network credentials or user documents were used.
- Both existing Node suites passed for popup and Cast handling, dynamic
  media, shadow content, embedded players, background visibility, PiP,
  manual pause and end-of-playback behavior.
- All 85 media tests passed in the Android Components selection. The first
  Fenix run passed 249 of 251 tests. The two timeouts were in new reader
  tests. Robolectric required draining main-looper posts from background
  processing. After that test-only change all 12 Hub tests passed in isolation.
  The combined rerun then passed all 251 tests across 22 suites. Together
  with media, 336 JVM tests passed with no errors, failures or skips.
- Tests exercised actual Compose tap, drag, edge clamping, hide, restore,
  global disable, four panel layouts, minimize, expansion, retained draft,
  private-tab isolation, cleanup and reduced viewport sizes in light and
  dark Material themes. Reader tests used a fixture EngineSession. Translation
  tests checked BrowserStore action results, site opt-out and consent review.
  The agent test checked denied, paused and approved reads and local JSON.
- Android SDK command-line lint found no issues on the Hub Kotlin sources
  and compiled classes in a minimal API 26–37 harness. This is separate from
  Fenix-wide Gradle lint. JavaScript and Python syntax and Git whitespace
  checks passed.

- Full Gradle `fenix:lintDebug` completed with a 5,100 MB heap. The last
  run resumed after storage pressure, reusing 264 completed analysis outputs
  from the identical source tree. No rules or findings were suppressed for
  this change. Fenix sets abortOnError to false. The report lists four errors
  and 26 warnings, plus 24 existing baseline exclusions. The four errors
  are unused resources in the existing splash, wordmark and menu layouts
  (fx_mobile_splashscreen_background, wordmark_text_height,
  browser_menu_max_width and browser_menu_padding). No error points to the
  Hub. Its 16 warnings cover 13 Kotlin extension suggestions, two configuration
  size reads and one test assertion style. Future full lint runs need network
  access to re-fetch temporary lint dependencies and sufficient scratch space.

### Device and service checks remaining

There was no attached Android device or emulator. Resized layouts do not
replicate a physical keyboard, rotation, or live browser window. Before
relying on the build, verify the following on the Pixel.

1. Update over Build 9 and verify startup, home gestures, normal and private
   groups, native menus and playback. Open and dismiss the bubble over a
   website. Check taps through empty space, toolbar placement, the group
   strip, keyboard, portrait/landscape, fullscreen, fonts and TalkBack.
2. Drag to each edge, restart the app, switch tabs, long-press to hide and
   restore via settings. Minimize during a request, resume, stop, close
   the tab and verify that private history and drafts do not reappear.
3. Exercise real Gecko native messaging, selection, text PDFs, scanned and
   large PDFs, form safety, live navigation and translation downloads.
   Compare a translated dynamic page with Original and check forms.
4. Use a disposable provider key with nonsensitive data to verify Android
   Keystore, endpoint isolation, streaming, errors, offline recovery, deletion,
   memory, battery and request privacy. Do not send sensitive documents.

## Build 11 (1.0.11)

- The incremental Gradle ARM64 assembly completed in 5m38s. Package
  com.blank.browser has versionCode 11. The APK contains 160,379,702 bytes
  with SHA-256 `cca056d74c9037bb76d25557f077e06be41533f21295fca8b4bea9cf9c6f0845`.
  Build 10 and Build 11 have identical signing certificate digests.
- The packaged manifest and aapt2 XML tree confirm the separate Website
  widget, configuration activity, private tap handler, icon layout, 1×1 cell
  dimensions and no periodic updates. Native verification passed for all
  23 ARM64 libraries, 16 KiB alignment, paired engine assets and 1,281
  GeckoView classes. Compiled Core bytecode registers each built-in Blank
  extension once.
- The full selected Fenix run passed all 260 tests across 23 suites, with no
  skips, failures or errors. Two successive applications of the final overlay
  produced identical hashes for the changed Fenix screens, manifest, Core,
  widget files and site sources.
- All nine SiteTest cases passed under Robolectric. The tests covered saved
  widget records, separate tap intents, image fallback, address validation,
  real browser tab additions and URL load actions, native pin storage,
  home tiles, pin editing and exclusion of private tab menu actions. The
  engine boundary was intercepted for navigation. The initial assertion
  about tile size needed the Compose bounds edges instead of width and
  height properties. That correction was test-only.
- The Node fixtures for the Hub bridge, background playback and popup/Cast
  protections passed.

### Pixel checks remaining

No Android device or launcher was connected. Place two widgets with different
addresses, tap the first repeatedly with Blank already open, then try cold
launch and a device restart. Verify live favicons, site-specific icon discovery,
the fallback artwork, accessibility and widget removal or reconfiguration.
Check direct pinning and long-press editing in normal mode. Confirm that
pin changes do not affect existing Android widgets or the private homepage.
