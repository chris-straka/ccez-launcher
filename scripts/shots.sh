#!/usr/bin/env bash
# Screenshot set for review (home, drawer, search, hidden space):
#   LAUNCHER_SERIAL=emulator-5562 scripts/shots.sh [out dir]
# Reviewed copies land in screenshots/ (the screenshot-test goldens).
set -euo pipefail
SERIAL="${LAUNCHER_SERIAL:?set LAUNCHER_SERIAL}"
OUT="${1:-${FLEET_ARTIFACTS:-${TMPDIR:-/tmp}/launcher-shots}}"
mkdir -p "$OUT"
# Only ever of ccez-launcher: another home app answers HOME otherwise.
adb -s "$SERIAL" shell cmd role get-role-holders android.app.role.HOME | grep -qx uk.ccez.launcher || { echo "ccez-launcher isn't the home app on $SERIAL"; exit 1; }
shot() { adb -s "$SERIAL" exec-out screencap -p > "$OUT/$1.png"; echo "$1"; }
# Home in front before a shot: on a busy Mac a fixed wait shot whatever
# app was still there (2026-12-11: the camera, then home for every screen).
home() {
  adb -s "$SERIAL" shell input keyevent KEYCODE_HOME
  for _ in $(seq 1 30); do
    adb -s "$SERIAL" shell dumpsys activity activities 2>/dev/null | grep -q 'topResumedActivity=.*uk\.ccez\.launcher/' && break
    sleep 1
  done
  sleep 2
}
home; shot home
adb -s "$SERIAL" shell input swipe 540 1500 540 700 250; sleep 1; shot drawer
# The drawer opens with search unfocused (2026-11-12): a tap on the field first.
adb -s "$SERIAL" shell input tap 540 170; sleep 1
adb -s "$SERIAL" shell input text "2+3*4"; sleep 1; shot search
for i in 1 2 3 4 5; do adb -s "$SERIAL" shell input keyevent KEYCODE_DEL; done
adb -s "$SERIAL" shell input swipe 200 1000 850 1000 250; sleep 1; shot hidden
home
echo "shots in $OUT"
