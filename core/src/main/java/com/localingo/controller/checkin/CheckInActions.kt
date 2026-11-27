package com.localingo.controller.checkin

// CheckInActions.kt
//
// What this file does: it lists what the learner can do in the check-in: start it (type, speak, pick a suggestion,
// "Nothing today", "Something that worked"), answer Gallito's follow-up question, decide
// about what a step made (approve, "Not quite", back, another translation), recover from a problem (try again, change
// what they said, open the setup or Settings), start over, rate the conversation, and go on when it is done.
//
// How it fits: CheckInPresenter implements this interface; the check-in pages call it when the learner taps. An action
// that does not fit where the check-in is does nothing.

/** What the learner can do in the check-in. An action that does not fit where the check-in is does nothing. */
interface CheckInActions {

    /**
     * Opens the setup ("How should Gallito think?") from the problem of a step that is not ready or whose key was
     * refused (on its key page for a refused key).
     */
    fun openSetup()

    /**
     * Answers the optional question about the conversation with [rating], 1 to 4 (a number outside that does nothing).
     * The question is not asked again in this visit.
     */
    fun rate(rating: Int)

    /** "Skip": nothing is saved, and the question is not asked again in this visit. */
    fun skipRating()

    /** The learner put a finger on the mic: it listens (in the learner's own language) while held. */
    fun holdStart()

    /** The learner lifted the finger: the text heard goes into the box. */
    fun holdEnd()

    /**
     * "Get the speech pack": the phone fetches the pack of the learner's own language (or its speech settings open).
     */
    fun getSpeechPack()

    /**
     * Starts a check-in with what the learner wrote, [text] (a blank text does nothing), and asks the first step.
     */
    fun send(text: String)

    /** Puts the suggestion [text] in the box; sending it records that it was a suggestion. */
    fun useSuggestion(text: String)

    /** "Nothing today": today is remembered, Gallito answers, no model is asked. */
    fun nothingToday()

    /** "Something that worked": the box asks what worked. */
    fun somethingWorked()

    /** Saves [text] as something the learner said in real life (a win). A blank text does nothing. */
    fun sendWin(text: String)

    /**
     * "Yes, that's it" / "Yes, let's practice this" / "Looks good": the result that waits is approved and the next step
     * runs.
     */
    fun approve()

    /** "Not quite": asks what is different. */
    fun notQuite()

    /** Sends [text] as the reason and asks the step again. */
    fun sendReason(text: String)

    /** Asks the step again without a reason. */
    fun justTryAgain()

    /** Leaves the reason question and shows the result's buttons again. */
    fun cancelReason()

    /** "Back to the situation" (or another earlier result after a problem): the learner goes back one step. */
    fun back()

    /** "Make another translation". */
    fun makeAnotherTranslation()

    /** After a problem: runs the step that is due again. */
    fun tryAgain()

    /**
     * After a busy free model: makes the model on this phone the writer of every writing step (a choice that stays, as
     * in Settings) and runs the step that is due again with it. Does nothing when no model on the phone can write.
     */
    fun usePhoneModel()

    /** Before the situation is approved: deletes the check-in and puts what the learner wrote back in the box. */
    fun changeWhatISaid()

    /** Stops the step that runs. Nothing is recorded for it. Can be asked again. */
    fun stop()

    /** The menu's "Start over": asks the learner to confirm. */
    fun askStartOver()

    /** The learner said no to "Start over". */
    fun cancelStartOver()

    /** Deletes the open check-in and its new phrases (the learner said yes, or the caller is sure). */
    fun startOver()

    /** Done: goes to the new phrases of this check-in. */
    fun seeNewPhrases()

    /** Leaves the screen (after "Nothing today" or a win). */
    fun leave()

    /**
     * Answers Gallito's follow-up question with [text] (a blank text does nothing); the understanding step runs again
     * with it.
     */
    fun answerFollowUp(text: String)

    /**
     * "Skip this question": no more questions in this run; the draft situation waits for the learner at once, with no
     * model call.
     */
    fun skipFollowUp()

    /** Opens Settings, where "Use the internet" is (offered by a problem only while the switch is off). */
    fun openSettings()


    /**
     * The words in the question's box are now [text]. Only kept in memory, so the question asked before the task is
     * ended knows of them; nothing is drawn again.
     */
    fun keepTyped(text: String)

    /**
     * The words in the "Not quite" sheet's box are now [text]. Only kept, so they come back in the sheet when its screen
     * is shown again (after Settings or a new window); nothing is drawn again.
     */
    fun keepReasonTyped(text: String)
}
