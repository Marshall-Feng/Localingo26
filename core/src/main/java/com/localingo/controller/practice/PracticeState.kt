package com.localingo.controller.practice

// PracticeState.kt
//
// What this file does: it says what the practice chat shows and what the learner can do there. Gallito plays the other
// person of the conversation the learner approved, in the language being learned; the learner answers, and gets a
// soft tip, never "wrong". The state holds meaning, not words: a tip is a kind (SAME, CLOSE, OTHER) with the line that
// was expected, and the view says it.
//
// How it fits: PracticePresenter builds the state and implements PracticeActions; PracticeScreen draws the state and
// calls the actions. The lines come from the partner (PracticePartner.kt).

import com.localingo.controller.core.BigMoment
import com.localingo.controller.core.PackOffer
import com.localingo.controller.core.RatingPrompt
import com.localingo.controller.core.Voice
import com.localingo.model.app.Highlights
import com.localingo.model.app.TipKind

/** One bubble of the practice chat. "sealed": the two classes below are the only kinds. */
sealed interface PracticeItem {

    /**
     * A [line] of the other person. [open]: the learner tapped it to see the pronunciation and the meaning (silent
     * rehearsal).
     */
    data class Partner(val line: TargetLine, val open: Boolean) : PracticeItem

    /**
     * What the learner said ([text]), and the soft [tip] under it (null until the partner has judged it). [expected] is
     * the line that was expected.
     */
    data class Learner(val text: String, val tip: TipKind?, val expected: TargetLine) : PracticeItem
}

/**
 * The learner's turn: what to say in their own language ([wanted]), the expected [line], and the [replies] offered as
 * chips.
 */
data class YourTurn(val wanted: String, val line: TargetLine, val replies: List<String>)

/** A phrase of this check-in that the learner kept ([id], [text]), offered at the end with "I used it". */
data class KeptPhrase(val id: String, val text: String)

/** Text the presenter puts in the box. [serial] changes with every new one, so the same text can be put again. */
data class PracticeDraft(val text: String, val serial: Int)

/**
 * What the practice chat shows:
 * - [highlights]: what the keyword colors are found from (null: "Highlight key words" is off);
 * - [title] and [partnerRole]: from the conversation;
 * - [chat]: the talk so far; [turn]: the learner's turn (null when the talk is over or there is nothing to practice);
 *   [over]: the end; [bigMoment]: the big moment Gallito celebrates face to face at this end (the first practice
 *   finished), or null;
 * - [quietMode]: the learner's setting; while it is on, no mic is offered;
 * - [voiceTag]: the language tag for "Hear it" (null: the language has none); [voiceAvailable]: the phone can speak it;
 *   [voiceStarting]: the phone's speech engine is still starting;
 * - [draft]: the text the presenter puts in the box;
 * - [missing]: the check-in has no translation to practice (it was deleted, or is not made yet);
 * - [kept]: the phrases of this check-in the learner kept (offered at the end with "I used it"); [usedNotice]: "I used
 *   it" was just tapped ("Added to your week");
 * - [voiceOffered]: the mic is shown next to the box (voice on, quiet mode off, a recognizer for the language being
 *   learned); [voice]: its state. The text it hears goes into the box and is not sent by itself;
 * - [pack]: the offer of the speech pack of the language being learned ([packLanguage] is its name), shown in place of
 *   the mic while the phone lacks it;
 * - [rating]: the optional question "How well does this fit your life?" about the conversation, asked at the end of
 *   the practice (with the rating given so far chosen, if there is one; it stays until the learner leaves the page or
 *   skips); null when there is nothing to ask;
 * - [confetti]: how many times "I used it" has reached the week's goal in this practice (GoalConfetti): each new one
 *   asks Gallito for his confetti toss; 0 for none.
 */
data class PracticeState(
    val highlights: Highlights? = null,
    val title: String,
    val partnerRole: String,
    val chat: List<PracticeItem>,
    val turn: YourTurn?,
    val over: Boolean,
    val bigMoment: BigMoment?,
    val quietMode: Boolean,
    val voiceTag: String?,
    val voiceAvailable: Boolean,
    val draft: PracticeDraft,
    val missing: Boolean,
    val kept: List<KeptPhrase>,
    val usedNotice: Boolean,
    val voiceOffered: Boolean,
    val voice: Voice,
    val voiceStarting: Boolean,
    val pack: PackOffer,
    val packLanguage: String,
    val rating: RatingPrompt?,
    val confetti: Int = 0,
)

/** What the learner can do in the practice chat. An action that does not fit does nothing. */
interface PracticeActions {

    /**
     * At the end: answers the optional question about the conversation with [rating], 1 to 4 (a number outside that
     * does nothing). It replaces the earlier rating of this conversation; the answer already chosen takes it back.
     */
    fun rate(rating: Int)

    /** At the end: "Skip". Nothing is saved, and the question is not asked again in this visit. */
    fun skipRating()

    /** The learner says [text] for their turn (a blank text does nothing). */
    fun send(text: String)

    /** Puts the reply [text] (a chip) in the box. */
    fun useReply(text: String)

    /** Shows or hides the pronunciation and the meaning of the partner's line at [index] of the chat. */
    fun toggleLine(index: Int)

    /** Reads [text] aloud in the language being learned (only on a tap). */
    fun hear(text: String)

    /** Quiet mode on or off ([on]), saved in the settings. */
    fun setQuietMode(on: Boolean)

    /** The learner put a finger on the mic (it listens in the language being learned while held). */
    fun holdStart()

    /** The learner lifted the finger: the text heard goes into the box. */
    fun holdEnd()

    /**
     * "Get the speech pack": the phone fetches the pack of the language being learned (or its speech settings open).
     */
    fun getSpeechPack()

    /** At the end: the learner used the kept phrase [id] in real life ("I used it"): one win with today's date. */
    fun used(id: String)

    /** At the end: starts the talk again. */
    fun practiceAgain()

    /** Leaves the screen, one stage back ("Skip practice"). */
    fun leave()

    /** "Back to Today" at the end: the task is over, and its tab is shown. */
    fun finish()

    /**
     * The words in the answer box are now [text]. Only kept in memory, so the question asked before the task is ended
     * knows of them; nothing is drawn again.
     */
    fun keepTyped(text: String)
}
