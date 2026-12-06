package com.localingo.ui

// RoundKey.kt
//
// What this file does: it draws a round key with an icon and no words: the back key of a page, the Settings key of
// Today and the close key of the notification "1 new card". It is 48 dp to touch, a round face on a small ledge (the
// theme's roundButtonBackground), and it goes down onto its ledge while pressed, like every key. A screen reader reads
// its description, since it shows no words.
//
// How it fits: AppHeader puts the back key at the start of a page's header; MainActivity puts the Settings key and
// the terminate key over the sky (ui/StageFrame.kt); the notification (task2/NewCardNotice.kt) and the bottom sheet
// (ui/BottomSheet.kt) put their close key at their end.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.localingo.R
import com.localingo.animation.keyPressOffset
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberThemeDrawable

/**
 * A round key showing the icon [icon] (a drawable resource), described to a screen reader as [description], placed by
 * [modifier]. A tap runs [onTap].
 */
@Composable
fun RoundKey(icon: Int, description: String, onTap: () -> Unit, modifier: Modifier = Modifier) {
    // Whether a finger is on the key now, and how far down the key is drawn.
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val pressOffset: Dp = keyPressOffset(pressed)
    val background: Drawable = rememberThemeDrawable(R.attr.roundButtonBackground)

    Box(
        modifier = modifier
            // 48 dp square: the smallest size a finger finds easily.
            .size(dimensionResource(R.dimen.size_touch))
            .offset(y = pressOffset)
            .drawableBehind(drawable = background, pressed = pressed)
            .clickable(interactionSource = touches, indication = null, role = Role.Button, onClick = onTap)
            // What a screen reader says for the key.
            .semantics { contentDescription = description }
            // The icon sits on the face, above the small ledge.
            .padding(bottom = dimensionResource(R.dimen.key_ledge_small)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(id = icon, color = colorResource(R.color.text))
    }
}
