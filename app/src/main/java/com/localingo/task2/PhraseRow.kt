package com.localingo.task2

// PhraseRow.kt
//
// What this file does: it draws one phrase of a set as a row: the Spanish words in bold with the phrase's tone as a
// small tag at the end ("Casual"), and the meaning in the learner's language under them.
//
// How it fits: the overview of a set (OverviewStep.kt) and the end of the visit (DoneStep.kt) show their phrases as
// PhraseRows. The tone tag is the shared ui/ToneTag.kt, the same tag as on a phrase's own page (PhraseStep.kt).

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.localingo.R
import com.localingo.stories.Phrase
import com.localingo.ui.SpanishText
import com.localingo.ui.ToneTag
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/** One [phrase] of a set: its words in bold with its tone at the end, and its meaning under them. */
@Composable
fun PhraseRow(phrase: Phrase, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    Column(
        modifier = modifier
            .fillMaxWidth()
            // gap_m above and below the row (the old app's rows).
            .padding(vertical = dimensionResource(R.dimen.gap_m)),
    ) {
        // The words, taking the width the tag leaves, and the tag.
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SpanishText(words = phrase.spanish, style = text.bodyBold, modifier = Modifier.weight(1f))
            ToneTag(tone = phrase.tone, modifier = Modifier.padding(start = dimensionResource(R.dimen.gap_s)))
        }
        // The meaning, under the words.
        BasicText(text = phrase.meaning, style = text.smallSoft)
    }
}
