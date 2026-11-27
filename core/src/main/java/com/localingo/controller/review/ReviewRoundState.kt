package com.localingo.controller.review

// ReviewRoundState.kt
//
// What this file does: it says what a round of the spaced review shows and what the learner can do in it. A round asks
// at most ROUND_SIZE of the due cards, one at a time: first the meaning (the learner says the phrase in their head, or
// types it first), then Show turns the card, and the learner grades themself with Again or Got it. The state is plain
// data; the words come from the screen. The typed text is part of the state and nothing else: it is never saved.
//
// How it fits: ReviewRoundPresenter builds a ReviewRoundState and implements ReviewRoundActions; the screen
// (view/review/ReviewRoundScreen.kt) draws the state and calls the actions.

import com.localingo.model.app.PhraseItem
import com.localingo.model.app.Highlights

/**
 * How a round ended: [cards] cards were answered (each card counts once: the repeat of an "Again" card does not),
 * [gotIt] of them were answered "Got it" the first time, and [stillDue] cards are due now, after the round (when more
 * than a round's worth were due).
 */
data class RoundSummary(val cards: Int, val gotIt: Int, val stillDue: Int)

/**
 * What a round shows:
 * - [card]: the phrase that is asked now (null when the round is over);
 * - [turned]: Show was pressed, so the phrase is shown;
 * - [typed]: what the learner typed in the optional box before Show (kept in memory only);
 * - [position] and [length]: where the card is in the round (the repeats of "Again" cards count in the length once
 *   they are added);
 * - [repeat]: this showing is the second one of a card answered "Again": practice only, its answer does not change the
 *   card;
 * - [summary]: how the round ended, once it is over (null before);
 * - [voiceTag]: the language tag of the card's phrase for "Hear it" (null: hidden); [voiceAvailable]: the phone can
 *   speak it; [voiceStarting]: its speech engine is still starting;
 * - [answer]: the answer the learner just gave (true: Got it, false: Again). It is only there until they press Show on
 *   the next card, so the screen can give Gallito one beat of a reaction to it (null otherwise);
 * - [highlights]: what the keyword colors are found from (null: "Highlight key words" is off).
 */
data class ReviewRoundState(
    val card: PhraseItem?,
    val turned: Boolean,
    val typed: String,
    val position: Int,
    val length: Int,
    val repeat: Boolean,
    val summary: RoundSummary?,
    val voiceTag: String?,
    val voiceAvailable: Boolean,
    val voiceStarting: Boolean,
    val answer: Boolean?,
    val highlights: Highlights? = null,
)

/**
 * What the learner can do in a round. An action that does not fit the moment (Got it before Show, Show twice) does
 * nothing.
 */
interface ReviewRoundActions {
    /**
     * The learner typed [text] in the box before Show (kept in memory, never saved). Does nothing once the card is
     * turned.
     */
    fun type(text: String)

    /** Turns the card: the phrase is shown. */
    fun show()

    /** "Again": the card goes back to box 1, due tomorrow, and comes back once at the end of the round. */
    fun again()

    /** "Got it": the card goes up one box. */
    fun gotIt()

    /** Reads the phrase aloud, only on a tap and only after Show. */
    fun hear()

    /** Starts a round of the cards that are still due (only when the summary says some are). */
    fun anotherRound()

    /** Leaves the round (what was answered is saved already). */
    fun close()
}
