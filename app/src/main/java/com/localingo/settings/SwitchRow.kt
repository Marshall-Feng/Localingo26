package com.localingo.settings

// SwitchRow.kt
//
// What this file does: it draws a setting that is on or off: a title, a line under it, and a switch at the end of the
// row. The switch is drawn in the app's clay look: a track pressed into the page (the pale track color while off,
// green while on, as the old app's bg_switch_track.xml) and a round white knob on a small ledge, at the start while
// off and at the end while on. The knob slides over when the setting changes (with the phone's animations removed it
// jumps). A tap anywhere on the row changes the setting, so the touch is large; a screen reader hears a switch, on or
// off. The knob's place shows the state, so color never carries it alone.
//
// How it fits: the place profile (PlaceProfileStep.kt) shows its "Save places" switch as a SwitchRow, and Look
// (LookStep.kt) its "Match the phone".

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/** The colors and sizes of the switch, in the page's theme; the sizes in pixels. */
private class SwitchLook(
    val trackBand: Color,
    val trackFace: Color,
    val onBand: Color,
    val onFace: Color,
    val knobFace: Color,
    val knobEdge: Color,
    val knobLedge: Color,
    val band: Float,
    val inset: Float,
    val knob: Float,
    val edge: Float,
)

/**
 * A setting named [title], with [line] under it, that is [on] or off, placed by [modifier]. A tap anywhere on the row
 * runs [onChange] with the new value (the opposite of [on]). [switchModifier] goes on the drawn switch alone (for
 * example the mark of Gallito's hint).
 */
@Composable
fun SwitchRow(
    title: String,
    line: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    switchModifier: Modifier = Modifier,
) {
    val text: AppTextStyles = rememberAppText()
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.size_touch))
            // toggleable tells a screen reader that the row is a switch, and whether it is on.
            .toggleable(
                value = on,
                interactionSource = touches,
                indication = null,
                role = Role.Switch,
                onValueChange = onChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The title and the line under it, then the switch at the end.
        Column(modifier = Modifier.weight(1f)) {
            BasicText(text = title, style = text.cardTitle)
            BasicText(text = line, style = text.smallSoft)
        }
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_m)))
        OnOffSwitch(on = on, modifier = switchModifier)
    }
}

// The switch, drawn: [on] puts the knob at the end of a green track, off at the start of a pale one; [modifier]
// goes on the track. It is decoration inside the row (the row is the switch for a screen reader and for touch).
@Composable
private fun OnOffSwitch(on: Boolean, modifier: Modifier) {
    // How the knob moves to its new end: in SWITCH_SLIDE_MS (twice the time a key comes back up), or at once without
    // animations.
    var movement: AnimationSpec<Float> = tween(durationMillis = Motion.SWITCH_SLIDE_MS, easing = Motion.standard)
    if (!Motion.animationsOn()) {
        movement = snap()
    }
    // Where the knob is now: 0 at the start (off), 1 at the end (on), a share between while it moves.
    var target: Float = 0f
    if (on) {
        target = 1f
    }
    val position: State<Float> = animateFloatAsState(targetValue = target, animationSpec = movement, label = "switch")
    val look: SwitchLook = readSwitchLook()

    Spacer(
        modifier = modifier
            // The track's size.
            .size(
                width = dimensionResource(R.dimen.place_switch_width),
                height = dimensionResource(R.dimen.place_switch_height),
            )
            .drawBehind {
                // Reading the position here makes Compose draw the switch again while the knob moves.
                paintSwitch(this, position.value, look)
            },
    )
}

// The switch's colors and sizes in the page's theme.
@Composable
private fun readSwitchLook(): SwitchLook {
    val pixelsPerDp: Float = LocalDensity.current.density
    return SwitchLook(
        trackBand = colorResource(R.color.track_sunk),
        trackFace = colorResource(R.color.track),
        onBand = colorResource(R.color.success_ledge),
        onFace = colorResource(R.color.success),
        knobFace = colorResource(R.color.card),
        knobEdge = colorResource(R.color.key_edge),
        knobLedge = colorResource(R.color.key_sand_deep),
        band = dimensionResource(R.dimen.sunk_band).value * pixelsPerDp,
        inset = dimensionResource(R.dimen.place_switch_inset).value * pixelsPerDp,
        knob = dimensionResource(R.dimen.place_switch_knob).value * pixelsPerDp,
        edge = dimensionResource(R.dimen.border).value * pixelsPerDp,
    )
}

// Paints the switch on [scope] with the knob at [position] (0 off, 1 on), in [look].
private fun paintSwitch(scope: DrawScope, position: Float, look: SwitchLook) {
    val width: Float = scope.size.width
    val height: Float = scope.size.height
    val corner: CornerRadius = CornerRadius(height / 2f, height / 2f)

    // The track's colors: green once the knob is past the middle, pale before.
    var band: Color = look.trackBand
    var face: Color = look.trackFace
    if (position > 0.5f) {
        band = look.onBand
        face = look.onFace
    }

    // The track, pressed into the page: the darker band fills it, and the face covers all of it but the band at the
    // top.
    scope.drawRoundRect(color = band, topLeft = Offset(0f, 0f), size = Size(width, height), cornerRadius = corner)
    scope.drawRoundRect(
        color = face,
        topLeft = Offset(0f, look.band),
        size = Size(width, height - look.band),
        cornerRadius = corner,
    )

    // The knob: its center slides from the start to the end of the track, inset from both ends.
    val radius: Float = look.knob / 2f
    val startX: Float = look.inset + radius
    val endX: Float = width - look.inset - radius
    val centerX: Float = startX + (endX - startX) * position
    val centerY: Float = height / 2f

    // Its ledge (the same disc, a little lower), then its face with a thin edge.
    scope.drawCircle(color = look.knobLedge, radius = radius, center = Offset(centerX, centerY + look.band))
    scope.drawCircle(color = look.knobFace, radius = radius, center = Offset(centerX, centerY - look.edge))
    scope.drawCircle(
        color = look.knobEdge,
        radius = radius,
        center = Offset(centerX, centerY - look.edge),
        style = Stroke(width = look.edge),
    )
}
