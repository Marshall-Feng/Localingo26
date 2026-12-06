package com.localingo.ui

// QuestionDialog.kt
//
// What this file does: it draws the app's question (the old app's dialog): a white box with round corners across the
// window, in its middle, with an optional bold title, the question's words, and at its bottom right the two answers,
// each as wide as its words: the "no" (a white key) and then the "yes" (the main key, or the red key of a delete).
// The window under it dims (the theme's dim behind a dialog), Gallito too, and takes no touch while it is open; the
// phone's Back closes it like the "no".
//
// How it fits: Settings' "Place cards?" and Task 3's "Discard this note?" open a QuestionDialog while the step's
// state says the question is open. It is Compose's Dialog (a small window of its own over the app's window), so it is
// drawn over Gallito. The dialog's window has its own context; the page's themed context is handed to it, so the
// question has the learner's theme.

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.localingo.R
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable

/**
 * The question with its [title] (null: none) and [words]. The "no" key shows [noWords] and runs [onNo] (also on the
 * phone's Back); the "yes" key shows [yesWords], is of the kind [yesKind] (KeyKind.MAIN, or KeyKind.DANGER for a
 * delete) and runs [onYes]. Draw it only while the question is open. Gives back nothing.
 */
@Composable
fun QuestionDialog(
    title: String?,
    words: String,
    noWords: String,
    yesWords: String,
    yesKind: KeyKind,
    onNo: () -> Unit,
    onYes: () -> Unit,
) {
    // The page's context, which carries the learner's theme, for the dialog's own window.
    val themed: Context = LocalContext.current
    Dialog(
        onDismissRequest = onNo,
        // The box chooses its own width (the window's, less a margin), and a tap outside it does not close it.
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalContext provides themed) {
            QuestionBox(
                title = title,
                words = words,
                noWords = noWords,
                yesWords = yesWords,
                yesKind = yesKind,
                onNo = onNo,
                onYes = onYes,
            )
        }
    }
}

// The white box of the question: the title, the words, and the answers at the bottom right.
@Composable
private fun QuestionBox(
    title: String?,
    words: String,
    noWords: String,
    yesWords: String,
    yesKind: KeyKind,
    onNo: () -> Unit,
    onYes: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()
    val box: Drawable = rememberDrawable(R.drawable.dialog_background)
    Column(
        modifier = Modifier
            // Across the window, a margin from its sides.
            .fillMaxWidth()
            .padding(horizontal = dimensionResource(R.dimen.stage_card_margin))
            .drawableBehind(box)
            .padding(dimensionResource(R.dimen.gap_xl)),
    ) {
        if (title != null) {
            BasicText(text = title, style = text.cardTitle, modifier = Modifier.semantics { heading() })
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        }
        BasicText(text = words, style = text.body)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xl)))
        // The answers at the end of the row: the "no", then the "yes".
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            ClayKey(words = noWords, kind = KeyKind.SECOND, onTap = onNo)
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
            ClayKey(words = yesWords, kind = yesKind, onTap = onYes)
        }
    }
}
