# ccez-launcher

An Android home screen built around learning languages (see `PLAN.md`).

- Tap the empty space above the recent app and date on Home to show a
  review card. Tap empty space again or use **Back** to hide it. The
  small bar above the row changes color while review is open. Reopen
  the card during the same visit to see the same prompt. Hiding it
  never grades or skips the word.
- Long-press empty space on Home to open Settings. Tap a color swatch
  to change the accent immediately. The word, its translation and the
  selected controls share that color. Blue is the default. The
  `home.accent` choices are blue, lavender, pink, peach, gold and mint.
- Home shows one Learning word at a time. **Settings → Review languages**
  starts with French only. Tap the flags to toggle languages immediately.
  Turn them all off to pause review.
  The selection also applies to app gates and the screen command.
  Other languages stay in your vocabulary. When French and other
  languages are selected, French gets four turns in five when available.
  Due French reviews come first, then French practice from earlier days.
  Other selected languages rotate on the fifth turn and fill in when
  French is exhausted. Gates and the screen command use the same mix
  for due words with a separate turn counter. Changes to
  study order in Tube stay in Tube. Home and drawer search omit
  language labels. On Home,
  Chinese words show tone-marked pinyin above the characters
  and Japanese words show furigana above the kanji. Each kanji or group
  shares its reading's color, alternating pink and blue. Plain kana stay
  white. When a word has several saved meanings, Home uses the Words
  sentence for the current meaning and highlights the word as it appears
  there. The headword stays on the front for a single meaning or when
  there’s no usable sentence. Tap the prompt to hear it and reveal
  the English meaning and example in place. Use the speaker to replay a sentence.
  After revealing a word, tap a Korean syllable to see its jamo or a
  Hindi cluster to see its consonants, vowels and marks. Arabic shows
  letter forms and marks. Chinese characters and Japanese kanji show
  available components. The letter view shows just the selected
  character and its parts. Go Back to tap another letter. In a sentence,
  the same breakdown appears below the word controls.
  Tap a word in the sentence to see its meaning and grammar icons. A
  French gerund opens as one phrase from either half: *en entrant*,
  “while coming in”. On a sentence card the icons describe the word as
  the sentence uses it, so *retire* is present, not infinitive.
  Tap a grammar icon for a short explanation.
  **Again**, **Good** and **Easy** appear with the answer.
  Each grade gives one short vibration. Swipe sideways to skip
  without grading. Tap the **Previous word** arrow at the top left of
  the prompt to revisit up to three words
  in reverse order during this visit to Home, even after the last word.
  The previous grade is highlighted. Choose a different grade to correct
  just that word, or swipe sideways to leave it unchanged. Either way,
  you return to where you left off. A skipped word has no highlight
  and can still be graded.
  Hold the word to copy it or hold Easy to mark it
  Known. Set **Words server** to the same address as Keys for shared
  vocabulary and reviews.
  If only your Mac can reach the server, `bun scripts/launcher.ts pull-words`
  downloads vocabulary and review history over adb. Both apps must have
  the same server configured. Local grades upload on the next direct sync.
- Save a word or phrase to **Learning** in any synced app. Words prepares
  cards in the background, including for existing Learning entries.
  A review shows just the translation that fits its sentence. Swipe to
  change the example and its answer together. Synonyms stay available
  in the editor. Each everyday meaning gets a card with one
  example per distinct usage. Interchangeable translations can share
  the same sentence. For French, Words checks
  matching Larousse French–English search results when available. Only
  the headword or short phrase goes to DeepSeek Search. This also applies
  to previews in **Edit translation**. New examples use a detail or
  construction that distinguishes the intended sense before you see
  the answer. Direct AI suggestions must point to that clue in the
  original language. The first meaning keeps
  the original review history. After you grade it, the next meaning can
  appear the following day. Extra meanings keep independent review schedules.
  Routine sync downloads cards and exchanges grades. Saving an edit
  or marking a meaning known sends that change separately to Words.
  Offline saves keep the version you edited until Words responds.
  On first sync Launcher uses the Words definitions and keeps
  older local drafts on the device for recovery. If the cards change
  while you edit all meanings, reopen the editor before saving.
- Tap the word, then **⋮ → Mark known**, or hold **Easy**. If more
  meanings remain, this retires the current meaning and unlocks the next
  one immediately. On the last meaning, it marks the word known across
  synced apps. Your grades stay intact.
- **⋮ → Edit card** opens the meaning you're reviewing, even offline.
  Change the meaning, examples or highlights, then tap **Save card**.
  Separate synonyms with commas. Use **View all 4 meanings** (the number
  varies) to see the other cards, including known ones. For a single
  meaning, use **Manage cards**. From there, **Edit** lets you add,
  remove or restore meanings. Tap **Preview** and save the set.
  **Restore original card** returns to the shared word and keeps
  automatic imports off for that entry.
- Until a set is ready, the original word still works. **Edit translation**
  lets you correct it immediately or compare **Current** and **Suggested**
  cards. You can start typing while a suggestion loads. Use **Add examples**
  to write your own. **Use automatic translation** clears the correction.
  Sync refreshes older automatic examples once while keeping review history,
  retired meanings, local corrections and custom cards. A download updates
  the current prompt in place. If the answer is open, the update waits
  until you dismiss it.
- Words sends the saved entry and its language to DeepSeek Flash. A
  separate call checks meanings and examples. Matching existing art uses
  the illustrated sentence and translation. The Words server tries its
  Command Code plan first and can use DeepSeek API credit. Opening
  **Edit translation** on an original card can also use the term, gloss
  and illustrated sentence with an authorized key from Keys. For direct
  suggestions, Keys supplies the current DeepSeek Flash model alongside
  the key. Local corrections and drafts stay on the device. Reviewing
  needs no AI call.
- Tap the word, then **⋮ → Chat**. Choose a starter question, type
  a message or tap the mic. The circular arrow starts fresh on the same word.
  LLM keeps previous conversations in its history. It gets the
  word, its reading, the meaning on the card and any example sentence
  with your first question. Follow-ups stay in the same conversation.
  Back returns to the card without grading it. Your Home Ask draft
  and conversation stay separate.
- When the sentence is the prompt, tap to reveal the short meaning
  above the highlighted word. The full English sentence appears as
  plain text between the prompt and the grade buttons. On a single-word
  prompt, both example sentences appear there. Tap the short meaning to
  hide or show the example. The prompt and buttons stay in place.
  Examples also close when you dismiss the answer or move to another card.
  Swipe a sentence or picture, or use the arrows to browse examples.
  Swiping a picture works even when the sentences are hidden.
  For *entraver*, one example can highlight *to obstruct* for traffic and
  another *to hinder* for a search. Swiping the word itself still skips it.
- When you reveal a meaning you keep missing, Home automatically asks
  Words for a picture if the prompt sentence has none. Words checks that
  the sentence and meaning still match the card. New pictures use image
  credit. Home reuses saved pictures, including after a failed download.
  Swiping to other examples and syncing your deck never order pictures.
- Revealing a sentence keeps every word at full brightness.
  Tap a word to highlight it. Home sends
  that occurrence, its sentence and the available translation to Words.
  Its AI identifies the base form and one English meaning in context.
  For example, *sens* in *je me sens bien* belongs to *se sentir*.
  In *le sens du mot* it belongs to *sens*.
  The mint sprout (Learning) and rose brain (Known) temporarily replace
  the grades. The selected icon gets a thin outline and check, just as
  in Ask. Both stay plain for a new word. Tap either to save the change in Words
  across synced apps. The shared Words client includes the displayed
  headword and meaning when saving. If either changes, the new preview
  appears and you can tap again to accept it. Neither action grades the
  original review. When the server is temporarily unavailable, the Words
  app can supply a cached reading or resolve that tap. An italic hint is
  provisional and never supplies the word or meaning to save. Home keeps
  the tap, your choice and its original time on this device and retries
  when you return or reconnect. A rejected request never triggers a
  second model. Home borrows read-only dictionaries for active languages
  from Words. Existing offline copies stay until a working shared pack
  matches byte for byte. Japanese pitch and the tokenizer stay local.
  Back or × returns to that review.
  The speaker plays the selected word. The chat bubble opens word chat.
  Choose **Is this example sentence correct?** to check the sentence
  and translation in view. Hold the sentence to select a phrase.
  Words prefers new examples with fewer words marked Known, allowing
  common grammar words. Existing examples stay as saved.
  Dictionary sources are in **Settings → Dictionary credits**.
  The speaker beside **⋮** plays the full sentence.
  When a picture appears, the grade buttons stay in
  place. While the picture is visible, the review has the whole
  home screen. Tap away or press Back to return without grading. Your Ask
  draft stays put.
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
  Back to close it. When you leave Home, your drawing stays saved
  and the card stays tucked away. Hold empty space for Settings, where **Sketchpad
  button** hides or shows the pencil.
  **Copy words** reads your handwriting on the phone and copies it. **Send to
  Keeps** makes the drawing and its words a note in
  [ccez-keeps](https://github.com/chris-straka/ccez-keeps), under Sketches.
- Swipe up for the drawer from the word, a grade button, Ask or a pin.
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
  All four languages use your Words Learning lists, even if Home
  reviews only cover other languages. Each language cycles through
  its saved words in spelling order, regardless of their review dates.
  Arabic and Hindi alternate saved words with built-in letter examples
  when both are available. A saved word gets just its Learning turn.
  Known words stay out of the rotation, including matching examples.
  While connected to Words, languages with no eligible cards are skipped.
  All four scripts have painted strokes on the large character and
  the word beneath it. Arabic and Hindi share a shuffle of all six
  accent colors. Each new Arabic or Hindi lock uses the next color
  for the letter, its place in the word and its sound in the
  pronunciation. Waking the phone again while locked keeps that color.
  The Home accent and the Chinese and Japanese reading colors stay
  independent.
  New words appear after sync. The wallpaper works offline from the last sync.
  After unlocking, tap **Ask** on Home. While the keyboard is open,
  the last lock screen word takes the date's place. The last app stays
  on the right. Close the keyboard to bring back the date.
  Tap the word or speaker to hear it. The mint sprout adds the word
  to **Learning**. The rose brain marks it **Known** and takes it out
  of rotation. A thin outline and checkmark show which one is selected.
  Tap the other icon to switch back. Both actions work on built-in
  examples and saved words. Changes sync through Words and leave
  grades alone. Launcher checks for
  updates on unlock if the last sync was over five minutes ago.
  The word clears when the screen turns off. Unlocking never grades a
  word, starts a chat or sends anything to the AI.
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

## Offline data and test helpers

Run `scripts/tools --help` from the checkout for the Rust commands. The
emulator checks use the same host tool for instrumentation reports, the
Sketchpad button and performance limits. Run its offline tests with
`cargo test --locked --manifest-path scripts/Cargo.toml`.

To rebuild the lock screen annotations, download the inputs outside the
checkout, then run the commands from the Launcher root. Review the credits
under `app/src/main/assets/licenses/` when changing data versions.

```sh
src=$(mktemp -d)
for lang in Arabic Hindi; do
  curl -fLSs "https://kaikki.org/dictionary/$lang/kaikki.org-dictionary-$lang.jsonl.gz" -o "$src/$lang.jsonl.gz"
done
scripts/tools alphabet-readings "$src/Arabic.jsonl.gz" "$src/Hindi.jsonl.gz"
gh release download -R Doublevil/JmdictFurigana '2.3.1+2026-12-25' -p JmdictFurigana.json.zip -D "$src"
gh release download -R scriptin/jmdict-simplified '3.6.2+20261221203755' -p 'kanjidic2-en*.json.zip' -D "$src"
scripts/tools letter-readings "$src/JmdictFurigana.json.zip" "$src"/kanjidic2-en*.json.zip
```
