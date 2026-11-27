package com.localingo.ai.framework

// RunEnvironment.kt
//
// What this file does: it lists what a run needs from outside itself: the prompt files, the model and the setup each
// step should use now, the day, a way to open a model, a way to wait, the safety guard's reminder sentence, and the
// ready content offered when no model can write.
//
// How it fits: the facade (AiReadWrite.kt) gives every run it starts one RunEnvironment (it fills it from what the app
// chose). The run (Run.kt) asks it when a step starts.

import java.time.LocalDate

/**
 * Everything a run needs from the outside. [currentModelOf] and [setupOf] are quick and are read when a step starts;
 * [open] is not quick (it may load a model) and runs on the worker thread.
 */
interface RunEnvironment {
    /** The prompt files. */
    val prompts: PromptFolder


    /** The model set for [step] now, or null when the app has set none. */
    fun currentModelOf(step: StepId): ModelId?

    /** Opens [model] for [step]. Throws ModelException (kind NOT_READY) saying what is missing: a file, a key. */
    fun open(step: StepId, model: ModelId): StepModel

    /** The prompt file and the temperature of [step] now. */
    fun setupOf(step: StepId): StepSetup

    /** The day of a session (the profile update dates it). */
    fun today(): LocalDate

    /** Waits [seconds] seconds on the worker thread (a run counts down a rate limit with it). */
    fun pause(seconds: Int)

    /**
     * The safety guard's reminder (HarmfulWords.kt) in the learner's own language [preferredLanguage]: the sentence
     * "safety_reminder" of understanding/templates.json, or the English one when that language has none.
     */
    fun safetyReminder(preferredLanguage: String): String

    /**
     * The ready content (ReadyContent.kt) for the learner of [profile] in [situation] (a labels.json key, or null for
     * "general"), with the joke chosen by [pick], or null when there is none.
     */
    fun readyContent(profile: Profile, situation: String?, pick: Int): ReadyContent?
}
