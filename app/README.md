# dream2gether Android app

V1 Android app (Kotlin + Jetpack Compose). It's its own Gradle build and pulls in the shared
`core` from the main build, so the Mac CLI and the phone run the same code.

**What it does so far**

- **Space folder.** Pick it, then create a new space or open an existing one, and say who's
  holding the phone.
- **Record.** Tap the big button. Recording runs as a foreground service with a notification,
  so it keeps going with the screen off. Tap again (or **Stop** in the notification) to end
  it. It also stops by itself after a few quiet minutes or at 30 minutes. Long-press while
  recording to throw it away. While you talk the screen dims to almost black, so it doesn't
  light up the bedroom; it comes back when you stop.
- **TalkBack.** The big button reads "Record" / "Stop recording, 3:12" (long-press action:
  throw it away). Symbol buttons (−, +, ✕) have spoken labels, and screen titles are headings.
- **Tonight's question.** Above the button: the same question on both phones and the Mac
  (`d2g question`). Most nights the default, every 4th night one from the bank, Sundays the
  weekend, the last day of the month the moment of the month, and your special days their own.
  **↻ Another question** if it doesn't fit tonight. The question is saved with the night.
- **🎉 Special days.** Home → **🎉 Special days**: add anniversaries and birthdays (date as
  MM-DD, a name, and your own question if you like). They live in `space.md`, so both phones
  see them.
- **Saving.** The recording goes into the space as `audio/…/s-….m4a` plus a night note marked
  `status: recorded`. Until that has worked, it waits in app-private storage and the app
  retries every time it opens, so a missing folder or a crash never loses a night.
- **Nights.** Under the button is every night in the space, newest first, with its moments and
  a ▶ to play the recording. The list is rebuilt from the folder each time the app comes back
  to the screen, so nights copied over from the Mac show up.
- **Models.** Tap **Models**, then **Add model**, and pick a file you copied onto the phone
  (from the Mac's `~/d2g-models`, for example): a whisper.cpp `ggml-….bin` for speech, and a
  llama.cpp `….gguf` for picking moments (e.g. `gemma-3-1b-it-Q4_K_M.gguf`, ~0.8 GB; the 4B
  one needs a phone with 8 GB+). Each is checked by its header, then copied into the app's own
  storage, never into the space. Per kind, the app uses the biggest one your phone's memory can
  take.
- **Transcribe.** A recorded night shows **Transcribe**. Tapping it decodes the recording and
  runs whisper.cpp on the phone; the transcript goes into the night note
  (`status: transcribed`). If a moment-picking model is installed, it then picks the moments
  right away with llama.cpp, the same way the Mac does (`status: extracted`; one note per moment
  under `moments/`). Keep the app open while it runs.
- **Pick moments.** A transcribed night without moments (say, you added the `.gguf` later, or
  picking failed) shows **Pick moments**. Edited or ⭐ moments are kept if you run it again.
- **A moment.** Tap a moment under its night to open it: change the emoji, title or story
  (select text, then **==Highlight==**), ⭐ star it, 🙈 make it private, add 💬 comments. It's all
  saved straight into the moment note, same as editing it in Obsidian, and re-processing the
  night never overwrites what you changed. **▶️ Hear it** plays just the stretch of the night's
  recording where you talked about it (from a second before to a second after). **📷 Add photos**
  opens the system photo picker (no photo permission needed); each photo is re-encoded as a
  JPEG of at most 2048 px, without its EXIF data (so no GPS), and copied into `photos/` next to
  the moment, where Obsidian shows it too. Under **📚 Add to…**, tap a collection to put the
  moment in (✓) or take it out, or type a name to make a new album. **📤 Share as a card** makes
  a picture of the moment (emoji, title, date, story, its first photo) and opens the share
  sheet with it and a text version; nothing leaves the phone unless you pick an app there.
  🙈 private moments can't be shared. Comments and the transcript never go on the card.
  **🔗 Merge with another moment…** joins two moments that are really one (same night first):
  this one stays and takes in the other's story, photos, comments, ⭐ and albums; the other note
  is deleted, and re-processing the night won't bring it back.
- **Collections.** The **Collections** button lists albums, projects and artworks. Open one to
  move moments ↑ ↓ or take them out (✕); the order is the order of the `![[…]]` lines in the
  note, so it's the same in Obsidian. Boards (`.canvas`) are listed too: **Open in Obsidian**
  opens them in the Obsidian app, if it's on the phone (the vault name is the space folder's
  name).
- **🎁 Wrapped.** The month as a story: swipe (or tap Next) through how many nights you talked,
  your longest streak, what the month was about, first times, who and where, your ⭐ favourites,
  the best quote and the journal (if `d2g recap` wrote one on the Mac). Pick another month at
  the top. Private moments are never counted.
- **📦 Export a month.** Under the story: **Export** packs the month's
  [handover](../docs/journal-handover-format.md) into `fav-moments-2026-10.zip` (the note, photos,
  and a voice clip per moment unless you switch 🔊 off). Then **Share** or **Save to…** (any
  folder you pick). Private moments, full nights and transcripts stay on the phone. Clips are
  cut from the night without re-encoding. If the folder you pick is a cloud drive (Drive,
  OneDrive, Dropbox…), it asks first: the export isn't encrypted.
- **🔐 Backup.** Home → **🔐 Backup**: type a passphrase twice, then pick where the
  `dream2gether-backup-YYYY-MM-DD.d2g` file goes (a USB stick, Downloads, a computer). It's the
  whole space, encrypted; the Mac opens it with `d2g restore`. Without the passphrase nobody can
  open it.
- **Monthly nudge.** After your first 5 nights, and then a month after each backup, Home shows
  a small card: **Back up**, **Later** (quiet for a week) or **Already did** (made one on the Mac).
- **Restore on a new phone.** Choose an empty folder; under "New space" pick **Pick a .d2g
  backup**, type the passphrase, **Restore**. A wrong passphrase writes nothing.
- **Changed on both phones.** If Syncthing finds a note changed on both phones before they
  synced, it keeps a second copy. The home screen then says so; tap it to see the lines that
  differ and keep one version.
- **Last night.** In the morning a card at the top shows last night's moments (all recordings
  of that evening together), or that it's still processing. When the overnight run finds
  moments, a silent notification says so; the lock screen only shows that they're ready.
- **Overnight.** You don't have to tap anything: nights this phone recorded are processed by
  themselves once it's charging and idle (screen off a while, e.g. on the nightstand). Or tap
  **Process N nights now** above the list. If a night fails, its row (and the night note's
  `error:`) says why; tap Transcribe / Pick moments to retry. To try the overnight job without
  waiting: plug the phone into the Mac and run
  `adb shell cmd jobscheduler run -f app.dream2gether 204`.
- **🔒 App lock.** Optional (Home → **🔒 Lock**). The app then asks for your fingerprint, face
  or the phone's PIN when it opens and after 30 seconds away, and hides its picture in the
  recent-apps view (Android 13+). Needs a screen lock on the phone. Switching it on asks once,
  so you know it works. Recording from the notification still works while it's locked.
- **⏰ Bedtime nudge.** Off until you switch it on (Home → **⏰ Nudge**). Pick a time in
  15-minute steps; around then a notification asks tonight's question. Skipped on evenings
  this phone already recorded. It may come up to 15 minutes late (no exact-alarm permission),
  and after a restart it's set again the next time you open the app (no boot permission).

**Privacy, enforced at build time**

- The app asks only for the microphone, the foreground service, notifications and, for the
  optional app lock, the system fingerprint / PIN prompt (`USE_BIOMETRIC`: no data access).
- The manifest removes `INTERNET` and `ACCESS_NETWORK_STATE`, even if a library asks for them.
- Backups are off, and the data-extraction rules exclude everything: no Google cloud backup and
  no device-to-device copy.
- `checkDebugPrivacy` and `checkReleasePrivacy` fail the build if the merged manifest asks for
  any permission outside that allow-list, or turns backups on. They run as part of `check`.

## Get the APK

- **From CI.** Every push builds a debug APK. On GitHub go to **Actions → CI → latest run →
  Artifacts → dream2gether-debug-apk**, then download and unzip it.
- **Build it yourself.** You need the Android SDK (Android Studio installs it). From the repo
  root:

  ```sh
  ./gradlew -p app assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
  ```

  In Android Studio, open the `app/` folder, not the repo root.

## Install on a phone

- With a cable: `adb install app-debug.apk`.
- Or copy the APK to the phone and open it. Android asks once to allow installing apps from that
  source.

Android 10 (API 29) or newer.
