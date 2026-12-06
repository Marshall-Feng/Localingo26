package com.localingo.animation

// KeyPress.kt
//
// What this file does: it moves a key down onto its ledge while a finger presses it, and back up when the finger
// lifts: down by key_press (3 dp) in KEY_DOWN_MS, up in KEY_UP_MS. With the phone's "Remove animations" on, the key
// jumps down and up at once. The key's own drawing shows the pressed face at the same time (its drawable's pressed
// state), so the face looks pushed into the ledge.
//
// How it fits: ClayKey, the round key and the microphone (ui/) ask keyPressOffset how far down to draw themselves.

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localingo.R

/**
 * How far down a key is drawn now. Takes [pressed], whether a finger is on the key now, and gives back a distance that
 * moves smoothly from 0 dp (up) to key_press (down) and back.
 */
@Composable
fun keyPressOffset(pressed: Boolean): Dp {
    // Where the key is going: down onto its ledge while pressed, up otherwise.
    var target: Dp = 0.dp
    if (pressed) {
        target = dimensionResource(R.dimen.key_press)
    }

    // How it gets there: quickly down, a little slower up, or at once without animations.
    var movement: AnimationSpec<Dp> = tween(durationMillis = Motion.KEY_UP_MS)
    if (pressed) {
        movement = tween(durationMillis = Motion.KEY_DOWN_MS)
    }
    if (!Motion.animationsOn()) {
        movement = snap()
    }

    val offset: State<Dp> = animateDpAsState(targetValue = target, animationSpec = movement, label = "key press")
    return offset.value
}
