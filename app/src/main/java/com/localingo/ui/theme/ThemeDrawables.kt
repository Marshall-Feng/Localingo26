package com.localingo.ui.theme

// ui/theme/ThemeDrawables.kt
//
// Theme plumbing: how Compose reads the XML themes; treat as a black box. A page never needs to open ui/theme/: it
// reads its text styles with rememberAppText(), a color with colorResource(R.color.<name>), and draws with the
// parts of ui/ (ClayKey, Card, Chip, ...). Every color, font and shape itself lives in res/values/theme_*.xml.
//
// What this file does: it lets Compose paint the app's drawables (res/drawable): a key on its ledge, a card, a chip,
// a day disc. A drawable is read with the theme of the page, so it has the theme's colors and, in Comic and Notebook,
// the theme's own hand-drawn shapes (SlantedDrawable, SketchedDrawable). Some drawables are chosen by the theme itself
// (the theme attribute keyMainBackground names Clay's key in Clay and Comic's slanted key in Comic). A drawable that
// looks different when pressed, chosen or listening is told so just before it is painted.
//
// How it fits: the parts of ui/ and today/ call rememberDrawable or rememberThemeDrawable, and paint the drawable
// behind a box with Modifier.drawableBehind.

import android.content.Context
import android.content.res.TypedArray
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext

/**
 * The drawable [id] of res/drawable, read with the page's theme and kept while the part is shown. Throws
 * IllegalArgumentException when [id] names no drawable.
 */
@Composable
fun rememberDrawable(id: Int): Drawable {
    val context: Context = LocalContext.current
    val drawable: Drawable = remember(context, id) {
        readDrawable(context, id)
    }
    return drawable
}

/**
 * The drawable that the page's theme names in its attribute [attribute] (for example R.attr.cardBackground), kept
 * while the part is shown. Throws IllegalArgumentException when the theme names none.
 */
@Composable
fun rememberThemeDrawable(attribute: Int): Drawable {
    val context: Context = LocalContext.current
    val drawable: Drawable = remember(context, attribute) {
        readThemeDrawable(context, attribute)
    }
    return drawable
}

// Reads the drawable [id] with [context]'s theme. mutate() gives this part its own copy, so a state or a size set
// here never changes the same drawable shown somewhere else.
private fun readDrawable(context: Context, id: Int): Drawable {
    val shared: Drawable? = context.getDrawable(id)
    if (shared == null) {
        throw IllegalArgumentException("no drawable with the id $id")
    }
    return shared.mutate()
}

// Reads the drawable that [context]'s theme names in [attribute], as its own copy (see readDrawable).
private fun readThemeDrawable(context: Context, attribute: Int): Drawable {
    val wanted: IntArray = intArrayOf(attribute)
    val values: TypedArray = context.obtainStyledAttributes(wanted)
    val shared: Drawable? = values.getDrawable(0)
    values.recycle()
    if (shared == null) {
        throw IllegalArgumentException("the theme names no drawable for the attribute $attribute")
    }
    return shared.mutate()
}

/**
 * Paints [drawable] behind the content, stretched to the whole box. The drawable is
 * shown [pressed] (a finger on it), [selected] (chosen), [activated] (the microphone listening), [enabled] (it can
 * be used) and [focused] (a field the learner types in), so a drawable with states shows the right one.
 */
fun Modifier.drawableBehind(
    drawable: Drawable,
    pressed: Boolean = false,
    selected: Boolean = false,
    activated: Boolean = false,
    enabled: Boolean = true,
    focused: Boolean = false,
): Modifier {
    val states: IntArray = statesOf(pressed, selected, activated, enabled, focused)
    return this.drawBehind {
        paintDrawable(this, drawable, states)
    }
}

// The Android states for the five yes-or-no values: a list of the states that are on.
private fun statesOf(
    pressed: Boolean,
    selected: Boolean,
    activated: Boolean,
    enabled: Boolean,
    focused: Boolean,
): IntArray {
    val states: ArrayList<Int> = ArrayList()
    if (pressed) {
        states.add(android.R.attr.state_pressed)
    }
    if (selected) {
        states.add(android.R.attr.state_selected)
    }
    if (activated) {
        states.add(android.R.attr.state_activated)
    }
    if (enabled) {
        states.add(android.R.attr.state_enabled)
    }
    if (focused) {
        states.add(android.R.attr.state_focused)
    }
    return states.toIntArray()
}

// Paints [drawable] in its [states] over all of [scope]'s box, on the Android canvas under Compose's drawing.
private fun paintDrawable(scope: DrawScope, drawable: Drawable, states: IntArray) {
    // The state is set just before painting; jumpToCurrentState skips a drawable's own fade between two states.
    drawable.state = states
    drawable.jumpToCurrentState()
    drawable.setBounds(0, 0, scope.size.width.toInt(), scope.size.height.toInt())
    drawable.draw(scope.drawContext.canvas.nativeCanvas)
}
