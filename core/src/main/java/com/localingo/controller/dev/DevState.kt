package com.localingo.controller.dev

// DevState.kt
//
// What this file does: it says what the Developer options screen shows (DevState) and what a developer can do there
// (DevActions). The screen exists in debug builds only. Its text is mostly data (a model's own reply, an exception's
// message, a prompt), so the state carries it as it is; the words around it (headings, buttons) are the screen's.
//
// How it fits: DevPresenter builds a DevState and implements DevActions; DeveloperScreen (in the app module) draws the
// state and calls the actions.

import com.localingo.ai.framework.StepId
import com.localingo.controller.place.Arrival
import com.localingo.model.app.GallitoColors
import com.localingo.model.app.PhrasesPerCheckIn

/**
 * A sample learner the developer can load: [id] is the file's name without ".json"; [name] is the learner's first
 * name.
 */
data class SampleLearner(val id: String, val name: String)

/** What waits for a yes or a no. The screen shows a question for it. */
sealed interface Pending {
    /** Load the sample [learner]? */
    data class LoadSample(val learner: SampleLearner) : Pending

    /** Delete everything and start again? */
    data object Reset : Pending
}

/**
 * One model attempt in the list: its place in the log ([index], the oldest is 0), which [step], which [model], how
 * long it took ([millis]), and why it failed ([error], null when it worked).
 */
data class AttemptRow(val index: Int, val step: String, val model: String, val millis: Long, val error: String?)

/** Everything about one attempt, for the page that shows what was sent and what came back. */
data class AttemptDetail(
    val step: String,
    val workflow: String,
    val model: String,
    val temperature: Double,
    val promptFile: String,
    val attempt: Int,
    val millis: Long,
    val system: String,
    val user: String,
    val reply: String?,
    val error: String?,
)

/**
 * The prompt of one [step]: its [file] now, the [variants] that exist (their names, without the step's file name and
 * ".md") and which one is in use ([variant], null for the step's own file).
 */
data class PromptLine(val step: StepId, val file: String, val variants: List<String>, val variant: String?)

/** The system prompt of [step] as it is sent ([system]), from the prompt [file], for the page that shows it. */
data class PromptPage(val step: StepId, val file: String, val system: String)

/** Something the code put right by itself (a repair) in [step], as the AI module reported it; [fatal]: a whole step. */
data class RepairRow(val step: String, val text: String, val fatal: Boolean)

/**
 * What Developer options show:
 * - [sayThis]: the sentence the microphone gives instead of the phone's recognizer, or null;
 * - [demo]: the Demo is in use, so "fail the next call" and "slow" apply;
 * - [failPending]: the next Demo call will fail;
 * - [slowSeconds]: the seconds each Demo call waits (0: none);
 * - [samples]: the sample learners that can be loaded;
 * - [phrasesPerCheckIn]: how many new phrases a check-in offers;
 * - [gallitoColors]: the colors Gallito is drawn in (shown when the app starts again);
 * - [attempts]: the model attempts, the newest first;
 * - [repairs]: the repairs the code made, the newest first;
 * - [detail]: the attempt whose page is open, or null;
 * - [pending]: a question waiting for yes or no, or null;
 * - [writeProblem]: the last file write that failed, or null;
 * - [places]: the learner's kinds of place, for "Arrive at";
 * - [arrival]: what "Arrive at" did last, or null;
 * - [prompts]: the prompt of every step;
 * - [promptPage]: the prompt whose page is open, or null.
 */
data class DevState(
    val sayThis: String?,
    val demo: Boolean,
    val failPending: Boolean,
    val slowSeconds: Int,
    val samples: List<SampleLearner>,
    val phrasesPerCheckIn: PhrasesPerCheckIn,
    val gallitoColors: GallitoColors,
    val attempts: List<AttemptRow>,
    val repairs: List<RepairRow>,
    val detail: AttemptDetail?,
    val pending: Pending?,
    val writeProblem: String?,
    val places: List<String>,
    val arrival: Arrival?,
    val prompts: List<PromptLine>,
    val promptPage: PromptPage?,
)

/** What a developer can do in Developer options. */
interface DevActions {
    /** Asks to load the sample learner [id]; confirm does it. */
    fun askLoadSample(id: String)

    /**
     * Sets the sentence that holding the microphone button gives, in place of the phone's recognizer ([text]; null or
     * blank turns it off). It lets the voice paths be tried on a phone or an emulator whose recognizer cannot be used.
     */
    fun setSayThis(text: String?)

    /** The next model call fails once (the Demo only). */
    fun failNextCall()

    /** Every model call waits [seconds] first (the Demo only); 0 turns it off. */
    fun setSlow(seconds: Int)

    /** How many new phrases a check-in offers from now on: one (the default), two or all. */
    fun setPhrasesPerCheckIn(count: PhrasesPerCheckIn)

    /** The colors Gallito is drawn in from the next start of the app: his own (CLASSIC) or the ORANGE experiment. */
    fun setGallitoColors(colors: GallitoColors)

    /**
     * Chooses the prompt [variant] of [step] (the name between the step's file name and ".md"; null: the step's own
     * file). A variant is an alternative prompt file. It applies from the next step.
     */
    fun choosePromptVariant(step: StepId, variant: String?)

    /** Opens the page that shows the system prompt of [step] as it is sent. */
    fun showPrompt(step: StepId)

    /** Closes the prompt page. */
    fun closePrompt()

    /** Opens the page of the attempt [index] (its AttemptRow.index). */
    fun showAttempt(index: Int)

    /** Closes the attempt page. */
    fun closeAttempt()

    /** Calls the entry point a sensor will call: the learner arrived at the kind of place [type]. */
    fun arriveAt(type: String)

    /** Asks to delete everything and start again; confirm does it. */
    fun askReset()

    /** "Yes" to the question that waits. */
    fun confirm()

    /** "No" to the question that waits. */
    fun cancel()
}
