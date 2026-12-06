package com.localingo.ui

// Icon.kt
//
// What this file does: it draws one small icon of res/drawable (a Material icon such as ic_arrow_back, or a theme's
// own check mark) at the icon size, in the color it is given. It is decoration: the key around it says what it does,
// so a screen reader skips the icon itself.
//
// How it fits: every part that shows a small icon uses it: the keys of ui/ (the round key, the danger key, the
// microphone), the tiles of Settings, the check marks of the week strip and of the Done steps, and the notification.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.localingo.R
import com.localingo.ui.theme.rememberDrawable

/** Draws the icon [id] (a drawable resource) in [color], size_icon (24 dp) square, placed by [modifier]. */
@Composable
fun Icon(id: Int, color: Color, modifier: Modifier = Modifier) {
    val icon: Drawable = rememberDrawable(id)
    Box(
        modifier = modifier
            .size(dimensionResource(R.dimen.size_icon))
            // Nothing in it for a screen reader.
            .clearAndSetSemantics {}
            .drawBehind {
                paintIcon(this, icon, color)
            },
    )
}

// Paints [icon] tinted with [color] over all of [scope]'s box.
private fun paintIcon(scope: DrawScope, icon: Drawable, color: Color) {
    icon.setTint(color.toArgb())
    icon.setBounds(0, 0, scope.size.width.toInt(), scope.size.height.toInt())
    icon.draw(scope.drawContext.canvas.nativeCanvas)
}
