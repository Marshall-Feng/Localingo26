package com.localingo.task2

// VisitHeader.kt
//
// What this file does: it draws the header of every step of a visit to the gym (the old app's place header): the
// round back key, the small caption "Practice set" over the place's name with a capital first letter ("Gym"), and at
// the end an optional label in terracotta ("1 of 3" on a phrase, "All done" at the end).
//
// How it fits: each step of the visit (ChooseStep, WritingStep, OverviewStep, PhraseStep, DoneStep) starts with a
// VisitHeader. It is the shared header (ui/AppHeader.kt with its HeaderEnd and HeaderLabel) with the visit's words.

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.ui.AppHeader
import com.localingo.ui.HeaderEnd
import com.localingo.ui.HeaderLabel
import java.util.Locale

/**
 * The header of a step of the visit to [placeName] ("gym"). The back key runs [onBack]. [endLabel] is the label at the
 * end of the header ("1 of 3", "All done"; null: none). Gives back nothing.
 */
@Composable
fun VisitHeader(placeName: String, onBack: () -> Unit, endLabel: String? = null) {
    AppHeader(
        title = placeTitleOf(placeName),
        onBack = onBack,
        caption = stringResource(R.string.place_practice_caption),
        // The label at the end of the header, when the step has one.
        end = {
            HeaderEnd(item = endLabel, content = { words: String -> HeaderLabel(words = words) })
        },
    )
}

// Takes a place's name ("gym"); gives back the name with a capital first letter ("Gym"), as the header shows it.
private fun placeTitleOf(placeName: String): String {
    if (placeName.isEmpty()) {
        return placeName
    }
    val firstLetter: String = placeName.substring(0, 1).uppercase(Locale.getDefault())
    return firstLetter + placeName.substring(1)
}
