# Build and update

The reference workspace uses /workspace/android and a sibling BlankBrowser checkout.
The pinned 162.0 source archive reports mozilla-release revision
5edea51bc9616b29e820e8c724a5b003c1db90c1. The prebuilt Gecko artifact is from
[Mozilla ARM64 opt](https://firefox-ci-tc.services.mozilla.com/tasks/I04qN2s-RIqJJKme3uTPtQ)
with Git revision e9163f3c06f1eb6c3957737c187d681367db06be.
Keep both inputs with inputs.sha256. These are separate builds from the same
release line. Check compatibility again when updating.

Use the supplied Linux toolchain layout in activate with JDK 25.0.5.1, Gradle
9.9.1, AGP 9.5.1, SDK and build tools 37, Rust 1.100, Python 3 and Mozilla's
Android build prerequisites. The Firefox archive contains dependency catalogs.
bootstrap.sh documents artifact-mode staging for a provisioned builder. It
requires network access and cached or available Mozilla CI artifacts. A clean
bootstrap has not been tested. On the staged builder run `bash build.sh`.
Use online Gradle resolution by removing --offline for an empty cache.
Only distribute the verified ARM64 output. The other splits lack this engine.

The debug source set provides an unminified developer channel with release
LeakCanary stub, debugging off, separate signing and no release lint gate.
Run lint separately with Google Maven available. Review debug-only resources,
logging and developer controls before production distribution.

## Signing
key.sh creates a random password and RSA PKCS12 under the activated HOME in
.blank with owner-only permissions. Both files are required for updates. Back up
the directory in a private secret store before retiring the workspace. Do not
put it in Git, CI artifacts or downloads. Loss of the key prevents in-place updates.
Use the same application ID, increase versionCode and check the signing certificate
against the first build before releasing. If the key is missing on an update
builder, restore it before running build.sh.

The original certificate digest is pinned in certificate.sha256. key.sh refuses
to create a replacement while that pin exists. An independent developer making
a separate app can remove the pin in a separate checkout, generate a fresh
identity with key.sh, and pin the SHA-256 digest of the new certificate (lowercase
hex, no colons). Such a build cannot update the personal APK.

The downloadable source bundle contains the original archive, engine artifact,
overlay.zip (this repository) and BlankBrowser-Fenix.zip (the applied app sources).
Extract the two pinned inputs under /workspace/android and the overlay into
/workspace/BlankBrowser. The bootstrap process uses the original archive and
apply.py. The app snapshot is provided for review.

## Build 4 engine pairing
The Java frontend remains the Fenix 162.0 overlay. The engine is GeckoView
162.0.2 (20261218144139). apply.py extracts classes.jar from the same
SHA-256-pinned ARM64 AAR used for native code and omni.ja. The Gradle hook
checks class-set equality and supplies those classes at the GeckoView Java
compile output before DEX generation. verify.sh compares all runtime class
files and checks build markers inside the APK. Review the class count and
markers when rebasing. This pin does not imply official Firefox distribution.

## Build 11 checks

The base overlay calls interface.py to apply the Fenix and Android Components
changes and install the playback assets. The signed output is copied to
`/workspace/shared/downloads/BlankBrowser-11.apk` after verification.
Use `bash unit.sh` for the selected Fenix JVM tests, `bash unit.sh media`
for the Android Components media tests and `node playback-test.cjs` for
simulated page visibility changes. Stop the assembly Gradle daemon with
`gradle --stop` in the activated environment before switching to tests on
a memory-constrained builder.

The build pulls the Apache-2.0 WireGuard Android tunnel 1.0.20260102 AAR
from Maven Central using wireguard.sh and checks its SHA-256 before use.
The environment also needs Chromium and Playwright for
`node protection-test.cjs`. Set CHROMIUM to the browser executable if
it is outside /usr/bin. The test uses a local fixture with intercepted
requests. The actual add-on installation uses the device's network and
normal Gecko permission handling.

The Hub uses existing Compose, Android Components and GeckoView APIs. The
overlay in interface.py copies the hub Kotlin files under org.mozilla.fenix.hub
and the built-in content script under assets/extensions/blank-hub. No new
SDK, cloud account or API credential is required to build. Use
`node hub-test.cjs` to exercise the content script with a local Chromium
fixture. The Fenix test selection in unit.sh includes HubTest. For full lint
use the same Gradle environment with `fenix:lintDebug` and the lint tooling
for the pinned Android Gradle plugin.

After assembling, use the activated environment and run
`python3 hub-transport-test.py`. It loads the compiled client and cached
JVM dependencies. The fixture uses an ephemeral TLS certificate for a
loopback server and a test-only trust store. It needs no provider account.

Build 11 uses the upstream `-PbenchmarkTest` switch for ARM64-only split
generation. The requested task remains `fenix:assembleDebug` with the
existing application ID and signing configuration. Widget and pin sources
and resources are staged from sites/ by interface.py. The widget uses
Android RemoteViews and the existing Gecko/Fenix tab and favicon services.
