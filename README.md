# ccez-launcher

An Android home screen built around learning languages (see `PLAN.md`).

- Home, drawer (swipe up; apps used lately first, or A–Z; swipe down at
  its top or back closes it), hidden space (swipe right in the drawer),
  search that also does sums and conversions. Back on home does nothing.
- Word logic is the ccez-keys Rust core (`~/SWE/ccez-keys/core`, UniFFI),
  built read-only from the sibling checkout; nothing word-shaped is
  re-written in Kotlin.
- Agents run it over adb: `bun scripts/launcher.ts status|get|set|log|dump|backup|restore`,
  and the layout (`apps`, `pins`, `pin`, `move`, `hide`, `folder`, …; `--help` lists them).
- Build and release locally (public repo since 2026-11-12, no Actions):
  `scripts/build.sh`, `scripts/release.sh`. Gates: `scripts/check.sh`
  (needs `LAUNCHER_SERIAL`, an emulator's); the unit and UI tests alone,
  on an emulator of their own: `scripts/fleet-check.sh` (through fleet).
