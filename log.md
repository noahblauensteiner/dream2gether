# Log

Pilot log. Newest on top. Caveman talk. Times in UTC.

## 2026-12-09 19:30 UTC · B-504 Polish ✅

- Big record button now real button for TalkBack: says "Record" / "Stop recording, 3:12". Long-press action "throw the recording away" in TalkBack menu too.
- Screen dims near black while recording (bedroom stays dark). Back to normal on stop.
- −, +, ✕ buttons get spoken labels. Screen titles marked as headings (TalkBack jumps between them).
- Empty states checked: nights, collections, special days, conflicts all already say something friendly.
- Tests: new label test (bedtime). App checked on CI. Core/cli unchanged (203).
- V1 backlog now done except ⏸ items waiting for Noah: B-012, B-013, B-106, B-206.

## 2026-12-09 19:27 UTC · B-505 Cloud-folder warning ✅

- Export "Save to…" picks Drive / OneDrive / Dropbox / other app → ⚠️ "not this phone, export isn't encrypted" → **Save anyway** or **Cancel** (cancel removes the empty file the picker made).
- Phone storage, Downloads, USB = quiet.
- Backup to a cloud: saves (it's encrypted) + note "keep a copy off the cloud too".
- Share: line under it says the zip goes unencrypted to the app you pick.
- Tests: app view + place tests on CI. Core/cli unchanged (203).
- Next: B-504 polish.

## 2026-12-09 19:25 UTC · B-503 Optional app lock ✅

- Home → **🔒 Lock**: switch on → system fingerprint / face / PIN prompt once → locked from now.
- Locks on cold start and after 30 s away. Rotation doesn't re-ask. Reboot does.
- Hides app picture in recent apps (Android 13+). Screenshots still allowed (share cards).
- Needs a screen lock on the phone, else says so.
- New permission `USE_BIOMETRIC` added to the privacy allow-list on purpose: normal permission, no data, system does the prompt, app only hears yes/no. No new library.
- Found: architecture promises "warn when export goes to a cloud folder", not built → new **B-505**.
- Tests: core/cli 203 green (+2). App lock view tests on CI.
- Next: B-504 polish.

## 2026-12-09 19:22 UTC · B-502 Bedtime nudge ✅

- Home → **⏰ Nudge**: switch on, time in 15-min steps (default 22:30). Off by default.
- Notification "🌙 Favourite moment time?" + tonight's question (special days too). Tap = open app.
- Skipped on evenings this phone already recorded.
- No new permission: inexact alarm (up to 15 min late), no boot receiver. After reboot: set again when app opens. Manifest guard still green.
- Also fixed B-405b CI: a view test ran off Robolectric's screen (test only). Backup screen now scrolls.
- Tests: core/cli 201 green (+4). App nudge view tests on CI.
- Next: B-503 optional biometric app lock.

## 2026-12-09 19:18 UTC · B-501 Evening questions ✅

- Tonight's question picked from the evening date only, so both phones + Mac ask the same thing.
- Order: special day → last day of month ("moment of the month") → Sunday ("weekend") → every 4th night a bank question (15, cycles before repeat) → default.
- Special days: `special_days` in `space.md`, like `06-14 Our anniversary` (+ `| own question`). Birthday → 🎂 question, other → 🎉 "memory of this past year".
- Phone: question above record button, **↻ Another question**, Home → **🎉 Special days** editor. Typos from Obsidian kept, flagged, not lost.
- Mac: `d2g question [--days 7]`, `d2g record` uses it, `init-space --special`.
- Tests: core/cli 197 green (+14). App view tests on CI.
- **Try on Mac:**
  1. `d2g init-space ~/d2g-q --name "N & K" --member noah:Noah --member kim:Kim --special "06-14 Our anniversary"`
  2. `d2g question --space ~/d2g-q --days 14` → see the mix.
  3. `d2g question --space ~/d2g-q --date 2027-06-14` → anniversary question.
- Next: B-502 bedtime reminder.

## 2026-12-09 19:11 UTC · B-405b Backup on the phone + monthly nudge ✅

- Home → **🔐 Backup**: passphrase twice → "Save backup to…" (system file picker) → `.d2g`. Same format as Mac, Mac can open it.
- New phone: pick empty folder → **Pick a .d2g backup** → passphrase → **Restore** → "who's holding this phone?".
- Nudge card on Home: after 5 nights, then 30 days after each backup. **Later** = quiet 1 week. **Already did** = made on Mac.
- Rule in core (`BackupReminder`), tested. Per phone: doesn't know about Mac backups, hence "Already did".
- Passphrase kept only in memory, wiped after use. No new permission (file picker).
- Tests: core/cli 183 green (+4). App backup/restore/nudge view tests on CI.
- Next: M5 (B-501…).

## 2026-12-09 19:07 UTC · B-405a Encrypted backup (Mac) ✅

- B-405 split: **a** = format + Mac (this), **b** = phone + monthly reminder.
- `d2g backup --out /Volumes/USB` → `dream2gether-backup-2026-12-09.d2g`. Whole space: notes, audio, photos, Obsidian settings.
- `d2g restore FILE NEWDIR` → space back, open in Obsidian.
- Crypto: passphrase → PBKDF2-SHA256 (600k rounds) → AES-256-GCM, 1 MiB chunks. Only Java's built-in crypto, no new library.
- Without passphrase: nothing readable, not even names or file list. Tested.
- Wrong passphrase → nothing written. Cut-off / tampered / padded file → refuses. Tested.
- Passphrase ≥ 8 chars, asked twice, never echoed. Backup refuses to sit inside the space.
- Tests: core/cli 179 green (+15).
- **Try on Mac:**
  1. `d2g backup --space ~/dream2gether-demo` (passphrase twice) → file on Desktop.
  2. `d2g restore ~/Desktop/dream2gether-backup-*.d2g ~/dream2gether-restored`
  3. Open `~/dream2gether-restored` in Obsidian: same as the demo.
  4. Try a wrong passphrase once: it says so, folder stays empty.
- Next: B-405b, backup on the phone + monthly reminder.

## 2026-12-09 19:02 UTC · B-404b Month export on the phone ✅

- 🎁 Wrapped → under story: 🔊 clips switch + **📦 Export Oct**. Then **Share** or **Save to…**.
- Same bundle as Mac (`fav-moments-2026-10.zip`): note + photos + clips. Core writes zip straight from space, one file at a time.
- Clips: phone `.m4a` cut with MediaExtractor + MediaMuxer, no re-encode. `.wav` cut in core Kotlin.
- Zip lives in app cache, only leaves via share sheet or Save to…. No new permission.
- File that can't be added = counted + shown, export still finishes.
- Tests: core/cli 164 green (+3: zip, wav cut). App export-row tests on CI. Clip cutter needs real phone (B-106 style check).
- Next: B-405 encrypted backup + restore.

## 2026-12-09 18:58 UTC · B-404a Month handover export (Mac) ✅

- B-404 split: **a** = core + Mac (this), **b** = phone.
- `d2g export 2026-10` → `~/Desktop/fav-moments-2026-10/` + `.zip`. Note + `photos/` + `audio/`.
- Note per spec: front matter + stats, journal, highlights, moments by week, numbers, dream list, album plan.
- Voice clip per moment = same stretch as ▶️ Hear it. ffmpeg cut, no re-encode.
- Private moments, full nights, transcripts: stay home. Tested.
- Won't write inside vault (Obsidian would show moments twice). `--replace` only deletes an earlier export.
- Tests: core/cli 161 green (+13, one with real ffmpeg cut).
- **Try on Mac:**
  1. `d2g demo ~/dream2gether-demo` (if not there yet).
  2. `d2g export 2026-10 --space ~/dream2gether-demo`
  3. Open `~/Desktop/fav-moments-2026-10/fav-moments-2026-10.md` (Obsidian, or any Markdown app).
  4. Demo audio is silent, so clips are empty. For real clips: export a month of your own space.
- Next: B-404b, same export on the phone.

## 2026-12-09 18:50 UTC · B-403 Month Wrapped ✅

- Home → **🎁 Wrapped**: month as swipe story. Newest month first, chips to pick another.
- Pages: cover (month note title if any) → nights + streak → 🥇🥈🥉 podium → first times → cast + places → ⭐ → quote → journal → photos → "see you next month".
- Empty pages skipped. Empty month: 2 kind pages. Private moments never counted (stats engine already).
- Journal comes from month note (`d2g recap` on Mac). Phone writing it itself: later.
- Tests: core/cli 148 green (+2, demo October story). App pager test on CI.
- Next: B-404 handover export bundle.

## 2026-12-09 18:47 UTC · B-308 merge two moments ✅ · M3 done

- Moment screen: **🔗 Merge with another moment…** → pick one (same night first, then nearest date) → asks → Merge.
- This one stays: gets other's story, quote, photos, comments, people, places, ⭐. 🙈 wins if either private.
- Same night: ▶️ stretch grows to cover both. Albums now point to the kept one (once). Other note deleted.
- New `merged:` list in the note (titles taken in). Re-run of the night won't bring the other back (found in test).
- Tests: core/cli 146 green (+2). App merge test on CI.
- M3 all ✅ (B-301…B-308). Next: M4 B-403.

## 2026-12-09 18:44 UTC · B-307 share a moment as a card ✅

- Moment screen: **📤 Share as a card** → picture 1080×1350 (emoji, title, date, story, first photo) + text.
- System share sheet. Leaves phone only if you pick an app. File in app cache, old ones wiped.
- 🙈 private: no share button. Comments + transcript never on card. `==marks==` removed.
- FileProvider: only `cache/share/` folder exposed. No new permission.
- Tests: core/cli 144 green (+2). App share-button test on CI.
- Next: B-308 merge two moments.

## 2026-12-09 18:42 UTC · B-306 sync conflicts ✅

- Both phones change same note before sync → Syncthing makes `x.sync-conflict-…md` copy.
- App + `d2g` now skip those copies when reading. No double moments.
- Home: "⚠️ 1 note was changed on both phones" → screen shows lines that differ (− here, + other).
- Tap **Keep − (in place)** or **Keep + (9 Dec 18:34)**. Other one deleted.
- Only note folders checked (fast). Audio/photos never conflict: written once.
- Tests: core/cli 142 green (+3). App conflict-screen tests on CI.
- CI: B-301…B-303 push ✅ both jobs.
- Next: B-307 share a moment as a card.

## 2026-12-09 18:39 UTC · B-305 collections ✅

- Moment screen: **📚 Add to…** → tap album to put in (✓) / take out. Type name → new album, moment in it.
- Home → **Collections**: all albums/projects/artworks. Open one: ↑ ↓ reorder, ✕ out, tap → moment.
- Order = order of `![[m-…]]` lines in the note. Same in Obsidian.
- Boards (`.canvas`) listed: **Open in Obsidian** (vault = folder name). No Obsidian on phone → says so.
- New file names from the title (`best-food-of-2026.md`), never overwrite (`-2`).
- Tests: core/cli 139 green (+2). App collection tests on CI.
- Next: B-306 conflict copies from sync.

## 2026-12-09 18:36 UTC · B-304 photos on moments ✅

- Moment screen: **📷 Add photos** → system photo picker. No photo permission. Up to 10 at once.
- Each photo: JPEG, max 2048 px, EXIF gone (no GPS in the shared folder). HEIC → JPEG, so Obsidian shows it.
- Saved as `photos/2026-12/m-…-1.jpg`, embedded `![[…]]` in the moment note. Numbers never reused.
- Thumbnails on the screen, **Remove** takes it out + deletes the file.
- Photos don't count as edits (re-run keeps them anyway).
- Tests: core/cli 137 green (+1). App photo-row test on CI.
- Next: B-305 collections ("Add to…").

## 2026-12-09 18:34 UTC · B-303 ▶️ hear a moment ✅

- Moment screen: **▶️ Hear it · 01:00–01:41**. Plays only that stretch of the night's recording, stops by itself.
- Starts 1.5 s early (lead-in), ends 1 s late. Clamped to the recording. No end known → 30 s.
- Tap again → ■ stop. Leave screen → stops.
- Tests: core/cli 136 green (+2). App test for the button on CI.
- CI: B-203c ✅, B-204 ✅ (both jobs).
- Next: B-304 photos via Photo Picker.

## 2026-12-09 18:32 UTC · B-302 moment screen ✅

- Tap moment under its night → own screen. Change emoji, title, story. Save.
- ==Highlight==: select text, tap. Tap again inside → gone. Same `==` as Obsidian.
- ⭐ star, 🙈 private, 💬 comments (your name + day, e.g. `Kim · 10 Dec`). Saved right away.
- New title shows in night list too (night note label kept in step).
- Edited title/story = "edited": re-run of the night keeps it. ⭐/🙈/💬 don't count as edits.
- Typing then tapping ⭐ keeps what you typed.
- Tests: core/cli 134 green (+3 edit tests). App moment-screen tests on CI.
- Next: B-303 ▶️ hear a moment's stretch of the recording.

## 2026-12-09 18:28 UTC · B-301 morning "Last night" card + notification ✅

- Home screen top: card "Last night · Wed 9 Dec" with its moments. Two recordings same evening → one card.
- Still processing / failed / no moments: card says so. Card gone after a day.
- After 01:00 it's still "Tonight": chat after midnight counts for the evening before.
- Overnight run found moments → silent notification "🌙 Last night: 3 favourite moments". Lock screen: only "moments are ready".
- Tests: core/cli 131 green (+4 card tests). App card test on CI.
- B-204 CI: still running at commit time.
- Next: B-302 moment screen (edit, ⭐, 🙈, highlight, comments).

## 2026-12-09 18:25 UTC · B-204 phone works the nights by itself overnight ✅

- Phone charging + idle → job wakes, does waiting nights: transcribe → pick moments. Oldest first, one at a time.
- Only nights this phone recorded (me + this device). Two phones never fight over one night.
- **Process N nights now** button above the list, if you don't want to wait.
- Fails → night note gets `status: failed` + `error: why`. Row shows it. Tap to retry. No endless retries.
- JobScheduler, not WorkManager: WorkManager adds wake-lock + boot permissions. Privacy guard stays green.
- Not kept over reboot: re-scheduled after each recording and app open.
- Try now without waiting: `adb shell cmd jobscheduler run -f app.dream2gether 204` (in `app/README.md`).
- Tests: core/cli 127 green (+2 queue tests). New app test for failed rows. App tests on CI.
- B-203c CI: build ✅, android still running at commit time.
- Next: M3 (B-301…).

## 2026-12-09 18:19 UTC · B-203c phone picks the moments ✅

- Transcribe now goes on by itself: whisper done → frees it → llama picks moments. Same code as Mac.
- No moment model yet, or picking failed: night shows **Pick moments**. Error stays on the row.
- One model in memory at a time.
- Context sized per chat: short night small (4k tokens, less RAM), 30-min night still fits (cap 16k).
- Tests: core/cli green (+3 context tests). New app test for the button. App tests run on CI.
- Real phone run waits for you (B-206).
- Next: B-204 overnight job while charging + "process now".

## 2026-12-09 18:16 UTC · B-203b phone takes moment-picking model ✅ (+ B-205)

- Models → Add model now takes `….gguf` too (llama.cpp). Header must say `GGUF`, else rejected.
- Known phone sizes: Gemma 3 1B (~0.8 GB, 4 GB RAM), Gemma 3 4B (~2.5 GB, 8 GB RAM).
- One rule, both kinds: biggest model that fits phone RAM, else smallest. B-205 done with it.
- Card shows ✓ on speech + moment model in use. Says what's missing.
- `.litertlm` dropped: our engine is llama.cpp.
- Tests: core/cli 122 green. App tests run on CI.
- Next: B-203c "Pick moments" button on a transcribed night.

## 2026-12-09 18:01 UTC · B-203a llama.cpp inside the app ✅
- B-201c CI green.
- B-203 cut in 3: B-203a engine, B-203b model import, B-203c "Pick moments" button.
- llama.cpp now compiled into app (own module). Source from PyPI package, pinned by hash.
- Trap found + dodged: whisper and llama each bring own "ggml" brain parts. Same build = name clash.
  Same app = could mix up at runtime → crash. Now: separate modules + each hides its ggml. CI checks it.
- Bridge: load model, chat in model's own format, answer forced into JSON shape (same shape as Mac).
- Checked C++ compiles against real headers here before CI. CI first try green (build 7 min).
- Same moment-picking code as Mac now plugs into phone (core's LanguageModel).
- Next: B-203b import AI model (.gguf) on phone.

## 2026-12-09 17:37 UTC · B-201c transcribe on phone ✅
- B-202 CI green.
- Recorded night in list → "Transcribe" button → phone unpacks m4a → whisper → transcript in night note.
- Row shows "Transcribing… keep app open", then "Transcribed · 42 lines · moments next". Error → shown in row, button back.
- Writing transcript = `core` (NightTranscriber), same code Mac could use. Night with moments keeps them.
- Name hint for whisper now one shared function (Mac + phone).
- 120 tests here + 6 app tests on GitHub, all green.
- Not tested on real phone yet: whisper speed, memory. → your B-206 test.
- **Try on phone:** add model (Models) → record 1 min → Transcribe → wait → copy folder to Mac → night note has transcript?
- Next: B-203 AI on phone picks moments (big, me split first).

## 2026-12-09 17:20 UTC · B-202 m4a → 16 kHz for whisper ✅
- B-201b CI green.
- Phone records 44.1 kHz. Whisper wants 16 kHz mono. New converter in `core`:
  streams in small pieces (30 min night never all in memory), filters high noise so it doesn't fold into speech.
- Tests: 1 kHz tone stays 1 kHz + same loudness, 11 kHz tone filtered away, piece size no matter, stereo → mono.
- App: Android decoder (MediaCodec) unpacks m4a → converter → WAV file for whisper.
- Shared WAV header code now used by demo, Mac recorder and phone. Less copy-paste.
- 117 tests here + 5 app tests, all green.
- Next: B-201c "Transcribe" button on phone (decoder + whisper → transcript in night note).

## 2026-12-09 17:03 UTC · B-201b model import ✅
- B-201a CI green.
- App: "Models" → "Add model" → file picker → pick `ggml-….bin` → copied into app's own storage (never space folder).
- Checks file before copy: name + whisper header. Wrong file → clear error, nothing copied.
- Progress shown while copying (big files). Remove button.
- App picks biggest speech model your phone RAM allows (8 GB phone → turbo, 4 GB → base…).
- GitHub's code checker (lint) caught my bug: used an Android 13-only call, app supports Android 10. Fixed.
- 112 tests here + 5 app tests on GitHub, all green.
- **Try on phone:** copy `~/d2g-models/ggml-small.en-q5_1.bin` (or any ggml) to phone Downloads → app → Models → Add model.
- Next: B-202 turn m4a into 16 kHz for whisper.

## 2026-12-09 16:42 UTC · B-201a whisper.cpp inside the app ✅
- B-105 CI green.
- B-201 too big → cut in 4: B-201a native build, B-201b model import, B-202 m4a → 16 kHz, B-201c transcribe button.
- whisper.cpp v1.8.5 now compiled into app on GitHub (64-bit ARM phones). Same engine as Mac.
  Source read from PyPI package because GitHub blocked on cloud box.
- Small C bridge (JNI): load model, transcribe, get lines with times. Text comes back as raw UTF-8 (JNI string trap avoided).
- CI checks: library inside APK + all 7 bridge functions there.
- WAV reader in `core` + 4 tests. 109 tests green.
- Not usable yet on phone: needs model import (B-201b) + audio decode (B-202).
- Next: B-201b model import.

## 2026-12-09 16:20 UTC · B-105 nights list + playback ✅
- B-103/104 CI green.
- App home: record button on top, under it all nights newest first:
  "Wed 7 Oct · 22:50 · 6 min · Sam" + moments (or "Recorded · not processed yet") + ▶ play.
- Play straight from space folder. One at a time. Tap again = stop.
- List rebuilt from files every time app comes back → stuff copied from Mac shows up.
- First real UI test (Robolectric) on GitHub. Robolectric's own download broke on GitHub →
  me let Gradle fetch its Android jar instead. 3 tries, then green.
- 105 tests here + app tests on GitHub, all green.
- **Try on phone:** new APK → open space → list shows nights? ▶ plays? Copy demo vault from Mac
  onto phone → 12 October nights show?
- M1 done except B-106 (your phone test ⏸). Next: B-201 whisper.cpp on Android.

## 2026-12-09 15:52 UTC · B-103 recorder + B-104 save to space ✅
- B-102 CI green.
- Phone records now: big button. Tap = start/stop. Long-press while recording = throw away.
- Runs as microphone service + notification (with Stop) → works with screen off.
- Same auto-stop brain as Mac: 3 min quiet, 30 min cap.
- Saved into space: `audio/…m4a` + night note `status: recorded`. Not yet processed (M2).
- Never lost: recording waits in app-private storage until space has it. Retry every app open.
- Permissions now allow-list only: microphone, foreground service, notifications. Anything else → build fails.
- 103 tests green. App build + lint green on GitHub, no warnings.
- **Try on phone:**
  1. New APK from Actions, install, open your space, pick who you are
  2. Tap Record, allow mic, talk 30 s, lock screen, unlock, tap stop
  3. Copy folder to Mac → `d2g reprocess <night id> --space … --retranscribe` → moments in Obsidian
- Next: B-105 list of nights + playback in app.

## 2026-12-09 15:34 UTC · B-102 space folder on phone ✅
- B-101 CI green.
- App: "Choose folder" → system folder picker → app keeps access after restart.
- Empty folder → form: your name, partner name, space name → makes same vault as `d2g init-space`
  (space.md, folders, Obsidian dashboard).
- Folder with space.md → opens it: name, nights, moments. Then "Who's holding this phone?" → remembered.
- File logic lives in `core` (tree store), tested on plain computer. Phone part just thin adapter.
- 99 tests green here. App builds green on GitHub, no warnings.
- **Try on phone:**
  1. New APK: GitHub → Actions → latest CI run → Artifacts → `dream2gether-debug-apk`
  2. Install, open, Choose folder → make `Documents/dream2gether-space`
  3. Create space. Copy folder to Mac (USB), open in Obsidian → dashboard there?
  4. Or other way: copy your Mac demo vault to phone, open it → shows 12 nights?
- Next: B-103 recorder on phone.

## 2026-12-09 15:16 UTC · B-101 Android app skeleton ✅
- B-010 CI green.
- Cloud box can't reach Google's Android downloads. So app = own Gradle build in `app/`, GitHub builds it.
  Uses same `core` brain as Mac tool.
- App now: dark night screen 🌙, "Record (coming soon)". Real recording = B-103.
- Privacy locked at build: no internet permission (removed even if library asks), no cloud backup,
  no phone-to-phone copy. Guard task fails build if that ever changes. Ran green on GitHub.
- First CI try green: build + android jobs. APK artifact uploaded (~9 MB).
- **Try on phone:**
  1. GitHub → Actions → CI → latest run → Artifacts → `dream2gether-debug-apk`, unzip
  2. `adb install app-debug.apk` or copy to phone + open (allow install once)
  3. App opens dark screen? Settings → Apps → dream2gether → no network permission?
- Next: B-102 space folder picker.

## 2026-12-09 14:56 UTC · B-010 d2g eval ✅
- B-009 CI green.
- `d2g eval --hf <model>`: runs AI on 5 pretend chats, scores 0–100.
  50 = found moments, 25 = details right (date, who, categories, first time, people), 15 = dreams, 10 = no junk.
- `-v` shows what AI found. `--save` adds table to `eval/RESULTS.md`.
- Found bug in my own scoring (finding nothing still got detail points). Fixed.
- 95 tests green.
- **Try on Mac (= B-012 for you):**
  1. `git pull`, `./gradlew :cli:installDist`, `cd` into repo
  2. `d2g eval --hf ggml-org/gemma-3-12b-it-GGUF --save`
  3. `d2g eval --hf ggml-org/gemma-3-4b-it-GGUF --save` (phone size)
  4. Push `eval/RESULTS.md` or paste me the scores → me pick defaults
- Next: B-101 Android app skeleton (APK built on GitHub).

## 2026-12-09 14:41 UTC · B-009 eval chats ✅
- B-025 CI green.
- 5 pretend chats in `eval/cases/` + what good AI should find:
  1. simple day (pancake, lake, laundry = not moment, camping = dream)
  2. Sunday weekend recap (Saturday/Friday dates right?)
  3. after midnight + first time skating
  4. same moment told twice → one moment, "grandma rosie" → "Grandma Rosi"
  5. quiet night → don't invent stuff
- Format check test: every case matches its chat. 89 tests green.
- All fake. Real chats never go here.
- Next: B-010 `d2g eval` scores a model on these.

## 2026-12-09 14:28 UTC · B-025 re-process a night ✅
- B-024 CI green.
- `d2g reprocess <night>`: AI picks moments again (new model / new prompt). `--retranscribe` = whisper again too.
- Your edits safe: edited moment stays, new copy of same thing dropped.
- Untouched moment refreshed but keeps same id → album links ok. Keeps ⭐, 🙈, photos, comments.
- AI no longer finds a moment → removed. But not if starred, private, photo, comment, or in album.
- 87 tests green.
- **Try on Mac:**
  1. `git pull`, `./gradlew :cli:installDist`
  2. Process a night, edit one moment in Obsidian, star another
  3. `d2g reprocess <night id> --space ~/dream2gether-space` → edited + starred still there?
- Mac epic all done. Next: B-009 synthetic test chats (for model bake-off B-012 on your Mac).

## 2026-12-09 14:14 UTC · B-024 month recap page ✅ (+ B-401, B-402)
- B-023 CI green.
- `d2g recap 2026-10`: writes `months/2026-10.md`. AI writes title + journal. Code counts all numbers.
- Page has: journal, ⭐ highlights, calendar with emoji per day, numbers (nights, streak, podium,
  people, places, firsts, quote), all moments by week.
- Your edits to title/journal stay forever. `--rewrite` = AI writes again. `--no-ai` = numbers only.
- Private moments: counted, never shown, never sent to AI.
- Demo now has October page too → look without any model.
- 82 tests green.
- **Try on Mac:**
  1. `git pull`, `./gradlew :cli:installDist`
  2. Fresh demo: `rm -rf ~/dream2gether-demo && d2g demo ~/dream2gether-demo` → Obsidian → `months/2026-10.md`
  3. Your space: `d2g recap 2026-12 --space ~/dream2gether-space` (needs `D2G_LLM_HF`)
  4. Edit journal in Obsidian, run recap again → your words stay?
- Mac epic: all 5 done ✅. Waiting on you: B-012 model test, B-013 Obsidian look.
- Next: B-025 re-process a night.

## 2026-12-09 13:58 UTC · B-023 record on Mac ✅
- B-022 CI green.
- `d2g record --by noah`: Mac mic → 48 kHz wav → m4a → same path as `process`.
- Stops: Enter, 3 min quiet, 30 min cap. `x` + Enter = throw away.
- Auto-stop brain in `core` (Android reuse later). Noise floor = quietest moment of last 20 s.
  People pause, fan don't → fan = silence. Talk right from start still counts.
- Recording never lost: waits in hidden `.d2g/recordings/` until done. Fail → stays + retry command printed.
  Ctrl+C → playable wav kept.
- Mic gives pure zeros 5 s → warn about mic permission.
- Checks whisper + AI model set up BEFORE you talk, not after.
- Errors now plain text, no stack trace.
- 74 tests green (fake mic). Real mic only on your Mac.
- **Try on Mac:**
  1. `git pull`, `./gradlew :cli:installDist`
  2. `d2g record --space ~/dream2gether-space --by noah` → allow mic for Terminal
  3. Talk 1 min, press Enter. Or stay quiet 3 min, see it stop.
  4. Obsidian: night with audio + moments?
- Next: B-024 month recap page.

## 2026-12-09 13:37 UTC · B-022 voice memo → moments ✅
- Cloud box got swapped. Half-done B-022 never pushed = gone. Me redo it. Nothing else lost.
- `d2g process memo.m4a --by noah`: ffmpeg makes 16 kHz wav (louder for quiet voices) → whisper.cpp → moments.
- Audio copied into `audio/`, original untouched. Night note plays it, moments get ▶️ time range.
- Whisper gets your names + glossary as hint, so spelling right.
- No words heard = night + audio still saved, big AI model never loaded.
- Checks member + "night already there" before slow transcribing.
- whisper-cli flags + JSON shape read from whisper.cpp source. Real ffmpeg tested here.
- 61 tests green.
- **Try on Mac:**
  1. `git pull`, `./gradlew :cli:installDist`, `brew install ffmpeg whisper-cpp`
  2. Get whisper model once (see `cli/README.md`), `export D2G_WHISPER_MODEL=…`
  3. Record 2 min chat with Voice Memos, share/export `.m4a` to Desktop
  4. `d2g process ~/Desktop/<memo>.m4a --space ~/dream2gether-space --by noah`
  5. Obsidian: night plays audio? transcript ok? moments ok?
- Next: B-023 record on Mac.

## 2026-10-25 02:04 UTC · B-021 typed chat → moments ✅
- `d2g process-transcript chat.txt --by noah --at "…"`: local AI reads chat, writes night + moment notes.
- AI talks to `llama-server` on Mac (127.0.0.1 only). Answer forced into JSON shape.
  Me check shape with llama.cpp's own converter: it works.
- AI never does date maths. It says "weekday:wednesday", code finds the date. After midnight still counts as the evening.
- Guards: fake quotes thrown away, unknown people → "both", only real categories, glossary spelling wins.
- Long chats cut in pieces, same moment twice = merged.
- `generated_hash` saved, so later re-runs keep your edits (new item B-025).
- 55 tests green.
- **Try on Mac:**
  1. `git pull`, `./gradlew :cli:installDist`, `brew install llama.cpp`
  2. `d2g init-space ~/dream2gether-space --name "Noah & …" --member noah:Noah --member <id>:<Name>`
  3. `export D2G_LLM_HF=ggml-org/gemma-3-12b-it-GGUF` (first run downloads ~7 GB)
  4. `d2g process-transcript examples/chats/pretend-saturday.txt --space ~/dream2gether-space --by noah --at "2026-10-24 22:41"`
  5. Look in Obsidian: dashboard shows the moments? Good titles? Dates right?
- Next: B-022 voice memo → moments.

## 2026-10-25 01:39 UTC · B-020 vault + dashboard ✅
- `d2g init-space` makes vault: `space.md`, folders, Start here, `Moments.base` dashboard, `Nights.base`, CSS.
- `d2g demo` makes fake October (Alex & Sam): 12 nights, 12 moments, 1 album. Audio = 1 sec silence.
- Dashboard views: All moments (cards), By month, Starred ⭐, Table. Card no photo = category colour.
- Bases syntax from Obsidian help repo. Card image keys (`image`, `imageFit`) = best guess, check on Mac.
- 36 tests green.
- **Try on Mac** (setup in `cli/README.md`):
  1. `brew install openjdk@21`, set `JAVA_HOME`, clone, `./gradlew :cli:installDist`
  2. `d2g demo ~/dream2gether-demo`
  3. Obsidian → Open folder as vault → `~/dream2gether-demo` → Start here
  4. Tell me: cards look nice? colours? By month ok? Audio player shows?
- Next: B-021 typed chat → moments.

## 2026-10-25 01:21 UTC · new epic: Mac + Obsidian 🧭
- You grill done: Mac runs full pipeline (`d2g`), Obsidian shows. Mac = M5, 24 GB.
- Input: voice memo file, record on Mac, typed chat. All three.
- Show first: nights + moments, moments dashboard, month recap page.
- Me make 5 items: B-020 vault + dashboard, B-021 typed chat → moments, B-022 voice memo,
  B-023 record on Mac, B-024 month recap page. Old B-005–B-008, B-011 folded in.
- Each item ends with something you try on Mac.
- Next: B-020.

## 2026-10-25 01:16 UTC · B-004 note files ✅ · B-002 CI ✅
- CI green on GitHub. Privacy guard works.
- Me teach brain to write + read all notes: space, night, moment, collection.
- Obsidian-proof: weird list styles, extra properties, extra sections, CRLF, hand comments, `==highlights==`.
  Read → write again → nothing lost.
- 24 tests green.
- Docs examples now match what code writes (block lists).
- Next: B-005 date resolver ("on Saturday" → real date).

## 2026-10-25 01:10 UTC · B-003 core model ✅
- Brain shapes made: Space, Member, Night, Segment, Moment, Comment, Collection, 11 categories.
- Ids: `s-2026-10-07-2250-sam` for nights, `m-2026-10-07-ramen-from-scratch-k3f9` for moments.
  Random tail = two phones never clash.
- 8 tests green.
- Log now has clock times, like you ask.
- Next: B-004 note files (write + read, Obsidian-safe).

## 2026-10-25 01:08 UTC · B-001 skeleton ✅ · B-002 CI 🔨
- Gradle project made: `core` (shared brain), `cli` (laptop tool `d2g`). Kotlin 2.2, JDK 21.
- `.gitignore` blocks audio, spaces, models. Only `eval/synthetic/` audio allowed.
- Maven Central angry at cloud box (429). Me use Google mirror, local only. CI uses normal Maven.
- CI workflow pushed: privacy guard + build. Wait green.

## 2026-10-25 01:02 UTC · kickoff
- Backlog made. V1 cut into items B-001 … B-504.
- Cloud box: Java + Gradle yes. Android SDK no. Model download no. Me build `core` + `cli` here,
  Android APK via GitHub Actions.
- Real voices never leave home. Me test with fake chats. You test real nights on laptop/phone (⏸ items).
- Next: B-001 skeleton.
