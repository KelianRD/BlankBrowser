#!/bin/bash
set -eo pipefail
R=$(cd "$(dirname "$0")" && pwd)
cd /workspace/android
source "$R/activate"
test -f firefox.tar.xz || curl -fL https://archive.mozilla.org/pub/firefox/releases/162.0/source/firefox-162.0.source.tar.xz -o firefox.tar.xz
test -f target.maven.zip || curl -fL https://firefox-ci-tc.services.mozilla.com/api/queue/v1/task/I04qN2s-RIqJJKme3uTPtQ/artifacts/public/build/target.maven.zip -o target.maven.zip
sha256sum -c "$R/inputs.sha256"
test -d firefox-162.0 || tar xf firefox.tar.xz
cd firefox-162.0
cp "$R/mozconfig" .
cargo --config .cargo/config.toml.in build --frozen -j2 --target-dir ../host-tools -p toolchain-embedded-uniffi-bindgen -p toolchain-nimbus-fml
./mach configure
./mach build -j2
