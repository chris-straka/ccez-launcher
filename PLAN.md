# ccez-launcher

An Android home screen (launcher) for the owner's Galaxy S24, built
around learning languages. It replaces Samsung's One UI Home. Owner,
2026-11-11: "I think I would like it better and it'd be snappier".

Read `~/AGENTS.md` (owner rules) and `~/SWE/AGENTS.md` first. This plan is
the spec; update it as you learn. Work the stages in order; each stage ends
with a release the owner can install.

## Ground rules

- Kotlin + Jetpack Compose, minSdk 26, targetSdk/compileSdk as
  `~/SWE/ccez-keys/android` uses (same Gradle and AGP versions: copy its
  `gradle/libs.versions.toml` and wrapper).
- Word data comes from the ccez-keys core (Rust, UniFFI), as the keyboard
  uses it: learning words, their statuses (shared with ccez-tube, ccez-llm,
  the Mac app through ccez-words), dictionaries and word cards. Reuse that
  crate (path or git dependency on `chris-straka/ccez-keys`, `core/`);
  never copy its logic into Kotlin.
- Speed is the point. Home shows instantly when an app closes: no
  recomposition storm, no work on the main thread at launch, the app list
  cached and refreshed in the background (LauncherApps callbacks). Measure
  cold start and return-to-home with `adb shell am start -W` and
  Macrobenchmark; put the numbers in this file.
- Quiet UI: pure black (AMOLED), no helper text, no branding, no badges
  (`~/SWE/AGENTS.md`, owner's taste notes). Sentence-case labels, few words.
- Verify on a remote emulator through fleet, screenshots in
  `$FLEET_ARTIFACTS`. Follow the workspace rules for placement. Never the
  owner's phone unless the owner asks that turn. Silent: emulator with
  `-no-audio`.
- Release the signed APK privately in `chris-straka/ccez-launcher-android`.
  The source repo stays public. Build locally with `scripts/release.sh`
  and the existing release key. The Android installer watches the private
  repo and defers installation while the app is busy.

## Stage 1: a launcher that's good at being a launcher — shipped

Shipped 2026-11-11 (see Status): HOME activity and the `ROLE_HOME` ask;
every profile's apps cached from `LauncherApps`; pinned row (a hold
lifts a pin with a buzz and the others make room as it moves; let go,
it stays where it was let go; rested over another app's icon until it
lights, a folder; a hold let go where it started opens the menu; home's
icons and names kept on disk so a restart draws them on the first
frame); swipe up anywhere on home (over the pins, the strips and the Ask
field too; a hold is the pin's lift, never the drawer) opens the drawer
with apps-only search by default. Enter launches the top app.
Opening the drawer leaves search unfocused and
the keyboard down; a tap on the field brings both (owner, 2026-11-12); a
swipe down with the drawer's list at its top closes it (owner,
2026-11-26); back goes one step at a time (owner, 2026-12-11): out of
Private to the drawer's list, a typed search cleared, then the
drawer closed (Settings, a folder or menu and the Ask panel close on it
too), then hides the review card. The home button shows home plain (an open
folder or menu closes); an app's menu has only rows that do something (no
"Pinned" for an app already on home, no Uninstall for a system app); app shortcuts on a hold
and pinned on home. Hidden apps sit below a divider. Swipe right in the
drawer to open Private, which also shows Android Private space with an
Unlock row for a locked profile. The optional fingerprint lock resets
when you leave Launcher. A swipe down pulls the shade
(status-bar call, verified on the emulator); double-tap to lock through
a small accessibility service, only when turned on. Still open from this
stage: the S24 check (One UI gesture navigation and Recents with a
third-party launcher) — that needs the owner's phone. Widgets stay
Stage 6.

## Stage 2: learning words on the home screen — shipped

Shipped 2026-11-11: words in the empty part of home from the core's
`screen_words` (gloss rules and FSRS already in the core; the launcher
calls `screenWords`/`gradeScreenWord` as they are). Faint, in over 2 s,
out after 90 s (never under a finger — a held word shows its meaning);
tap Good, hold Again, double-tap Easy; grades sync through ccez-words
(`words.server` setting; `launcher sync`); dictionaries download per
language from the ccez-lang-core release, checked by SHA-256.
Settings include `words.count` (0–12) and `words.review_languages`, mirrored into the
core. Verified on launcher_avd with a live French dictionary
("parvenir à" → "to reach").

## Stage 3: drawer search

Dictionary results retired on 2026-12-28. With **Search apps only** off,
the drawer adds calculations, conversions and Android settings pages.

## Stage 4: a word before a time-sink app — shipped

Shipped 2026-11-11: per-app gates (hold an app → "Word first"), off by
default. Opening a gated app first shows one due word — tap it for the
answer and Again / Good / Easy (or the app's name to open ungraded, or a second tap on the icon
straight through) — then the app opens. A slow word fetch never holds
the launch up (800 ms at most). Needs home words on (`words.count`),
since both come from the core's one screen-words call.

## Stage 5: the launcher speaks the languages — shipped

Shipped 2026-11-11 (`words.app_name_langs`, `words.clock_lang`): app
names translated once with ML Kit and cached (`app-names.json`),
rotating daily through the learning languages; a hold's menu keeps the
usual name, and search matches either. The clock and date written out
in the day's language. A tap says them. Numbers 0–59 use small tables
for 14 languages (ICU spellout is not in the public SDK and reflection to it
is blocked — checked on the emulator); other languages keep digits,
their weekday and month still localized.

## Stage 6: strips and widgets — shipped, two numbers blocked on ccez-tube

Shipped 2026-11-11: an Ask field through ccez-llm's
`ccez-llm://send?text=` deep link (answered in place on home since
2026-11-18: see Status), and widget hosting (pick in Settings
or another app's pin request, configure when asked, hold to remove;
restores rebind by provider). Blocked, written here plainly: ccez-tube
exposes no cross-app state (no control provider, no custom scheme —
checked in `~/SWE/ccez-tube` 2026-11-11), so "the last video at its
place" ships as a Continue strip for the app used last (since 2026-11-14:
Android's usage record, else the last app opened from here; ccez-tube
resumes itself), and "minutes listened" is not shown. Both need a small
read-only surface in ccez-tube (a `content call` like this app's
Control) — outside this repo. The Ask deep link is verified only to
the point of a clean "not installed" log on the emulator; ccez-llm
isn't installed there.

## Built in from the start (future-proofing, owner agreed 2026-11-11)

- Run by agents (owner, 2026-11-08: "settings yourself", "logs for
  agents"): every setting in one JSON file the app watches, and an adb
  route to read and set them (`adb shell content call` on an exported,
  signature-or-shell-only ContentProvider, or a debug broadcast), wrapped
  by `scripts/launcher.ts get|set|log|dump`. A log with context (what was
  tapped, which app, timings) readable the same way; user-facing errors
  stay a few plain words.
- The layout too, without tapping through the app (owner, 2026-11-12):
  `launcher apps [--json] [query]`, `pins`, `pin <app> [--at N]`,
  `unpin <app|N>`, `move <app|N> <to>`, `hide`/`unhide <app>`, `hidden`,
  `place <app> drawer|hidden|private`,
  `folder <name> <app>…`, `unfolder <name>`, `rename-folder <old> <new>`,
  `gate <app> on|off`, `open <app>`, `home`, `drawer`, `shortcuts <app>`,
  `pin-shortcut <app> <id|label>` (AgentCommands.kt, the pure part in
  LayoutOps.kt). Each is one call, checked before anything is written,
  logged as an `agent` event, and through `LayoutStore.update`, so the
  open screen redraws at once. `<app>` is a label (any case, a unique
  prefix), a package or a key; a name that fits several lists them and
  changes nothing; only installed apps pin. `open` skips the word gate.
- From any tailnet computer: adb is the route, no server. Wireless
  debugging on the phone, reached over the tailnet:
  `LAUNCHER_SERIAL=<phone tailnet address>:<port> bun scripts/launcher.ts …`
  runs `adb connect` first when needed. z is paired already; the address
  and port live outside this repo (the port changes when wireless
  debugging restarts). Another computer pairs once (`adb pair`, the code
  the phone shows) before connecting.
- Backup and restore of the layout: pins, hidden apps, Private,
  folders, settings, as one JSON file, with `scripts/launcher.ts backup|
  restore` over adb (validated before writing), as ccez-keys' keyboard
  does (`Backup.kt`, `keys backup/restore`). Restores tested on the
  emulator, never the owner's phone.
- Quiet with the overlay: while ccez-launcher is the home app, the
  keyboard's words-on-screen overlay leaves the home screen to it (a
  shared setting or a broadcast; the overlay already reads the front app).
- One review schedule: the words use the core's FSRS scheduler (being added
  to ccez-keys' core, synced through ccez-words), never a schedule of their
  own.
- Quality gates, run before every release: unit tests, Compose UI tests
  on the emulator, screenshot tests of home, drawer, search, Private
  and review before and after a tap, and a
  Macrobenchmark of cold start and return-to-home that fails the release
  when either gets slower than the numbers recorded here.
- Big text and TalkBack: every screen works at the largest font and
  display size, words and labels readable by TalkBack.
- Tablet and landscape: layouts that use the width (more columns, the
  drawer beside home), checked on a tablet emulator.
- Edge-to-edge and predictive back from the start; targetSdk kept current.

## Not doing

- Icon packs and full themes. Keep the dark background and one accent.
- Anything that needs Google Play services.

## Status

While visible, refresh from Words on vocabulary changes. Resume after reconnect
and retry a failed pull twice while home is visible. Only successful
syncs start the five-minute cooldown. A failed word or meaning change
keeps the review card on screen. The confirmation vibration follows the save.

- Use Android Models for on-device translation when installed. Share
  language downloads across apps. Keep using an existing local pair during
  migration and retire old copies only after a successful shared translation.
  Standalone installs still use ML Kit directly.

2027-01-01 — Home starts with the review card hidden. Tap empty space
above the recent app and date to show the card. Tap there again or use
Back to hide it. Reopening during the same visit keeps the prompt and
language turn. Hold empty space for Settings. The Previous word arrow
on the prompt revisits up to three words, even after the last grade.

2027-01-01 — The card shows just the word until a tap reveals the answer.
Again, Good and Easy appear with it, in space kept for them so nothing
moves. A revisited word shows its previous grade right away.
Short words use one line at up to 72 sp. Longer phrases keep two lines.
The word before a gated app works the same way.

2026-12-30 — Direct translation suggestions use the Flash model and key
from one approved Keys reply. Only the fixed DeepSeek endpoint receives
the key. Older Keys versions use the default Flash alias.

2026-12-30 — A tap in a sentence highlights one word in place.
Launcher sends its exact position, sentence and available translation
to Words at `/review/selection`. Words resolves the base form and English
meaning with AI and reports the shared status. Learning and Known
send the displayed headword and meaning through the shared client.
The sentence keeps its brightness and position after reveal. Ask
and Home use the same outlined sprout and brain. A check follows
the current choice for the selected occurrence. Home records the
choice and its original time before sending, then retries temporary
failures on opening Home or reconnecting. A conflict refreshes the
preview and waits for a new tap. Only temporary outages can trigger
a new lookup through the installed Words app. Its signed readings
reconcile before saving. Provisional hints stay out of saves and
chat. Home borrows the active languages’ read-only dictionary packs
from Words. Keys and Launcher share the same dictionary manager. A new pack
refreshes the visible reading without another tap or grade. Keep standalone
downloads and remove only byte-identical, fully replaced private packs.
The bubble opens word chat and offers to
check the sentence. Dictionary credits live in Settings.

2026-12-30 — The lock screen uses custom brushwork for the 28 Arabic
and 46 Hindi letters, including when they appear above a saved word.
Each stroke follows pressure points with repeatable bristle marks.
The brush follows the contours of complete words, including saved
vocabulary. Android shapes each word before painting so Arabic joins
and Hindi vowel signs stay in place across the color change.
Arabic and Hindi shuffle all six accents together, independently of
Home. Each new Arabic or Hindi lock takes the next color for the
large letter, the highlight in the word and its sound in the
pronunciation. The current color and remaining order survive redraws
and service restarts. A new shuffle never starts with the last color.
Chinese and Japanese use lighter brush texture on the large character
and each group in the word. Tone colors and furigana pairs stay
independent of the accent. The readings and meanings stay in plain type.

2026-12-30 — Examples should make the intended sense clear from
the sentence alone. When the editor uses a direct AI suggestion, it
checks for a clue outside the target and drops that field before display.

2026-12-30 — Settings has six accent swatches (`home.accent`). Blue
remains the default. The highlighted word and gloss share this color.
Revealing a sentence preserves its brightness and typography. The
sprout and brain use the same mint and rose icons, outline and check
as Ask. TalkBack reads each status by name. The gloss has space for a
second line. Synced changes refresh the selection in place.

2026-12-30 — Tap the flags in Settings → Review languages to toggle
each language immediately. French starts enabled. The selection filters
Home, app gates and the screen command. `words.review_languages` takes
a list such as `["fr","ko"]`. An empty list pauses reviews.
Revealed letters use Keys' breakdowns for Hangul, Devanagari, Arabic
and Han characters. The character view leaves out the source word.

2026-12-29 — Home automatically requests a missing picture on reveal
for the prompt sentence of a meaning Words flags for repeated misses.
Words rechecks eligibility and the sentence before drawing. Saved picture
IDs survive download errors. A failed drawing can retry on a later reveal.
Swiping, grading and sync never order pictures. Home has no picture action.

2026-12-29 — Routine study sync sends grades without card content.
Explicit saves and Mark known for a meaning use the Words edit endpoint
with the original revision. Removed meanings are listed by ID. An
unavailable edit endpoint leaves the save queued locally.

2026-12-29 — The first sync uses the cards from Words. Launcher keeps
unlinked drafts locally and checks the original cards before saving the
full set. An edit stays tied to the revision the user saw.

2026-12-29 — Home and word chat use one answer per example. Synonyms
remain in the editor. Cards with multiple meanings use a sentence
prompt for the language being learned. English is the answer language. Whisper listens
for changes in quiet speech while ignoring steady low-level noise.

2026-12-29 — Word chat fills the screen. Back returns to the same
answer. Opening chat, resetting, closing, dictation controls and
answers give tactile feedback. The meter shows quiet sounds on a
logarithmic scale and keeps equal samples from consecutive buffers.

2026-12-29 — Tap a word in a revealed sentence and choose Add to
Learning. The shared core saves its headword and syncs it to Words
with the sentence as a temporary hint for the first meaning. Words
writes a new example. Saving leaves the current review untouched. Opening the lookup again
checks its current status. Known words can return to learning.

2026-12-29 — Edit card opens only the meaning under review. Save card
updates it by ID and keeps concurrent changes to other meanings.
View all meanings opens the set, including known cards. A single
meaning has Manage cards. After reveal, tap a word in a sentence to
look it up, hear it or ask about it in context. The toolbar speaker
plays the sentence. Word chat starts with suggestions and no greeting.

2026-12-29 — The short meaning sits above the highlighted word in
a sentence prompt. English sentences appear as plain text above the
grade buttons.

2026-12-29 — Home uses the highlighted Words sentence as the prompt
for a word with several saved meanings, including retired siblings.
The first tap reveals English and one example without repeating the
prompt. Tapping the meaning hides or shows the example. A late download
refreshes the same closed card and leaves an open answer alone.

2026-12-29 — The first download can include grades on secondary
meanings even with an empty profile.

2026-12-29 — Home exchanges saved cards and newer split schedules with
Words at `/deck/study`. Stable server IDs map to existing on-device
schedules. A response cannot overwrite an edit made while it was in
flight. Linked picture IDs include exact examples and word illustrations.

2026-12-29 — Generated cards and suggestions use one sentence per
distinct usage. Interchangeable synonyms share an example. The first
sync with the new sets refreshes old automatic cards once. Existing
meanings keep their schedules and known flags. New splits get new
local ids. Plain translation overrides and restores remain local.

2026-12-29 — Mark known and holding Easy retire the current meaning while others
remain. On the last one they mark the word known across synced apps.

2026-12-29 — The English highlight uses color alone to keep line breaks. Longer
examples scroll above the grade buttons. The picture
can still be swiped on its own. Dismissing the answer or leaving the card
closes the examples.

2026-12-29 — Words looks for the matching Larousse French–English entry
when preparing French cards and when previewing a suggestion in Edit
translation. The writer and checker use the same search result. If no
entry matches, the usual AI review continues. Saved sets still open offline.

2026-12-29 — Home claims upward swipes that start on the word before
the review can start scrolling. The drawer opens during the gesture.
The example area still scrolls and sideways gestures keep their actions.

2026-12-29 — French gets four of five eligible Home turns. Due French
words come before French practice from previous days. Other languages
rotate on the fifth turn and fill gaps. The study language limit still
applies. App gates and the screen command use their own due-only mix.
The keyboard, dictation and wallpaper keep their own selection rules.

2026-12-29 — Words prepares and independently checks groups of meanings
and translated examples for all Learning entries. Launcher downloads
prepared cards after sync and keeps corrections, custom cards and explicit
restores. The first card uses the existing word schedule. Later meanings
open one at a time after a grade or Mark known. Saved cards open
offline. Original cards retain Edit translation and editable suggestions.
An existing illustration stays paired with its sentence and matching label.

2026-12-28 — Home uses the reviewed sense for noun articles and grammar
symbols. Home Ask animates while waiting and streaming. It gives light
feedback at the start and on success. An upward swipe on a panel that
fits opens the drawer. Long threads keep their own scroll gestures.

The optional **Hear word** shortcut speaks the last word actually drawn
by Lock screen letters after a normal system unlock. No second prompt or
Home panel. A regular unlock remains silent. No vocabulary saved to disk.

2026-12-28 — Saving one group keeps the shared grade.
Split cards keep separate schedules and can be restored to the
original. Each example has a sentence, optional English translation and
matching gloss. Swipe the sentence or picture to page through them.
The shared word picture stays intact. Chat and sentence audio use the visible example.

2026-12-28 — A review keeps the word and grades in their original
positions as the example and picture load. The picture uses the space
above the word when it fits.
Holding the sentence selects text without speaking, dismissing or grading.

2026-12-28 — **Chat** opens a conversation with five starter questions.
The reset icon starts a fresh thread and clears the word chat draft.
The first question includes the card's language,
displayed form, reading, meaning and example when available. Opening
chat alone sends nothing. The learner can check a translation, ask for
usage, type or dictate. Back returns to the same review and preserves
its grade, any picture and the Home Ask draft. LLM keeps answered chats.

2026-12-28 — Back on plain home steps through the last three words
graded or skipped on this visit, most recent first. Browsing leaves grades
intact. The original grade is highlighted. A sideways swipe or tapping that
grade returns to the live word unchanged. A different grade replaces only
that answer and returns to the live word. Keys preserves the original review
time and checks for a newer answer before saving. Only the first grade on a
skipped word adds to the daily count. An open answer, picture or menu closes first.
When a settings refresh changes the word on screen, grade buttons follow it.

2026-12-28 — Home prepares the saved edit, example and cached picture
off the UI thread before reveal. The edit wins, then the cached picture
meaning, then the Keys dictionary. A late picture or server refresh cannot
replace a visible meaning. Reopening the word uses the updated cache.

2026-12-28 — The clock, widgets, strips and pins fade out together when
a review picture appears and fade back together on dismissal.
The grades stay available.
Home keeps any unsent Ask text. A text-only example or a failed image
download leaves the controls in place.

2026-12-28 — A clear 18 dp upward swipe on home starts opening the
drawer during the gesture. The entrance takes 130 ms. A small motion
still permits a tap, a held pin still moves, and Sketchpad keeps its
drawing area. Swiping up on a grade opens the drawer without grading.

2027-01-01 — A word tapped in a sentence shows its grammar icons beside
Hear, Chat and Close. The Keys core reads the sentence: *en* and its
participle open as one phrase with the gerund icon, and the looked-up
headword decides words with two readings (*porte*). Undecided words
show no icon. The phrase's meaning joins the two Words readings
(“while” + “coming in”). When they don't join (*en courant*), the
verb's meaning stands alone. Saving the phrase saves the verb. Sentence
cards take their icons from the form in the line. The highlight looks
for a whole word, so *en* no longer lights up inside *entend*.

2026-12-28 — Adjacent grammar icons have an 8 dp gap. The buttons
stay 48 dp tall. Only the selected icon and its explanation show
until a second tap or the five-second timeout restores the group.

2026-12-28 — Home waits for a tap before showing or announcing the
English answer. Readings and all three grades stay available. A tap
speaks the word and shows its meaning and tools. Back, Home, a tap
elsewhere or leaving Launcher hides them. Grading requests one short
click through the vibrator, with Android feedback as a fallback.
Home no longer reads copied text. Drawer search no longer shows a
dictionary card. Copying a word or handwriting still works.

The Keys core supplies grammar for the displayed word, including form
notes matched to the lemma. The toolbar shows specific clues such as
infinitive, imperfect and transitivity in place of the verb bolt. A tap
explains a symbol. Translation suggestions try the Words server's
Command Code route to DeepSeek first, then the API key. Ask is unchanged.

2026-12-30 — After unlock, the last lock screen word replaces the date
while Home Ask has focus and the keyboard is visible. Typing keeps it
there. Closing the keyboard restores the usual row. The last app stays
available on the right. The word stays in memory until screen off or
wallpaper removal. Tap the word or speaker to hear it. The mint sprout
sets Learning and the rose brain sets Known for both saved words and
built-in examples. The selected icon gets a matching outline and
checkmark. Both have 48 dp touch targets. Ask preserves the draft.
A sync removes Known words, even the current wallpaper
example. Learning words take one turn in the personal rotation.
Settings can restore examples hidden locally by older versions
without overriding Known. Opening Ask sends nothing.

2026-12-28 — With Clock off, two equal rounded bubbles above Ask show
the local weekday and date on the left and the last app on the right.
The 8 dp gap matches the space between Ask and its buttons.
The app's icon and name are centered in one button. The date is
read-only and refreshes at midnight and on return to home. Clock on
keeps the date at the top and gives the last app the full row.
Hidden and private apps stay out. Without a previous app, the shortcut
is absent. A transient Google Scene Viewer activity counts as neither
a previous app nor a visit for drawer ranking. Google Search still counts.

2026-12-28 — Home review and wallpaper descriptions
omit language labels. Home reserves room for the tools so revealing
them leaves the word in place. Tap the word to play or replay it.
Tap a grammar symbol for its label. An outside tap hides the tools
and still reaches the tapped control. Back and Home also hide them.

2026-12-27 — Home no longer displays the daily review count or moves
the buttons after the first grade. Swipes wait until the skip or
drawer threshold before canceling a button tap. A failed grade write
shows a short error. The Keys review schedule is unchanged.

2026-12-27 — Tapping the word speaks it and shows tools inline on
black. Home keeps one short meaning and one row of grades. No pop-up
card or More list. Grammar symbols use the core's dictionary labels
and screen tags, with Tube's artwork and a cube for nouns.

The ⋮ menu offers Mark known, editing and Chat.
Local edits use the saved headword and language.
Only Save applies a suggestion. Use automatic translation
removes the edit. Launcher reads the Words server's `/stuck` list and
caches its examples and pictures locally. Closing the tools stops polling.
Neither editing nor loading a picture grades a word.

2026-12-28 — The microphone inside Ask keeps the keyboard down. A pause
or the arrow submits the final transcript once. A rejected question stays
editable. Tapping the field opens the keyboard, whose dictation settings
are independent. Cancel, Back, Home and leaving Launcher stop capture.
Ask requests microphone permission on the first tap. Android's
on-device recognizer uses the device language. Missing speech packs
fall back to the local ccez-whisper service. The preview follows the
last three lines and ignores empty interim results. Whisper samples up to
four seconds of recent speech when idle, then transcribes the full recording
on finish. Audio and previews stay on the device. Only the final question
goes to ccez-llm.

2026-12-27 — **Lock screen letters** in Settings opens the system live
wallpaper picker. The optional LetterWallpaper draws one letter, word,
reading and meaning on black. Android owns the clock, lock and fingerprint
reader. Use the small top clock. One turn per lock cycle, unchanged on a
second wake while locked. All four scripts use local ccez-words Learning
lists independently of home review filters and dates. Arabic (28) and
Hindi (46) cycle through their remaining new alphabet examples. With
saved words in that language, every other turn draws from its Learning
list. Either list can run alone. The highlight includes vowel marks
and conjuncts. On the wallpaper, the matching sound
shares the letter's color. Brackets mark that span in the alphabet
examples and the offline guides built by `scripts/tools alphabet-readings`.
They never appear in the displayed text. Unaligned readings stay neutral. A connected list with no Chinese or Japanese
Learning words skips the corresponding language. An unconfigured
launcher without these lists uses offline examples. Wallpaper preferences
keep the turn, unlock state, shuffled accents and hidden example IDs.
Changes to words and dictionary installs refresh the in-memory cards on
a background thread. A word already on screen stays through unlock
unless a vocabulary update removes it from rotation.
`launcher status` reports counts in `lock_words`, without vocabulary.

Chinese pairs each character with pinyin in the ccez-lang tone colors
(red, orange, green, blue or neutral gray). Japanese pairs kanji and
furigana in alternating pink and blue. Bare kana stay on the word line.
The core selects the reading. For adjacent kanji use the exact spelling
and reading from JmdictFurigana where available. Keep grouped readings
together when the dictionary cannot split them. To rebuild the alignment
and KANJIDIC2 gloss asset, see `scripts/tools letter-readings` and
`app/src/main/assets/licenses/letter-readings.txt`.

LetterArt shapes Arabic words with [Lateef Bold](https://github.com/google/fonts/tree/main/ofl/lateef)
and Hindi words with [Tillana SemiBold](https://github.com/google/fonts/tree/main/ofl/tillana).
Chinese uses [Ma Shan Zheng](https://github.com/google/fonts/tree/main/ofl/mashanzheng)
and Japanese uses [Yuji Syuku](https://github.com/google/fonts/tree/main/ofl/yujisyuku).
The bundled fonts include their full character sets for words added after
installation. OFL notices ship in `app/src/main/assets/licenses`.

The wallpaper leaves room above the system sensor. Previews do not
move the sequence or populate Ask. Lock screen examples have no effect on grades.

2026-12-27 — Home shows Chinese and Japanese words in large type with
readings in place of the language label. Home puts tone-marked
pinyin above each Chinese character and furigana above Japanese kanji.
Japanese uses the same pink and blue pairs as the lock screen. Only
an exact spelling and reading match can split a group of adjacent
kanji. Plain kana stay white and do not advance the colors.
A tap gives haptic feedback and plays the word. The Keys core supplies the
readings through `stripWords` and `rubySplit`. Grades work during a
dictionary download. Tapping retries a failed background download, as
does `launcher sync <lang>`. Opening or closing tools never grades.

2026-12-27 — Home opens to word review. One word at a
time, with Again, Good and Easy on home. Their
icons are pink, mint and sky blue, with white labels on dark buttons.
A sideways swipe skips without grading. Hold the word to copy or
hold Easy for Known. The Keys core supplies
one word through `homeReview`, due words first and then extra practice
excluding today's grades. `words.count` controls the due batch size for
app gates and `launcher screen`. Zero turns home review and gates off.
`words.review_languages` controls the languages. Shared vocabulary and
review history require the same reachable Words server as Keys.
When only the Mac has access, `launcher pull-words` streams its downloads
to the core via adb (`syncWordsVia`). Local changes stay pending until
the next two-way sync.

Speed check on the optimized review build (arm64 emulator, host graphics,
best of five with `am start -W`): 105 ms cold, 53 ms back to home.
Open Settings before each cold stop. With home in front Android could
restart it automatically and report 0 ms for the already running activity.

The pencil beside Ask switches to Sketchpad. The check, Back or leaving
home returns to words. A drawing never takes touches in review. In
Sketchpad start drawer and notification swipes on a strip, Ask or a pin.
`home.draw` controls the button. A hold still opens Settings. A tap
marks a dot only within 3 s of a line. Colour, Undo and Clear appear
after a stroke. Undo brings a cleared page back. Strokes are kept in dp
from home’s top left in `files/launcher/drawing.json` and included in
`launcher backup`. The app opens the store before the first composition
so a cold start keeps the saved page. The status bar's date and AM/PM are Samsung's:
One UI 9 shows them only through Good Lock's QuickStar (SystemUI asks for
its plugin before it reads either setting), never from adb alone.

What's drawn can be read and kept (owner, 2026-12-27: "it should use OCR
to detect what I typed so I can copy it in a note in ccez-keeps"). Copy
words puts the text on the clipboard; Send to Keeps makes a note of the
words and the drawing, on Keeps' Sketches tab. The drawing stays on home.
If recognition waits a minute for the model, Keeps gets the drawing alone.
The words are read from the strokes, not a picture (ML Kit digital ink, on
the phone, about 20 MB on first use), a written line at a time, in the
phone's language only: French or Japanese handwriting reads as English on
an English phone. The strokes go over as strokes, thinned and fitted to
Keeps' 3:2 page (its action `dev.cstraka.keeps.action.SKETCH`); without a
Keeps that has it, the button isn't there (InkRead.kt, InkTest,
DrawOnHomeTest). The release build keeps WorkManager's Room
database, the ML Kit registrars and digital ink classes through shrinking.
Checked on the emulator with the signed, optimized APK. A cold start
succeeded and Copy words pasted the handwritten "HI" as "HI" with no
`ink-read-failed` in the log.

To send a separate sketch without opening or editing the saved page,
`bun scripts/launcher.ts send-sketch drawing.json` takes the `drawing`
object from a Launcher backup. The shell-only command uses the same
handwriting reader and Keeps intent as the button.

Drawer search defaults to apps only. Exact names rank first, including
apps below the divider. Turning off **Search apps only** restores sums,
conversions and settings pages. Launcher no longer
reads contacts. Older backups can still be restored.

Hold an app or search result to choose **Hide** or **Move to Private**.
Hidden apps stay searchable and appear A–Z below the last normal row.
Private apps stay off home and out of drawer search. On upgrade, old
fingerprint-protected entries stay in Private. Other hidden entries
move below the divider. The existing lock setting applies to Private.

Live speech prepares Android and the paired Mac in parallel. Warm-up
uses only a language tag. An installed offline voice gets priority on
Android. On a tap, the Mac gets 120 ms to start when Android is ready.
Both speak at normal speed. Only the latest tap plays. Keys → Learning →
Use Mac voices controls Mac speech across apps.

The home app is named Launcher. Ask opens conversations in LLM.

Layout saves verify the previous file before rotating the backup. A failed rotation
leaves the primary intact, and later changes retry the save.


My apps opens from Settings or `launcher my-apps`. It uses the private Dash
directory when available, caches the last response and can open visible
personal-profile entries through the same gate as the drawer.

2026-12-11, later: three of the review's design notes, each with the
owner's yes that day. (1) Back in the drawer goes one step at a time: with
a search typed it clears the search and the next one closes the drawer
(it closed the drawer whole); from the hidden space it goes to the
drawer's list, then home (it went straight home; nothing here recorded
that as wanted). (2) The hidden space, with its fingerprint setting on,
locks again whenever the launcher is left: a hidden app opened, another
app, Recents, the screen off (`PrivateLock`, shut on the activity's stop;
it stayed open as long as the drawer did, through a hidden app opened and
closed). Something over the launcher that doesn't take its place, the
fingerprint prompt included, leaves it open. (3) An app's menu has no row
that does nothing: no grey "Pinned" for an app already on home, no
Uninstall for a system app (Android can't remove one; its updates come off
from App info). The rows are a list now (`AppMenu.rows`, unit-tested).
Checked on the emulator with real edge swipes and, for the lock, a PIN set
for the check and Android's own prompt: unlocked, a hidden app opened,
back, locked. UI tests backClearsATypedSearchThenClosesTheDrawer,
backFromTheHiddenSpaceGoesToTheListThenHome (HomeGesturesTest) and
HiddenLockTest; unit tests AppMenuTest. Not checked: a fingerprint on the
S24. Unit tests 70, UI tests 47 (`scripts/check.sh` on launcher_avd), all
pass, the perf gate with them this time (cold start 522 ms, return to home
124 ms, z quieter for a moment). A first run of the gates lost one UI
test, the server field's in ReviewFixesTest, to Compose's own
"performMeasureAndLayout called during measure layout" under load: alone
it passed three times of three, and the second full run was clean. Built
on ccez-keys 2e24454. Released as v0.1.88.

2026-12-11: the owner's report and a review. "I can swipe left on the
launcher and it will close nothing which is weird. Like it plays the swipe
animation and takes me to the same page I was just on": home had no back
handler of its own, so Android took a back swipe on home for "leave this
app", played its close animation, finished the activity and started home
again. Home now always holds one (MainActivity): back does nothing on
home, and the drawer, the hidden space, Settings, a folder or menu and the
Ask panel still close on it first. On the emulator with real edge swipes:
before, a finish and a new activity in Android's event log; after, no
lifecycle event at all. Two UI tests press back through the window and
fail without the fix. From the review: the home button closes a folder or
widget menu left open (it stayed up over home); the status and navigation
bars keep light icons whatever the phone's theme (dark and unseen on black
with the phone in its light theme); the clock reads the time on every
return to home (its wait for the next minute doesn't count time asleep);
sums put the sign after the power (-2^2 is -4) and conversions take km/h
and m/s by name; `shots.sh` waits for home before a shot (on a busy Mac it
shot the camera, then home for every screen) and the four goldens it makes
are new; code nothing used is out (an app matcher, a shortcut counter, the
drop's edge moves). The clock follows the phone's 12/24-hour setting since
v0.1.85, AM/PM small beside the digits. Unit tests 67, UI tests 43
(`scripts/check.sh` on launcher_avd), all pass. The perf gate did not: z
was under other jobs (load over 40), and v0.1.85 measured the same on the
same emulator in turn (best cold start 1006 ms, this build 990 ms).
Released as v0.1.87.

2026-12-04: rebuilt on ccez-keys 0602781 (ccez-lang-core v0.2.2): a
Japanese word is saved and looked up under one spelling whatever the
script (ねこ → 猫, 下さい → ください), as in every other app.

2026-12-03: the drawer by use (owner: "the apps that I most recently use
to hover the top of my app drawer and apps I rarely use to go to the
bottom"). Each time an app came to the front in the past two weeks
counts, worth half as much a day later (`UseRank`, AppUse.kt; back in the
same app within a minute is one visit): apps used today or every day sit
at the top, ones last used weeks ago near the bottom, never-used ones last
in A–Z. From Android's usage record when allowed (it is on the owner's
phone), else launches from here (kept on disk either way). Read on each
return to home, only what's new; the drawer takes it as it opens and
keeps that order while open (a reorder under the finger would also scroll
the grid off its top). `drawer.by_use` (Settings "Drawer by use", default
on) turns it back to A–Z. Search and the hidden space keep their order.
Released as v0.1.82: v0.1.81 was tagged on a fleet snapshot commit
(9483873, not on main), so main's own 81st commit couldn't take that number.
Checked on the owner's phone (the usage record read in 37–60 ms, 43 apps;
used apps on top, never-used ones last in A–Z). Unit tests 67, UI tests 40
(fleet, a fresh emulator), all pass.

2026-11-18 late: Ask answers on home (owner: "an AI chat that I can do
right on the home screen that resets after a certain point of
inactivty"). A question goes to ccez-llm's `AskService` (a bound
service with a Messenger; only apps holding its `ASK_FROM_HOME`
permission may bind: ccez-llm's own key, or this app's release
certificate by `knownCerts`). ccez-llm answers with its own DeepSeek
route and keeps the thread in its history; this app holds no key and no
model code. The panel opens above the last app and grows up to
just under the optional clock, over the
strips between; it streams, shows up to three sources and keeps
follow-ups in one thread. It clears after
`ask.reset_minutes` (default 5, 1–60; Settings "Ask resets after
(min)") without activity, when the screen goes off, on back, on a swipe
down and on the close mark. "Carry on in ccez-llm" opens the thread
there (`ccez-llm://chat?id=home-<id>`). A failed answer shows its reason
in words and Retry. Without a ccez-llm that has the service, Ask falls
back to the old `ccez-llm://send?text=` link. Checked on the emulator
with a debug ccez-llm through the Mac: answer, follow-up, carry on (both
exchanges in ccez-llm's history), and the idle, screen-off and back
resets in the log. Not checked: the release-signed permission on the
phone, and the ccez-keys key route. Unit tests 62, UI tests 32 (on a
fresh emulator through fleet: `scripts/fleet-check.sh`).

2026-11-18 night: a status strip and screen for z (owner: "a widget on my
phone that has the fleet status and the game build thing to send build
requests"). The feed is ccez-dash on z (a private repo, over the tailnet
only); the launcher reads it when `dash.server` is set and shows nothing
otherwise. Strip: machines with their jobs, what runs by project and the
queue, the two worst problems, each game's Play build with a rebuild
button. A tap opens the rest: the night's check, Carbon, Claude's week,
AI watch, Keep z quiet. Checked on the emulator against the real feed
(its DNS set to MagicDNS so the tailnet name resolves, as on the phone):
a tap on HLH's button built HLH on z (`Building · assets`, then fresh);
a second ask was refused; Keep z quiet held z in fleet and let it go.
A home-screen strip rather than an Android widget: home is this app, and
a strip has buttons, live refresh and the full screen behind it without
a second app. Unit tests 59.

2026-11-18 evening (v0.1.67): an updated app kept Android's robot icon
until the launcher restarted (Ccez YT after each self-update). A
refresh dropped the package's icons before the new list was in, and a
cell drawing in between read the replaced APK. Now its icons go after
the list, are drawn from the current entry, a draw that raced the
change isn't kept, and an entry whose APK is gone is listed again.
Checked on the phone: five reinstalls of Ccez YT with home showing kept
its icon (the old build showed the robot three times in three). The
app is named Ccez Launcher, like the owner's other apps.

2026-11-18, the owner's two reports and an audit: the pinned row's
icons come with their names on the first frame after a restart (saved
on disk, the memory cache read at once, only an updated package's icons
dropped); drag to move rebuilt (the row makes room, a quick drop moves,
a rest over an icon makes the folder, one gesture handler for the grid,
a buzz on lift); from the audit: a widget that fails can't crash home,
app-list refreshes run in order, icon decodes four at a time and the
cache sized by bytes, search regexes made once, home words keyed, the
updater's single run and SHA-256 signer check, errors logged (and to
logcat) where they were dropped, a black window before the first frame,
no activity restart on rotation or font scale, "Set as home" re-checked
on return, `check.sh`/`perf.sh` refuse anything but an emulator and
`build.sh` won't make a new key unasked. Unit tests 53, all pass.

2026-11-14, second pass on the review fixes (unit tests 48, all pass;
instrumented tests compile, not run: no emulator this pass): the moved-cell
tests now tell the fix from the bug (the held cell's menu is titled with
the app it shows; a tap after a move launches that app); French clock
hours and minutes are feminine (vingt et une heures, une heure une);
layout saves run on their own thread, in order, the last change winning;
the server field is also saved when Settings closes; number settings use
icons; a pinned app no longer listed is named, not shown as its package;
`release.sh` refuses uncommitted ccez-keys data, Cargo.toml or Cargo.lock
too, and the core build reruns when they change.

2026-11-14, review fixes (unit tests 45, all pass; instrumented tests
written, not run: no emulator this pass): dock cells act on the pin they
show after a move or a late app list; the word gate keeps every touch;
the clock speaks the current time and changes language at midnight; an
app missing from one listing keeps its pin while still installed, and
folders tidy after uninstall, hide and `folder` (a new one-app folder is
refused); widgets sized in dp, together at most a quarter of the screen;
pinned widgets ask Android's bind permission instead of being dropped;
Continue counts only drawer apps; Ask drops focus on send; home words
fetch only in front; clock words fixed for de, zh, ko, fr, es, it, pt;
icons with spoken names for Save, Dismiss, Pin and Back; settings without
helper lines; 48 dp touch areas; layout saves synced with a `.bak`
fallback; stack traces in the log; `launcher restore` prints the phone's
answer. Open: the golden for settings needs a fresh
`scripts/shots.sh` run on launcher_avd; the S24 checks below still stand.

2026-11-12: agent commands for the layout (see "Run by agents"): apps,
pins, pin/unpin/move, hide/unhide/hidden, folders, gate, open, home,
drawer, shortcuts, pin-shortcut; `LAUNCHER_SERIAL` takes host:port for
wireless debugging over the tailnet. Unit tests for matching and every
layout change (LayoutOpsTest), instrumented tests through Control
(AgentCommandsTest). `open`, `home` and `drawer` start activities from the
provider; that works on launcher_avd (API 36, the home role held) with
another app in front — the S24 isn't checked.

2026-11-12, branch `look` (not merged, waiting on the owner's yes): one
refined look. One grid (20 dp margins; dock and drawer icons land on
them), a thin left-aligned clock, filled pill fields for Search and Ask,
six pins in one row on a phone (`dockColumns`), search results with app
icons and the kind on the right, quiet hairline-split app menu with the
app's icon, word cards with lighter chips, home words that wrap their
meaning on screen and keep apart (spacing follows the font size), and the
drawer rising in and sinking out. Behaviour and gestures unchanged; all
gates passed on launcher_avd (23 instrumented tests), goldens updated
except `home-widget.png` and `gate.png` (unchanged screens' code).

2026-11-12, from the owner's S24: the drawer no longer focuses search or
raises the keyboard on open, and a swipe up on the pinned row, the Ask
field or the Continue strip opens the drawer as on empty home (a hold
still lifts a pin). UI tests for both (`HomeGesturesTest`), all gates
passed on launcher_avd.

2026-11-11, after the build: rebuilt on ccez-keys 9f87bb3, so words are
saved and looked up by their dictionary headword (ccez-words/PLAN.md) and
cards show short form tags. Checked on launcher_avd by hand: drawer,
search, calculator, hidden space and the app menu are this launcher's (the
first screenshots were the emulator's own launcher: the connected tests
uninstall the app, scripts/check.sh now reinstalls it before any shot);
hiding an app leaves the open drawer at once. Installed on the owner's S24 as the home app.

Stage 1 shipped 2026-11-11 (first tagged release; one release per stage).
Everything under "Stage 1" above and "Built in from the start" is in:
settings in one watched JSON with `scripts/launcher.ts get|set|log|dump`
over adb (shell-only ContentProvider), layout backup/restore validated
before writing (tested round-trip and bad-backup rejection on the
emulator), self-update from GitHub releases (`updates.self`, off unless
set), edge-to-edge + predictive back, adaptive columns and a beside-home
drawer in wide landscape, TalkBack labels, large-font checked. Perf on
launcher_avd (arm64 emulator, software rendering, busy host — tripwire
numbers only): Macrobenchmark cold median 471 ms (min 388),
return-to-home median 180 ms (min 109); `am start -W` best 256 ms /
61 ms on a quiet run. Baseline in `perf-baseline.json` (700 / 150 ms,
gate at +25% in `scripts/perf.sh`); replace with S24 numbers on the
owner's install. Gates run per stage on launcher_avd (`scripts/check.sh`):
unit tests, instrumented tests, screenshots in `screenshots/`, perf.
Notes: the overlay truce is launcher-side only (it broadcasts
`HOME_VISIBLE` to uk.ccez.keys and reports `home_visible` in status);
the keys overlay still needs its own front-app check for
uk.ccez.launcher, in that repo. Private space and the second profile
are coded but untested here (this emulator has neither). The S24
One UI/Recents check and the "delete the word widget" call wait on the
owner's install.

Stages 2–6 shipped the same day (see each above), a tagged release
each. Gates: unit tests, 18 instrumented tests, screenshots, perf —
run per stage on launcher_avd. What remains is all owner-side or
another repo's: install a release on the S24 and fill in the One UI
gesture/Recents findings and real perf numbers; check the second
profile and Private space on that phone; the keys overlay's front-app
check (in ccez-keys); a read-only state surface in ccez-tube for the
last video's title and minutes listened; and hearing the clock speak
(emulator tests stay silent). The signing key lives in
`~/.config/ccez-launcher/` (made once by `scripts/build.sh`) — back it
up; a new key means uninstalling the launcher and its layout.
