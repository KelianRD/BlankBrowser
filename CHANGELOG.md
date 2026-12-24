# Build 1

* Applied independent package identity and signing to ARM64 Fenix 162.
* Added Blank monochrome launcher and Compose wordmark, home shortcut,
  top address bar, homepage search and a Google first-run preference.
* Enabled Fenix tab groups, strip, drag/drop, reorder and menu controls.
* Disabled account sign-in, default sponsored surfaces, telemetry defaults,
  stock site backfill and debug log sink output.

# Build 2 (1.0.2)

* Use the Blank launcher glyph on a dark launch background with no splash animation.
* Gate Fenix's developer-only StrictMode enforcement on the actual debug flag.
* Package Gecko's omni.ja from the same pinned ARM64 AAR as its native code.
* Keep the signing identity and increment Android versionCode for in-place updates.

# Build 3 (1.0.3)

- Guard the Recents-only background path on launcher starts.
- Use the top address bar for homepage search by default.
- Repair the package targets of launcher shortcuts and add Startup report.
- Keep short local startup markers and exception frame names in private app storage.

# Build 4 (1.0.4)

- Pair the GeckoView Java classes with the 162.0.2 native engine and resources.
- Use Android native crash diagnostics instead of Gecko's signal handling
  and disable automatic developer-channel engine debug logs.
- Read signal code and up to ten library-relative frames from the newest main
  process native crash when Android provides a tombstone. No trace uploads.

# Build 5 (1.0.5)

- Open the three-dot menu as a rounded popup over the page. Keep page controls
  visible while the list scrolls.
- Show a close button only on the focused grouped tab. Open a fresh home tab
  when closing the last normal tab from the strip.
- Simplify the normal home page to the Blank logo, search and up to five
  distinct recent searches. Keep history off the private home page.
- Keep Android media sessions and add a bundled YouTube playback helper
  adapted from Mozilla webcompat intervention 2060611.
- Keep Build 4's engine and signing identity.

# Build 6 (1.0.6)

- Use a white status area and toolbar on the normal home page. Remove the
  private mode shortcut there and keep the return control in private mode.
- Show up to four square recent-search tiles. Tap a tile to repeat its query.
- Swipe right on the normal home page to open a private tab. Swipe left for
  History. Ignore short drags and vertical scrolling.
- Open the installed Proton VPN client from the three-dot menu. Declare only
  that package for this shortcut. Show a message if the client is unavailable.

# Build 7 (1.0.7)

- Swipe right on private home to return to normal browsing. Use grey search
  surfaces in dark and light mode.
- Add a built-in blocker for unsolicited script popups, request local media
  playback and hide common Cast buttons. Start uBlock Origin installation
  via Mozilla's signed add-on flow.
- Replace the external Proton VPN launcher with a native panel for importing,
  selecting and connecting WireGuard profiles. Scope routes to Blank, use
  Android Keystore for local encryption and display handshake-based status.

# Build 8 (1.0.8)

- Resume the last active tab on mode switches. Create a first home tab
  only when the destination mode is empty.
- Change the gesture on private home to swipe left for normal browsing.
  The right swipe on private home has no action.
- Add private-only groups with in-memory membership, private favicons,
  a group strip, an editor, and filters in the unlocked private tray.
  Discard an empty group when its last member closes.
- Install the startup diagnostic handler once even after repeated builds.

# Build 9 (1.0.9)

- Add **Open link in private tab group** directly below **Open link in
  private tab** in both versions of the long-press link menu. Keep the
  source tab selected. Group it with the linked page or append the new
  private tab to its existing group. Use the link target on linked images.

# Build 10 (1.0.10)

* Add the Blank logo bubble and four native tools to the homepage and web tabs.
* Add opt-in streaming providers, Android Keystore encryption, per-tab history
  controls, evidence review and private-mode restrictions.
* Read websites, selections and supported text PDFs. Add local excerpts,
  on-device Gecko page translation, optional AI analysis and translation.
* Add a local command planner with separate permissions and approval on each
  step. There is no model-driven script execution or automated submission.

# Build 11 (1.0.11)

* Add an Android 1×1 Website widget. Configure each one independently with
  a web address or a pinned site. Each tap opens a fresh tab.
* Add a square pinned-site grid above recent searches, direct pin and unpin
  actions in the regular page menu and long-press editing on the homepage.
* Use Blank artwork when an icon is missing or the browser would generate
  a letter avatar. Keep history when removing a pin.
* Keep the existing Hub, playback and protection registration stable across
  repeated applications of the build overlay.
