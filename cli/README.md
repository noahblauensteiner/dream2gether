# `d2g` on your Mac

The laptop tool. Same processing as the phone will do, running offline on your Mac, writing
into a space folder you open as an Obsidian vault.

## One-time setup

```sh
brew install openjdk@21
export JAVA_HOME="$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home"   # add to ~/.zshrc

git clone https://github.com/noahblauensteiner/dream2gether.git
cd dream2gether
git checkout ccr-b1b5ed18-ozzraj
./gradlew :cli:installDist
alias d2g="$PWD/cli/build/install/d2g/bin/d2g"                                      # add to ~/.zshrc
```

You also need [Obsidian](https://obsidian.md) 1.9 or newer (for the dashboard).

Later items need `brew install ffmpeg whisper-cpp llama.cpp` plus model files; their steps
get added here when they land.

After `git pull`, run `./gradlew :cli:installDist` again.

## Try the demo

```sh
d2g demo ~/dream2gether-demo
```

In Obsidian: **Open folder as vault** → `~/dream2gether-demo` → open **Start here**.
The demo is a fictional October for Alex & Sam. Its audio files are one second of silence.

## Make your own space

```sh
d2g init-space ~/dream2gether-space --name "Noah & …" --member noah:Noah --member kim:Kim
```

- `--member` is `id:Name`. The id is lowercase and goes into file names.
- `--special "06-14 Our anniversary"` (repeat) gives a day its own evening question. Add
  `| your question` to pick it yourself. They're the `special_days` property in `space.md`, so
  you can also edit them in Obsidian or on the phone.
- Keep the space **outside** this repo. It holds your real nights and must never be committed.

## Typed chat → moments

Pretend you talked, type it, and let the local model pick the moments. Nothing leaves the Mac:
llama.cpp runs the model on the Mac's GPU, on `127.0.0.1` only.

```sh
brew install llama.cpp
export D2G_LLM_HF=ggml-org/gemma-3-12b-it-GGUF        # ~7 GB, downloaded once; add to ~/.zshrc

d2g process-transcript examples/chats/pretend-saturday.txt \
  --space ~/dream2gether-space --by noah --at "2026-10-24 22:41"
```

- The chat file has one line per turn, `Name: text` (see `examples/chats/`).
- `--at` says when you talked. "On Wednesday" is then resolved to the right date.
- **Phone-sized model** (what an Android phone could run): `--hf ggml-org/gemma-3-4b-it-GGUF`.
- **Faster repeats.** Each run loads the model again. Keep one server running instead:

  ```sh
  llama-server -hf ggml-org/gemma-3-12b-it-GGUF --port 8080      # in its own terminal
  export D2G_LLM_URL=http://127.0.0.1:8080
  ```

- **Same time twice.** The same `--by` and `--at` is the same night, so the second run is
  refused. Pick another time.

## Voice memo → moments

Record a bedtime chat with any voice recorder (phone or Mac), then turn the file into a night
with its audio, transcript and moments. whisper.cpp transcribes on the Mac's GPU; nothing is
uploaded.

```sh
brew install ffmpeg whisper-cpp
mkdir -p ~/d2g-models
curl -L -o ~/d2g-models/ggml-large-v3-turbo.bin \
  https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-turbo.bin   # ~1.6 GB, once
export D2G_WHISPER_MODEL=~/d2g-models/ggml-large-v3-turbo.bin                            # add to ~/.zshrc

d2g process ~/Desktop/bedtime.m4a --space ~/dream2gether-space --by noah
```

- **Formats.** Anything ffmpeg reads: `.m4a` from Voice Memos, `.mp3`, `.wav`, ….
- **Time.** When you talked defaults to the file's time minus its length. Set it with `--at`.
- **Audio is kept.** The file is copied into the space's `audio/` folder and the original
  isn't touched. In Obsidian the night note plays it, and each moment shows its time range.
- **Names.** Whisper gets your names and the glossary from `space.md` as a hint, so it
  spells them your way.
- **Smaller or faster.** `ggml-small.en.bin` (~470 MB) is closer to what a phone runs.
- **Privacy.** Keep real recordings outside this repo folder.

## Record on the Mac

The real thing: put the MacBook on the nightstand and talk.

```sh
d2g question --space ~/dream2gether-space          # tonight's question (same as the phones)
d2g question --space ~/dream2gether-space --days 7 # the coming week
d2g record --space ~/dream2gether-space --by noah
```

- **The question.** `d2g record` shows tonight's question and saves it with the night;
  `--question "…"` asks your own instead.

- **Stopping.** Press **Enter** to stop. It also stops by itself after 3 quiet minutes
  (`--silence-minutes`) or at 30 minutes (`--max-minutes`), so it never records the whole night.
- **Throwing it away.** Type **x** + Enter.
- **What happens next.** The recording is processed like `d2g process`: audio is kept,
  transcribed, and moments are picked out.
- **Nothing gets lost.** Until processing succeeds, the recording waits in the space's hidden
  `.d2g/recordings/` folder. If something fails, it stays there and d2g prints the exact
  `d2g process …` command to retry. Ctrl+C leaves a playable `.wav` there too.
- **First time.** macOS asks whether your terminal app may use the microphone: allow it. If you
  said no, turn it on under System Settings → Privacy & Security → Microphone. If d2g hears
  pure silence for 5 seconds, it warns you about this.
- **Background noise.** A fan or rain doesn't count as talking: anything that never pauses
  becomes the room's quiet level after about 20 seconds.

## Month recap page

```sh
d2g recap 2026-10 --space ~/dream2gether-space
```

This writes `months/2026-10.md`, a page that's live in Obsidian:

- a title and a journal written by the local model, from that month's non-private moments;
- highlights (your ⭐ moments);
- a calendar with each day's emoji;
- the month in numbers: nights, streak, category podium, people, places, firsts, quote;
- every moment of the month, embedded week by week.

- **Your edits stay.** Edit the title or journal in Obsidian and later runs keep your words;
  only the numbers and lists refresh. `--rewrite` lets the model write them again.
- **No model needed for numbers.** `--no-ai` refreshes only the numbers and keeps the words.
- **Try it on the demo first:** `d2g recap 2026-10 --space ~/dream2gether-demo --no-ai`.
  The demo already has an October page.

## Month handover (export)

The one thing meant to leave the vault: a self-contained month for a journal, a printed
book or a photo album ([format](../docs/journal-handover-format.md)).

```sh
d2g export 2026-10 --space ~/dream2gether-space             # → ~/Desktop/fav-moments-2026-10/ + .zip
d2g export 2026-10 --space ~/dream2gether-space --no-clips  # text and photos only
```

- **What's in it:** `fav-moments-2026-10.md` (journal, highlights, every moment week by week,
  the numbers, a dream list and an album plan), `photos/` and `audio/` (one short clip per
  moment, cut from the night without re-encoding).
- **What stays home:** private moments, full nights and transcripts.
- **Your journal edits win.** It uses the month page's journal as it is now; run `d2g recap` first.
- **Not inside the space.** It refuses `--out` inside the vault, or Obsidian would show every
  moment twice. `--replace` overwrites an earlier export of that month, and only that.

## Encrypted backup

Every device with the space is already a copy. This is the one that survives losing all of
them: the whole space (notes, audio, photos, Obsidian settings) sealed with a passphrase.

```sh
d2g backup --space ~/dream2gether-space --out /Volumes/USB     # asks for a passphrase twice
d2g restore /Volumes/USB/dream2gether-backup-2026-12-09.d2g ~/dream2gether-restored
```

- **Without the passphrase nobody can open it**, not even you, and nothing inside (names,
  dates, file list) can be read. Pick one you'll remember; at least 8 characters.
- **Restore goes into a new, empty folder**, then open that folder in Obsidian. A wrong
  passphrase writes nothing.
- **Not inside the space:** the backup would back itself up next time.
- Syncthing's own `.stversions` and `.stfolder` are left out.

## Re-process a night

Tried a better model, or a new prompt landed? Pick a night's moments again:

```sh
d2g reprocess s-2026-12-08-2241-noah --space ~/dream2gether-space
d2g reprocess s-2026-12-08-2241-noah --space ~/dream2gether-space --retranscribe   # new whisper model too
```

- **Edited moments stay.** Starred, commented or collected moments are kept too.
- **Same id.** Untouched moments are refreshed in place and keep their id, so album links
  don't break.
- **Id or path.** The night can be its id or the path of its note.

## Compare models (eval)

Which model picks the best moments on your Mac? Score it on the pretend chats in `eval/cases`:

```sh
cd dream2gether                      # the repo folder
d2g eval --hf ggml-org/gemma-3-12b-it-GGUF --save
d2g eval --hf ggml-org/gemma-3-4b-it-GGUF --save       # phone-sized
d2g eval --hf ggml-org/gemma-3-12b-it-GGUF -v          # show what it found
```

- **Per case** you see the moments found, the details right (date, who, categories…), the
  dreams, whether it added junk, the time taken, and a 0–100 score.
- **`--save`** appends a table to `eval/RESULTS.md`. Those results are about pretend chats
  only, so they're fine to commit.

## Commands

| Command | What it does |
|---|---|
| `d2g init-space DIR --name … --member id:Name … [--special "MM-DD Name"]` | New empty space with the Obsidian starter kit |
| `d2g question [--date YYYY-MM-DD] [--days N] [--another]` | Tonight's evening question |
| `d2g demo DIR` | Demo space with a fictional October |
| `d2g process-transcript FILE --by id [--at …] [--space DIR]` | Typed chat → night note + moment notes |
| `d2g process FILE --by id [--at …] [--space DIR]` | Recording → night with audio, transcript and moments |
| `d2g record --by id [--space DIR]` | Record from the Mac's microphone, then process |
| `d2g recap [YYYY-MM] [--no-ai] [--rewrite] [--space DIR]` | Write or refresh the month page |
| `d2g reprocess NIGHT [--retranscribe] [--space DIR]` | Pick a night's moments again, keeping edits |
| `d2g export [YYYY-MM] [--out DIR] [--no-clips] [--replace] [--space DIR]` | Month handover bundle: folder + zip |
| `d2g backup [--out DIR] [--space DIR]` | Whole space → encrypted `.d2g` file |
| `d2g restore FILE DIR` | Encrypted `.d2g` file → space in a new folder |
| `d2g eval [--save] [-v]` | Score a model on the pretend chats in `eval/cases` |
| `d2g --help` | All commands and options |
