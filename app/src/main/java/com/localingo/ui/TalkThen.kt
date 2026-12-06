package com.localingo.ui

// TalkThen.kt
//
// What this file does: it holds the one rule for Gallito's mood just after he says something, the same in every task:
//  - when he says a line in his card, he talks (TALKING) for about the time the line takes to say (talkTimeOf);
//  - when he praises the learner, he is glad (JOY) for a short moment (JOY_MS), not for the rest of the step;
// then he settles into the mood the step asks for next: calm (IDLE), or the hint that shows the key that moves the task
// on (HINT). The other two moods are the pages' own: he listens (LISTENING) while the learner holds a microphone, and
// thinks (THINKING) while FakeAi works.
//
// How it fits: the steps of Task 2 and of Settings' place profile ask for their mood with rememberTalkThen or
// rememberJoyThen and give it to Gallito (GallitoPage, or Gallito in a box). The Task 1 and Task 3 pages keep their own
// timers (a line there can change inside a step) and take the times from here: talkTimeOf and JOY_MS.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.localingo.gallito.GallitoMood
import kotlinx.coroutines.delay

// How long Gallito talks for each letter of a line, in milliseconds: about the pace of a person who says it aloud.
private const val TALK_PER_LETTER_MS: Long = 60L

// The shortest and the longest time he talks for one line, in milliseconds.
private const val TALK_SHORTEST_MS: Long = 1500L
private const val TALK_LONGEST_MS: Long = 4000L

/** How long Gallito is glad (JOY) when he praises the learner, in milliseconds: a short joy, then he is back. */
const val JOY_MS: Long = 1800L

/**
 * Takes the [line] Gallito says; gives back how long he talks for it, in milliseconds: about the time it takes to say
 * it, at least TALK_SHORTEST_MS and at most TALK_LONGEST_MS.
 */
fun talkTimeOf(line: String): Long {
    val time: Long = TALK_PER_LETTER_MS * line.length
    if (time < TALK_SHORTEST_MS) {
        return TALK_SHORTEST_MS
    }
    if (time > TALK_LONGEST_MS) {
        return TALK_LONGEST_MS
    }
    return time
}

/**
 * Takes the [line] Gallito says when the step appears and the mood that follows ([after]); gives back his mood now:
 * TALKING for about the time the line takes to say, then [after].
 */
@Composable
fun rememberTalkThen(line: String, after: GallitoMood): GallitoMood {
    return rememberMoodFor(first = GallitoMood.TALKING, milliseconds = talkTimeOf(line), after = after)
}

/**
 * Takes the mood that follows ([after]); gives back Gallito's mood now on a step where he praises the learner: JOY
 * for a short moment after the step appears, then [after].
 */
@Composable
fun rememberJoyThen(after: GallitoMood): GallitoMood {
    return rememberMoodFor(first = GallitoMood.JOY, milliseconds = JOY_MS, after = after)
}

// Takes the mood he shows first ([first]), for how long ([milliseconds]), and the mood that follows ([after]); gives
// back his mood now: [first] from the moment the step appears, [after] once the time is over.
@Composable
private fun rememberMoodFor(first: GallitoMood, milliseconds: Long, after: GallitoMood): GallitoMood {
    val firstShown: MutableState<Boolean> = remember { mutableStateOf(true) }

    // Once, when the step appears: wait while he shows the first mood, then let him settle.
    LaunchedEffect(Unit) {
        delay(milliseconds)
        firstShown.value = false
    }

    if (firstShown.value) {
        return first
    }
    return after
}
