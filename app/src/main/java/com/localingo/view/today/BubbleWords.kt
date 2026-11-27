package com.localingo.view.today

// BubbleWords.kt
//
// What this file does: it gives the words of each of Gallito's lines on Today (BubbleLine in core): the big line, the
// small line under it, and the next step a greeting's small line tells. It only looks words up; it decides nothing.
//
// How it fits: TodayBubble calls these to fill Gallito's bubble. The words are in strings_today.xml (and the day's
// question and "Where do you go often?", which other screens use too), in English, Spanish and Chinese.

import com.localingo.R
import com.localingo.controller.today.BubbleLine
import com.localingo.controller.today.NextStep

/** The words of the big line of [line]. A fact's big line is "Did you know?". */
fun bigWordsOf(line: BubbleLine): Int {
    return when (line) {
BubbleLine.HELLO_MORNING -> R.string.today_line_hello_morning
            BubbleLine.HELLO_CROW -> R.string.today_line_hello_crow
            BubbleLine.HELLO_AFTERNOON -> R.string.today_line_hello_afternoon
            BubbleLine.HELLO_AGAIN -> R.string.today_line_hello_again
            BubbleLine.HELLO_EVENING -> R.string.today_line_hello_evening
            BubbleLine.HELLO_DAY -> R.string.today_line_hello_day
            BubbleLine.HELLO_OWL -> R.string.today_line_hello_owl
            BubbleLine.HELLO_CAP -> R.string.today_line_hello_cap
            BubbleLine.WEEK_FRESH -> R.string.today_line_week_fresh
            BubbleLine.WEEK_FRIDAY -> R.string.today_line_week_friday
            BubbleLine.WEEK_WEEKEND -> R.string.today_line_week_weekend
            BubbleLine.WEEK_DAYS -> R.string.today_line_week_days
            BubbleLine.WEEK_GOAL -> R.string.today_line_week_goal
            BubbleLine.WEEK_BACK -> R.string.today_line_week_back
            BubbleLine.HINT_QUESTION -> R.string.today_question
            BubbleLine.HINT_MOMENT -> R.string.today_line_hint_moment_title
            BubbleLine.HINT_TALK -> R.string.today_line_hint_talk_title
            BubbleLine.HINT_MISSED -> R.string.today_line_hint_missed_title
            BubbleLine.HINT_VOICE -> R.string.today_line_hint_voice_title
            BubbleLine.HINT_PLACE -> R.string.today_line_hint_place_title
            BubbleLine.HINT_NEW -> R.string.today_line_hint_new_title
            BubbleLine.HINT_PRACTICE -> R.string.today_line_hint_practice_title
            BubbleLine.HINT_REVIEW -> R.string.today_line_hint_review_title
            BubbleLine.HINT_USE -> R.string.today_line_hint_use_title
            BubbleLine.FUN_CROW -> R.string.today_line_fun_crow_title
            BubbleLine.FUN_FLY -> R.string.today_line_fun_fly_title
            BubbleLine.FUN_LUNCH -> R.string.today_line_fun_lunch_title
            BubbleLine.FUN_WEEKEND -> R.string.today_line_fun_weekend_title
            BubbleLine.FACT_ES_TWO_BE -> R.string.today_fact_title
            BubbleLine.FACT_ES_SOBREMESA -> R.string.today_fact_title
            BubbleLine.FACT_ZH_TONES -> R.string.today_fact_title
            BubbleLine.FACT_ZH_VERBS -> R.string.today_fact_title
            BubbleLine.FACT_EN_GOODBYE -> R.string.today_fact_title
            BubbleLine.FACT_EN_SET -> R.string.today_fact_title
    }
}

/**
 * The words of the small line of [line], or 0 when it has none of its own: a greeting and a week line show the next
 * step instead (nextWordsOf), and the day's question stands alone.
 */
fun smallWordsOf(line: BubbleLine): Int {
    return when (line) {
            BubbleLine.HINT_MOMENT -> R.string.today_line_hint_moment_text
            BubbleLine.HINT_TALK -> R.string.today_line_hint_talk_text
            BubbleLine.HINT_MISSED -> R.string.today_line_hint_missed_text
            BubbleLine.HINT_VOICE -> R.string.today_line_hint_voice_text
            BubbleLine.HINT_PLACE -> R.string.today_line_hint_place_text
            BubbleLine.HINT_NEW -> R.string.today_line_hint_new_text
            BubbleLine.HINT_PRACTICE -> R.string.today_line_hint_practice_text
            BubbleLine.HINT_REVIEW -> R.string.today_line_hint_review_text
            BubbleLine.HINT_USE -> R.string.today_line_hint_use_text
            BubbleLine.FUN_CROW -> R.string.today_line_fun_crow_text
            BubbleLine.FUN_FLY -> R.string.today_line_fun_fly_text
            BubbleLine.FUN_LUNCH -> R.string.today_line_fun_lunch_text
            BubbleLine.FUN_WEEKEND -> R.string.today_line_fun_weekend_text
            BubbleLine.FACT_ES_TWO_BE -> R.string.today_line_fact_es_two_be
            BubbleLine.FACT_ES_SOBREMESA -> R.string.today_line_fact_es_sobremesa
            BubbleLine.FACT_ZH_TONES -> R.string.today_line_fact_zh_tones
            BubbleLine.FACT_ZH_VERBS -> R.string.today_line_fact_zh_verbs
            BubbleLine.FACT_EN_GOODBYE -> R.string.today_line_fact_en_goodbye
            BubbleLine.FACT_EN_SET -> R.string.today_line_fact_en_set
        else -> 0
    }
}

/** The words of the next step [step], the small line under a greeting. */
fun nextWordsOf(step: NextStep): Int {
    return when (step) {
        NextStep.CHECK_IN -> R.string.today_next_check_in
        NextStep.NEW_PHRASES -> R.string.today_next_new_phrases
        NextStep.PRACTICE -> R.string.today_next_practice
        NextStep.DONE -> R.string.today_status_done
    }
}
