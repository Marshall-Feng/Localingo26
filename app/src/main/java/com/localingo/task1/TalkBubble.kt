package com.localingo.task1

// TalkBubble.kt
//
// What this file does: it draws one line of the practice talk as a chat bubble (the old app's talk turns): who says it
// in a small gray caption over the bubble, the line in Spanish in bold, and its translation in the learner's language
// (the phone's) under it in soft words. The other person's bubble sits at the start of the row, a pale gray-beige box
// pressed into the card (bg_box); the learner's sits at the end, a pale terracotta bubble (bg_bubble_learner), about
// 230 dp wide. A screen reader reads the name, the line and the translation as one.
//
// How it fits: PracticeStep shows the partner's line and, once the learner answered, the learner's line.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.semantics
import com.localingo.R
import com.localingo.ui.SpanishText
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable

/**
 * One line of the talk: [speaker]'s name over a bubble with the [spanish] line and its translation [english] (in the
 * learner's language).
 * [mine] is true for the learner's own line. Gives back nothing.
 */
@Composable
fun TalkBubble(speaker: String, spanish: String, english: String, mine: Boolean) {
    val text: AppTextStyles = rememberAppText()

    // The other person's bubble: at the start, the gray box. The learner's own: at the end, pale terracotta, about
    // 230 dp wide at most.
    var alignment: Alignment.Horizontal = Alignment.Start
    var bubbleId: Int = R.drawable.bg_box
    var width: Modifier = Modifier.fillMaxWidth()
    if (mine) {
        alignment = Alignment.End
        bubbleId = R.drawable.bg_bubble_learner
        width = Modifier.widthIn(max = dimensionResource(R.dimen.learner_bubble_width))
    }
    val bubble: Drawable = rememberDrawable(bubbleId)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // The name, the line and the translation are read as one by a screen reader.
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = alignment,
    ) {
        BasicText(text = speaker, style = text.caption)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
        Column(
            modifier = Modifier
                .then(width)
                // The bubble behind the words, and the room inside it.
                .drawableBehind(bubble)
                .padding(dimensionResource(R.dimen.gap_m)),
        ) {
            SpanishText(words = spanish, style = text.bodyBold)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
            BasicText(text = english, style = text.smallSoft)
        }
    }
}
