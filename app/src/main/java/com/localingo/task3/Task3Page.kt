package com.localingo.task3

// Task3Page.kt
//
// What this file does: it is the page of Task 3, a missed moment saved by voice and practiced (Storyboard 3: the
// hotel front desk, the driver who could come earlier), drawn in the old app's look. Task 3 starts on the check-in's
// Tell (checkin/TellStep.kt, on the Task 1 page) with "Couldn't say it" chosen: the learner taps the record key (or
// types) to say the moment. This page goes on from there with its steps (MomentStep.kt):
//   Check Notes the words the record key heard, with one word misheard ("to fight"); say them again, or tap the pencil
//               ("Edit"); then "Save and practice" (or "Discard", which asks first and goes back to Tell).
//   Thinking    Gallito thinks (the scripted AI waits 1.5 to 3 seconds).
//   Try to say  the line in Spanish; tap the record key, say it, tap it again. Gallito jumps for joy, then Done.
//   Done        "You practiced it. Next time, you can say it.", and the practiced line; "Done" shows the past notes.
//   Past notes  the note ("Driver booking"); "I said it for real" marks it Completed; "Back to Today" leaves.
// The page is one stage card (ui/StageCard.kt). Each step has its header (the back key, "Daily check-in" over the
// step's title) and, under it, the check-in's step bar with its four labels as on Tell (Tell, Focus, Your phrases,
// Practice; the current one in terracotta, as in the old app), and slides in and out with them
// (ui/StepWithHeader.kt), as the old app's pages did; the short steps (Check Notes, the thinking, "Try to say") are
// drawn larger, header and all.
// Gallito stands in the middle of the card's top edge, and by the header on the past notes. While the record key
// listens, the words he hears show word by word left of the small stop key (ui/HeardWordsOverlay.kt): on "Try to say"
// above it, on Check Notes growing down from right under the note's card.
//
// How it fits: MainActivity opens it with the words the learner told on Tell (toldWords, toldSeconds) and the window's
// Gallito (his stage and his mood holder; this page writes his mood from MomentState), and goes back to Tell, with
// "Couldn't say it" still chosen, on onBackToTell. What the page remembers and what each tap changes is in
// MomentState.kt; each step is drawn by its own file (CheckNotesStep.kt, ...); the story's words come from
// stories/Task3Story.kt and the AI's answer from fakeai/FakeAi.kt. This file runs the page's timers: the AI's wait,
// Gallito's talk, his joy, his hint, and the heard words landing in the note. Back steps back inside the page
// (PageBackHandler), and from Check Notes back to Tell. Reaching Done tells MainActivity the check-in is done
// (onCheckedIn), "I said it for real" counts a real use (onPhraseUsed), and "Back to Today" leaves (onLeave); Today
// shows all of it.

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import com.localingo.PageBack
import com.localingo.PageBackHandler
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.animation.StepChange
import com.localingo.fakeai.FakeAi
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoStage
import com.localingo.stories.AiReply
import com.localingo.stories.Task3Story
import com.localingo.stories.Translation
import com.localingo.ui.AppHeader
import com.localingo.ui.HeaderEnd
import com.localingo.ui.HeaderLabel
import com.localingo.ui.HeardWordsOverlay
import com.localingo.ui.JOY_MS
import com.localingo.ui.PERCH_MIDDLE
import com.localingo.ui.PERCH_TAB_CORNER
import com.localingo.ui.StageCard
import com.localingo.ui.StepBar
import com.localingo.ui.StepWithHeader
import com.localingo.ui.WORKING_PAGE_ZOOM
import com.localingo.ui.talkTimeOf
import kotlinx.coroutines.delay

// The parts of the step bar: the check-in's four (Tell, Focus, Your phrases, Practice), as on Tell; and the index of
// each part this page shows as its current one.
private const val STEP_BAR_PARTS: Int = 4
private const val BAR_TELL: Int = 0
private const val BAR_PHRASES: Int = 2
private const val BAR_PRACTICE: Int = 3

// The largest sizes of the short steps, their header too: Check Notes as the old app's note page and "Try to say" as
// its practice, both 120 percent.
private const val CHECK_NOTES_ZOOM: Float = 1.2f
private const val TRY_TO_SAY_ZOOM: Float = 1.2f

/**
 * The Task 3 page. [gallito] is the window's Gallito stage and [gallitoMood] his mood holder. [toldWords] is what the
 * learner said (or typed) on the check-in's Tell, and [toldSeconds] how long they spoke (0 for typed words): the note
 * starts with them. [onBackToTell] goes back to Tell (Back on Check Notes, or "Discard"). [onCheckedIn] runs when the
 * check-in is done (Done), and [onPhraseUsed] when the learner says they used the note's words for real. The header's
 * back key runs [onBack] (Back, as the back gesture: the page's own back action, named in [pageBack]); "Back to Today",
 * the key that finishes the task, runs [onLeave] (straight to Today). Gives back nothing.
 */
@Composable
fun Task3Page(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    pageBack: PageBack,
    toldWords: String,
    toldSeconds: Int,
    onBackToTell: () -> Unit,
    onCheckedIn: () -> Unit,
    onPhraseUsed: () -> Unit,
    onBack: () -> Unit,
    onLeave: () -> Unit,
) {
    // What the page remembers while it is shown, and the scripted AI of this story.
    val moment: MomentState = remember { MomentState(toldWords = toldWords, toldSeconds = toldSeconds) }
    val fakeAi: FakeAi = remember { FakeAi(script = Task3Story.replies) }
    val step: MomentStep = moment.step.value

    // Back: one step back inside the page (an open question or edit box closes first); on Check Notes, back to Tell.
    PageBackHandler(pageBack = pageBack, enabled = true) {
        val usedHere: Boolean = moment.stepBack()
        if (!usedHere) {
            onBackToTell()
        }
    }

    // While Gallito thinks: ask the scripted AI (it waits 1.5 to 3 seconds) and show the line of its answer on the
    // practice. Leaving the step (Back) stops the wait, since the effect starts again for the new step.
    LaunchedEffect(step) {
        if (step == MomentStep.THINKING) {
            val answer: AiReply = fakeAi.reply(learnerSaid = moment.noteWords.value)
            if (answer is Translation) {
                moment.practiceReady(practiceLineOf(answer))
            }
        }
    }

    // Gallito gives the line to try to say ("Try to say", then the Spanish line): he talks (practiceReady starts it)
    // for about the time it takes to say the line, then calms down.
    var practiceWords: String = ""
    val shownLine: PracticeLine? = moment.practiceLine.value
    if (shownLine != null) {
        practiceWords = stringResource(R.string.moment_try_to_say) + " " + shownLine.spanish
    }
    LaunchedEffect(moment.talking.value) {
        if (moment.talking.value) {
            delay(talkTimeOf(practiceWords))
            moment.talking.value = false
        }
    }

    // Gallito jumps for joy (the line was said, or "I said it for real") for a short moment, then calms down. After
    // the practice, Done follows his jump, and the check-in is done.
    LaunchedEffect(moment.glad.value) {
        if (moment.glad.value) {
            delay(JOY_MS)
            val reachedDone: Boolean = moment.joyEnded()
            if (reachedDone) {
                onCheckedIn()
            }
        }
    }

    // The words heard again on Check Notes wait a moment (while Gallito goes back to his perch), then fade into the
    // note (at once when the phone's animations are removed).
    LaunchedEffect(moment.landingWords.value) {
        if (moment.landingWords.value != null) {
            if (Motion.animationsOn()) {
                delay(Motion.HEARD_WORDS_STAY_MS)
            }
            moment.wordsLanded()
        }
    }

    // Gallito's hint: when the step waits for the learner, after a quiet while (HINT_FIRST_MS; HINT_LATER_MS when the
    // learner came back to this step) he peeks at the step's next key, until the learner does something. Each change
    // below (a new step, the words fixed, the note completed, or the waiting starting or ending) starts the wait again.
    val waiting: Boolean = moment.waitsForLearner()
    LaunchedEffect(step, waiting, moment.fixed.value, moment.completed.value) {
        moment.hinting.value = false
        if (waiting) {
            var quietWhile: Long = Motion.HINT_FIRST_MS
            if (moment.movedBack.value) {
                quietWhile = Motion.HINT_LATER_MS
            }
            delay(quietWhile)
            moment.hinting.value = true
        }
    }

    // Gallito's mood is the one the state asks for; the window's Gallito shows it (it is written after each drawing
    // of the page).
    val mood: GallitoMood = moment.gallitoMood()
    SideEffect {
        gallitoMood.value = mood
    }

    // Where Gallito stands: in the middle of the card's top edge, and by the header on the past notes (old Review).
    var perchAlong: Float = PERCH_MIDDLE
    if (step == MomentStep.PAST_NOTES) {
        perchAlong = PERCH_TAB_CORNER
    }

    // The page's card on the living stage; Gallito hops at every new step (in place, or along the edge to the past
    // notes).
    StageCard(gallito = gallito, perchAlong = perchAlong, step = step) {
        Box(modifier = Modifier.fillMaxSize()) {
            // The step with its header (the header and the step bar at its top, as each page of the old app had); it
            // slides when the step changes, its header with it. A short step is drawn larger, header and all.
            StepChange(
                step = step,
                back = moment.movedBack.value,
                modifier = Modifier.fillMaxSize(),
            ) { shown: MomentStep ->
                // Only the step shown now marks Gallito's hint key; a step that is leaving marks none.
                var stage: GallitoStage? = null
                if (shown == moment.step.value) {
                    stage = gallito
                }
                StepWithHeader(
                    largest = zoomOf(shown),
                    header = {
                        TaskHeader(step = shown, onBack = onBack)
                        if (shown != MomentStep.PAST_NOTES) {
                            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
                            CheckInBar(step = shown)
                        }
                        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
                    },
                ) {
                    ShowStep(
                        shown = shown,
                        gallito = stage,
                        moment = moment,
                        onBackToTell = onBackToTell,
                        onPhraseUsed = onPhraseUsed,
                        onLeave = onLeave,
                    )
                }
            }

            // On "Try to say", the words Gallito hears, word by word, above its small stop key at the bottom
            // (ui/HeardWordsOverlay.kt), as on Task 1's practice; this box reaches the bottom left of the card's
            // content. (Check Notes draws them itself, under its note's card.)
            val line: PracticeLine? = moment.practiceLine.value
            if (moment.recording.value && step == MomentStep.PRACTICE && line != null) {
                HeardWordsOverlay(sentence = line.spanish)
            }
        }
    }
}

// Takes a [step]; gives back the largest size it is drawn at, its header too (null: its normal size), as the old app
// zoomed its short pages: Check Notes as the old note page (CHECK_NOTES_ZOOM), the thinking as the working pages
// (WORKING_PAGE_ZOOM) and "Try to say" as the old practice (TRY_TO_SAY_ZOOM). Done and the past notes fill the card
// at their normal size.
private fun zoomOf(step: MomentStep): Float? {
    return when (step) {
        MomentStep.CHECK -> CHECK_NOTES_ZOOM
        MomentStep.THINKING -> WORKING_PAGE_ZOOM
        MomentStep.PRACTICE -> TRY_TO_SAY_ZOOM
        MomentStep.DONE -> null
        MomentStep.PAST_NOTES -> null
    }
}

// The header of the step [step]: the back key (runs [onBack]), "Daily check-in" over the step's title, and "All done"
// at the end on Done. The past notes have their title alone.
@Composable
private fun TaskHeader(step: MomentStep, onBack: () -> Unit) {
    var caption: String? = stringResource(R.string.moment_caption)
    if (step == MomentStep.PAST_NOTES) {
        caption = null
    }
    // The item at the end: "All done" on Done (its string id), else none. It changes with the step (HeaderEnd).
    var endWords: Int? = null
    if (step == MomentStep.DONE) {
        endWords = R.string.ui_all_done
    }
    AppHeader(
        title = stringResource(titleOf(step)),
        onBack = onBack,
        caption = caption,
        end = {
            HeaderEnd(item = endWords, content = { words: Int -> HeaderLabel(words = stringResource(words)) })
        },
    )
}

// The step switch: draws the step [shown] with the values of [moment] and says what each tap does. [gallito] is the
// page's Gallito, or null while the step leaves. [onBackToTell], [onPhraseUsed] and [onLeave] are the page's (see
// Task3Page).
@Composable
private fun ShowStep(
    shown: MomentStep,
    gallito: GallitoStage?,
    moment: MomentState,
    onBackToTell: () -> Unit,
    onPhraseUsed: () -> Unit,
    onLeave: () -> Unit,
) {
    when (shown) {
        // Check Notes: saying it again hears the words right. "Discard" (after its question) goes back to Tell; the
        // note is forgotten with the page.
        MomentStep.CHECK -> CheckNotesStep(
            gallito = gallito,
            words = moment.noteWords.value,
            seconds = moment.noteSeconds.value,
            editing = moment.editing.value,
            editorValue = moment.editorValue.value,
            fixed = moment.fixed.value,
            askingDiscard = moment.askingDiscard.value,
            micWords = Task3Story.learnerSays,
            recording = moment.recording.value,
            onEdit = { moment.startEditing() },
            onTyped = { value: TextFieldValue -> moment.typed(value) },
            onEditDone = { moment.stopEditing() },
            onStartRecording = { moment.startRecording() },
            onRecorded = { words: String, seconds: Int -> moment.heardAgain(words, seconds) },
            onSave = { moment.save() },
            onAskDiscard = { moment.askDiscard() },
            onKeep = { moment.keep() },
            onDiscard = {
                // The question closes first, so it is gone before the page fades back to Tell.
                moment.discarded()
                onBackToTell()
            },
        )

        // Gallito thinks; the page moves on by itself (see the effect in Task3Page).
        MomentStep.THINKING -> ThinkingStep(words = moment.noteWords.value)

        // Try to say: saying the line makes Gallito jump for joy, then Done follows (see the effect in Task3Page).
        MomentStep.PRACTICE -> {
            val line: PracticeLine? = moment.practiceLine.value
            if (line != null) {
                PracticeStep(
                    gallito = gallito,
                    line = line,
                    recording = moment.recording.value,
                    onStartRecording = { moment.startRecording() },
                    // The second tap: the line was said (the words and seconds are not needed here).
                    onRecorded = { _: String, _: Int -> moment.practiced() },
                )
            }
        }

        // Done, with the line the learner practiced: "Done" shows the past notes.
        MomentStep.DONE -> DoneStep(
            line = moment.practiceLine.value,
            onDone = { moment.showPastNotes() },
        )

        // Past notes: a real use counts on Today's goal; "Back to Today" leaves the task.
        MomentStep.PAST_NOTES -> {
            var practiceSpanish: String = ""
            val line: PracticeLine? = moment.practiceLine.value
            if (line != null) {
                practiceSpanish = line.spanish
            }
            PastNotesStep(
                gallito = gallito,
                title = Task3Story.noteTitle,
                words = moment.noteWords.value,
                practiceSpanish = practiceSpanish,
                completed = moment.completed.value,
                onSaidForReal = {
                    // Counted once: a tap on the key while it fades into the tag does nothing.
                    if (!moment.completed.value) {
                        moment.saidForReal()
                        onPhraseUsed()
                    }
                },
                onBackToToday = onLeave,
            )
        }
    }
}

// The title of the header on [step] (a string resource).
private fun titleOf(step: MomentStep): Int {
    return when (step) {
        MomentStep.CHECK -> R.string.moment_check_title
        MomentStep.THINKING -> R.string.moment_practice_title
        MomentStep.PRACTICE -> R.string.moment_practice_title
        MomentStep.DONE -> R.string.moment_done_title
        MomentStep.PAST_NOTES -> R.string.moment_past_notes
    }
}

// The step bar on [step]: the check-in's four parts with their labels, as on Tell (task1/Task1Header.kt), the
// current one in terracotta.
@Composable
private fun CheckInBar(step: MomentStep) {
    val labels: List<String> = listOf(
        stringResource(R.string.checkin_bar_tell),
        stringResource(R.string.checkin_bar_focus),
        stringResource(R.string.task1_phrases_title),
        stringResource(R.string.checkin_bar_practice),
    )
    StepBar(steps = STEP_BAR_PARTS, done = partsDoneOf(step), labels = labels, current = currentPartOf(step))
}

// The index of the bar's current part on [step], as in the old app: Tell on Check Notes (the words told are checked),
// "Your phrases" while Gallito makes the line, Practice on "Try to say" and on Done.
private fun currentPartOf(step: MomentStep): Int {
    return when (step) {
        MomentStep.CHECK -> BAR_TELL
        MomentStep.THINKING -> BAR_PHRASES
        MomentStep.PRACTICE -> BAR_PRACTICE
        MomentStep.DONE -> BAR_PRACTICE
        MomentStep.PAST_NOTES -> BAR_PRACTICE
    }
}

// How many parts of the step bar are filled on [step]: the parts before the current one, and all four on Done (as in
// the check-in's Task 1). (The past notes show no bar.)
private fun partsDoneOf(step: MomentStep): Int {
    if (step == MomentStep.DONE || step == MomentStep.PAST_NOTES) {
        return STEP_BAR_PARTS
    }
    return currentPartOf(step)
}
