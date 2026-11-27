package com.localingo.controller.place

// PlacePracticeState.kt
//
// What this file does: it says what the place practice shows and what the learner can do there. A visit to a place
// has four pages: "At the gym? What fits today?" with a few choices and "Not today"; the overview of a new set of three
// phrases ("Practice these" or "Different ones"); the phrases one at a time, with "Hear it", a quiet rehearsal and Keep
// or Skip; and the end, with "New set" and "Done". The phrases come from the learner's own place entry (what they do
// there) and one model step (the phrase set, prompt llm5).
//
// How it fits: PlacePracticePresenter keeps the visit and builds a PlacePracticeState (with the help of
// PlacePracticeStateBuilder.kt); the screen (view/place/PlacePracticeScreen.kt) draws it and calls
// PlacePracticeActions.

import com.localingo.controller.checkin.Busy
import com.localingo.controller.core.RatingPrompt
import com.localingo.controller.core.ScreenProblem
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.TipKind
import com.localingo.model.app.Highlights

/**
 * The pages of a visit:
 * - CHOOSE: the question "What fits today?" with the choices;
 * - OVERVIEW: a new set waits for the learner's yes, with all its phrases at once ("Practice these" or "Different
 * ones"; the chosen design);
 * - PHRASES: the phrases one at a time;
 * - END: what was kept, "New set" and "Done".
 */
enum class PlacePage { CHOOSE, OVERVIEW, PHRASES, END }

/**
 * One choice for "What fits today?": a thing the learner does at this place (their own words from the profile), or the
 * general one. "sealed" means these two are the only kinds of choice.
 */
sealed interface PlaceChoice {
    /** A thing the learner does at the place, in their own words ([text], from the profile). */
    data class Interaction(val text: String) : PlaceChoice

    /** "Something to say there": the place has no interactions or activities in the profile. */
    data object General : PlaceChoice
}

/**
 * A quiet rehearsal: what the learner typed ([text]), the tip for it ([tip]; never "wrong") and the line that was
 * expected ([expected]).
 */
data class Rehearsal(val text: String, val tip: TipKind, val expected: String)

/** How a visit ended: how many phrases were [kept] and how many were [skipped]. */
data class PlaceSummary(val kept: Int, val skipped: Int)

/**
 * What the place practice shows:
 * - [type]: the kind of place;
 * - [page]: the page of the visit;
 * - [choices]: the choices of the CHOOSE page;
 * - [busy]: the step that runs now (shown with Stop), or null;
 * - [problem]: the problem of the step that failed or was stopped, or null;
 * - [phrases]: the set of the visit; [index]: the position of the phrase shown on the PHRASES page;
 * - [open]: the shown phrase's pronunciation and meaning are open;
 * - [note]: the set's safety note (empty when there is none);
 * - [rehearsal]: the last quiet rehearsal of the shown phrase, or null;
 * - [summary]: what was kept, on the END page (null before);
 * - [voiceTag]: the language tag "Hear it" reads in (null: no voice); [voiceAvailable]: the phone can speak it;
 * [voiceStarting]: the phone's speech engine is still starting;
 * - [rating]: the optional question "How well does this fit your life?" about the set, asked on the END page, with
 * the rating given so far chosen; it stays until the learner leaves the page or skips (null: nothing to ask);
 * - [needsSetup]: no model can write the phrases, so the question card offers the setup before a choice;
 * - [setupHelps]: the problem is mended in the setup (a refused key, an unknown or missing model), so the problem card
 * offers it;
 * - [internetOff]: "Use the internet" is off in Settings, so an unreachable online model is most likely that switch;
 * the problem card then says so and offers Settings (the chosen design "Match the check-in");
 * - [highlights]: what the keyword colors are found from (null: "Highlight key words" is off).
 */
data class PlacePracticeState(
    val type: String,
    val page: PlacePage,
    val choices: List<PlaceChoice>,
    val busy: Busy?,
    val problem: ScreenProblem?,
    val phrases: List<PhraseItem>,
    val index: Int,
    val open: Boolean,
    val note: String,
    val rehearsal: Rehearsal?,
    val summary: PlaceSummary?,
    val voiceTag: String?,
    val voiceAvailable: Boolean,
    val voiceStarting: Boolean,
    val rating: RatingPrompt?,
    val needsSetup: Boolean,
    val setupHelps: Boolean,
    val internetOff: Boolean,
    val highlights: Highlights? = null,
)

/** What the learner can do at a place. An action that does not fit the page does nothing. */
interface PlacePracticeActions {
    /**
     * On the END page: answers the optional question about the set of phrases with [rating], 1 to 4 (a number outside
     * that does nothing).
     */
    fun rate(rating: Int)

    /** On the END page: "Skip". Nothing is saved, and the question is not asked again for this set in this visit. */
    fun skipRating()

    /** The learner chose what fits today ([choice]): the model is asked for the phrases of the place. */
    fun choose(choice: PlaceChoice)

    /** "Not today": closes the screen. Nothing is saved and no model is asked. */
    fun notToday()

    /** Stops the step that runs. It can be asked again. */
    fun stop()

    /** After a problem: asks again. */
    fun tryAgain()

    /** Shows or hides the pronunciation and meaning of the shown phrase. */
    fun toggleOpen()

    /** Reads the shown phrase aloud, only on a tap. */
    fun hear()

    /**
     * The learner typed what they would say ([text]), to rehearse quietly: the tip appears. A blank text does nothing.
     */
    fun rehearse(text: String)

    /** Keeps the shown phrase and shows the next. */
    fun keep()

    /** Leaves the shown phrase out and shows the next. */
    fun skip()

    /** On the END page: asks for another set for the same place (the set just shown is told as turned down). */
    fun newSet()

    /** Leaves the screen. */
    fun done()

    /** On the OVERVIEW page: "Practice these" (the learner's yes); the phrases open one at a time. */
    fun practiceThese()

    /**
     * On the OVERVIEW page: "Different ones", with the learner's [reason] (null or blank: none); the set is turned down
     * and another is written.
     */
    fun differentOnes(reason: String?)

    /** Opens the setup ("How should Gallito think?"). */
    fun openSetup()

    /** Opens Settings, where the switch "Use the internet" is; offered with a problem while that switch is off. */
    fun openSettings()

    /** Opens the place profile ("Change your places"), where the learner adds, pauses or removes places. */
    fun openPlaceProfile()
}
