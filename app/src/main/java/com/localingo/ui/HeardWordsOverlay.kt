package com.localingo.ui

// HeardWordsOverlay.kt
//
// What this file does: it places the heard words (HeardWords.kt) over a step while the record key listens, beside
// the top of Gallito's listening close-up, which rises from the window's bottom left (as in the old app). Gallito is
// drawn over the page, so the box keeps clear of him (the old app drew the words over him instead). There are three
// places, one for each kind of step that records:
//  - On the practices (Task 1's practice and Task 3's "Try to say"), where the record key sits at the card's bottom,
//    the box starts right of his comb and sits above the small stop key (HeardWordsOverlay). Its bottom edge stays at
//    its place and the words grow upward, word by word, so they never cover the record key's dock. The numbers are
//    heard_words_start, heard_words_bottom and heard_words_width (res/values/dimens_stage.xml), measured from the
//    bottom left of the card's content.
//  - On Tell, where the record key sits right under the question, the box is beside the small stop key wherever it
//    is (HeardWordsBesideStopKey): in the key's row, on its left, its bottom edge level with the key's
//    middle, still growing upward; it is as wide as the row leaves it, so even a long sentence stays under the parts
//    above the row and clear of Gallito's comb under it.
//  - On Check Notes, where the record key sits under the note's card, the box's top edge is right under the card and
//    it grows downward (HeardWordsUnderNote), left of the small stop key, as the words stand left of the stop key in
//    the old app: so it never covers the note's words or "No audio was kept.", and a long sentence goes on over the
//    room the record key left when it glided away and over the keys under it (the step draws it in front of them;
//    Gallito's close-up covers them anyway while he listens). It starts right of Gallito's comb
//    (heard_words_start_row).
//
// How it fits: the practices' pages (task1/Task1Page.kt, task3/Task3Page.kt) draw HeardWordsOverlay last in a box
// that reaches the bottom left of the card's content, only while their record key listens (the page keeps that
// state). On Tell (checkin/TellStep.kt) the record key's own row (ui/MicDock.kt) draws HeardWordsBesideStopKey while
// it listens; Check Notes (task3/CheckNotesStep.kt) draws HeardWordsUnderNote under its note's card. The words are
// the story's own sentence (the demo uses no microphone).

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.localingo.R

/**
 * The heard words of [sentence] at their place on a practice, in a box whose bottom left is the bottom left of the
 * card's content. Gives back nothing.
 */
@Composable
fun BoxScope.HeardWordsOverlay(sentence: String) {
    HeardWords(
        sentence = sentence,
        modifier = Modifier
            // At the bottom left of the card's content, so they grow upward.
            .align(Alignment.BottomStart)
            // In from the start, and up from the bottom: beside the top of Gallito's close-up, clear of him.
            .padding(
                start = dimensionResource(R.dimen.heard_words_start),
                bottom = dimensionResource(R.dimen.heard_words_bottom),
            )
            // Never wider than the card's room at the right.
            .widthIn(max = dimensionResource(R.dimen.heard_words_width)),
    )
}

/**
 * The heard words of [sentence] beside the small stop key, drawn in the record key's row (a Box as wide as the card's
 * content, with the key's middle at the row's middle and the stop key at its right end): in from the left by
 * heard_words_start_beside, up to the stop key less a small gap, with the box's bottom edge level with the row's
 * middle. The box grows upward from there and takes no room in the row. Gives back nothing.
 */
@Composable
fun BoxScope.HeardWordsBesideStopKey(sentence: String) {
    // The room kept free at the row's right end: the small stop key and a gap before it.
    val stopKeyRoom: Dp = dimensionResource(R.dimen.size_record_key_small) + dimensionResource(R.dimen.gap_s)
    Box(
        modifier = Modifier
            // A line of no height at the row's middle: the stop key's middle.
            .align(Alignment.CenterStart)
            // Across the row, in from the start and clear of the stop key at the end.
            .fillMaxWidth()
            .padding(start = dimensionResource(R.dimen.heard_words_start_beside), end = stopKeyRoom),
    ) {
        // The words, growing upward from that line.
        HeardWords(sentence = sentence, modifier = Modifier.drawnAboveItsPlace())
    }
}

/**
 * The heard words of [sentence] on Check Notes, drawn where the step's column puts this part: right under the note's
 * card, as a line of no height across the column. The box's top edge is on that line, in from the left by
 * heard_words_start_row (right of Gallito's comb) and up to the small stop key less a small gap (the key sits at the
 * right end of its row, below); it grows downward from there and takes no room in the column. [modifier] is the
 * column's say about it (the step draws it in front of the parts under it). Gives back nothing.
 */
@Composable
fun HeardWordsUnderNote(sentence: String, modifier: Modifier) {
    // The room kept free at the column's right end: the small stop key and a gap before it.
    val stopKeyRoom: Dp = dimensionResource(R.dimen.size_record_key_small) + dimensionResource(R.dimen.gap_s)
    Box(
        modifier = modifier
            // Across the column.
            .fillMaxWidth()
            // In from the start, right of Gallito's comb, and clear of the stop key at the end.
            .padding(start = dimensionResource(R.dimen.heard_words_start_row), end = stopKeyRoom)
            // A small gap under the card, without taking room in the column.
            .offset(y = dimensionResource(R.dimen.gap_s)),
    ) {
        // The words, growing downward from that line.
        HeardWords(sentence = sentence, modifier = Modifier.drawnBelowItsPlace())
    }
}

// Gives back the modifier that measures a part at the height it wants but gives it no height in its parent, and
// draws it above its place: its bottom edge is where its place is, so it grows upward.
private fun Modifier.drawnAboveItsPlace(): Modifier {
    return this.layout({ measurable: Measurable, constraints: Constraints ->
        drawnAboveLayout(this, measurable, constraints)
    })
}

// Measures the part ([measurable]) as tall as it likes, then places it above a place of no height.
private fun drawnAboveLayout(scope: MeasureScope, measurable: Measurable, constraints: Constraints): MeasureResult {
    val wanted: Constraints = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
    val placeable: Placeable = measurable.measure(wanted)
    return scope.layout(placeable.width, 0) {
        placeable.place(0, -placeable.height)
    }
}

// Gives back the modifier that measures a part at the height it wants but gives it no height in its parent, and
// draws it below its place: its top edge is where its place is, so it grows downward.
private fun Modifier.drawnBelowItsPlace(): Modifier {
    return this.layout({ measurable: Measurable, constraints: Constraints ->
        drawnBelowLayout(this, measurable, constraints)
    })
}

// Measures the part ([measurable]) as tall as it likes, then places it below a place of no height.
private fun drawnBelowLayout(scope: MeasureScope, measurable: Measurable, constraints: Constraints): MeasureResult {
    val wanted: Constraints = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
    val placeable: Placeable = measurable.measure(wanted)
    return scope.layout(placeable.width, 0) {
        placeable.place(0, 0)
    }
}
