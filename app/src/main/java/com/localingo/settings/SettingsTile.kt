package com.localingo.settings

// SettingsTile.kt
//
// What this file does: it draws one tile of Settings' first step (the old app's settings tiles): a white card with a
// terracotta icon and the tile's name in bold on its first line, and a gray line under them that says what is set now
// ("Clay", "Off"). A tap opens the step of that tile; the tile shows pressed while a finger is on it.
//
// How it fits: SettingsMainStep shows two SettingsTiles side by side: Look and Place profile.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.localingo.R
import com.localingo.animation.keyPressOffset
import com.localingo.ui.Icon
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberThemeDrawable

/**
 * A tile with the [icon] (a drawable resource) and its [name], and the [line] of what is set under them, placed by
 * [modifier]. A tap runs [onTap]. Gives back nothing.
 */
@Composable
fun SettingsTile(icon: Int, name: String, line: String, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val pressOffset: Dp = keyPressOffset(pressed)
    val tile: Drawable = rememberThemeDrawable(R.attr.cardBackground)
    val text: AppTextStyles = rememberAppText()

    Column(
        modifier = modifier
            .heightIn(min = dimensionResource(R.dimen.settings_tile_height))
            // Down a little while pressed.
            .offset(y = pressOffset)
            .drawableBehind(drawable = tile, pressed = pressed)
            .clickable(interactionSource = touches, indication = null, role = Role.Button, onClick = onTap)
            // Room inside, more at the bottom, over the ledge.
            .padding(
                start = dimensionResource(R.dimen.gap_l),
                end = dimensionResource(R.dimen.gap_m),
                top = dimensionResource(R.dimen.gap_m),
                bottom = dimensionResource(R.dimen.card_padding_bottom),
            ),
    ) {
        // The icon and the name.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(id = icon, color = colorResource(R.color.accent_strong))
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
            BasicText(text = name, style = text.bodyBold)
        }
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
        // What is set now.
        BasicText(text = line, style = text.smallSoft)
    }
}
