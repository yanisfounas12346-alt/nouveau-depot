#!/usr/bin/env bash
# Run only on a disposable hosted runner. Never change the launcher of a connected phone.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
export ANDROID_SERIAL=emulator-5554
image='system-images;android-35;google_apis;x86_64'
sdkmanager 'emulator' "$image"
sudo chgrp "$(id -gn)" /dev/kvm
sudo chmod g+rw /dev/kvm
# Recent command-line tools may default to an XDG path while the emulator uses ~/.android.
export ANDROID_EMULATOR_HOME="$RUNNER_TEMP/baka-android"
export ANDROID_AVD_HOME="$ANDROID_EMULATOR_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
avd="$ANDROID_AVD_HOME/baka35.avd"
ANDROID_USER_HOME="$ANDROID_EMULATOR_HOME" avdmanager create avd --name baka35 --package "$image" --device pixel_6 --path "$avd" <<<no
ls -la "$ANDROID_AVD_HOME"
test -s "$avd/config.ini"
if [[ ! -s "$ANDROID_AVD_HOME/baka35.ini" ]]; then
  printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-35\n' "$avd" > "$ANDROID_AVD_HOME/baka35.ini"
fi
emulator="$ANDROID_HOME/emulator/emulator"
"$emulator" -list-avds | grep -Fx baka35
adb start-server
"$emulator" -avd baka35 -port 5554 -no-window -no-snapshot \
  -no-boot-anim -no-audio -gpu swiftshader -cores 2 -memory 3072 >emulator.log 2>&1 &
pid=$!
trap 'if kill -0 "$pid" 2>/dev/null; then adb emu kill || true; fi' EXIT
deadline=$((SECONDS + 300))
until [[ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; do
  if ! kill -0 "$pid" 2>/dev/null || (( SECONDS > deadline )); then
    tail -100 emulator.log
    exit 1
  fi
  sleep 2
done
adb devices -l
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb shell settings put global "$setting" 0
done
adb shell input keyevent KEYCODE_MENU
resolve_home() {
  adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
    -c android.intent.category.HOME | tail -1 | tr -d '\r'
}
original=$(resolve_home)
echo "Accueil initial $original"
[[ "$original" == */* && "$original" != android/* && "$original" != fr.baka.os/* ]]
tests=0
gradle --no-daemon :app:connectedDebugAndroidTest || tests=$?
# Gradle removes the test installation. Check the actual archived APK and both HOME choices.
wait_for_home() {
  local expected=$1
  for _ in {1..15}; do
    if [[ "$(resolve_home)" == "$expected" ]]; then
      echo "Accueil confirmé $expected"
      return
    fi
    sleep 1
  done
  echo "Accueil incorrect, attendu $expected, obtenu $(resolve_home)" >&2
  return 1
}
adb install -r app/build/outputs/apk/debug/app-debug.apk
home=fr.baka.os/fr.mangavoice.app.BakaHomeActivity
adb shell cmd package set-home-activity "$home"
wait_for_home "$home"
adb shell input keyevent KEYCODE_HOME
sleep 3
adb shell dumpsys activity activities | grep -E 'ResumedActivity.*fr.baka.os/|topResumedActivity.*fr.baka.os/'
adb exec-out screencap -p > home.png
test -s home.png
adb shell cmd package set-home-activity "$original"
wait_for_home "$original"
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell dumpsys activity activities | grep -E 'ResumedActivity|topResumedActivity' | grep -F "${original%%/*}/"
# Preserve any instrumentation failure even if both launcher switches succeeded.
exit "$tests"
