# Blank Browser

Personal ARM64 Android browser based on Mozilla Fenix 162.0. The fork uses
GeckoView and a separate package, com.blank.browser. It retains Firefox's native
browser screens and adds Blank defaults for home, search, toolbar and tab groups.
It is an experimental developer build. Sync is unavailable.

## Pixel installation

Transfer BlankBrowser-2.apk to the phone. Open it in Files, allow installation
from that source when Android prompts, tap Install, then revoke the source
permission. Keep Play Protect enabled. To make it the default, open Settings →
Apps → Default apps → Browser app → Blank Browser. Existing Firefox data stays
separate. Keep the original app installed for future signed updates.

Read [test coverage](TESTING.md), [implementation checklist](ROADMAP.md)
and [build notes](BUILD.md). The repository stores the source changes as an
overlay on pinned Firefox sources. The personal APK and private signing
material are excluded from this public repository.
