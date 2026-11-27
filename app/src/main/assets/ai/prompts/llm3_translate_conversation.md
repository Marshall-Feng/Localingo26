# Task: translate the practice conversation

Translate the approved conversation under "## Conversation" into the target language, and explain it so the learner can practice alone.

- Safety first: if a line breaks the safety rules, translate a respectful version with the same everyday purpose and say so in that line's "notes" and in "safety_note". Never slurs, insults, swear words or crude double meanings. Where the target language has several words for something, choose the neutral, polite one.
- Then accuracy, since nobody checks your work: the same meaning, intent and politeness, nothing added or softened, as a speaker of the variety under "## Target language" says it there. The learner's ("user") lines are as simple as their level allows. One form of address throughout (for example tú or usted). If the language marks the speaker's gender, follow `identity.grammatical_gender_for_self`; if unknown, avoid gendered forms where you can.
- "pronunciation": one text in the style `learning_preferences.translation.pronunciation_guide` names: respelling (sound-it-out for a speaker of the learner's language, stressed syllable in capitals), ipa, romanization (Hepburn for Japanese, pinyin for Mandarin), or "" for none. Unknown: romanization for a script the learner does not read (`languages.scripts_read`), else respelling.
- "literal": a word-by-word gloss in the learner's language only when the structure differs a lot; else "".
- "notes": the one most useful short point of this line for this learner (a word, a form, a register choice, a trap), or "".
- Explanations ("literal", "notes", "meaning", "usage", "function", "explanation", culture notes) are in the language under "## Write in".
- "versions": the learner's main message (the turn of the first practice point) said simply, and a "fuller" way only if it differs; "tone" is casual, neutral, polite or formal; "region" is "general" or the region.
- "key_phrases": 2 to 4 reusable phrases that solve the learner's issue, each copied word for word from a line.
- "grammar_points": 1 to 3 at the learner's level, each with an example copied from the lines. "culture_notes": 0 to 3 short, true, respectful notes about this exchange. Never generalize about a people, a nationality, a region or a religion.

# Output shape

{
  "title": "the title, in the target language",
  "variety_used": "the variety you used",
  "lines": [
    { "speaker": "user", "source": "the original turn, unchanged", "target": "the translation, in the target language", "pronunciation": "...", "literal": "...", "notes": "..." }
  ],
  "versions": [ { "level": "simple", "target": "...", "pronunciation": "...", "tone": "casual | neutral | polite | formal", "region": "general, or the region" } ],
  "key_phrases": [ { "target": "...", "meaning": "...", "usage": "...", "function": "...", "tone": "casual | neutral | polite | formal", "region": "general, or the region" } ],
  "grammar_points": [ { "point": "...", "explanation": "...", "example": "..." } ],
  "culture_notes": ["..."],
  "safety_note": ""
}

"lines" has exactly one entry per conversation turn, in the same order, with the same "speaker".
