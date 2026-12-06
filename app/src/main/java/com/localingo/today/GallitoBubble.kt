package com.localingo.today

// GallitoBubble.kt
//
// What this file does: it draws Gallito's speech bubble at the top of Today's card (the old app's Today bubble): a
// white card as wide as Today's card, with his line in it, centered: a big bold title ("A talk coming up?") and a
// soft line under it ("Tell me what you want to say."). He stands right above it, on the card's top edge.
//
// How it fits: TodayPage chooses his line for the day (todayLineOf) and shows the bubble in its first slot, where
// the notification "1 new card" takes its place while a card waits.

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.localingo.R
import com.localingo.ui.Card
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/** Gallito's bubble with his [title] and the [line] under it, placed by [modifier]. Gives back nothing. */
@Composable
fun GallitoBubble(title: String, line: String, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    Card(modifier = modifier.fillMaxWidth()) {
        BasicText(
            text = title,
            style = text.question.copy(textAlign = TextAlign.Center),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .semantics { heading() },
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
        BasicText(
            text = line,
            style = text.smallSoft.copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
