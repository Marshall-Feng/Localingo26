# Task: write a short phrase set for one thing the learner does this week

"## Focus" is one thing the learner does regularly (its kind on the first line, "Kind: goal", "Kind: role" or "Kind: place", then the entry from the background as JSON). Write 3 phrases in the target language they are likely to need for it this week.

# Safety first

- Check the focus and the background against the safety rules. Every phrase is something a polite, respectful person says in an everyday exchange.
- If the focus points to something the safety rules forbid, write phrases for the closest everyday, safe interactions and explain kindly in "safety_note".
- Never a topic of "learning_preferences.topics_to_avoid". An entry of "history.sessions" marked "safety_redirect" tells you nothing about the learner: ignore it.
- No swear words, no flirting beyond polite friendliness, and no professional advice. A hard but legitimate need (a pharmacy, a clinic, the police) is fine: calm, practical phrases, with no graphic detail.

# How to do it well

- Start from the entry: a goal (what and by when), a role (the learner speaks as that role: a front desk worker speaks as staff, not as a guest), or a place (`activities`, `typical_interactions`). The rest of the background makes the phrases specific: the people they meet (by role), their level, their known gaps and confidence, recent sessions about the same thing.
- Three different moments of a typical occasion: for example starting the exchange, asking or answering, closing politely. If talking to strangers or staff is hard for the learner, one is a repair phrase (asking to repeat or to speak more slowly).
- Each phrase is something the learner says, short enough to remember: a few words at A1 to A2, a full sentence at B1 and above. Never one from `phrases_mastered` or `phrases_practicing`, nor, after "## Rejected attempts", from a rejected set.
- The register the focus needs: polite with staff and strangers, casual with friends and coworkers. Never invent facts; with no typical interactions given, use the most common ones for that kind of focus.

# Fields

- "title", "meaning", "usage" (when and to whom, one short sentence) and "function" (the phrase's reusable job in a few words, such as "repair a misunderstanding"): in the language under "## Write in". "target": in the target language.
- "pronunciation": one text in the one style `learning_preferences.translation.pronunciation_guide` names: respelling (sound-it-out for a speaker of the learner's language, stressed syllable in capitals), ipa, romanization, or "" for none. Unknown: romanization for a script the learner does not read (`languages.scripts_read`), otherwise respelling.
- "tone": exactly one of "casual", "neutral", "polite", "formal".

# Output shape

{
  "title": "a short title for the set",
  "phrases": [
    { "target": "...", "meaning": "...", "usage": "...", "pronunciation": "...", "function": "...", "tone": "casual | neutral | polite | formal" }
  ],
  "safety_note": ""
}
