# ccez-launcher

An Android home screen built around learning languages (see `PLAN.md`).

- Draw with a finger on the empty part of home. It stays until you
  undo or clear it. Hold to open Settings, where **Draw on home** turns it off.
  **Copy words** reads your handwriting on the phone and copies it. **Send to
  Keeps** makes the drawing and its words a note in
  [ccez-keeps](https://github.com/chris-straka/ccez-keeps), under Sketches.
- Swipe up from the strips or the pinned apps for the drawer (from anywhere
  with **Draw on home** off). Search finds apps by name. Enter opens the
  best match. Turn off **Search apps only** for sums, conversions, word
  cards and Android settings. Launcher never requests contacts.
- Hold an app in the grid or search results. **Hide** puts it below the
  divider at the end of the drawer and keeps it searchable. **Move to
  Private** removes it from the drawer and search. Swipe right in the
  drawer to open **Private**. Its optional fingerprint lock resets when
  you leave Launcher.
- Swipe down at the top of the drawer to close it. Back exits Private,
  clears a search or closes the drawer, one step at a time.
- Hold home and open **Lock screen letters** in Settings. In Android's
  wallpaper picker, choose **Lock screen** to keep your home wallpaper.
  If your clock fills the middle, use a small clock at the top. Each new
  lock alternates between Arabic and Hindi. The letter is highlighted
  in an example word with a reading and meaning. It works offline,
  including before you have saved any words. To stop, choose another
  lock screen wallpaper in Android.
- Word logic is the ccez-keys Rust core (`~/SWE/ccez-keys/core`, UniFFI),
  built read-only from the sibling checkout; nothing word-shaped is
  re-written in Kotlin.
- Agents run it over adb: `bun scripts/launcher.ts status|get|set|log|dump|backup|restore`,
  and the layout (`apps`, `pins`, `pin`, `move`, `hide`, `place`, `folder`, …; `--help` lists them).
- Build and release locally (public repo since 2026-11-12, no Actions):
  `scripts/build.sh`, `scripts/release.sh`. Gates: `scripts/check.sh`
  (needs `LAUNCHER_SERIAL`, an emulator's); the unit and UI tests alone,
  on an emulator of their own: `scripts/fleet-check.sh` (through fleet).
