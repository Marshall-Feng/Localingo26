package com.localingo.controller.checkin

// CheckInState.kt
//
// What this file does: it says what the check-in screen shows. The check-in is a chat with Gallito: the chat is a list
// of items (ChatItem) built from the run of the AI module, so a screen made again is the screen it was before. Under
// the chat is what the learner can do now (InputBar). The state holds meaning, never display text: a line of Gallito
// is an enum value, a problem is a ScreenProblem, and the texts the learner wrote and the results of the models (a
// situation, a conversation) pass through as data.
//
// How it fits: CheckInPresenter builds a CheckInState after every change; CheckInScreen and its pages draw it. What the
// learner can do is in CheckInActions.kt; the chat is built by chatOf (CheckInChat.kt); the small facts of the pages
// (a key phrase, the payoff, where the check-in started) are in CheckInFacts.kt. The place phrases (Places) use Busy.

import com.localingo.ai.framework.ContextIssue
import com.localingo.ai.framework.Conversation
import com.localingo.ai.framework.StepId
import com.localingo.controller.core.BigMoment
import com.localingo.controller.core.PackOffer
import com.localingo.controller.core.RatingPrompt
import com.localingo.controller.core.ScreenProblem
import com.localingo.controller.core.Voice
import java.time.Instant
import com.localingo.model.app.Highlights

/** What Gallito says by himself. The view turns each into words. */
enum class GallitoLine {
    // The question that opens a check-in.
    ASK,

    // He understood: "Nothing today" is fine.
    NOTHING_TODAY_OK,

    // He asks what worked (the learner said "Something that worked").
    WIN_ASK,

    // He is glad about what worked.
    WIN_THANKS,

    // The conversation was approved: he is making the phrases, and the learner may leave.
    TRANSLATING,

    // The phrases are made (they are on Today and in New phrases).
    PHRASES_READY,

    // The profile update is saved: the check-in is done.
    PROFILE_SAVED,
}

/** The two things the learner can choose instead of typing. */
enum class LearnerChoice { NOTHING_TODAY, SOMETHING_WORKED }

/**
 * The state of a result card in the chat: REJECTED (the learner said "Not quite"; the card is dimmed with its reason),
 * CURRENT (it waits for the learner) or APPROVED.
 */
enum class CardStatus { REJECTED, CURRENT, APPROVED }

/** One item of the chat. "sealed" means the classes below are the only kinds of item. */
sealed interface ChatItem {

    /** A line Gallito says by himself. */
    data class Gallito(val line: GallitoLine) : ChatItem

    /** What the learner typed (or said, or picked from the suggestions). */
    data class Learner(val text: String) : ChatItem

    /** What the learner picked instead of typing. */
    data class Chose(val choice: LearnerChoice) : ChatItem

    /**
     * The situation (the understanding step, LLM1). [reason] is what the learner said was different, for a rejected
     * card; null otherwise (or when they gave no reason).
     */
    data class Situation(val result: ContextIssue, val status: CardStatus, val reason: String?) : ChatItem

    /** The practice conversation (LLM2), written in the learner's own language. [reason] as for a Situation. */
    data class ConversationCard(val result: Conversation, val status: CardStatus, val reason: String?) : ChatItem

    /**
     * The translation (LLM3), as far as the learner needs to see it:
     * - [main]: the main message in its simple version (null when the translation has none);
     * - [phraseCount]: how many phrases were made;
     * - [safetyNote]: the translation's safety note ("" when none);
     * - [fuller]: the fuller version of the main message (null: none);
     * - [tone] and [region]: the labels of the simple version ("" when not given);
     * - [phrases]: the key phrases. The page shows only [main] and the count when there are none.
     */
    data class Translation(
        val main: String?,
        val phraseCount: Int,
        val safetyNote: String,
        val status: CardStatus,
        val fuller: String?,
        val tone: String,
        val region: String,
        val phrases: List<KeyLine>,
    ) : ChatItem

    /** A step failed or was stopped: the kind of problem, for the plain words. */
    data class ProblemLine(val problem: ScreenProblem) : ChatItem
}

/** What the learner can do now: the part of the screen under the chat. "sealed": these are the only kinds. */
sealed interface InputBar {

    /** Nothing: a step runs (the screen shows the busy line with Stop), or nothing is left to do. */
    data object None : InputBar

    /**
     * The box, with sentence starters the screen offers as chips, "Nothing today" and
     * "Something that worked". The starters become the learner's words, so they are in [ownLanguage], the learner's
     * own language by its English name ("Spanish"; empty without a profile: the app's language). [missedExample] says which example the question shows: the missed moment's (true) or the coming
     * talk's (false), chosen at random each time the check-in opens.
     * [demoExample] is the one sentence the Demo has real replies for, while the Demo is in use (else null): the screen
     * says so and offers it.
     */
    data class Typing(
        val starterPlace: String?,
        val ownLanguage: String,
        val missedExample: Boolean,
        val demoExample: String?,
    ) : InputBar

    /** The box asks what worked. */
    data object Win : InputBar

    /** The result of [step] waits for the learner. [canGoBack]: "Back to the situation" is offered. */
    data class Confirm(val step: StepId, val canGoBack: Boolean) : InputBar

    /** The learner said "Not quite" for [step] and is asked what is different (or to just try again). */
    data class Reason(val step: StepId) : InputBar

    /**
     * A step failed or was stopped ([problem]). "Try again" runs it again. The other fields:
     * - [canChange]: "Change what I said" is offered (before the situation is approved);
     * - [again]: the step failed once more after the learner pressed "Try again" (Gallito then cries, not only looks
     * sad);
     * - [step]: the step that failed (null: not known, and the header names no step);
     * - [canGoBack]: "Back" to the nearest earlier result is possible;
     * - [internetOff]: "Use the internet" is off, so an unreachable model offers Settings;
     * - [phrasesReady]: the step was the profile update and the phrases exist, so the page keeps "Practice now" and
     * "See your new phrases" and offers "Try saving again";
     * - [phoneModel]: the free model is busy and a model on this phone can write, so the page offers "Use the model on
     * the phone";
     * - [pauseEndsAt]: when the pause a busy free model asked for ends (counted from the moment the failure was first
     * seen, so the countdown never starts over), or null when there is none to count down.
     */
    data class Problem(
        val problem: ScreenProblem,
        val canChange: Boolean,
        val again: Boolean,
        val step: StepId?,
        val canGoBack: Boolean,
        val internetOff: Boolean,
        val phrasesReady: Boolean,
        val phoneModel: Boolean = false,
        val pauseEndsAt: Instant? = null,
    ) : InputBar

    /**
     * Gallito asks a follow-up question before he writes the situation, because what the learner said is not enough
     * (the chosen design D-1; the understanding step writes [question] in the learner's own language). It
     * is question [number] of [of] (at most 2). [answers] are the learner's words and their earlier answers, in order;
     * [guess] is what Gallito will go on with if the learner skips (the draft's intended message; null: not shown).
     * Example: FollowUp("Nice! What do you want to tell them, or ask them?", 1, 2, listOf("Video call with my partner's
     * parents on Sunday"), "Tell them how the interview went").
     */
    data class FollowUp(
        val question: String,
        val number: Int,
        val of: Int,
        val answers: List<String>,
        val guess: String?,
    ) : InputBar

    /**
     * The check-in is done: practice now ([canPractice]) or see the new phrases. [payoff] is the sentence the learner
     * could not say, in the language learned, with its key phrases (null: not shown). [remember] are short facts the
     * profile update added, in the learner's own language (empty for a session with a safety note; the card is then
     * not shown). [bigMoment] is the big moment Gallito celebrates face to face on this check-in (the first check-in,
     * a week of check-ins kept), or null.
     */
    data class Done(
        val canPractice: Boolean,
        val payoff: Payoff?,
        val remember: List<String>,
        val bigMoment: BigMoment?,
    ) : InputBar

    /** "Nothing today" or a win was saved: only the way back to Today is left. */
    data object Finished : InputBar
}

/**
 * A step that runs now ([step]) and when it was asked for ([startedAt]; the view counts the seconds from there).
 * [retryIn] is the seconds left while the free tier is busy and the step waits to try again by itself, or null while
 * the step runs. The place phrases use it too.
 */
data class Busy(val step: StepId, val startedAt: Instant, val retryIn: Int? = null)

/** Text the presenter puts in the box. [serial] changes with every new one, so the same text can be put again. */
data class Draft(val text: String, val serial: Int)

/**
 * What the check-in screen shows:
 * - [chat]: the whole conversation so far; [bar]: what the learner can do; [busy]: the step that runs, or null;
 * - [draft]: the text to put in the box;
 * - [voiceOffered]: the mic is offered; [voice]: the state of the hold-to-talk button (the text it hears goes into the
 *   box, it is not sent by itself);
 * - [canStartOver]: the menu offers "Start over" (a check-in is open and its profile update is not saved yet);
 *   [startOverAsked]: the learner pressed it and is asked to confirm;
 * - [pack]: the offer of the speech pack of the learner's own language ([packLanguage] is its name), shown in place of
 *   the mic while the phone lacks it;
 * - [rating]: the optional question "How well does this fit your life?" about the check-in's practice conversation,
 *   shown when the check-in is done and its phrases are ready, with the rating given so far chosen; it stays until the
 *   learner leaves the page or skips (null: nothing to ask);
 * - [needsSetup]: no model can run the first step (nothing chosen, a file not downloaded, a key missing), so the
 *   question page offers the setup before the learner speaks;
 * - [highlights]: what the keyword colors are found from (null: "Highlight key words" is off);
 * - [reasonDraft]: the words to put in the "Not quite" sheet's box when its screen is shown again (a new serial each
 *   time they must be put there; empty: none).
 */
data class CheckInState(
    val chat: List<ChatItem>,
    val bar: InputBar,
    val busy: Busy?,
    val draft: Draft,
    val voiceOffered: Boolean,
    val canStartOver: Boolean,
    val startOverAsked: Boolean,
    val voice: Voice,
    val pack: PackOffer,
    val packLanguage: String,
    val rating: RatingPrompt?,
    val needsSetup: Boolean,
    val highlights: Highlights? = null,
    val reasonDraft: Draft = Draft("", 0),
)
