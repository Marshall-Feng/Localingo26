package com.localingo.controller.today

// BubbleLine.kt
//
// What this file does: it names every line Gallito may say in his bubble on Today when no task is in progress: greetings by the time of day, greetings by how the week is going, hints for the next step, and
// light lines. It also names the
// next step that a greeting's small line tells, and puts a chosen line together with what it needs (TodayLine). These
// are names only: the words, in three languages, are in the app's strings_today.xml.
//
// How it fits: BubbleLineChooser.kt decides which lines may be said now and picks one; TodayPresenter keeps the
// chosen TodayLine in the TodayState; TodayBubble (the app) turns it into words.

/** The kinds of line, as the rules of BubbleLineChooser use them. */
enum class BubbleKind {
    // A greeting for the time of day (its small line is the next step).
    GREETING,

    // A greeting about the week: only good news, never a missed day (its small line is the next step).
    WEEK,

    // A hint about a key or a chip in view (it has its own small line).
    HINT,

    // Gallito himself or the time of day (it has its own small line).
    LIGHT,

    // A fact about the language being learned (its big line is "Did you know?").
    FACT,
}

/**
 * One line of Gallito's bubble. [key] is the line's id, saved in the settings so the next line is never the same, and
 * the name of its words in strings_today.xml. [kind] says which rules apply. [language] is, for a fact, the language
 * it is about, by its English name in the app's table of languages ("Spanish"); empty for every other line.
 */
enum class BubbleLine(val key: String, val kind: BubbleKind, val language: String = "") {
    // Greetings by the time of day: two for each part of the day.
    HELLO_MORNING("hello_morning", BubbleKind.GREETING),
    HELLO_CROW("hello_crow", BubbleKind.GREETING),
    HELLO_AFTERNOON("hello_afternoon", BubbleKind.GREETING),
    HELLO_AGAIN("hello_again", BubbleKind.GREETING),
    HELLO_EVENING("hello_evening", BubbleKind.GREETING),
    HELLO_DAY("hello_day", BubbleKind.GREETING),
    HELLO_OWL("hello_owl", BubbleKind.GREETING),
    HELLO_CAP("hello_cap", BubbleKind.GREETING),

    // Greetings by the week.
    WEEK_FRESH("week_fresh", BubbleKind.WEEK),
    WEEK_FRIDAY("week_friday", BubbleKind.WEEK),
    WEEK_WEEKEND("week_weekend", BubbleKind.WEEK),
    WEEK_DAYS("week_days", BubbleKind.WEEK),
    WEEK_GOAL("week_goal", BubbleKind.WEEK),
    WEEK_BACK("week_back", BubbleKind.WEEK),

    // Hints for the next step of the three tasks: the check-in (its key, also by voice with its microphone), the
    // place phrases (Today's place chips), and what comes after a check-in (the new phrases, practice, Review). The
    // hints that led to Talk and the Diary went with them.
    HINT_QUESTION("hint_question", BubbleKind.HINT),
    HINT_MOMENT("hint_moment", BubbleKind.HINT),
    HINT_TALK("hint_talk", BubbleKind.HINT),
    HINT_MISSED("hint_missed", BubbleKind.HINT),
    HINT_VOICE("hint_voice", BubbleKind.HINT),
    HINT_PLACE("hint_place", BubbleKind.HINT),
    HINT_NEW("hint_new", BubbleKind.HINT),
    HINT_PRACTICE("hint_practice", BubbleKind.HINT),
    HINT_REVIEW("hint_review", BubbleKind.HINT),
    HINT_USE("hint_use", BubbleKind.HINT),

    // Light lines.
    FUN_CROW("fun_crow", BubbleKind.LIGHT),
    FUN_FLY("fun_fly", BubbleKind.LIGHT),
    FUN_LUNCH("fun_lunch", BubbleKind.LIGHT),
    FUN_WEEKEND("fun_weekend", BubbleKind.LIGHT),

    // Facts about the language being learned: two for each language of this version (Spanish, Chinese, English).
    FACT_ES_TWO_BE("fact_es_two_be", BubbleKind.FACT, "Spanish"),
    FACT_ES_SOBREMESA("fact_es_sobremesa", BubbleKind.FACT, "Spanish"),
    FACT_ZH_TONES("fact_zh_tones", BubbleKind.FACT, "Chinese (Mandarin)"),
    FACT_ZH_VERBS("fact_zh_verbs", BubbleKind.FACT, "Chinese (Mandarin)"),
    FACT_EN_GOODBYE("fact_en_goodbye", BubbleKind.FACT, "English"),
    FACT_EN_SET("fact_en_set", BubbleKind.FACT, "English"),
}

/** The next step a greeting's small line tells, from what Today offers now. */
enum class NextStep {
    // No check-in today: "Tell me what you couldn't say."
    CHECK_IN,

    // New phrases wait to be kept.
    NEW_PHRASES,

    // The newest conversation is ready to practice.
    PRACTICE,

    // Checked in today and nothing waits: "You checked in today. Nice."
    DONE,
}

/**
 * The line Gallito says now: the [line]; for a greeting, the [nextStep] its small line tells (null for every other
 * kind, which has its own small line or none); and for WEEK_DAYS, the number of days of this week with a check-in
 * ([dayCount]; 0 for every other line).
 */
data class TodayLine(val line: BubbleLine, val nextStep: NextStep?, val dayCount: Int)
