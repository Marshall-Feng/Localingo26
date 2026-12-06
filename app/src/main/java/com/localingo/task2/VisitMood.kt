package com.localingo.task2

// VisitMood.kt
//
// What this file does: it holds how Gallito acts on a step of a visit to the gym, the old app's way. When the step
// appears:
//  1. he is glad for a short moment (JOY) on the end, the visit done (the phrase page shows its own joy on "Keep it");
//  2. he says the step's line (TALKING) for about the time it takes to say it;
//  3. he is calm on his perch (IDLE);
//  4. after a quiet while (20 seconds, the first time the visit shows the step and on a later visit alike) he flies to
//     the step's main key and peeks out from behind it (HINT), and stays there until the learner taps.
//
// How it fits: ChooseStep, OverviewStep, PhraseStep and DoneStep ask for their mood here and write it into the
// window's mood holder; each step marks the key his hint points at (gallitoHintKey). The times are the shared ones:
// talkTimeOf and JOY_MS (ui/TalkThen.kt), HINT_FIRST_MS and HINT_LATER_MS (animation/Motion.kt).

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.localingo.animation.Motion
import com.localingo.gallito.GallitoMood
import com.localingo.ui.JOY_MS
import com.localingo.ui.talkTimeOf
import kotlinx.coroutines.delay

/**
 * Takes what Gallito does when a step appears: [joyFirst] (true on the end, Done: he is glad first), the [line]
 * he says ("" for none) and [laterVisit] (true when the visit has shown this step before: his hint waits
 * HINT_LATER_MS).
 * Gives back his mood now, which moves on by itself (see the top of this file).
 */
@Composable
fun rememberVisitMood(joyFirst: Boolean, line: String, laterVisit: Boolean): GallitoMood {
    // The mood shown now. The step starts with its first moment, so he never shows a wrong mood for a frame.
    val mood: MutableState<GallitoMood> = remember { mutableStateOf(firstMoodOf(joyFirst, line)) }

    // How long he stays calm before his hint.
    var hintWait: Long = Motion.HINT_FIRST_MS
    if (laterVisit) {
        hintWait = Motion.HINT_LATER_MS
    }

    // His moments, one after the other, from the moment the step appears. A LaunchedEffect, because the moments are
    // timed: it runs once for the step, and it stops when the step leaves.
    LaunchedEffect(Unit) {
        // A short joy first, on the end.
        if (joyFirst) {
            mood.value = GallitoMood.JOY
            delay(JOY_MS)
        }
        // The step's line.
        if (line.isNotEmpty()) {
            mood.value = GallitoMood.TALKING
            delay(talkTimeOf(line))
        }
        // Calm, then his hint at the step's main key.
        mood.value = GallitoMood.IDLE
        delay(hintWait)
        mood.value = GallitoMood.HINT
    }
    return mood.value
}

// Takes [joyFirst] and the [line] of a step; gives back the mood he shows as the step appears: JOY when joyFirst,
// else TALKING when he has a line, else IDLE.
private fun firstMoodOf(joyFirst: Boolean, line: String): GallitoMood {
    if (joyFirst) {
        return GallitoMood.JOY
    }
    if (line.isNotEmpty()) {
        return GallitoMood.TALKING
    }
    return GallitoMood.IDLE
}
