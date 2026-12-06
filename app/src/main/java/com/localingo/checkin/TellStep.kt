package com.localingo.checkin

// TellStep.kt
//
// What this file does: it draws Tell, the check-in's first step, which Task 1 and Task 3 share, in the old app's look:
// the check-in's choice ("Coming up" or "Couldn't say it") at the top, Gallito's question in a big card under it, the
// "More" key (it opens the example sheet), and right under that the record key with "Tap to talk" and "Type instead"
// (ui/MicDock.kt). While the key waits, three thin rings stand around it when the card has room for them; when it has
// not (the longer question), they fold away.
//  - The learner taps the record key to start and taps it again to stop (never "hold to talk"). While it listens, the
//    words Gallito hears grow beside the small stop key, on its left (ui/HeardWordsOverlay.kt). After the second tap they
//    drop into the box with the round Send key, stay a moment, and the check-in goes on by itself with them; with
//    "Couldn't say it" they go straight on to Task 3's Check Notes.
//  - "Type instead" puts the box with its round Send key in the record key's place; the keyboard opens at once. While
//    the keyboard is open the card is short, so only the box shows under the step bar. While it is closed, the record
//    key stays under the box and the Send key when the card has room for it, and records as above.
//  - A tap on the other chip changes the part under the chips with the step motion (its question and its example);
//    the chips keep their place.
// The recording is pretend: no microphone is used, and the story's sentence is what the learner said.
//
// How it fits: the Task 1 page (task1/Task1Page.kt) shows it on its TELL step, under the card's header and step bar,
// and gives it the window's Gallito stage, so his hint can stand beside the record key itself (MicDock's
// keyModifier, as on every step with a record key). The page decides what the learner's words do: with "Coming up",
// Task 1 goes on; with "Couldn't say it", MainActivity opens the Task 3 page with them. The page keeps whether the
// record key listens (Gallito listens with it). Back while typing goes back to the record key (Task1Page).

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.animation.StepChange
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.gallito.rememberGallitoStage
import com.localingo.ui.MicDock
import com.localingo.ui.MoreKey
import com.localingo.ui.SendRow
import com.localingo.ui.hiddenUnlessItFits
import kotlinx.coroutines.delay

// Typed words were not spoken: their note lasts no seconds.
private const val TYPED_SECONDS: Int = 0

// Where along the record key Gallito's hint points: its right side (old app: along 1.0 of the key). The key is round,
// so he stands beside it (on its right when the card has room) instead of peeking.
private const val RECORD_KEY_ALONG: Float = 1f

/**
 * The Tell step. [gallito] is the stage his hint marks the record key on. [missedMoment] is true when "Couldn't say
 * it" is chosen; [scriptWords] is what the pretend record key hears. [typing] says whether the learner types instead
 * of speaking, and [typed] is what is typed so far (each change goes to [onTypedChange]). [recording] says whether the
 * record key listens now (the page keeps it). The taps: [onComingUp] and [onMissedMoment] (the chips),
 * [onStartTyping] ("Type instead"), [onStartRecording] and [onStopRecording] (the first and the second tap of the
 * record key), and [onSaid], which gets what the learner said or typed and how many seconds they spoke (a moment
 * after the second tap, or at Send). Gives back nothing.
 */
@Composable
fun TellStep(
    gallito: GallitoStage,
    missedMoment: Boolean,
    scriptWords: String,
    typing: Boolean,
    typed: String,
    recording: Boolean,
    onTypedChange: (String) -> Unit,
    onComingUp: () -> Unit,
    onMissedMoment: () -> Unit,
    onStartTyping: () -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onSaid: (words: String, seconds: Int) -> Unit,
) {
    // Whether the phone's keyboard is open: the card is short then, so only the box to type in shows.
    val keyboardOpen: Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // Whether the More sheet is open.
    val moreOpen: MutableState<Boolean> = remember { mutableStateOf(false) }

    // What the record key heard at its second tap (null before), and for how many seconds the learner spoke.
    val heard: MutableState<String?> = remember { mutableStateOf(null) }
    val heardSeconds: MutableState<Int> = remember { mutableStateOf(0) }

    // A LaunchedEffect is needed here: after the second tap, the heard words stay in the box for a moment
    // (HEARD_WORDS_STAY_MS), so the learner sees what was heard; then the check-in goes on by itself.
    LaunchedEffect(heard.value) {
        val heardWords: String? = heard.value
        if (heardWords != null) {
            delay(Motion.HEARD_WORDS_STAY_MS)
            onSaid(heardWords, heardSeconds.value)
        }
    }

    // The box's hint asks what Gallito asks: with "Couldn't say it", "What did you want to say?".
    var boxHint: String = stringResource(R.string.checkin_box_hint)
    if (missedMoment) {
        boxHint = stringResource(R.string.checkin_missed_ask_title)
    }

    // The part of the other chip, while it leaves, marks its record key on a stage nobody draws.
    val unusedStage: GallitoStage = rememberGallitoStage()

    // The record key's second tap: it stops listening. With "Coming up", the words it heard go into the box for a
    // moment (as in the old app). With "Couldn't say it", they go straight on to Check Notes, which fades in while
    // Gallito springs back.
    val stopRecording: (String, Int) -> Unit = { words: String, seconds: Int ->
        onStopRecording()
        if (missedMoment) {
            onSaid(words, seconds)
        } else {
            heardSeconds.value = seconds
            heard.value = words
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // The check-in's choice keeps its place; it makes room while the keyboard is open.
        if (!keyboardOpen) {
            CheckInChoice(missedMoment = missedMoment, onComingUp = onComingUp, onMissedMoment = onMissedMoment)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
        }

        // The rest of the step, for the chosen chip. When the other chip is chosen, it changes with the step
        // motion ("Couldn't say it" comes from the end side, "Coming up" from the start side).
        StepChange(
            step = missedMoment,
            back = !missedMoment,
            modifier = Modifier.weight(1f),
        ) { shownMissed: Boolean ->
            // Only the shown chip's record key marks Gallito's hint on the window's stage.
            var keyStage: GallitoStage = unusedStage
            if (shownMissed == missedMoment) {
                keyStage = gallito
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Gallito's question and the More key, unless the keyboard needs the room.
                if (!keyboardOpen) {
                    TellQuestion(missedMoment = shownMissed)
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
                    MoreKey(onTap = { moreOpen.value = true })
                }

                // The record key (or the box) right under the More key (the old app's place). The rest of the
                // card under it stays empty.
                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
                val heardWords: String? = heard.value
                if (heardWords != null) {
                    // Just after the second tap: the heard words in the box for a moment. Send is not needed:
                    // the check-in goes on by itself (see the LaunchedEffect above).
                    SendRow(
                        value = heardWords,
                        onValueChange = {},
                        hint = boxHint,
                        sendWords = stringResource(R.string.checkin_send),
                        onSend = {},
                    )
                } else if (typing) {
                    // Typing: the box with its Send key.
                    TypingPart(
                        typed = typed,
                        hint = boxHint,
                        onTypedChange = onTypedChange,
                        onSend = { onSaid(typed.trim(), TYPED_SECONDS) },
                    )
                    // Under them, the record key, while the keyboard is closed and the card has room for the
                    // whole key; it records as below.
                    if (!keyboardOpen) {
                        MicDock(
                            recording = recording,
                            scriptWords = scriptWords,
                            onStart = onStartRecording,
                            onStop = stopRecording,
                            modifier = Modifier
                                // Drawn only when the whole key fits under the box.
                                .hiddenUnlessItFits()
                                // A little room between the box and the key.
                                .padding(top = dimensionResource(R.dimen.gap_s)),
                            wordsBesideKey = true,
                        )
                    }
                } else {
                    // The record key in its thin rings (when they fit the room left), "Tap to talk" and "Type
                    // instead"; Gallito's hint stands beside the key. While it listens, the words Gallito hears
                    // grow beside the small stop key.
                    MicDock(
                        recording = recording,
                        scriptWords = scriptWords,
                        onStart = onStartRecording,
                        onStop = stopRecording,
                        onTypeInstead = onStartTyping,
                        keyModifier = Modifier.gallitoHintKey(stage = keyStage, along = RECORD_KEY_ALONG),
                        idleRings = true,
                        wordsBesideKey = true,
                    )
                }
            }
        }
    }

    // The More sheet, over the page, while it is open.
    if (moreOpen.value) {
        ExampleSheet(missedMoment = missedMoment, onClose = { moreOpen.value = false })
    }
}

// Typing instead of speaking: the box with [typed] in it (each change goes to [onTypedChange]; [hint] shows while it
// is empty) and its round Send key, which runs [onSend] once something is typed. The box takes the keyboard's focus
// at once, so the keyboard opens.
@Composable
private fun TypingPart(typed: String, hint: String, onTypedChange: (String) -> Unit, onSend: () -> Unit) {
    val focus: FocusRequester = remember { FocusRequester() }

    // Once, when typing starts: the box asks for the keyboard.
    LaunchedEffect(Unit) {
        focus.requestFocus()
    }

    SendRow(
        value = typed,
        onValueChange = onTypedChange,
        hint = hint,
        sendWords = stringResource(R.string.checkin_send),
        onSend = {
            // Send does something only once the box holds more than spaces.
            if (typed.isNotBlank()) {
                onSend()
            }
        },
        modifier = Modifier.focusRequester(focus),
    )
}
