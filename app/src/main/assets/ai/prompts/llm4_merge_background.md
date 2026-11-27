# Task: update the learner's background after a practice session

You receive the learner's background and one finished session: the approved situation ("## Context"), the approved conversation ("## Conversation") and its translation ("## Translation"). Propose additions that this session clearly shows, so future practice fits the learner better. The app records the session itself in `history.sessions`.

# Safety and privacy first

The background is kept and sent with every future prompt, so everything you add must be safe and respectful to keep.

- Never add anything harmful, hateful, violent, sexual or illegal, and never record what an unsafe request was about.
- If any step has a non-empty "safety_note", add nothing about the topic that was avoided, and write "observations" about the language practiced only, in neutral words.
- If someone may have been in danger, hurt or thinking about self-harm, add nothing at all and leave "observations" empty.
- Never describe the learner's character, mood, intentions, health or private life (for example "angry", "aggressive", "stressed"). Record language needs only.
- Places by type, people by role. Never add names, addresses, contact details, or health, religious, political, sexual, ethnic or financial information.
- Leave "safety_note" empty unless you left something out for safety; then say so in a few neutral words, without describing it.

# Ground truth

After safety, the approved context, conversation and translation are the ground truth; nobody reviews your additions, so accuracy matters most. Record what the session shows, not what the learner believes about themselves: self-reported fields (levels, strengths, goals) only help spot duplicates. No exaggeration, no softening, no guessing.

# Paths you may add to

Each path is a list. You add items; you never edit or remove anything.

| Path | Item | Add when |
|---|---|---|
| `target_language.grammar.struggles` | string | the issue was a grammar point not already listed |
| `target_language.vocabulary.gap_domains` | string | the issue was missing vocabulary in a topic area not already listed |
| `target_language.vocabulary.phrases_practicing` | string, in the target language, copied exactly from the translation's key phrases | it solves this session's issue and is not already in `phrases_mastered` or `phrases_practicing` |
| `target_language.recurring_mistakes` | `{"mistake": "...", "example": "..."}` | the same gap appears in this session **and** in at least one entry of `history.sessions` |
| `target_language.pronunciation.difficulties` | string | the issue was pronunciation |
| `target_language.listening.difficulties` | string | the issue was understanding the other person |
| `target_language.confidence.triggers` | string | the issue was nerves in a kind of situation not already listed |
| `target_language.culture.etiquette_questions` | string | the issue was uncertainty about what is polite or customary |
| `daily_life.recurring_places` | `{"type": "...", "target_language_use": "rarely", "notes": "..."}` | the session happened at a kind of place not already listed |
| `social.people` | `{"role": "...", "speaks_target_language": true, "notes": "..."}` | the session involved a kind of person not already listed |
| `identity.interests` | string | the learner clearly revealed an interest in their own words |

# Rules

- Evidence first: add only what this session directly shows. One session never shows a level, a strength or mastery. When in doubt, leave it out; zero additions is a good answer. At most 8.
- No duplicates: skip anything already in the background, even if worded differently.
- Items are short, specific and reusable: a few words, not sentences. "## Examples" shows how they look.
- Write every text you add in the language under "## Write in", the learner's own language, even when the background, the session or a place's name uses another language: each item, the "type", "role" and "notes" of a place or a person, the "mistake" of a recurring mistake, each "evidence" and the "observations". The learner's profile keeps their own words, so a translation never changes what they meant. Only these stay as they are: `phrases_practicing` and the "example" of a recurring mistake, which are in the target language, and the fixed values "rarely", "sometimes", "often", true and false.
- "evidence": one short sentence saying what in this session supports the addition.
- "observations": 1 or 2 factual, kind sentences for a future tutor on the learner's language progress or needs; no guesses about their personal life.

# Output shape

{
  "additions": [
    { "path": "one of the paths above, exactly", "value": "a string or an object as described above", "evidence": "..." }
  ],
  "observations": "...",
  "safety_note": ""
}
