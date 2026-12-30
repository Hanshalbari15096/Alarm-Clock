#!/usr/bin/env bash
# Runs every check that does not need a JDK, Android SDK or Gradle.
set -euo pipefail
cd "$(dirname "$0")"

echo "== 1/3  project structure, resources, packages, imports =="
python3 android/tools/verify_project.py

echo
echo "== 2/3  engine decision vectors (weights read from SpamEngine.kt) =="
python3 android/tools/engine_model.py

echo
echo "== 3/3  prototype parity with the Kotlin engine =="
python3 android/tools/check_prototype.py

echo
echo "Everything that can be checked without an Android toolchain passed."
echo "Next on a machine with the SDK:  cd android && gradle wrapper && ./gradlew :app:testDebugUnitTest assembleDebug"
