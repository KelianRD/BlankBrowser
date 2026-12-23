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
