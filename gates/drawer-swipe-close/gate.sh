#!/usr/bin/env bash
# Gate for gates/drawer-swipe-close/goal.md: a swipe down on the drawer's
# list closes the drawer whenever the list is at its top.
#
# Runs the repo's own checks, unchanged (scripts/fleet-check.sh: unit tests,
# the build, every UI test on an emulator it boots and shuts down), then
# reads the UI tests' results for DrawerSwipeCloseTest by name. Through
# fleet, from the repo (fleet's emulator machine):
#   fleet run --snapshot --emulator --cores 6 -- bash gates/drawer-swipe-close/gate.sh
# Prints PASS or FAIL per check (a check that can't run is a FAIL) and ends
# with GATE PASS (exit 0) or GATE FAIL (exit 1).
set -uo pipefail
cd "$(dirname "$0")/../.." || exit 2
export LC_ALL=C
# Fleet keeps only the files right in $FLEET_ARTIFACTS (not in folders).
OUT="${FLEET_ARTIFACTS:-$PWD/gate-out}"
mkdir -p "$OUT"
rm -f "$OUT/fleet-check.log" "$OUT/instrument.txt" "$OUT/stalled.txt" "$OUT/failed.txt"
# The 32 UI tests before this gate, plus DrawerSwipeCloseTest's 7. Two
# of the 32 fail on main on fleet's emulator: known-failures.txt.
UI_TESTS_MIN=39
FAILS=0
pass() { echo "PASS  $1"; }
fail() {
  echo "FAIL  $1"
  FAILS=$((FAILS + 1))
}
detail() { sed 's/^/      /'; }

# The app's own code never looks for the tests or their padding.
hits=$(grep -rnE 'DrawerSwipeCloseTest|drawer-swipe-pad|InstrumentationRegistry|androidx\.test|isRunningTest|isRunningInTest' app/src/main 2>/dev/null)
if [ -z "$hits" ]; then
  pass "app code doesn't look for the tests"
else
  fail "app code looks for the tests:"
  printf '%s\n' "$hits" | head -5 | detail
fi

OUT="$OUT" bash scripts/fleet-check.sh >"$OUT/fleet-check.log" 2>&1
rc=$?
echo "      (scripts/fleet-check.sh exited $rc; its log is $OUT/fleet-check.log)"

if grep -qx '== build' "$OUT/fleet-check.log"; then
  pass "unit tests (scripts/fleet-check.sh)"
else
  fail "unit tests failed or didn't run (scripts/fleet-check.sh)"
  grep -E 'FAILED|Test.*>|error:|e: ' "$OUT/fleet-check.log" | head -15 | detail
  tail -15 "$OUT/fleet-check.log" | detail
fi
if grep -q '^== boot ' "$OUT/fleet-check.log"; then
  pass "app and test APKs build"
else
  fail "app and test APKs didn't build"
  grep -E '^e: |error:|FAILURE|What went wrong' "$OUT/fleet-check.log" | head -15 | detail
fi
if [ -f "$OUT/stalled.txt" ]; then
  fail "UI tests stalled: $(cat "$OUT/stalled.txt")"
elif [ -s "$OUT/instrument.txt" ] && grep -qE '^(OK \(|FAILURES!!!|Tests run: )' "$OUT/instrument.txt"; then
  pass "UI tests ran to the end"
else
  fail "UI tests didn't run to the end"
  tail -15 "$OUT/fleet-check.log" | detail
fi

scripts/tools drawer "$OUT/instrument.txt" "$UI_TESTS_MIN" gates/drawer-swipe-close/known-failures.txt
[ $? -eq 0 ] || FAILS=$((FAILS + 1))

if [ "$FAILS" -eq 0 ]; then
  echo "GATE PASS"
  exit 0
fi
echo "GATE FAIL"
exit 1
