package com.localingo.controller.review

// ReviewState.kt
//
// What this file does: it says what the Review tab shows and what the learner can do there: the phrases they kept,
// grouped by where they came from (the newest first), each with "Hear it", "I used it" (one tap, no proof asked: a text
// message or a try counts), how many times it was used, and delete; and the card that starts a round of the spaced
// review. The state is plain data; the words come from the screen.
//
// How it fits: ReviewPresenter builds a ReviewState and implements ReviewActions; the screen
// (view/review/ReviewScreen.kt) draws the state and calls the actions.

import com.localingo.model.app.PhraseItem
import java.time.LocalDate

/** A kept phrase ([item]) and how many times the learner used it in real life ([timesUsed]). */
data class ReviewPhrase(val item: PhraseItem, val timesUsed: Int)

/**
 * The kept phrases that came from one source: one check-in's conversation or one kind of place. [label] is the
 * source's name (the conversation's title or the place).
 */
data class ReviewGroup(val label: String, val phrases: List<ReviewPhrase>)

/**
 * What the Review tab shows:
 * - [groups]: the kept phrases by where they came from, the group with the phrase kept most recently first;
 * - [focused]: a phrase the screen scrolls to (Today opened it), or null;
 * - [justUsed]: the phrase whose "I used it" was just tapped (the screen says "Added to your week"), or null;
 * - [confirmDelete]: the phrase the learner asked to delete and has not answered about yet, or null;
 * - [voiceTag]: the language tag for "Hear it" (null: hidden); [voiceAvailable]: the phone can speak it;
 *   [voiceStarting]: its speech engine is still starting;
 * - [dueToday]: how many kept phrases of the active language are due for the spaced review today; [nextReview]: the
 *   next day one is due (null when none is due later);
 * - [needsReview]: what Gallito's hint shows (he guides to Start): phrases are due and no question (a delete) is open;
 * - [confetti]: how many times "I used it" has reached the week's goal while this tab was open (GoalConfetti): each new
 *   one asks Gallito for his confetti toss; 0 for none.
 */
data class ReviewState(
    val groups: List<ReviewGroup>,
    val focused: String?,
    val justUsed: String?,
    val confirmDelete: String?,
    val voiceTag: String?,
    val voiceAvailable: Boolean,
    val voiceStarting: Boolean,
    val dueToday: Int,
    val nextReview: LocalDate?,
    val needsReview: Boolean,
    val confetti: Int = 0,
)

/** What the learner can do in Review. An action for a phrase that is not there does nothing. */
interface ReviewActions {
    /** The learner used the phrase [id] in real life: one win with today's date and where the phrase came from. */
    fun used(id: String)

    /** Reads the phrase [id] aloud (the chosen version), only on a tap. */
    fun hear(id: String)

    /** Asks to delete the phrase [id]; [confirm] does it. */
    fun askDelete(id: String)

    /** Yes: deletes the phrase that was asked about (the phrase only: the profile is not changed). */
    fun confirm()

    /** No: keeps it. */
    fun cancel()

    /** Starts a round of the spaced review (opens the round's screen). Does nothing when no phrase is due. */
    fun startReview()
}
