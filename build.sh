#!/bin/bash
set -eo pipefail
R=$(cd "$(dirname "$0")" && pwd)
cd /workspace/android
source "$R/activate"
bash "$R/wireguard.sh"
bash "$R/key.sh"
cd firefox-162.0
python3 "$R/apply.py" "$PWD"
gradle -PbenchmarkTest --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process -Dorg.gradle.jvmargs="-Xmx4800m -Xms512m -XX:+UseG1GC -XX:ActiveProcessorCount=2" --offline --no-configuration-cache -I "$R/blank.gradle" fenix:assembleDebug
python3 "$R/test.py" "$PWD"
bash "$R/verify.sh"
cp obj-android/gradle/build/mobile/android/fenix/app/outputs/apk/debug/fenix-arm64-v8a-debug.apk /workspace/shared/downloads/BlankBrowser-11.apk
