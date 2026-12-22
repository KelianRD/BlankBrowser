#!/bin/bash
set -eo pipefail
cd "$(dirname "$0")"
source ./activate
root=/workspace/android/firefox-162.0/obj-android/gradle/build/mobile/android
classes=intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes
stdlib=$(find "$GRADLE_USER_HOME/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib" -name 'kotlin-stdlib-2*.jar' | sort -V | tail -1)
java -ea -cp "$root/fenix/app/$classes:$root/android-components/components/lib/state/$classes:$stdlib" StripTest.java
