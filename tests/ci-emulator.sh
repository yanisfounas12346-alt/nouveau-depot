#!/usr/bin/env bash
# Run only on a disposable hosted runner. Never change the launcher of a connected phone.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
export ANDROID_SERIAL=emulator-5554
image='system-images;android-35;google_apis;x86_64'
sdkmanager 'emulator' "$image"
sudo chgrp "$(id -gn)" /dev/kvm
sudo chmod g+rw /dev/kvm
avdmanager create avd --name baka35 --package "$image" --device pixel_6 <<<no
"$ANDROID_HOME/emulator/emulator" -avd baka35 -port 5554 -no-window -no-snapshot \
  -no-boot-anim -no-audio -gpu swiftshader -cores 2 -memory 3072 >emulator.log 2>&1 &
trap 'adb emu kill || true' EXIT
timeout 240 adb wait-for-device
timeout 240 bash -c 'until adb shell getprop sys.boot_completed | grep -q 1; do sleep 2; done'
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb shell settings put global "$setting" 0
done
adb shell input keyevent KEYCODE_MENU
resolve_home() {
  adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
    -c android.intent.category.HOME | tail -1 | tr -d '\r'
}
original=$(resolve_home)
[[ "$original" == */* && "$original" != android/* && "$original" != fr.baka.os/* ]]
gradle --no-daemon :app:connectedDebugAndroidTest
# Gradle removes the test installation. Check the actual archived APK and both HOME choices.
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell cmd package set-home-activity fr.baka.os/fr.mangavoice.app.BakaHomeActivity
adb shell input keyevent KEYCODE_HOME
sleep 3
[[ "$(resolve_home)" == fr.baka.os/* ]]
adb shell dumpsys activity activities | grep -E 'ResumedActivity.*fr.baka.os/|topResumedActivity.*fr.baka.os/'
adb exec-out screencap -p > home.png
adb shell cmd package set-home-activity "$original"
adb shell input keyevent KEYCODE_HOME
[[ "$(resolve_home)" == "$original" ]]
