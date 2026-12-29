# ccez-launcher

Owner rules: `~/AGENTS.md`, `~/SWE/AGENTS.md`. The spec and stages are in
`PLAN.md`; keep its Status section current and delete what ships.

- Android only: Kotlin + Jetpack Compose. Word logic comes from the
  ccez-keys core (Rust, UniFFI), never re-written in Kotlin.
- When deciding how to split a French word into cards, consult the matching
  Larousse French–English entry when available. Group synonyms and split
  only common senses that need separate recall. Write original examples.
- Verify on the emulator with screenshots; never the owner's phone unless
  asked. Tests stay silent. The unit and UI tests on an emulator go
  through fleet (`fleet run --snapshot --emulator --cores 6 --
  scripts/fleet-check.sh`): it boots its own, names a hung test, and
  shuts it down. Never leave an emulator or Gradle daemon running on z.
- Commit small, push to `origin main`. Releases are local
  (`scripts/release.sh`).
- This repo is public (owner, 2026-11-12): no tailnet hostnames or
  addresses, phone serials, keys, tokens or personal data in code, docs,
  commits or screenshots. Addresses an agent needs come from env or
  settings at run time.
