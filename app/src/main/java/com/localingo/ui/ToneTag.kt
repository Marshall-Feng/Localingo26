package com.localingo.ui

// ToneTag.kt
//
// What this file does: it draws a phrase's tone as a small tag ("Casual"): a pale terracotta pill on a thin ledge
// (bg_tag), in bold terracotta words, in the app's language. A tag is a label, not a key.
//
// How it fits: Task 2's phrase rows and a phrase's own page (task2/PhraseRow.kt, task2/PhraseStep.kt) and Task 1's
// phrase cards (task1/PhraseCardStep.kt) show it, so a phrase's tone looks the same everywhere.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable

/**
 * The [tone] of a phrase ("casual", as the story writes it) as a tag, in the app's language, placed by [modifier].
 * Draws nothing when the phrase has no tone.
 */
@Composable
fun ToneTag(tone: String, modifier: Modifier = Modifier) {
    if (tone.isBlank()) {
        return
    }
    val text: AppTextStyles = rememberAppText()
    val pill: Drawable = rememberDrawable(R.drawable.bg_tag)

    // The tone's word in the app's language; a tone the app does not know is shown as the story writes it.
    var word: String = tone
    val wordId: Int? = toneWordIdOf(tone)
    if (wordId != null) {
        word = stringResource(wordId)
    }

    BasicText(
        text = word,
        style = text.captionBold.copy(color = colorResource(R.color.accent_strong)),
        modifier = modifier
            .drawableBehind(pill)
            // Room around the word, more at the bottom, over the pill's ledge.
            .padding(
                start = dimensionResource(R.dimen.gap_m),
                end = dimensionResource(R.dimen.gap_m),
                top = dimensionResource(R.dimen.gap_s),
                bottom = dimensionResource(R.dimen.place_tag_padding_bottom),
            ),
    )
}

// Takes a tone as the story writes it ("casual"); gives back the string id of its word, or null for a tone the app
// does not know.
private fun toneWordIdOf(tone: String): Int? {
    return when (tone.lowercase()) {
        "casual" -> R.string.place_tone_casual
        "neutral" -> R.string.place_tone_neutral
        "polite" -> R.string.place_tone_polite
        "formal" -> R.string.place_tone_formal
        else -> null
    }
}
