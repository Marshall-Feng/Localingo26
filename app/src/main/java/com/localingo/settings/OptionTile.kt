package com.localingo.settings

// OptionTile.kt
//
// What this file does: it draws one answer of a choice as a tile: a white key on a small ledge (the theme's
// optionBackground) with a name in the title style, an optional line under it, and a check at its end while it is
// chosen. A chosen tile stays pressed in with a pale fill, has the check, and a screen reader hears that it is
// selected, so the choice never shows by color alone. It is at least 48 dp high.
//
// How it fits: the Settings page shows each look as an OptionTile (each theme drawn in its own theme).

import android.graphics.drawable.Drawable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.localingo.R
import com.localingo.ui.Icon
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberThemeDrawable

/**
 * One answer of a choice, named [name], with an optional [line] under the name (null for none), placed by [modifier].
 * [chosen] says whether it is the chosen answer; a tap runs [onTap].
 */
@Composable
fun OptionTile(name: String, line: String?, chosen: Boolean, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val background: Drawable = rememberThemeDrawable(R.attr.optionBackground)
    val text: AppTextStyles = rememberAppText()

    Row(
        modifier = modifier
            .heightIn(min = dimensionResource(R.dimen.size_touch))
            .drawableBehind(drawable = background, pressed = pressed, selected = chosen)
            // selectable tells a screen reader that this is one answer of a choice, and whether it is the chosen one.
            .selectable(
                selected = chosen,
                interactionSource = touches,
                indication = null,
                role = Role.RadioButton,
                onClick = onTap,
            )
            // Room inside, more at the bottom, over the ledge.
            .padding(
                start = dimensionResource(R.dimen.gap_m),
                end = dimensionResource(R.dimen.gap_s),
                top = dimensionResource(R.dimen.gap_s),
                bottom = dimensionResource(R.dimen.theme_tile_padding_bottom),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The name, and the line under it when there is one.
        Column(modifier = Modifier.weight(1f)) {
            BasicText(text = name, style = text.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line != null) {
                BasicText(text = line, style = text.smallSoft)
            }
        }
        // The check of the chosen answer; the same room stays empty on the others, so the names do not move.
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_xs)))
        if (chosen) {
            Icon(id = R.drawable.ic_check_circle_filled, color = colorResource(R.color.accent_strong))
        } else {
            Spacer(modifier = Modifier.size(dimensionResource(R.dimen.size_icon)))
        }
    }
}
