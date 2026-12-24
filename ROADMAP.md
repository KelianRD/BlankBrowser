# Implementation checklist

Checked items describe source integration. See TESTING.md for actual test coverage.

- [x] Fenix, Kotlin, Compose, Android Components, GeckoView and Application Services.
- [x] Blank launcher, wordmark, top simple toolbar, home shortcut, center search,
      Google initial migration when available, configurable engines and theme controls.
- [x] Disable sponsored defaults, news, weather, setup checklist and stock shortcut backfill.
- [x] Enable upstream grid, group names and colors, drag/drop, live reorder, group menu,
      group favicon strip and homepage tabs. Retain native swipe, undo, dynamic toolbar,
      pull to refresh, private browsing and session storage.
- [x] Keep native WebExtensions, local logins, autofill, media session, PiP,
      permissions, tracking protection, HTTPS-only, data clearing, bookmarks, downloads,
      reader, translation, desktop mode, sharing, uploads, PDF and link handling.
- [ ] Verify all of the above on Android. Check group close/restore, long-press links,
      moving tabs, strip position, fullscreen and keyboard insets in particular.
- [x] Add an upper-corner menu with a fixed navigation row, an active-tab close
      button, a minimal normal home page and a YouTube background playback helper.
- [x] Add a white normal home header, square search tiles, right swipe for
      private browsing, left swipe for history and left swipe back to normal
      from private home. Resume the last used tab in each mode.
- [x] Add memory-only private groups, a private group editor, group strip
      and filters in the unlocked private tab tray.
- [x] Support long-pressing a web link to create or extend a private group
      without recording the tabs in normal group storage.
- [ ] Verify private lock, filters, switching and last-tab cleanup on Pixel.
- [x] Add neutral search surfaces, a bundled popup and Cast helper and
      first-launch installation of uBlock Origin through Mozilla Add-ons.
- [x] Replace the app launcher with an in-browser WireGuard profile panel
      for Proton VPN, encrypted local profile storage and a browser-only VPN.
- [ ] Native Proton sign-in, server inventory and Smart Protocol are absent.
- [ ] Verify device routing, IPv4/IPv6, DNS, handshakes, network changes,
      permission revocation, notification behavior and extension installation.
- [ ] Verify swipe thresholds and header contrast
      on the Pixel in both system themes.
- [ ] Verify menu placement, active-tab close and lock-screen playback on Pixel.
      Check Bluetooth pause/resume and the interaction with installed extensions.
- [ ] Finish the neutral palette. Audit remaining Firefox
      branding, promotional surfaces, debug controls, locale defaults and network traffic.
- [ ] Obtain independent Mozilla OAuth authorization and a registered redirect.
      Replace the disabled entry points and placeholder in components/FxaServer.kt,
      validate account pairing and Sync scopes, then test on isolated profiles.
      Never use Firefox's official credentials. No Sync support in this build.
- [ ] Run lint and broader upstream tests in CI, performance and security review,
      battery benchmarks and Pixel installation/update tests. No hosted runner enabled.
- [x] Add the draggable, per-tab AI Hub, four native overlays and settings.
- [x] Integrate the Gecko reader, text PDFs on Android 15+, reviewed provider
      streaming, step-by-step agent actions and Gecko page translation.
- [ ] Verify on the Pixel with an approved provider, large documents, IME,
      rotation, live pages, TalkBack and real translation language packs.
- [ ] Evaluate local OCR for scanned PDFs and local generative models against
      APK size, device support, privacy and resource use.
- [x] Add an Android website widget with independent URLs, icons and direct new tabs.
- [x] Add normal-mode homepage pins with site icons, editing and history-safe removal.
- [ ] Verify widget placement, reconfiguration, cold startup, launcher icon sizing,
      offline fallback and device restart on the Pixel.
