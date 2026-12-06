package com.localingo.task3

// GallitoMarks.kt
//
// What this file does: it gives a step of Task 3 the mark Gallito needs on it: the hint key (the key he peeks from
// behind in his HINT mood). While one step slides out and the next slides in, both are on screen for a moment; only
// the step shown now may mark its key, or his hint would point at the step that leaves. So a step that is leaving gets
// no Gallito stage (null) and this function gives it no mark. A step marks one key at a time: the key that moves the
// task on now.
//
// How it fits: Task3Page gives each step its GallitoStage, or null while the step leaves; a step adds
// hintKeyMark(...) to its next key. The mark itself is the gallito module's (gallitoHintKey in gallito/Gallito.kt).
// Where Gallito stands is the page's stage card's (ui/StageCard.kt), not a step's.

import androidx.compose.ui.Modifier
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey

// Where along a wide key Gallito's hint peeks out: near its right end, away from its centered words.
private const val WIDE_KEY_ALONG: Float = 0.85f

/**
 * Takes the page's Gallito [gallito] (null on a step that is leaving, or for a key that is not the next one now) and
 * where along the key he peeks ([along]: 0 its left end, 1 its right end). Gives back the hint key mark for a key, or
 * no mark when [gallito] is null.
 */
fun hintKeyMark(gallito: GallitoStage?, along: Float = WIDE_KEY_ALONG): Modifier {
    if (gallito == null) {
        return Modifier
    }
    return Modifier.gallitoHintKey(stage = gallito, along = along)
}
