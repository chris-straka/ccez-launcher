# ccez-launcher

An Android home screen built around learning languages (see `PLAN.md`).

- Home shows one Learning word and its meaning at a time. Two turns
  in three go to the first language with words ready. The third cycles
  through the others in study order. Launcher uses the Keys core's
  learning order, which matches Tube's default list. Edits in Tube
  stay in Tube. Reviews come before extra practice. Home and drawer
  search omit language labels. On home,
  Chinese words show tone-marked pinyin above the characters
  and Japanese words show furigana above the kanji. Each kanji or group
  shares its reading's color, alternating pink and blue. Plain kana stay
  white. Tap a word to hear it and reveal its tools above it. Tap again
  to replay it. Tap a grammar symbol to see its name. The cube means
  noun and the lightning bolt means verb. Tap elsewhere to hide the tools.
  Choose **Again**, **Good** or **Easy** to grade. Swipe sideways to skip
  without grading. Hold the word to copy it or hold Easy to mark it
  Known. Set **Words server** to the same address as Keys for shared
  vocabulary and reviews.
  If only your Mac can reach the server, `bun scripts/launcher.ts pull-words`
  downloads vocabulary and review history over adb. Both apps must have
  the same server configured. Local grades upload on the next direct sync.
- Tap a home word, then **⋮**. Choose the brain, **Mark known**, to
  take it out of review. **Edit translation**
  changes the short meaning on home. You can type offline,
  tap a suggestion, or choose **Use automatic translation** to clear
  a saved edit. Edits stay in Launcher. Opening the editor asks for a
  suggestion for the displayed term through Keys if already authorized,
  otherwise through the configured Words server.
- **Make a picture** asks the Words server for the same illustrated
  example that Tube shows. The picture and its short example appear
  below the word when the tools are open. **New picture** requests a replacement.
  Pictures share Tube's prepaid allowance of 20 a day. Neither action
  grades the word.
- With **Clock** off, two bubbles sit above **Ask**. The left shows the
  weekday and date. Tap the right bubble with the app icon and name
  to reopen the last app.
  When the large clock already shows the date, the app gets the full row.
- Tap the mic inside **Ask** to dictate without opening the keyboard.
  Pause or tap Stop to get a draft. Tap the text to edit it, the arrow
  to send it, or the × to discard it. The first tap requests microphone
  access. Dictation uses the device language and runs locally through
  Android's on-device recognizer or ccez-whisper.
- Tap the pencil beside Ask to open **Sketchpad**. Tap the check or go
  Back to return to words. When you leave home, your drawing stays saved
  and review returns. Hold empty space for Settings, where **Sketchpad
  button** hides or shows the pencil.
  **Copy words** reads your handwriting on the phone and copies it. **Send to
  Keeps** makes the drawing and its words a note in
  [ccez-keeps](https://github.com/chris-straka/ccez-keeps), under Sketches.
- Swipe up for the drawer. In Sketchpad, start on the strips, Ask or a pin.
  Search finds apps by name. Enter opens the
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
  Use a small clock at the top. Each new lock cycles through Arabic,
  Hindi, simplified Chinese and Japanese. The highlighted character
  appears in a word with a reading (including pinyin or kana) and
  meaning. In Chinese, pinyin sits above each character. The two
  share a tone color (red, orange, green, blue or neutral gray).
  Japanese kana appear above the matching kanji in pink and blue.
  All four languages use your ccez-words Learning lists, even if
  home reviews only cover other languages. Arabic and Hindi start
  with their alphabet examples. Once you save words in either
  language, its turns alternate between letters and your words.
  The matching sound in the pronunciation shares the letter's color
  on the lock screen and in the help card.
  New words appear after sync. Mark one Known to remove it from
  the personal rotation. The wallpaper works offline from the last sync.
  After unlocking, tap the character beside Ask to see it again and
  hear the word. Chinese and Japanese cards explain each character.
  Seeing or hearing a word here never grades it or moves its review.
  To stop, choose another lock screen wallpaper in Android.
- Word logic is the ccez-keys Rust core (`~/SWE/ccez-keys/core`, UniFFI),
  built read-only from the sibling checkout; nothing word-shaped is
  re-written in Kotlin.
- Agents run it over adb: `bun scripts/launcher.ts status|get|set|log|dump|backup|restore`,
  `send-sketch <drawing.json>` for a separate drawing, and the layout (`apps`, `pins`, `pin`, `move`, `hide`, `place`, `folder`, …; `--help` lists them).
- Build and release locally (public repo since 2026-11-12, no Actions):
  `scripts/build.sh`, `scripts/release.sh`. Gates: `scripts/check.sh`
  (needs `LAUNCHER_SERIAL`, an emulator's); the unit and UI tests alone,
  on an emulator of their own: `scripts/fleet-check.sh` (through fleet).
