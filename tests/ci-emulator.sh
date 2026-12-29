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
adb shell svc power stayon true
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb shell settings put global "$setting" 0
done
adb shell input keyevent KEYCODE_MENU
resolve_home() {
  adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
    -c android.intent.category.HOME | tail -1 | tr -d '\r'
}
home_resumed() {
  adb shell dumpsys activity activities | grep -E 'ResumedActivity|topResumedActivity' | grep -F "${1%%/*}/"
}
# sys.boot_completed can precede both user unlock and the real HOME activity.
adb shell input keyevent KEYCODE_HOME
deadline=$((SECONDS + 120))
while true; do
  candidate=$(resolve_home)
  case "$candidate" in
    android/*|com.android.settings/*|fr.baka.os/*|*FallbackHome*|*ResolverActivity*|*setupwizard*|*sdksetup*) ;;
    */*)
      # A first-boot setup activity can temporarily be both resolved HOME and resumed.
      if home_resumed "$candidate"; then
        sleep 2
        if [[ "$(resolve_home)" == "$candidate" ]] && home_resumed "$candidate"; then break; fi
      fi ;;
  esac
  if (( SECONDS > deadline )); then
    echo "Aucun lanceur Android opérationnel sur l’AVD. Dernière résolution : $candidate" >&2
    adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME
    exit 1
  fi
  sleep 2
done
original=$candidate
echo "Accueil initial $original"
[[ "$original" == */* && "$original" != android/* && "$original" != fr.baka.os/* ]]

# eSpeak is a test dependency on this disposable AVD only. Its bundled French
# dictionary must be extracted before any client connects to the TTS service.
engine=com.reecedunn.espeak
apk="$RUNNER_TEMP/espeak-1.52.0-signed.apk"
curl --fail --location --silent --show-error --retry 3 --max-time 90 \
  https://github.com/espeak-ng/espeak-ng/releases/download/1.52.0/espeak-1.52.0-signed.apk -o "$apk"
printf '%s  %s\n' 741b46abf84d843f9b0cce80136f60ffee9b9fe591601b9701aa2a9ff99c9ddf "$apk" | sha256sum --check
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --verbose --print-certs "$apk"
python3 - "$apk" <<'PY'
import io
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1]) as apk:
    apk.getinfo("lib/x86_64/libttsespeak.so")
    with zipfile.ZipFile(io.BytesIO(apk.read("res/t8.zip"))) as data:
        for item in ("fr_dict", "lang/roa/fr"):
            if not data.read("espeak-ng-data/" + item):
                raise SystemExit("Ressource française vide : " + item)
PY
adb install "$apk"
adb shell am start -W -n "$engine/.DownloadVoiceData"
# am start -W waits for launch, while DownloadVoiceData finishes asynchronously.
deadline=$((SECONDS + 90))
until home_resumed "$original"; do
  if (( SECONDS > deadline )); then
    echo "Retour après installation eSpeak non confirmé. Attendu $original, obtenu $(resolve_home)" >&2
    adb shell dumpsys activity activities | grep -E 'ResumedActivity|topResumedActivity' || true
    exit 1
  fi
  sleep 1
done
adb shell cmd package query-services --brief -a android.intent.action.TTS_SERVICE -p "$engine" | grep -F "$engine/"
adb shell settings put secure tts_default_synth "$engine"
adb shell settings put secure tts_default_locale "$engine:fr_FR"
[[ "$(adb shell settings get secure tts_default_synth | tr -d '\r')" == "$engine" ]]
[[ "$(adb shell settings get secure tts_default_locale | tr -d '\r')" == "$engine:fr_FR" ]]
tests=0
gradle --no-daemon :app:connectedDebugAndroidTest || tests=$?
# Summarize the reports of this disposable build, retaining the instrumentation exit code.
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET

for label, folder in [('JVM', 'test-results/testDebugUnitTest'),
                      ('Android', 'outputs/androidTest-results/connected')]:
    cases = {}
    for xml in (Path('app/build') / folder).rglob('TEST-*.xml'):
        for case in ET.parse(xml).iter('testcase'):
            cases[case.get('classname'), case.get('name')] = case
    print(label, len(cases), 'tests')
    for (suite, name), case in cases.items():
        outcome = next((node for node in case if node.tag in ('failure','error','skipped')), None)
        if outcome is not None:
            detail = (outcome.get('message') or '') + ' ' + (outcome.text or '')
            print(label, suite, name, outcome.tag, detail.strip()[:550])
            for line in detail.splitlines():
                if 'at fr.mangavoice.app.' in line:
                    print('  ', line.strip()[:240])
        elif suite and suite.endswith(('StripOcrTest','AssistedCaptureTest','ZonePlanTest')):
            print(label, suite, name, 'OK')
lint = Path('app/build/reports/lint-results-debug.xml')
if lint.exists():
    issues = list(ET.parse(lint).iter('issue'))
    print('Lint', {s:sum(i.get('severity') == s for i in issues) for s in ('Fatal','Error','Warning')})
PY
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
home_resumed "$original"
# Preserve any instrumentation failure even if both launcher switches succeeded.
exit "$tests"
