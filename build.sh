#!/bin/bash
set -eo pipefail
R=$(cd "$(dirname "$0")" && pwd)
cd /workspace/android
source activate
bash "$R/key.sh"
cd firefox-162.0
python3 "$R/apply.py" "$PWD"
gradle --offline --no-configuration-cache -I "$R/blank.gradle" fenix:assembleDebug
python3 "$R/test.py" "$PWD"
bash "$R/verify.sh"
cp obj-android/gradle/build/mobile/android/fenix/app/outputs/apk/debug/fenix-arm64-v8a-debug.apk /workspace/shared/downloads/BlankBrowser.apk
