# The learner's profile: field guide

The user background is one JSON object describing the learner, with the focus on
their relationship to the target language. Every LLM receives it. Examples: `../app/src/debug/assets/ai/samples/`.

**Required:** `target_language.language`. `languages.preferred_language` defaults to
`English` when missing or empty. Every other field is optional; missing or empty means
"unknown". Unknown keys are allowed.

**Written by:** `user` = onboarding/settings ; `app` = location profile and check-ins
(later) ; `LLM4` = additions after a session (section LLM4 paths) ; `code` = set by the module.

## Value sets

| Name | Values |
|---|---|
| CEFR | `A1` `A2` `B1` `B2` `C1` `C2` `unknown` |
| level3 | `low` `medium` `high` |
| use4 | `never` `rarely` `sometimes` `often` |

## meta

| Path | Type | By | Meaning |
|---|---|---|---|
| `schema_version` | int | code | Current: 2 |
| `created_at`, `updated_at` | `YYYY-MM-DD` | code | `updated_at` set by LLM4 merge |
| `data_sources.{check_ins,location_profile,voice_notes,app_activity}` | bool | user | Which sources the learner consented to (each separately) |

## identity

| Path | Type | By | Meaning |
|---|---|---|---|
| `display_name`, `preferred_address` | string | user | Name the app uses; how to address them |
| `age_range` | `18-22` `23-29` `30-39` `40-49` `50+` | user | Pick age-appropriate situations |
| `pronouns` | string | user | Refer to the learner correctly |
| `grammatical_gender_for_self` | `feminine` `masculine` `neutral` `unspecified` | user | Gender agreement when the learner speaks a gendered language |
| `life_stage`, `occupation`, `field_of_study_or_work`, `education_level` | string | user | Realistic situations and vocabulary domains |
| `roles[]` | `{role, where}` | user | A part the learner plays, for example `{front desk staff, hotel}`; `where` is optional. The learner speaks as this role (staff, not guest). `where` is a kind of place, like `recurring_places`: never a named employer or an address |
| `home_region` | city, region, country | user | Local context. Never a street address |
| `timezone` | IANA name | user | Times in situations |
| `living_situation` | string, coarse | user | Home situations (e.g. "dorm with roommate") |
| `personality_traits` | string[] | user | Partner style, pacing |
| `communication_style`, `humor_style` | string | user | Tone of conversations |
| `interests` | string[] | user, LLM4 | Engaging topics |

## languages

| Path | Type | By | Meaning |
|---|---|---|---|
| `preferred_language` | string | user | The learner's own language, set at first launch; **default `English`**. Language of explanations and of the conversation draft (translated only after approval) |
| `native_languages[]` | `{language, variety, notes}` | user | Source of transfer and interference |
| `other_languages[]` | `{language, level: CEFR, notes}` | user | Cognates and extra transfer |
| `scripts_read` | string[] | user | Whether romanization is needed |

## target_language

| Path | Type | By | Meaning |
|---|---|---|---|
| `language` | string | user | **Required.** Language being learned |
| `level.{overall,listening,speaking,reading,writing}` | CEFR | user | Pitch difficulty per skill |
| `level.source`, `level.assessed_at` | string, date | user | How reliable the level is |
| `learning_history.{years_studied,started_age,current_course}` | number, int, string | user | Background knowledge |
| `learning_history.methods`, `learning_history.media` | string[] | user | What they already use |
| `learning_history.weekly_practice` | `{days, minutes_per_day}` | user, app | Time budget |
| `heritage.{is_heritage_speaker,family_speakers,notes}` | bool, string, string | user | Heritage speakers need register/literacy, not basics |
| `goals[]` | `{goal, timeframe, priority: level3}` | user | What to practice first |
| `motivation.{types,summary}` | `integrative`/`instrumental`/`intrinsic`/`required`[], string | user | Framing |
| `use.{frequency,contexts,interlocutors}` | string, string[], string[] | user, app | Where and with whom the language comes up |
| `register.{preferred,comfortable_with_usted,formal_situations}` | `formal`/`informal`/`mixed`, bool, string[] | user | Politeness level. `comfortable_with_usted` = comfort with the formal "you" (any language) |
| `pronunciation.{strengths,difficulties,accent_goal}` | string[], string[], string | user, LLM4 | Pronunciation notes |
| `listening.{comfortable_with,difficulties}` | string[] | user, LLM4 | Listening support |
| `grammar.{mastered,learning,struggles}` | string[] | user, LLM4 | Grammar to reuse vs. to practice |
| `vocabulary.{estimated_size,strong_domains,gap_domains}` | string, string[], string[] | user, LLM4 | Vocabulary coverage by topic |
| `vocabulary.{phrases_mastered,phrases_practicing}` | string[] (target language) | user, LLM4 | Reuse mastered phrases; recycle practicing ones |
| `vocabulary.false_friends_known` | string[] | user | Traps already known |
| `recurring_mistakes[]` | `{mistake, example}` | user, LLM4 | Errors seen more than once |
| `native_language_interference` | string[] | user | Predictable transfer errors |
| `confidence.speaking_anxiety` | level3 | user | How much scaffolding |
| `confidence.willingness_to_communicate.{friends,coworkers,strangers,service_staff,authority_figures}` | level3 | user | Confidence by type of person |
| `confidence.{triggers,coping_strategies}` | string[] | user, LLM4 | Situations that cause freezing; what they do instead |
| `confidence.correction_preference` | string | user | How to correct |
| `culture.{countries_visited,familiarity,etiquette_questions}` | string[], string, string[] | user, LLM4 | Cultural notes to give |

## daily_life

| Path | Type | By | Meaning |
|---|---|---|---|
| `routine_summary` | string | user, app | One-paragraph week |
| `weekly_schedule[]` | `{days, time, activity, place_type}` | user, app | When situations happen |
| `recurring_places[]` | `{type, visits_per_week, avg_minutes, typical_times, activities[], target_language_use: use4, typical_interactions[], notes}` | app, LLM4 | Place profile weighted by frequency and duration. Place **types** only |
| `upcoming_events[]` | `{event, date, relevance}` | user | Practice ahead of real events |

## social

| Path | Type | By | Meaning |
|---|---|---|---|
| `people[]` | `{role, relationship, speaks_target_language, variety, interaction_frequency, typical_topics[], notes}` | user, LLM4 | Who they talk to. **Roles only**, never names |
| `communities` | string[] | user | Clubs, groups |

## learning_preferences

Since the conversation and translation prompts are shorter.
They no longer tell the model to use the learner's interests, humor, partner speed, preferred register, practicing
phrases, recurring mistakes, interference, gloss setting or explanation depth. These fields are still kept and
summarized for the model; only the prompts' instructions to use them are gone.

| Path | Type | By | Meaning |
|---|---|---|---|
| `session_minutes`, `best_time`, `check_in_mode` | int, string, `text`/`voice`[] | user | Session fit |
| `conversation.length` | `exchange` (about4 turns) `short` (about6 turns) `medium` (about8) `long` (about10) | user | LLM2 length |
| `conversation.{difficulty,humor,partner_speed}` | string | user | Conversation style (kept, but the shorter prompts no longer read humor or partner_speed) |
| `translation.pronunciation_guide` | `respelling` `ipa` `romanization` `none` | user | LLM3 pronunciation field |
| `translation.literal_gloss` | bool | user | Kept; the shorter prompts write the gloss only where the structure differs a lot, whatever this says |
| `translation.explanation_depth` | `brief` `detailed` | user | Kept; the shorter prompts always write short notes |
| `correction_style` | `gentle` `direct` | user | Tone of corrections |
| `topics_of_interest`, `topics_to_avoid` | string[] | user | All LLMs must avoid `topics_to_avoid` |
| `accessibility` | string[] | user | Stated needs, e.g. "prefers text over audio". Never a diagnosis |

## Privacy (binding for the app, LLM4, and sample data)

- Place **types**, never addresses or coordinates. People by **role**, never names or contacts.
- Never store health, religion, politics, sexuality, ethnicity, finances, or ID numbers.
  `accessibility` holds stated preferences only.
- Every field must be something the learner entered, consented to, or approved in a session.
