package com.localingo.ui

// CompletedTag.kt
//
// What this file does: it draws the tag "Completed" with a check mark before its words, in the old app's Tag look (its
// Review row of a moment said for real, row_review_moment.xml): a pale terracotta pill on a thin ledge (bg_tag), a
// terracotta check and bold terracotta words, so the check and the word say it, not the color alone. A tag is a label,
// not a key.
//
// How it fits: Task 3's Past notes shows it in place of "I said it for real" once the learner tapped it. It looks like
// a phrase's tone tag (ToneTag.kt), with the check in front.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import com.localingo.R
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable

/** The tag with a check and [words] ("Completed"), placed by [modifier]. Gives back nothing. */
@Composable
fun CompletedTag(words: String, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    val pill: Drawable = rememberDrawable(R.drawable.bg_tag)
    val wordsColor: Color = colorResource(R.color.accent_strong)
    Row(
        modifier = modifier
            // The pale terracotta pill on its ledge.
            .drawableBehind(pill)
            // Room around the check and the words, more at the bottom, over the pill's ledge.
            .padding(
                start = dimensionResource(R.dimen.gap_m),
                end = dimensionResource(R.dimen.gap_m),
                top = dimensionResource(R.dimen.gap_s),
                bottom = dimensionResource(R.dimen.place_tag_padding_bottom),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(id = R.drawable.ic_check, color = wordsColor)
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_xs)))
        BasicText(text = words, style = text.captionBold.copy(color = wordsColor))
    }
}
