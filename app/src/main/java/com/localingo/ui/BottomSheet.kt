package com.localingo.ui

// BottomSheet.kt
//
// What this file does: it draws a sheet that comes up from the bottom of the window (the old app's More sheet): a
// white sheet with round top corners, its title and a round close key at the top, then its content. The window under
// it dims and takes no touch; the close key or the phone's Back closes it.
//
// How it fits: the check-in's Tell opens it from "More" (the example sentence). Like QuestionDialog, it is Compose's
// Dialog, drawn over Gallito, with the page's themed context handed to it.

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.localingo.R
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable

/**
 * A sheet with its [title] and [content], at the bottom of the window. The close key and the phone's Back run
 * [onClose]. Draw it only while it is open. Gives back nothing.
 */
@Composable
fun BottomSheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // The page's context, which carries the learner's theme, for the sheet's own window.
    val themed: Context = LocalContext.current
    Dialog(
        onDismissRequest = onClose,
        // The sheet is as wide as the window and sits at its bottom.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        CompositionLocalProvider(LocalContext provides themed) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                SheetBox(title = title, onClose = onClose, content = content)
            }
        }
    }
}

// The white sheet: the title and the close key at the top, then the content, with room above the navigation bar.
@Composable
private fun SheetBox(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val text: AppTextStyles = rememberAppText()
    val sheet: Drawable = rememberDrawable(R.drawable.bg_sheet)
    val navigationBar: Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawableBehind(sheet)
            .padding(
                start = dimensionResource(R.dimen.page_margin),
                end = dimensionResource(R.dimen.page_margin),
                top = dimensionResource(R.dimen.gap_l),
                bottom = dimensionResource(R.dimen.gap_xl) + navigationBar,
            ),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                style = text.title,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            RoundKey(icon = R.drawable.ic_close, description = stringResource(R.string.notice_dismiss), onTap = onClose)
        }
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        content()
    }
}
