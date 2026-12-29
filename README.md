# ccez-launcher

An Android home screen built around learning languages (see `PLAN.md`).

- Home shows one Learning word at a time. Two turns
  in three go to the first language with words ready. The third cycles
  through the others in study order. Launcher uses the Keys core's
  learning order, which matches Tube's default list. Edits in Tube
  stay in Tube. Reviews come before extra practice. Home and drawer
  search omit language labels. On home,
  Chinese words show tone-marked pinyin above the characters
  and Japanese words show furigana above the kanji. Each kanji or group
  shares its reading's color, alternating pink and blue. Plain kana stay
  white. Tap the word to hear it and reveal the English meaning and
  tools in place. Tap again to replay it. Tap a grammar icon for a short
  explanation. Tap elsewhere or go Back to hide the answer and tools.
  **Again**, **Good** and **Easy** work before and after the reveal.
  Each grade gives one short vibration. Swipe sideways to skip
  without grading. Press or swipe **Back** to revisit up to three words
  in reverse order during this visit to Home, even after the last word.
  The previous grade is highlighted. Choose a different grade to correct
  just that word, or swipe sideways to leave it unchanged. Either way,
  you return to where you left off. A skipped word has no highlight
  and can still be graded. Back hides an open answer first.
  Hold the word to copy it or hold Easy to mark it
  Known. Set **Words server** to the same address as Keys for shared
  vocabulary and reviews.
  If only your Mac can reach the server, `bun scripts/launcher.ts pull-words`
  downloads vocabulary and review history over adb. Both apps must have
  the same server configured. Local grades upload on the next direct sync.
- Tap a home word, then **⋮**. Choose the brain, **Mark known**, to
  take it out of review. **Edit translation**
  changes the short meaning on home. You can type offline,
  tap a suggestion, or choose **Use automatic translation** to clear
  a saved edit. Edits stay in Launcher and take priority. A cached
  picture's meaning comes next, followed by the dictionary. If a picture
  downloads while you're reading, its meaning waits for the next reveal.
  A verb meaning like “it emerges” shows **ressort**, while the noun
  keeps **le ressort** and its gender. Opening the editor asks for a
  suggestion with high reasoning using the term and the illustrated
  sentence when available. The Words server tries DeepSeek
  through Command Code first, with a DeepSeek API key as fallback.
  If Words is unavailable, Launcher can use an already authorized
  DeepSeek key from Keys. Ordinary reviews need no AI request.
- Tap the word, then **⋮ → Chat**. Choose a starter question, type
  a message or tap the mic. **Reset** starts fresh on the same word.
  LLM keeps previous conversations in its history. It gets the
  word, its reading, the meaning on the card and any example sentence
  with your first question. Follow-ups stay in the same conversation.
  Back returns to the card without grading it. Your Home Ask draft
  and conversation stay separate.
- **⋮ → Suggest cards** sends the term and displayed meaning to the
  configured Words server right away. Compare the proposed examples
  and translations. Tap **Save card** or **Save cards** to accept,
  or **Edit** to adjust the suggestion. On a split word the suggestion
  updates only the meaning you're reviewing.
- **⋮ → Edit translation** lets you save a quick correction or choose
  **Add examples** (or **Edit examples** if a sentence is available).
  Your typed translation carries over. For cards with saved examples,
  **Edit translation** goes straight to the meanings and sentences.
  Separate synonyms with commas and choose the highlight for each
  sentence. Tap **Preview** to check changes before saving.
  You can write cards offline.
- Swipe the sentence or picture, or use the arrows to browse examples.
  Tap the word to reveal the translation that fits this sentence.
  For *entraver*, one example can highlight *to obstruct* for traffic and
  another *to hinder* for a search. Swiping the word itself still skips it.
  **Make 2 pictures** (the count varies) requests art for the missing
  examples on this card. Each request sends the saved sentence and meaning
  to Words and can spend image credits. Swiping never requests new art.
- A single group uses the original review history. Split meanings have
  separate schedules on this device. **⋮ → Edit translation** lets you
  revise examples or restore the original card and its shared schedule.
  Marking the word Known takes all its meanings out of review.
- On an unedited card, **Make a picture** asks the Words server for the same illustrated
  example that Tube shows. The word and grade buttons stay in place
  as the picture and sentence appear. Tap the example sentence to hear
  it in the language you're studying. Hold a word in the sentence to
  select it, then drag the handles to select a phrase. While the picture
  is visible, the review has the whole home screen. Tap away or press Back
  to return without grading. Your Ask draft stays put. **New picture**
  requests a replacement. Neither picture action grades the word.
- With **Clock** off, two bubbles sit above **Ask**. The left shows the
  weekday and date. Tap the right bubble with the app icon and name
  to reopen the last app.
  When the large clock already shows the date, the app gets the full row.
- Home **Ask** gives a light tap when a request starts and another when
  the response finishes. A wave gives way to the live text. Swipe up
  over a short answer to open the drawer. A longer thread scrolls.
- Tap the mic inside **Ask** to dictate without opening the keyboard.
  The preview follows the latest words as you speak. Android can revise
  them as you go. With Whisper, the preview updates in short bursts.
  Pause or tap ↑ to finish and send the question. Tap × to cancel.
  To review before sending, tap the field and type or use the keyboard
  mic with auto-send off. The first tap on the Ask mic requests microphone
  access. Dictation uses the device language and runs locally through
  Android's on-device recognizer or ccez-whisper.
- Ask fills the space beside the **Sketchpad** pencil. Tap the pencil
  to open Sketchpad. Tap the check or go
  Back to return to words. When you leave home, your drawing stays saved
  and review returns. Hold empty space for Settings, where **Sketchpad
  button** hides or shows the pencil.
  **Copy words** reads your handwriting on the phone and copies it. **Send to
  Keeps** makes the drawing and its words a note in
  [ccez-keeps](https://github.com/chris-straka/ccez-keeps), under Sketches.
- Swipe up for the drawer, even from a grade button, Ask or a pinned app.
  It opens during the swipe. In Sketchpad, start on the strips, Ask or a pin.
  Search finds apps by name. Enter opens the
  best match. Turn off **Search apps only** for sums, conversions and
  Android settings. Search skips dictionary lookups. Home leaves
  the clipboard alone. Launcher never requests contacts.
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
  on the lock screen.
  New words appear after sync. Mark one Known to remove it from
  the personal rotation. The wallpaper works offline from the last sync.
  Lock screen examples stay on the lock screen. Seeing one never
  grades it or moves its review.
  To hear the displayed word on a Galaxy, hold the lock screen, unlock
  to edit, tap a bottom corner, select **Hear word**, then tap **Done**.
  Swipe that corner and unlock normally to hear the word once. Ordinary
  unlocks stay silent. To stop, choose another lock screen wallpaper in Android.
- Word logic is the ccez-keys Rust core (`~/SWE/ccez-keys/core`, UniFFI),
  built read-only from the sibling checkout; nothing word-shaped is
  re-written in Kotlin.
- Agents run it over adb: `bun scripts/launcher.ts status|get|set|log|dump|backup|restore`,
  `send-sketch <drawing.json>` for a separate drawing, and the layout (`apps`, `pins`, `pin`, `move`, `hide`, `place`, `folder`, …; `--help` lists them).
- Build locally and release APKs to the private Android release repo:
  `scripts/build.sh`, `scripts/release.sh`. Gates: `scripts/check.sh`
  (needs `LAUNCHER_SERIAL`, an emulator's); the unit and UI tests alone,
  on an emulator of their own: `scripts/fleet-check.sh` (through fleet).
