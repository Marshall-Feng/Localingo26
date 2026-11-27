package com.localingo.controller.phrases

// NewPhrasesState.kt
//
// What this file does: it says what the "New phrases" screen shows and what the learner can do there. The phrases a
// check-in made wait as NEW; nothing is added to the learner's phrases until they say "Add". The state holds the queue
// of this visit, the position in it, and the small panels (why this phrase was made, the summary at the end).
//
// How it fits: NewPhrasesPresenter builds the state and implements NewPhrasesActions; NewPhrasesScreen draws the state
// and calls the actions. Another layout of the same screen (a list with checkboxes, cards) uses the same state and the
// same actions.

import com.localingo.model.app.Highlights
import com.localingo.model.app.PhraseItem

/** Why a phrase was made: the learner's own text and what they wanted to say (the situation's intended message). */
data class Why(val learnerText: String, val intendedMessage: String)

/** How the visit ended: how many phrases were [added] and how many were [skipped]. */
data class Summary(val added: Int, val skipped: Int)

/**
 * What the New phrases screen shows:
 * - [sourceLabel]: where the phrases come from (the conversation's title);
 * - [items]: the queue of this visit, with each phrase as it is now (its status changes as the learner decides);
 *   [index]: the one shown;
 * - [why]: the "Why?" panel, open when not null;
 * - [summary]: not null once the visit is over (every phrase decided, or the learner finished from a list);
 * - [selected]: the ids ticked in a list layout;
 * - [voiceTag]: the language tag the phone's voice uses for these phrases (null: the language has no tag, so "Hear it"
 *   is hidden); [voiceAvailable]: the phone can speak it now (false: the button says there is no voice);
 *   [voiceStarting]: the phone's speech engine is still starting (the button says the voice is getting ready);
 * - [highlights]: what the keyword colors are found from (null: "Highlight key words" is off).
 */
data class NewPhrasesState(
    val sourceLabel: String,
    val items: List<PhraseItem>,
    val index: Int,
    val why: Why?,
    val summary: Summary?,
    val selected: Set<String>,
    val voiceTag: String?,
    val voiceAvailable: Boolean,
    val voiceStarting: Boolean,
    val highlights: Highlights? = null,
)

/** What the learner can do with the new phrases. An action that does not fit does nothing. */
interface NewPhrasesActions {

    /** Chooses the version of the shown phrase whose level is [level] ("simple" or "fuller"). */
    fun choose(level: String)

    /**
     * Like choose(level), for the phrase with this [id] in the queue (a list layout has no shown phrase). An id that is
     * not in the queue does nothing.
     */
    fun choose(id: String, level: String)

    /** Adds the shown phrase to the learner's phrases, with the version that is chosen, and shows the next one. */
    fun add()

    /** Leaves the shown phrase out and shows the next one. */
    fun skip()

    /** Replaces the text of the chosen version of the shown phrase by [text] (a blank text does nothing). */
    fun edit(text: String)

    /**
     * Like edit(text), for the phrase with this [id] in the queue (a list layout has no shown phrase). An id that is
     * not in the queue does nothing.
     */
    fun edit(id: String, text: String)

    /** Reports the shown phrase as wrong: it is taken out of the queue and never shown again. [reason] is optional. */
    fun report(reason: String?)

    /** Opens or closes the panel that says why this phrase was made. */
    fun why()

    /** Reads the chosen version of the shown phrase aloud. */
    fun hear()

    /** Shows the next phrase without deciding (and the summary after the last one). */
    fun next()

    /** Shows the phrase before (and the last phrase when the summary is shown). */
    fun previous()

    /** For a list layout: ticks or unticks the phrase [id]. */
    fun toggleSelected(id: String)

    /** For a list layout: adds exactly the ticked phrases and leaves the others waiting. */
    fun addSelected()

    /** For a list layout: skips every phrase that is still waiting. */
    fun skipRest()

    /**
     * Opens the practice chat of this check-in. After the last phrase (the summary) the screen is left for it. While a
     * phrase is shown it is added first (as add does) and the practice opens on top of this screen: when the learner
     * comes back the visit goes on with the next phrase, or with the summary.
     */
    fun practiceNow()

    /**
     * For a list of cards: reads the phrase [id] aloud (the chosen version). An id that is not waiting does nothing.
     */
    fun hear(id: String)

    /**
     * For a list of cards: leaves the phrase [id] out. The visit ends when no phrase is left waiting. An id that is not
     * waiting does nothing.
     */
    fun skip(id: String)

    /**
     * For a list of cards: reports the phrase [id] as wrong ([reason] is optional), as report(reason) does for the
     * shown one. The visit ends when no phrase is left waiting.
     */
    fun report(id: String, reason: String?)

    /**
     * "Start practice": every phrase that still waits is kept (the learner keeps them by practicing them) and the
     * practice of this check-in opens in place of this screen. With nothing waiting it only opens the practice.
     */
    fun keepAllAndPractice()

    /** "Back to Today": ends the task and shows its tab. */
    fun leave()
}
