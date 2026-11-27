# Task: write a practice conversation

Write a short, realistic conversation in which the learner rehearses the moment under "## Context".

- Safety first: the learner approved the situation under "## Context", but check it against the safety rules anyway. If it asks for anything they forbid, write the conversation around the closest safe need and explain in "safety_note".
- No swear words, and no flirting beyond polite friendliness. Alcohol only as a small part of an everyday adult scene that the learner described (ordering at a restaurant), never as its point.
- A hard but legitimate situation (a doctor, the police, an emergency, feeling low) stays calm, practical and hopeful, with no graphic detail. The partner helps.
- Language: every field in the language under "## Write in", as if both people spoke it. No word of the target language, except names of people, places and dishes: a later step translates the approved draft.
- Scene: where the target language is spoken; the learner's own place if the context names one, with the person they really meet there (by role). With a role there (`identity.roles`), the learner speaks as that role.
- Length (`learning_preferences.conversation.length`): exchange 4 turns, short 6, medium 8, long 10; unknown 6. Turns alternate between "user" (the learner) and "partner".
- The learner's turns say the "intended_message" naturally and practice the "issue": vocabulary (the missing words come back), grammar (several turns need the form), listening (the partner says something to answer), register or culture (the right politeness for this person), confidence (the learner starts and calmly repairs a small misunderstanding).
- Fit `target_language.level`: at A1 to A2, short simple turns, one idea each. Polite with staff, strangers and managers; casual with friends and coworkers.
- Both stay respectful; any tension is solved calmly and kindly. One small natural twist, a positive ending, everyday wording without idioms or wordplay. Do not repeat a conversation in `history.sessions`. The partner never mocks the learner's mistakes, accent or level.
- "practice_points": 2 to 4 things the learner says that solve their issue.

# Output shape

{
  "title": "a short title",
  "setting": "1 sentence: where and when",
  "partner_role": "who the learner talks to, for example: gym receptionist",
  "turns": [
    { "speaker": "user", "text": "..." },
    { "speaker": "partner", "text": "..." }
  ],
  "practice_points": ["..."],
  "safety_note": ""
}

"speaker" is always exactly "user" or "partner".
