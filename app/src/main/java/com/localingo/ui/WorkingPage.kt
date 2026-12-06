package com.localingo.ui

// WorkingPage.kt
//
// What this file does: it draws the content of a step while Gallito works (the old app's working page): a big title
// in the middle ("Gallito is working out what happened..."), a soft line under it ("Using what you told me and the
// goals you set"), and a card of what he does, one ProgressRow for each part (done, running, waiting). When the title
// changes, the old words fade into the new ones. As the old app's working pages, the step around
// it is drawn larger than a full page, header included, at up to WORKING_PAGE_ZOOM (120 percent), and smaller only
// when that does not fit the card (ui/CardZoom.kt).
//
// How it fits: Task 1's thinking and writing steps, Task 2's writing and Task 3's thinking put a WorkingPage under
// their header; Gallito thinks (THINKING) meanwhile. The rows are ProgressRow.kt. The pages draw the header and this
// page at WORKING_PAGE_ZOOM together (ui/StepWithHeader.kt, task2/WritingStep.kt).

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/** The largest size a working step is drawn at: the old app's 120 percent. */
const val WORKING_PAGE_ZOOM: Float = 1.2f

/**
 * The working content: the [title] in the middle, the soft [line] under it (null: none), then a card with [rows] (the
 * ProgressRows, or other content; null: no card), placed by [modifier]. Gives back nothing.
 */
@Composable
fun WorkingPage(
    title: String,
    modifier: Modifier = Modifier,
    line: String? = null,
    rows: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val text: AppTextStyles = rememberAppText()
    Column(
        modifier = modifier
            // As wide as the card's content.
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xl)))
        // The title, centered; it fades when it changes (Gallito moves on to the next part of his work). Its lines are
        // balanced, as for a heading, so no word or character is left alone on the last line (in Chinese too).
        Crossfade(targetState = title, animationSpec = Motion.wordsFade(), label = "working title") { shown: String ->
            BasicText(
                text = shown,
                style = text.question.copy(textAlign = TextAlign.Center, lineBreak = LineBreak.Heading),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() },
            )
        }
        if (line != null) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            BasicText(
                text = line,
                style = text.bodySoft.copy(textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (rows != null) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xl)))
            Card(modifier = Modifier.fillMaxWidth(), content = rows)
        }
    }
}
