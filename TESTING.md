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
