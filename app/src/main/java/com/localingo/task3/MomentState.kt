package com.localingo.task3

// MomentState.kt
//
// What this file does: it is what the Task 3 page remembers while it is shown, and what each tap changes: the step
// shown now (and whether the last change was a step back), the note (its words and how long the learner spoke),
// whether the learner is editing the words or being asked "Discard this note?", whether the record key listens, the
// line Gallito gave to practice, and whether the note was used for real. It also says which mood Gallito shows for all
// of that, and whether the step waits for the learner (then Gallito's hint may come). Every value is a Compose state,
// so a change draws the page again. Nothing is saved: when the learner leaves the page, it is all forgotten.
//
// How it fits: Task3Page makes one MomentState (with remember) from the words the learner told on the check-in's Tell,
// calls its functions from the taps of its steps, and runs the timers (Gallito's talk, joy and hint, the heard words
// landing in the note); the step files (CheckNotesStep.kt, ...) only read its values and draw them.

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.localingo.gallito.GallitoMood

/**
 * What the Task 3 page remembers, and what each tap changes. The note starts as [toldWords], what the learner said
 * (or typed) on the check-in's Tell, and [toldSeconds], how long they spoke (0 for typed words). Used from the main
 * thread only.
 */
class MomentState(toldWords: String, toldSeconds: Int) {

    /** The step shown now. The page starts on Check Notes, with the words told on Tell. */
    val step: MutableState<MomentStep> = mutableStateOf(MomentStep.CHECK)

    /** Whether the last change of step was a step back (the step change then slides the other way). */
    val movedBack: MutableState<Boolean> = mutableStateOf(false)

    /** Whether the record key listens now, from its first tap to its second (Gallito listens). */
    val recording: MutableState<Boolean> = mutableStateOf(false)

    /**
     * Whether Gallito is giving the line to try to say now (TALKING). It starts when the practice opens, and Task3Page
     * ends it after about the time the line takes to say.
     */
    val talking: MutableState<Boolean> = mutableStateOf(false)

    /**
     * Whether Gallito is glad now (JOY): a short jump when the learner said the line on the practice (then Done
     * follows) or used the note for real. Task3Page ends it after a short moment.
     */
    val glad: MutableState<Boolean> = mutableStateOf(false)

    /** Whether Gallito's hint shows now (he peeks at the step's next key). Task3Page starts it after a quiet while. */
    val hinting: MutableState<Boolean> = mutableStateOf(false)

    /** The note's words: as told on Tell, said again, or edited by the learner. */
    val noteWords: MutableState<String> = mutableStateOf(toldWords)

    /** How many seconds the learner spoke for the note. */
    val noteSeconds: MutableState<Int> = mutableStateOf(toldSeconds)

    /**
     * The words the record key just heard on "Check Notes", on their way into the note, or null. They wait a short
     * moment (while Gallito goes back to his perch), then become the note's words (Task3Page).
     */
    val landingWords: MutableState<String?> = mutableStateOf(null)

    /**
     * Whether the learner fixed the words on "Check Notes" (said them again, or edited them): Gallito's hint then points
     * at "Save and practice" instead of the pencil.
     */
    val fixed: MutableState<Boolean> = mutableStateOf(false)

    /** Whether the learner is editing the words, and the edit box's words with the place of its cursor. */
    val editing: MutableState<Boolean> = mutableStateOf(false)
    val editorValue: MutableState<TextFieldValue> = mutableStateOf(TextFieldValue(""))

    /** Whether "Discard this note?" is asked now. */
    val askingDiscard: MutableState<Boolean> = mutableStateOf(false)

    /** The line Gallito gave to try to say, or null before he has thought. */
    val practiceLine: MutableState<PracticeLine?> = mutableStateOf(null)

    /** Whether the learner said they used the note's words for real (the past note is Completed). */
    val completed: MutableState<Boolean> = mutableStateOf(false)

    /**
     * The record key's first tap: it listens. Does nothing during the short joy after the line was said. While the
     * learner edits the words, the edit box closes first (it keeps what was typed), so the heard words can land in the
     * note.
     */
    fun startRecording() {
        if (glad.value) {
            return
        }
        if (editing.value) {
            stopEditing()
        }
        recording.value = true
    }

    /**
     * The record key's second tap on "Check Notes": the learner said the words again. The time is the new [seconds] at
     * once; the heard [words] land in the note a moment later (wordsLanded).
     */
    fun heardAgain(words: String, seconds: Int) {
        recording.value = false
        noteSeconds.value = seconds
        landingWords.value = words
    }

    /** The heard words are now the note's words (they fade in), and the note counts as fixed. */
    fun wordsLanded() {
        val landing: String? = landingWords.value
        if (landing == null) {
            return
        }
        noteWords.value = landing
        landingWords.value = null
        fixed.value = true
    }

    /** The pencil ("Edit"): the words go into an edit box, with the cursor after the last word. */
    fun startEditing() {
        wordsLanded()
        val words: String = noteWords.value
        editorValue.value = TextFieldValue(text = words, selection = TextRange(words.length))
        editing.value = true
    }

    /** The learner typed in the edit box: [value] is its words and cursor now; the note keeps the words. */
    fun typed(value: TextFieldValue) {
        editorValue.value = value
        noteWords.value = value.text
    }

    /** The keyboard's Done or Enter key: the words are shown as plain text again (they keep what was typed). */
    fun stopEditing() {
        editing.value = false
        fixed.value = true
    }

    /** "Save and practice": the note is kept as it is now, and Gallito thinks. Does nothing while the note is empty. */
    fun save() {
        wordsLanded()
        if (noteWords.value.isBlank()) {
            return
        }
        editing.value = false
        askingDiscard.value = false
        goTo(MomentStep.THINKING)
    }

    /** Gallito has thought: [line] is the line to try to say, and the practice shows it while he says it. */
    fun practiceReady(line: PracticeLine) {
        practiceLine.value = line
        talking.value = true
        goTo(MomentStep.PRACTICE)
    }

    /** The record key's second tap on the practice: the learner said the line, and Gallito jumps for joy. */
    fun practiced() {
        recording.value = false
        talking.value = false
        glad.value = true
    }

    /**
     * Gallito's short joy is over. After the practice it leads on to Done: gives back true when Done is shown now
     * (the check-in is done), else false.
     */
    fun joyEnded(): Boolean {
        glad.value = false
        if (step.value == MomentStep.PRACTICE) {
            goTo(MomentStep.DONE)
            return true
        }
        return false
    }

    /** "Done": the past notes, with this note in them. */
    fun showPastNotes() {
        goTo(MomentStep.PAST_NOTES)
    }

    /** "I said it for real": the past note is Completed, and Gallito jumps for joy. */
    fun saidForReal() {
        completed.value = true
        glad.value = true
    }

    /** "Discard": the question "Discard this note?" opens (the note is not thrown away yet). */
    fun askDiscard() {
        editing.value = false
        askingDiscard.value = true
    }

    /**
     * "Keep", the no of the question: the question closes and the note stays. ("Discard", the yes, leaves the page
     * for the check-in's Tell: Task3Page does that, and the note is forgotten with the page.)
     */
    fun keep() {
        askingDiscard.value = false
    }

    /** "Discard", the yes of the question: the question closes (Task3Page then leaves for the check-in's Tell). */
    fun discarded() {
        askingDiscard.value = false
    }

    /**
     * Back inside the page: an open question or edit box closes first; otherwise the page goes one step back. From
     * the practice, Back goes to "Check Notes" (not to Gallito's thinking). Gives back true when Back was used here,
     * and false on "Check Notes" with nothing open: there is no earlier step on this page, so Task3Page goes back to
     * the check-in's Tell.
     */
    fun stepBack(): Boolean {
        // A recording that Back cuts short never gets its second tap: the record key stops listening. Gallito's line
        // or joy stops with the step it was for, and words still on their way land in the note now.
        recording.value = false
        talking.value = false
        glad.value = false
        wordsLanded()

        // An open question or edit box closes first.
        if (askingDiscard.value) {
            askingDiscard.value = false
            return true
        }
        if (editing.value) {
            editing.value = false
            return true
        }

        // Otherwise one step back, when there is one.
        when (step.value) {
            MomentStep.CHECK -> return false
            MomentStep.THINKING -> goBackTo(MomentStep.CHECK)
            MomentStep.PRACTICE -> goBackTo(MomentStep.CHECK)
            MomentStep.DONE -> goBackTo(MomentStep.PRACTICE)
            MomentStep.PAST_NOTES -> goBackTo(MomentStep.DONE)
        }
        return true
    }

    // Moves on to [next]: it slides in from the end side.
    private fun goTo(next: MomentStep) {
        movedBack.value = false
        step.value = next
    }

    // Moves back to [previous]: it slides in from the start side.
    private fun goBackTo(previous: MomentStep) {
        movedBack.value = true
        step.value = previous
    }

    /**
     * Takes nothing; gives back whether the step shown now waits for the learner with nothing else going on (no
     * recording, no edit box, no question, no line or joy of Gallito's, no words landing): then, after a quiet while,
     * Gallito's hint shows the step's next key. Gallito's thinking and Done wait for nobody.
     */
    fun waitsForLearner(): Boolean {
        // Something is going on: the learner speaks, types or is asked, or Gallito talks or is glad.
        if (recording.value || editing.value || askingDiscard.value) {
            return false
        }
        if (talking.value || glad.value || landingWords.value != null) {
            return false
        }

        // Otherwise it depends on the step.
        when (step.value) {
            MomentStep.CHECK -> return true
            MomentStep.THINKING -> return false
            MomentStep.PRACTICE -> return true
            MomentStep.DONE -> return false
            MomentStep.PAST_NOTES -> return true
        }
    }

    /**
     * Takes nothing; gives back the mood Gallito shows now: he listens while the record key listens, jumps for joy for
     * a moment when the learner said the line or used the note for real, peeks at the next key when his hint is on,
     * talks while he gives the line to try to say, thinks while the AI works, and is glad all through Done. Otherwise
     * he is calm.
     */
    fun gallitoMood(): GallitoMood {
        // While the record key listens, he listens (the close-up).
        if (recording.value) {
            return GallitoMood.LISTENING
        }

        // A short joy, whatever the step (the line said on the practice, or "I said it for real").
        if (glad.value) {
            return GallitoMood.JOY
        }

        // His hint, only while the step still waits for the learner.
        if (hinting.value && waitsForLearner()) {
            return GallitoMood.HINT
        }

        // Otherwise it depends on the step.
        when (step.value) {
            MomentStep.CHECK -> return GallitoMood.IDLE
            MomentStep.THINKING -> return GallitoMood.THINKING
            MomentStep.PRACTICE -> {
                if (talking.value) {
                    return GallitoMood.TALKING
                }
                return GallitoMood.IDLE
            }
            MomentStep.DONE -> return GallitoMood.JOY
            MomentStep.PAST_NOTES -> return GallitoMood.IDLE
        }
    }
}
