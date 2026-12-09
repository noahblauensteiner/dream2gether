# Backlog

Pilot: Claude. Pulls the top open item, builds it, logs it with a timestamp in [log.md](log.md),
commits, pushes.
Specs live in [docs/](docs/). Each item is done when its checks pass and its tests are green.

**Status:** ⬜ todo · 🔨 doing · ✅ done · ⏸ waiting on you (Noah) · 🚫 blocked

**Ground rules**
- Never commit real recordings or a real space folder. Tests use synthetic data only.
- The app gets no network permission. Everything runs offline.
- Real-voice testing happens on your devices, never in CI.

## V1: M0b Mac + Obsidian (epic, now)

Goal: run the whole thing on your MacBook (M5, 24 GB) and see it in Obsidian. Everything runs
offline on the Mac (whisper.cpp and llama.cpp with Metal). The old items B-005–B-008 and B-011
are folded in here.

| ID | Item | You can try | Status |
|---|---|---|---|
| B-020 | **Vault + dashboard.** `d2g init-space` creates a vault: `space.md`, folders, a CSS snippet, a moments dashboard (Bases: cards by month, category, ⭐), and a "Start here" note. `d2g demo` fills it with synthetic October nights. Mac setup guide (Homebrew, one build command). | Open the vault in Obsidian and browse the dashboard | ✅ |
| B-021 | **Typed chat → moments.** `d2g process-transcript chat.txt --by <you> --at <date time>`. Local LLM via `llama-server`, output forced to a JSON schema. Date resolver ("on Saturday" → date), extraction prompt v1, `generated_hash`. Fake-LLM tests in CI. | Write a pretend bedtime chat and see moment notes appear | ✅ |
| B-022 | **Voice memo → moments.** `d2g process memo.m4a`: ffmpeg → whisper.cpp → transcript, then B-021. Audio copied into the vault, so the night note plays it and each moment shows its ▶️ time range. | Drop in a phone or Mac voice memo | ✅ |
| B-023 | **Record on the Mac.** `d2g record`: records from the Mac mic, stops on Enter, after ~3 min of silence, or at 30 min, then processes. The auto-stop logic lives in `core`, so Android reuses it. | Talk at night next to the MacBook | ✅ |
| B-024 | **Month recap page.** `d2g recap 2026-10` writes `months/2026-10.md`: stats computed in code, a title and journal from the LLM, highlights, and the month's moments embedded. Your journal edits are kept on re-run. | Open "October Wrapped" in Obsidian | ✅ |
| B-025 | **Re-process a night.** `d2g reprocess <night>` runs extraction again (new model or prompt). It replaces only moments whose `generated_hash` still matches, so moments you edited stay. | Edit one moment, re-process, see it kept | ✅ |

## V1: M0 Foundation & laptop test

| ID | Item | Done when | Status |
|---|---|---|---|
| B-001 | Repo skeleton: Gradle multi-project (`core`, `cli`), Kotlin/JVM, version catalog, `.gitignore` that blocks audio and space folders | `./gradlew build` green | ✅ |
| B-002 | CI: GitHub Actions builds and tests on every push; a guard fails if audio files appear outside `eval/synthetic/` | Workflow green on the branch | ✅ |
| B-003 | Core model: Space, Night, Moment, Collection, the categories enum, id generation (`s-…`, `m-…-xxxx`) | Unit tests | ✅ |
| B-004 | Note files: write and read space, night, moment and collection notes per [formats](docs/session-file-format.md). The parser tolerates Obsidian edits and keeps unknown content. | Round-trip tests, including hand-edited fixtures | ✅ |
| B-009 | Synthetic eval set: 5 scripted English bedtime chats with expected moments (`eval/`) | Files plus a format check | ✅ |
| B-010 | `d2g eval`: score extracted moments against expected ones (title, date, categories) | Report printed; test on canned outputs | ✅ |
| B-012 | Model bake-off on your Mac: phone-size (~2–4B) vs Mac-size (~12B) LLMs, whisper `small.en` vs `large-v3-turbo`; pick defaults | Results in `eval/RESULTS.md` | ⏸ |
| B-013 | First look: open a generated space in Obsidian and say if it feels right | Your OK | ⏸ |

## V1: M1 Android recorder & archive

| ID | Item | Done when | Status |
|---|---|---|---|
| B-101 | Android app skeleton (Compose, Kotlin, uses `core`). Manifest has no `INTERNET` permission and `allowBackup=false`. CI builds a debug APK artifact. | APK in CI; a test asserts the manifest permissions | ✅ |
| B-102 | Space folder: pick it via the system folder picker, create a new space or open an existing one | Instrumented or unit tests on the file layer | ✅ |
| B-103 | Recorder: foreground service (microphone type), AAC `.m4a`, notification, auto-stop on silence and at the cap, long-press cancel | Unit tests for the auto-stop logic | ✅ |
| B-104 | On stop: write the audio and a bare night note into the space | Test with a fake recorder | ✅ |
| B-105 | Nights list built from the files, plus playback; rebuild the index when the folder changes | UI test or screenshot | ✅ |
| B-106 | Phone test: install the APK, record 2 nights, copy the folder to the laptop, open it in Obsidian | Your OK | ⏸ |

## V1: M2 On-device processing

| ID | Item | Done when | Status |
|---|---|---|---|
| B-201a | whisper.cpp built into the app (NDK + CMake in CI, pinned release), JNI binding behind `SpeechToText`, WAV reader in `core` | CI builds the native library and checks its JNI symbols; WAV tests | ✅ |
| B-201b | Model import: pick a `ggml-*.bin` with the file picker, copy it into app-private storage (never the space), list installed models | Unit tests on the model list; app builds | ✅ |
| B-202 | Decode `.m4a` to 16 kHz mono PCM with MediaCodec (to a temporary WAV) | Unit test on the resampling | ✅ |
| B-201c | "Transcribe" a recorded night on the phone: decode, whisper, transcript into the night note (`status: transcribed`) | App builds; you check it on your phone with B-206 | ✅ |
| B-203a | llama.cpp built into the app (own Android module, hash-pinned source), JNI generation with JSON-schema grammar behind `LanguageModel` | CI builds it and checks its JNI symbols | ✅ |
| B-203b | Language-model import: `.gguf` header check, known phone-sized models, pick by RAM (with B-205) | Unit tests; app builds | ✅ |
| B-203c | "Pick moments" on a transcribed night with the phone's model (core's `NightReprocessor`) | App builds; you check it on your phone with B-206 | ✅ |
| B-204 | Overnight job (JobScheduler: charging + idle) plus "process now"; status tracked in the night note | Tests | ✅ |
| B-205 | Pick model sizes by the phone's RAM | Unit test | ✅ (in B-203b) |
| B-206 | Real-night test on your phone | Your OK | ⏸ |

## V1: M3 Daily use

| ID | Item | Status |
|---|---|---|
| B-301 | Morning "Last night" card and notification | ✅ |
| B-302 | Moment screen: edit fields, ⭐ star, 🙈 private, ==highlight==, 💬 comments | ✅ |
| B-303 | ▶️ Hear-it: play a moment's stretch of the recording | ✅ |
| B-304 | Photos via Photo Picker, copied into the space | ✅ |
| B-305 | Collections: "Add to…", reorder, list canvases (open in Obsidian) | ✅ |
| B-306 | Detect conflict copies and ask which version to keep | ✅ |
| B-307 | Share a moment as a card | ✅ |
| B-308 | Merge two moments | ✅ |

## V1: M4 Recap & export

| ID | Item | Status |
|---|---|---|
| B-401 | Stats engine in `core` (counts, streaks, podium, cast and places), done with B-024 | ✅ |
| B-402 | Month note: generated stats, LLM title and journal; your edits kept, done with B-024 | ✅ |
| B-403 | Recap story screen ("Month Wrapped") | ✅ |
| B-404a | Handover export: core renders `fav-moments-YYYY-MM.md` per [format](docs/journal-handover-format.md); `d2g export` on the Mac writes folder + zip, ffmpeg cuts clips | ✅ |
| B-404b | Handover export on the phone: same bundle, clips cut without re-encoding, shared as a zip | ✅ |
| B-405a | Encrypted backup: core `.d2g` format (chunked AES-GCM, PBKDF2) + `d2g backup` / `d2g restore` on the Mac | ✅ |
| B-405b | Backup and restore on the phone (save with the file picker, restore into an empty folder), plus a gentle monthly reminder on Home | ✅ |

## V1: M5 Habit

| ID | Item | Status |
|---|---|---|
| B-501 | Evening questions: rotation and specials | ✅ |
| B-502 | Bedtime reminder (opt-in) | ✅ |
| B-503 | Optional biometric app lock | ✅ |
| B-504 | Polish: accessibility, dark-room UI, empty states | ✅ |
| B-505 | Warn when an export or backup goes to a cloud folder (Drive, OneDrive…), as [architecture](docs/architecture.md#privacy-guarantees-and-how-to-check-them) promises | ✅ |

## Later (to be broken down when V1 is done)

- **V1.5:** dream list, photo suggestions from the gallery, "one year ago tonight".
- **V2:** Pi bedside box: button daemon, LED, e-ink display, talking-stick mode, Syncthing.
- **Languages:** German, Dutch, then mixing languages mid-sentence.
- **Later:** iOS, our own desktop app (Compose Multiplatform), Year Wrapped, photo book,
  photo-album companion.
