package com.localingo.ui

// SunkBox.kt
//
// What this file does: it draws the gray box of a sentence (the old app's "Box" style), pressed into the card: a pale
// gray-beige box with round corners and a darker band along its top. Its content is laid out top to bottom, with
// 16 dp of room inside.
//
// How it fits: a step puts a sentence the learner should see as one thing in a SunkBox: a kept phrase on Done, the
// "Try saying" line of a practice, the words of Task 3's note, the example of the More sheet.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.localingo.R
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberDrawable

/** A sunk box placed by [modifier], with [content] inside, top to bottom. Gives back nothing. */
@Composable
fun SunkBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val box: Drawable = rememberDrawable(R.drawable.bg_box)
    Column(
        modifier = modifier
            .drawableBehind(box)
            .padding(dimensionResource(R.dimen.card_padding)),
        content = content,
    )
}
