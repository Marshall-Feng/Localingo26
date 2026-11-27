package com.localingo.controller.today

// TodayState.kt
//
// What this file does: it says what the Today screen shows and what the learner can do there: where the check-in is,
// how many new phrases wait, what to practice and to review, the week's dots, and the learner's places (one shortcut
// each). The state is plain data with no display text: a status is an enum value, a date is a
// LocalDate, and the only texts are the learner's own data or a model's words (a conversation's title, a phrase).
//
// How it fits: TodayPresenter builds a TodayState and implements TodayActions; the screen (view/today/TodayScreen.kt)
// draws the state and calls the actions.

import com.localingo.controller.core.CheckInMode
import com.localingo.controller.core.OpenRun
import com.localingo.model.app.DayMark
import com.localingo.model.app.NameProblem
import java.time.LocalDate

/** Where today's check-in is. */
enum class CheckInStatus {
    // No check-in is open and none was done today: the card asks the question.
    NONE,

    // A check-in is open and a model step runs for it now.
    RUNNING,

    // A check-in is open and a result waits for the learner to confirm.
    WAITING,

    // A check-in is open, no step runs and no result waits: it is ready to go on (after a failure, a stop or the
    // terminate key, in the same run of the app).
    READY,

    // The learner checked in today (or said "Nothing today") and nothing is open.
    DONE_TODAY,

    // The learner switched check-ins off in the profile's data sources.
    OFF,
}

/**
 * What the Today screen shows:
 * - [date]: today;
 * - [checkIn]: where the check-in is;
 * - [voiceOffered]: the "Say it" button is shown (the voice data source is on and the phone can recognize the learner's
 *   own language);
 * - [newCount]: how many of this week's phrases wait to be kept;
 * - [week]: the seven days of the week, Monday first;
 * - [canPractice]: a check-in has a translation to practice;
 * - [weekUses]: how many phrases the learner used in real life this week, in every language; [useGoal]: the number
 *   they aim for;
 * - [reviewDue]: how many kept phrases of the active language are due for the spaced review today;
 * - [places]: the kinds of place of the learner's place profile ("gym"), which the place sheet offers for practice;
 * - [needsSetup]: no model can run the steps of a check-in (nothing chosen, a file not downloaded, a key missing), so
 *   Today offers the setup;
 * - [open]: where the open check-in's run is, never with a model problem (null: none is open, or its step failed and
 *   it is simply ready to go on; the check-in's own page shows the problem); [openWords]: what the learner said in
 *   it, which the bubble quotes (null when there is nothing to quote);
 * - [needsCheckIn]: what Gallito's hint shows (he guides to the main button): no check-in was done today and none is open,
 *   check-ins are on, and a model can run one;
 * - [bubble]: the line Gallito says in his bubble while no task is in progress (a greeting, a hint, a light line or a
 *   fact; BubbleLineChooser.kt), or null while the bubble tells a task (an open check-in, the setup, check-ins off);
 * - [ownLanguage]: the learner's own language by its English name, for the common kinds of place "Add a place" offers
 *   ("" without a profile); [addPlaceError]: what is wrong with the place the learner last tried to add (null: nothing).
 */
data class TodayState(
    val date: LocalDate,
    val checkIn: CheckInStatus,
    val voiceOffered: Boolean,
    val newCount: Int,
    val week: List<DayMark>,
    val canPractice: Boolean,
    val weekUses: Int,
    val useGoal: Int,
    val reviewDue: Int,
    val places: List<String>,
    val needsSetup: Boolean,
    val open: OpenRun?,
    val openWords: String?,
    val needsCheckIn: Boolean,
    val bubble: TodayLine? = null,
    val ownLanguage: String = "",
    val addPlaceError: NameProblem? = null,
)

/** What the learner can do on Today. */
interface TodayActions {
    /** Opens the setup ("How should Gallito think?"), offered while no model can run the steps of a check-in. */
    fun openSetup()

    /** Starts the check-in in [mode], or goes on with the one that is open. */
    fun checkIn(mode: CheckInMode)

    /** Opens the new phrases to approve one by one. Does nothing when there is none. */
    fun openNewPhrases()

    /** Opens the practice chat of the latest check-in that has a translation. Does nothing when there is none. */
    fun practice()

    /** Opens a round of the spaced review. Does nothing when no phrase is due. */
    fun review()

    /** Opens the phrases for the kind of place [type] (one of [TodayState.places]; anything else does nothing). */
    fun openPlace(type: String)

    /**
     * "Add a place": adds
     * the kind of place [type] to the profile and turns the place profile on, so its chip shows. A blank text does
     * nothing; a text that is not a name shows [TodayState.addPlaceError].
     */
    fun addPlace(type: String)
}
