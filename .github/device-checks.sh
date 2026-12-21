#!/usr/bin/env bash
set -euo pipefail
folder=/sdcard/Android/data/dev.mean.app/files
mkdir -p previews
trap 'adb pull "$folder/" previews/last-device || true' ERR
./gradlew --no-daemon :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
adb pull "$folder/" previews/narrow

# Run the same packaged client at the reference width, with a fresh test database.
adb shell pm clear dev.mean.app
adb shell wm size 780x1760
adb shell wm density 320
adb shell am instrument -w -r -e class dev.mean.app.ClientTest dev.mean.app.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/mean-client.log
grep -Eq 'OK \([0-9]+ tests?\)' /tmp/mean-client.log
adb pull "$folder/" previews/phone
adb shell pm clear dev.mean.app
adb shell cmd uimode night yes
adb shell am instrument -w -r -e 'class' 'dev.mean.app.ClientTest#landingAndTabs' dev.mean.app.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/mean-dark.log
grep -Eq 'OK \(1 test\)' /tmp/mean-dark.log
adb pull "$folder/" previews/dark
