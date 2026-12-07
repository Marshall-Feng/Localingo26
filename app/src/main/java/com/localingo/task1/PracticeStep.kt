package com.localingo.task1

// PracticeStep.kt
//
// What this file does: it draws the practice talk (TA4 "Practice to talk") in the old app's practice look: the
// partner's mother asks her line, shown as her chat bubble in Spanish with its translation (Gallito plays
// her); under it, the gray "Try saying" box with the answer to try, in quotes, and what it means; at the bottom, the
// record key (ui/MicDock.kt). The whole step, its header too, is drawn larger as in the old app (up to PRACTICE_ZOOM,
// 120 percent, ui/StepWithHeader.kt); when the answer makes the step taller, the header keeps its size and only the
// talk is drawn smaller to fit (as in the old app). The learner taps the record key to start and taps
// it again to stop; while it listens, the words Gallito hears grow over the step. After the second tap, Gallito's
// line "Well done." comes in its white box at the top, the learner's answer appears as their own bubble with "That
// says it." under it, and the main key "Go on" takes the record key's place. "Skip practice" is in the step's header
// (Task1Header.kt).
//
// How it fits: Task1Page shows it on the PRACTICE step with two lines of FakeAi's Translation (Task1Story.translation)
// and the other person's role from the Conversation (Task1Story.conversation). The record key pretends to record: no
// microphone is used, and the answer's Spanish line is what the learner said. The page keeps whether it listens
// (Gallito listens with it), draws the heard words over the step (ui/HeardWordsOverlay.kt) and makes him glad when the
// answer lands. The bubbles are TalkBubble.kt.

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.stories.TranslatedLine
import com.localingo.ui.ClayKey
import com.localingo.ui.GallitoSays
import com.localingo.ui.KeyKind
import com.localingo.ui.MicDock
import com.localingo.ui.SpanishText
import com.localingo.ui.SunkBox
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

// Where along the record key Gallito's hint points: its right side (old app: along 1.0 of the key, as on Task 3's
// practice). The key is round, so he stands beside it instead of peeking.
private const val RECORD_KEY_ALONG: Float = 1f

// Where along "Go on" his hint peeks out once the learner answered: near its left end, for "That says it." sits
// right above its right end (his head and comb would cover it there).
private const val GO_ON_HINT_ALONG: Float = 0.15f

/** The largest size the practice step and its header are drawn at: 120 percent, as the old practice. */
const val PRACTICE_ZOOM: Float = 1.2f

/**
 * The practice talk. [partnerName] is who asks, [question] her line and [answer] the learner's line to practice.
 * [answered] says whether the learner has answered. [gallito] is the stage his hint marks the record key, then "Go
 * on", on. [recording] says whether the record key listens now. The taps: [onStartRecording] (the record key's first
 * tap), [onAnswered] (its second tap) and [onGoOn] ("Go on"). Gives back nothing.
 */
@Composable
fun PracticeStep(
    partnerName: String,
    question: TranslatedLine,
    answer: TranslatedLine,
    answered: Boolean,
    gallito: GallitoStage,
    recording: Boolean,
    onStartRecording: () -> Unit,
    onAnswered: () -> Unit,
    onGoOn: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()

    Column(modifier = Modifier.fillMaxSize()) {
        // The talk.
        Column(modifier = Modifier.fillMaxWidth()) {
            // Answered: Gallito's praise at the top.
            if (answered) {
                GallitoSays(words = stringResource(R.string.task1_well_done))
                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            }

            // Her line.
            TalkBubble(speaker = partnerName, spanish = question.spanish, english = question.english, mine = false)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

            if (answered) {
                // The learner's line, once said, and Gallito's note on it.
                TalkBubble(
                    speaker = stringResource(R.string.task1_you),
                    spanish = answer.spanish,
                    english = answer.english,
                    mine = true,
                )
                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
                BasicText(
                    text = stringResource(R.string.task1_tip_same),
                    style = text.caption,
                    modifier = Modifier.align(Alignment.End),
                )
            } else {
                // The answer to try, in its gray box: the caption, the Spanish line in quotes, what it means.
                SunkBox(modifier = Modifier.fillMaxWidth()) {
                    BasicText(text = stringResource(R.string.task1_try_saying), style = text.caption)
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
                    SpanishText(words = stringResource(R.string.task1_quoted, answer.spanish), style = text.phrase)
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
                    BasicText(text = answer.english, style = text.bodySoft)
                }
            }
        }

        // At the bottom: the record key while the learner answers, then the main key that goes on to Done.
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        if (answered) {
            ClayKey(
                words = stringResource(R.string.task1_go_on),
                kind = KeyKind.MAIN,
                onTap = onGoOn,
                modifier = Modifier
                    // As wide as the card's content.
                    .fillMaxWidth()
                    // Gallito's hint peeks out from behind it, near its left end.
                    .gallitoHintKey(stage = gallito, along = GO_ON_HINT_ALONG),
            )
        } else {
            // The record key; Gallito's hint stands beside the key itself, not the whole dock.
            MicDock(
                recording = recording,
                scriptWords = answer.spanish,
                onStart = onStartRecording,
                onStop = { words: String, seconds: Int -> onAnswered() },
                keyModifier = Modifier.gallitoHintKey(stage = gallito, along = RECORD_KEY_ALONG),
            )
        }
    }
}
