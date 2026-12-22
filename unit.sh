#!/bin/bash
set -eo pipefail
R=$(cd "$(dirname "$0")" && pwd)
cd /workspace/android
source "$R/activate"
cd firefox-162.0
gradle --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process -Dorg.gradle.jvmargs="-Xmx5500m -Xms512m -XX:+UseG1GC -XX:ActiveProcessorCount=2" --no-configuration-cache -I "$R/blank.gradle" fenix:testDebugUnitTest --tests "org.mozilla.fenix.tabgroups.strip.redux.*"
