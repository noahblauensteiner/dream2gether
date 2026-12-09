# Eval set

Pretend bedtime chats with what a good model should get out of them. All synthetic: never put
real chats or recordings here.

`d2g eval --hf <model> --save` scores a model on them and appends the result to `RESULTS.md`
(see `cli/README.md`).

**Scoring, out of 100 per case:**

| Part | Points | For |
|---|---|---|
| Moments | 50 | finding the expected moments |
| Details | 25 | getting their details right |
| Dreams | 15 | finding the dreams |
| Clean | 10 | adding no junk |

Each case is two files in `cases/`:

- `NN-name.txt`: the chat, in the same format as `d2g process-transcript` takes (`Name: text`).
- `NN-name.json`: when it was said, who's in the space, and what to expect:

| Field | Meaning |
|---|---|
| `at`, `by`, `question` | As the `process-transcript` options |
| `members`, `glossary_people`, `glossary_places` | The pretend space |
| `moments[]` | Moments a good model finds. A found moment matches when its title and story contain every `about` word (case-insensitive, so `skat` matches "skating"). Optional checks: `date`, `categories_any` (at least one), `who`, `first_time`, `people_any` (at least one) |
| `max_moments` | More found moments than this counts against the model |
| `avoid` | Words no found moment may be about: chores, complaints |
| `dreams[]` | Future plans a good model lists as dreams |

The cases cover:

1. A simple day.
2. Weekday references on a Sunday.
3. A chat after midnight, with a first time.
4. The same moment told twice, glossary spelling, and a complaint.
5. A quiet night where nothing should be invented.
