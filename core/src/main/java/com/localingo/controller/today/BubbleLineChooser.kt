package com.localingo.controller.today

// BubbleLineChooser.kt
//
// What this file does: it decides which of Gallito's lines may be said on Today now, and picks one at random, never
// the line said last. A line may be said
// only when it is true now: a greeting for the time of day it is, a week line only with good news that holds, a hint
// only about a key or a chip in view, a fact only about the language being learned. Before the day's check-in
// every line is about the check-in. It never looks at a model or a
// problem: Today never tells one.
//
// How it fits: TodayPresenter builds the BubbleFacts from the TodayState, the clock and the settings, asks for a line
// each time Today shows, and asks again when the line it has stops being true. The lines are named in BubbleLine.kt.

import com.localingo.model.app.rig.isLateNight
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random

// From how many days with a check-in this week Gallito says so (fewer is never mentioned).
private const val DAYS_TO_PRAISE: Int = 3

// After how many days without Today being shown Gallito says "Good to see you!" (and never why).
private const val DAYS_AWAY: Long = 3

// Lunch time, in minutes after midnight: from 11:30 until 13:59.
private const val LUNCH_FROM_MINUTE: Int = 11 * 60 + 30
private const val LUNCH_UNTIL_MINUTE: Int = 14 * 60

/**
 * What the choice of a line looks at:
 * - [now]: the phone's date and time;
 * - [status]: where today's check-in is; [newCount]: the new phrases that wait to be kept; [canPractice]: a check-in
 *   has a translation to practice; [reviewDue]: the kept phrases due for review; [hasPlaces]: the learner has a place
 *   (its chip is in view);
 * - [checkInDays]: the days of this week with a check-in (or "Nothing today"); [goalReached]: this week's real-use goal
 *   is reached;
 * - [daysAway]: the days since Gallito's bubble was last shown on Today (null: never before);
 * - [language]: the English name of the language being learned ("Spanish"), empty when there is none.
 */
data class BubbleFacts(
    val now: LocalDateTime,
    val status: CheckInStatus,
    val newCount: Int,
    val canPractice: Boolean,
    val reviewDue: Int,
    val hasPlaces: Boolean,
    val checkInDays: Int,
    val goalReached: Boolean,
    val daysAway: Long?,
    val language: String,
)

/**
 * True when the bubble of [state] is free for one of Gallito's lines: no check-in is open, a model can run, and
 * check-ins are on. Otherwise the bubble tells that task in its own words.
 */
fun bubbleIsFree(state: TodayState): Boolean {
    if (state.needsSetup) {
        return false
    }
    return state.checkIn == CheckInStatus.NONE || state.checkIn == CheckInStatus.DONE_TODAY
}

/**
 * The facts for a line from [state], the time [now], the day the bubble was last shown ([lastShownOn], null: never)
 * and the English name of the language being learned ([language]).
 */
fun bubbleFactsOf(state: TodayState, now: LocalDateTime, lastShownOn: LocalDate?, language: String): BubbleFacts {
    // The days of this week with a check-in.
    var checkInDays = 0
    for (day in state.week) {
        if (day.checkedIn) {
            checkInDays = checkInDays + 1
        }
    }

    // How long the bubble was not seen, in whole days.
    var daysAway: Long? = null
    if (lastShownOn != null) {
        daysAway = ChronoUnit.DAYS.between(lastShownOn, now.toLocalDate())
    }

    return BubbleFacts(
        now = now,
        status = state.checkIn,
        newCount = state.newCount,
        canPractice = state.canPractice,
        reviewDue = state.reviewDue,
        hasPlaces = state.places.isNotEmpty(),
        checkInDays = checkInDays,
        goalReached = state.useGoal > 0 && state.weekUses >= state.useGoal,
        daysAway = daysAway,
        language = language,
    )
}

/** True when [line] is true to say with [facts]. */
fun lineFits(line: BubbleLine, facts: BubbleFacts): Boolean {
    val hour = facts.now.hour
    val minuteOfDay = facts.now.hour * 60 + facts.now.minute
    val day = facts.now.dayOfWeek
    val weekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
    val notCheckedIn = facts.status == CheckInStatus.NONE
    val checkedIn = facts.status == CheckInStatus.DONE_TODAY

    // Before the day's check-in every line is about it: a greeting or a week line (their small line asks for the
    // check-in) or one of the check-in hints. Facts, fun lines and the other hints come after it.
    if (notCheckedIn && !isCheckInLine(line)) {
        return false
    }

    // A fact is about one language: it fits while that language is learned.
    if (line.kind == BubbleKind.FACT) {
        return line.language == facts.language
    }

    return when (line) {
        // Greetings: morning 5:00 to 11:59, afternoon 12:00 to 17:59, evening 18:00 to 21:59, late night 22:00 to 4:59
        // (the hours of his nightcap).
        BubbleLine.HELLO_MORNING, BubbleLine.HELLO_CROW -> hour >= 5 && hour <= 11
        BubbleLine.HELLO_AFTERNOON, BubbleLine.HELLO_AGAIN -> hour >= 12 && hour <= 17
        BubbleLine.HELLO_EVENING, BubbleLine.HELLO_DAY -> hour >= 18 && hour <= 21
        BubbleLine.HELLO_OWL, BubbleLine.HELLO_CAP -> isLateNight(hour)

        // The week: only good news.
        BubbleLine.WEEK_FRESH -> day == DayOfWeek.MONDAY
        BubbleLine.WEEK_FRIDAY -> day == DayOfWeek.FRIDAY
        BubbleLine.WEEK_WEEKEND -> weekend
        BubbleLine.WEEK_DAYS -> facts.checkInDays >= DAYS_TO_PRAISE
        BubbleLine.WEEK_GOAL -> facts.goalReached
        BubbleLine.WEEK_BACK -> facts.daysAway != null && facts.daysAway >= DAYS_AWAY

        // Hints: the day's question and "One small moment?" while there is no check-in today; the phrases, the
        // practice and real use once there is; a place chip on Today; the review.
        BubbleLine.HINT_QUESTION, BubbleLine.HINT_MOMENT, BubbleLine.HINT_TALK, BubbleLine.HINT_MISSED,
        BubbleLine.HINT_VOICE -> notCheckedIn
        BubbleLine.HINT_NEW -> checkedIn && facts.newCount > 0
        BubbleLine.HINT_PRACTICE -> checkedIn && facts.newCount == 0 && facts.canPractice
        BubbleLine.HINT_USE -> checkedIn && facts.newCount == 0
        BubbleLine.HINT_PLACE -> facts.hasPlaces
        BubbleLine.HINT_REVIEW -> facts.reviewDue > 0

        // Light lines: his fun facts at any time, lunch time, the weekend.
        BubbleLine.FUN_CROW, BubbleLine.FUN_FLY -> true
        BubbleLine.FUN_LUNCH -> minuteOfDay >= LUNCH_FROM_MINUTE && minuteOfDay < LUNCH_UNTIL_MINUTE
        BubbleLine.FUN_WEEKEND -> weekend

        // Every fact was answered above.
        else -> false
    }
}

/**
 * True when [line] is about the day's check-in: a greeting or a week line (the small line under it asks for the
 * check-in while there is none today) or one of the check-in hints.
 */
fun isCheckInLine(line: BubbleLine): Boolean {
    if (line.kind == BubbleKind.GREETING || line.kind == BubbleKind.WEEK) {
        return true
    }
    return line == BubbleLine.HINT_QUESTION || line == BubbleLine.HINT_MOMENT || line == BubbleLine.HINT_TALK ||
        line == BubbleLine.HINT_MISSED || line == BubbleLine.HINT_VOICE
}

/** The next step a greeting's small line tells with [facts]. */
fun nextStepOf(facts: BubbleFacts): NextStep {
    if (facts.status != CheckInStatus.DONE_TODAY) {
        return NextStep.CHECK_IN
    }
    // The same order as Today's main key: new phrases first, then practice.
    if (facts.newCount > 0) {
        return NextStep.NEW_PHRASES
    }
    if (facts.canPractice) {
        return NextStep.PRACTICE
    }
    return NextStep.DONE
}

/** [line] with what it needs from [facts]: a greeting's next step, and the number of days for WEEK_DAYS. */
fun todayLineOf(line: BubbleLine, facts: BubbleFacts): TodayLine {
    var nextStep: NextStep? = null
    if (line.kind == BubbleKind.GREETING || line.kind == BubbleKind.WEEK) {
        nextStep = nextStepOf(facts)
    }
    var dayCount = 0
    if (line == BubbleLine.WEEK_DAYS) {
        dayCount = facts.checkInDays
    }
    return TodayLine(line, nextStep, dayCount)
}

/**
 * Picks one of the lines that fit [facts], at random with [random], and never the line whose key is [lastKey] (the
 * line said last) unless it is the only one that fits. Any kind may come: a greeting, a hint, a light line or a fact
 *.
 */
fun chooseLine(facts: BubbleFacts, lastKey: String, random: Random): TodayLine {
    // Every line that is true to say now.
    val fitting = ArrayList<BubbleLine>()
    for (line in BubbleLine.entries) {
        if (lineFits(line, facts)) {
            fitting.add(line)
        }
    }

    // Leave out the line said last, so the bubble never says the same line twice in a row.
    val choices = ArrayList<BubbleLine>()
    for (line in fitting) {
        if (line.key != lastKey) {
            choices.add(line)
        }
    }
    if (choices.isEmpty()) {
        choices.addAll(fitting)
    }

    // A greeting fits at every hour, so there is always a choice. Were nothing left, Gallito would still say the
    // day's question before the check-in, and his own fun fact after it.
    if (choices.isEmpty()) {
        if (facts.status == CheckInStatus.NONE) {
            return todayLineOf(BubbleLine.HINT_QUESTION, facts)
        }
        return todayLineOf(BubbleLine.FUN_CROW, facts)
    }
    val picked = choices[random.nextInt(choices.size)]
    return todayLineOf(picked, facts)
}
