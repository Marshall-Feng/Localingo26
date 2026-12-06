package com.localingo.ui

// MicDock.kt
//
// What this file does: it is the demo's record key and what goes with it (the old app's microphone dock): a big round
// dark key with a white microphone, "Tap to talk" under it, and, when the step allows it, the small key "Type instead"
// under that. The learner taps the key to start and taps it again to stop (never "hold to talk"). While it listens,
// the key turns terracotta with a sound wave on it, shrinks and glides to the right end of the dock, three pale
// terracotta rings swell slowly around it (one swell every 1.2 seconds, never a flash), and "Tap to talk" hides; a
// screen reader hears "Listening... tap to stop". It does not use the phone's microphone and needs no permission: it
// only counts the seconds between the two taps, and the second tap gives back the story's sentence (the words the
// learner is said to speak) with them. With the phone's animations removed, the key changes at once and the rings
// stand still.
//
// On Tell the dock sits right under the question and shows the old app's three thin still rings around the key while
// it waits, when the card has room for them under the parts above; when it has not, the rings and their room fold
// away and the key, "Tap to talk" and "Type instead" stay. There the heard words grow beside the small stop key while
// it listens.
//
// How it fits: the check-in's Tell, Task 1's practice and Task 3's steps draw a MicDock with their story's sentence.
// The page keeps whether it listens ([recording]): the first tap runs onStart, and the page then shows Gallito's
// close-up (he listens, LISTENING) and the heard words (HeardWords.kt, placed by HeardWordsOverlay.kt); the second tap
// runs onStop. A step that wants Gallito's hint on the record key alone gives a keyModifier: it goes on the key's
// resting place.

import android.graphics.drawable.Drawable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable
import kotlinx.coroutines.delay

// One second, in milliseconds: the step of the seconds counted while the key listens.
private const val ONE_SECOND_MS: Long = 1000L

// How far the rings swell and shrink: from SMALLEST_RING times their size to their full size.
private const val SMALLEST_RING: Float = 0.9f

/**
 * The record key, placed by [modifier]. [recording] says whether it listens now (the page keeps it). [scriptWords] is
 * the sentence the story says the learner speaks. The first tap runs [onStart]; the second tap runs [onStop] with the
 * words and the seconds between the two taps. [onTypeInstead] is what "Type instead" does (null: no such key).
 * [keyModifier] goes on the key's resting place (the middle of the dock's top row, the key's size), for example the
 * mark of Gallito's hint (he stands beside the round key); it stays there while the key glides and takes no touch.
 * [idleRings] true (Tell): the three thin rings around the key while it waits, when the room the dock is given has
 * them (the step's column gives the dock the room left under the parts above it); else no rings and no room for
 * them. [wordsBesideKey] true (Tell): while it listens, the heard words grow beside the small stop key,
 * on its left (HeardWordsBesideStopKey; the step then draws no HeardWordsOverlay of its own). Gives back nothing.
 */
@Composable
fun MicDock(
    recording: Boolean,
    scriptWords: String,
    onStart: () -> Unit,
    onStop: (words: String, seconds: Int) -> Unit,
    modifier: Modifier = Modifier,
    onTypeInstead: (() -> Unit)? = null,
    keyModifier: Modifier = Modifier,
    idleRings: Boolean = false,
    wordsBesideKey: Boolean = false,
) {
    val text: AppTextStyles = rememberAppText()

    // The seconds counted while the key listens: from 0, one more every second, until the key stops (LaunchedEffect
    // ends its loop when recording changes).
    val seconds: MutableState<Int> = remember { mutableStateOf(0) }
    LaunchedEffect(recording) {
        if (recording) {
            seconds.value = 0
            while (true) {
                delay(ONE_SECOND_MS)
                seconds.value = seconds.value + 1
            }
        }
    }

    // What a tap does: start, or stop and give back the words and the seconds.
    val tap: () -> Unit = {
        if (recording) {
            onStop(scriptWords, seconds.value)
        } else {
            onStart()
        }
    }

    // The words a screen reader hears for the key, and the words under it at rest.
    val tapToTalk: String = stringResource(R.string.mic_tap_to_talk)
    var keyWords: String = tapToTalk
    if (recording) {
        keyWords = stringResource(R.string.mic_listening)
    }

    // The thin rings around the key while it waits (Tell): their colors, line and sizes, and the row's height with
    // them (as high as the biggest ring, and the key's ledge under it).
    val idleRingColor: Color = colorResource(R.color.line)
    val idleOuterRingColor: Color = colorResource(R.color.track)
    val idleRingLine: Dp = dimensionResource(R.dimen.border)
    val ringSizes: List<Dp> = listOf(
        dimensionResource(R.dimen.size_mic_ring_s),
        dimensionResource(R.dimen.size_mic_ring_m),
        dimensionResource(R.dimen.size_mic_ring_l),
    )
    val ledge: Dp = dimensionResource(R.dimen.key_ledge_mic)
    val keyRowHeight: Dp = dimensionResource(R.dimen.size_mic_key)
    val ringRowHeight: Dp = dimensionResource(R.dimen.size_mic_ring_l) + ledge

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // The row the key moves in: as high as the big key. With the idle rings, the row is measured after "Tap to
        // talk" and "Type instead" (a column measures a weighted part last, with the room the others left), and is
        // as high as the rings when that room has them.
        var rowHeight: Modifier = Modifier.height(keyRowHeight)
        if (idleRings) {
            rowHeight = Modifier
                // Measured last, with the room left; it never takes more than it needs.
                .weight(weight = 1f, fill = false)
                // As high as the rings when they fit that room, else as high as the key.
                .ringRoomIfItFits(tall = ringRowHeight, short = keyRowHeight)
        }
        Box(
            modifier = rowHeight
                .fillMaxWidth()
                // The thin rings around the waiting key, only when the row has their room.
                .drawBehind {
                    val ringsFit: Boolean = size.height >= ringRowHeight.toPx()
                    if (idleRings && !recording && ringsFit) {
                        drawIdleRings(this, ringSizes, idleRingColor, idleOuterRingColor, idleRingLine, ledge)
                    }
                },
        ) {
            // An empty box at the key's resting place, the key's size, that carries keyModifier. It is under the key,
            // so every tap reaches the key.
            Spacer(
                modifier = Modifier
                    // In the middle of the row, where the key waits.
                    .align(Alignment.Center)
                    // As wide as the key's face, as high as the row.
                    .size(width = dimensionResource(R.dimen.size_mic), height = dimensionResource(R.dimen.size_mic_key))
                    // What the step puts on the key, for example Gallito's hint mark.
                    .then(keyModifier),
            )
            RecordKey(
                recording = recording,
                description = keyWords,
                onTap = tap,
            )
            // While it listens, on Tell and "Try to say": the heard words beside the small stop key.
            if (recording && wordsBesideKey) {
                HeardWordsBesideStopKey(sentence = scriptWords)
            }
        }
        // "Tap to talk" under the key while it waits (it keeps its room while the key listens, so nothing jumps).
        var labelColor: Color = colorResource(R.color.text)
        if (recording) {
            labelColor = Color.Transparent
        }
        BasicText(text = tapToTalk, style = text.captionBold.copy(color = labelColor))
        // "Type instead", when the step allows it.
        if (onTypeInstead != null) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            Chip(
                words = stringResource(R.string.checkin_type_instead),
                onTap = onTypeInstead,
                icon = R.drawable.ic_keyboard,
            )
        }
    }
}

// The key itself, in its row (a Box): dark and big in the middle while it waits; terracotta, small and at the row's
// right end while it listens ([recording]), with the rings around it. Described as [description]; a tap runs [onTap].
@Composable
private fun BoxScope.RecordKey(
    recording: Boolean,
    description: String,
    onTap: () -> Unit,
) {
    val key: Drawable = rememberDrawable(R.drawable.bg_mic)
    val ledge: Dp = dimensionResource(R.dimen.key_ledge_mic)
    val ringColor: Color = colorResource(R.color.accent_halo)
    val faintRingColor: Color = colorResource(R.color.accent_halo_faint)
    val ringSizes: List<Dp> = listOf(
        dimensionResource(R.dimen.size_mic_ring_s),
        dimensionResource(R.dimen.size_mic_ring_m),
        dimensionResource(R.dimen.size_mic_ring_l),
    )

    // How the key moves: in RECORD_KEY_MS, or at once without animations.
    var keyMove: AnimationSpec<Dp> = tween(
        durationMillis = Motion.RECORD_KEY_MS,
        easing = Motion.emphasizedDecelerate,
    )
    var glideMove: AnimationSpec<Float> = tween(
        durationMillis = Motion.RECORD_KEY_MS,
        easing = Motion.emphasizedDecelerate,
    )
    if (!Motion.animationsOn()) {
        keyMove = snap()
        glideMove = snap()
    }
    // The face's size: big while it waits, small while it listens.
    var faceTarget: Dp = dimensionResource(R.dimen.size_mic)
    // Where it is across the row: the middle (0) while it waits, the right end (1) while it listens.
    var alongTarget: Float = 0f
    if (recording) {
        faceTarget = dimensionResource(R.dimen.size_record_key_small)
        alongTarget = 1f
    }
    val face: State<Dp> = animateDpAsState(targetValue = faceTarget, animationSpec = keyMove, label = "record key")
    val along: State<Float> = animateFloatAsState(targetValue = alongTarget, animationSpec = glideMove, label = "glide")

    // The rings' swell: from SMALLEST_RING to 1 and back, again and again, while the key listens.
    val swelling: InfiniteTransition = rememberInfiniteTransition(label = "rings")
    val swell: State<Float> = swelling.animateFloat(
        initialValue = SMALLEST_RING,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = Motion.RING_SWELL_MS / 2, easing = Motion.standard),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "swell",
    )
    var ringScale: Float = 1f
    if (Motion.animationsOn()) {
        ringScale = swell.value
    }

    Box(
        modifier = Modifier
            // Across the row: 0 is the middle, 1 the right end.
            .align(BiasAlignment(horizontalBias = along.value, verticalBias = 0f))
            // The face and its ledge.
            .size(width = face.value, height = face.value + ledge)
            // The rings behind the key while it listens, around the face's middle.
            .drawBehind {
                if (recording) {
                    drawRings(this, ringSizes, ringScale, ringColor, faintRingColor, face.value.toPx() / 2f)
                }
            }
            .drawableBehind(drawable = key, activated = recording)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onTap,
            )
            .semantics { contentDescription = description }
            // The icon sits on the face, above the ledge.
            .padding(bottom = ledge),
        contentAlignment = Alignment.Center,
    ) {
        // A white microphone while it waits; while it listens, a sound wave (the old app's stop key).
        var iconColor: Color = colorResource(R.color.on_ink)
        var iconId: Int = R.drawable.ic_mic_filled
        if (recording) {
            iconColor = colorResource(R.color.on_accent)
            iconId = R.drawable.ic_graphic_eq
        }
        Icon(id = iconId, color = iconColor)
    }
}

// Draws the three thin rings of the waiting key in [scope] (the key's row), around the key's face: the middle of the
// row, moved up by half the key's [ledge] (the key stands on its ledge in the row's middle). Each ring of [sizes] is
// its diameter; a line of [line], the inner ring in [color] and the two outer ones in [outerColor]. They stand still.
private fun drawIdleRings(
    scope: DrawScope,
    sizes: List<Dp>,
    color: Color,
    outerColor: Color,
    line: Dp,
    ledge: Dp,
) {
    val pixelsPerDp: Float = scope.density
    val middle: Offset = Offset(x = scope.size.width / 2f, y = scope.size.height / 2f - ledge.value * pixelsPerDp / 2f)
    val stroke: Stroke = Stroke(width = line.value * pixelsPerDp)
    for (index in sizes.indices) {
        val radius: Float = sizes[index].value * pixelsPerDp / 2f
        var ringColor: Color = outerColor
        if (index == 0) {
            ringColor = color
        }
        scope.drawCircle(color = ringColor, radius = radius, center = middle, style = stroke)
    }
}

// Gives back the modifier that makes the key's row [tall] when the room it is given has that much, else [short]
// (the old app's rings fold away with their room when the card has no room for them).
private fun Modifier.ringRoomIfItFits(tall: Dp, short: Dp): Modifier {
    return this.layout({ measurable: Measurable, constraints: Constraints ->
        ringRoomLayout(this, measurable, constraints, tall.roundToPx(), short.roundToPx())
    })
}

// Measures the row ([measurable]) at [tall] pixels when that fits the room of [constraints], else at [short] pixels.
private fun ringRoomLayout(
    scope: MeasureScope,
    measurable: Measurable,
    constraints: Constraints,
    tall: Int,
    short: Int,
): MeasureResult {
    var height: Int = short
    if (tall <= constraints.maxHeight) {
        height = tall
    }
    val placeable: Placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    return scope.layout(placeable.width, placeable.height) {
        placeable.place(0, 0)
    }
}

// Draws the three rings in [scope] around the point [faceRadius] from the box's top, in its middle: each ring of
// [sizes] (its diameter) times [scale], the inner ones in [color] and the outer one in [faintColor].
private fun drawRings(
    scope: DrawScope,
    sizes: List<Dp>,
    scale: Float,
    color: Color,
    faintColor: Color,
    faceRadius: Float,
) {
    val middle: Offset = Offset(x = scope.size.width / 2f, y = faceRadius)
    // From the biggest ring to the smallest, so the smaller ones are drawn over the bigger ones.
    for (index in sizes.indices.reversed()) {
        val radius: Float = sizes[index].value * scope.density * scale / 2f
        var ringColor: Color = color
        if (index == sizes.size - 1) {
            ringColor = faintColor
        }
        scope.drawCircle(color = ringColor, radius = radius, center = middle)
    }
}
