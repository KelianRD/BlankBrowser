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
