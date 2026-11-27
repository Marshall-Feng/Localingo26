package com.localingo.model.app.rig

// Feathers.kt
//
// What this file does: it keeps the few feathers that fall from Gallito. A feather pops out of him, floats down with a gentle sway (tilting as it swings, as a real feather
// does), lands on the top edge of his card, lies down, rests a moment and fades away. Never more than three are on the
// screen at once. It is a small particle system: a list of feathers, each moved a little at every frame.
//
// How it fits: the app's StageGallito owns one Feathers for the stage. It drops feathers when an idle move's frame
// says so (a flight's takeoff, a fast turn, a surprise; a play's landing), steps them at every frame and clears them
// with "Remove animations"; GallitoLayer draws them after Gallito (FeatherPainter). The numbers are the design reference's
//. Plain Kotlin, no Android.

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Never more than this many feathers on the screen. */
const val FEATHERS_AT_MOST: Int = 3

/** How long a feather is drawn, from its tip to its quill, in dp. */
const val FEATHER_LENGTH_DP: Double = 26.0

// How fast a feather pops upward out of him, in dp per second.
private const val POP_SPEED_DP: Double = 70.0

// How quickly it turns from popping up to falling, in dp per second, each second.
private const val GRAVITY_DP: Double = 240.0

// How fast it sinks once it floats, in dp per second (a feather never falls faster).
private const val FLOAT_SPEED_DP: Double = 40.0

// How far it swings to each side of its path, in dp; how long one full swing takes, in seconds; how far it tilts at
// the ends of a swing, in degrees.
private const val SWAY_WIDTH_DP: Double = 15.0
private const val SWAY_SECONDS: Double = 1.4
private const val SWAY_TILT: Double = 30.0

// How quickly a sideways push dies away: the part of it lost each second.
private const val DRAG: Double = 2.0

// How much of his speed a feather starts with.
private const val PUSH_SHARE: Double = 0.25

// After landing: how long it takes to lie down, to rest, and to fade, in seconds.
private const val LIE_SECONDS: Double = 0.25
private const val REST_SECONDS: Double = 0.8
private const val FADE_SECONDS: Double = 0.6

// A feather that has not landed by then fades where it is, in seconds.
private const val LONGEST_FALL_SECONDS: Double = 3.2

// The longest step a frame may take, in seconds: after a pause the feathers go on, they do not jump.
private const val LONGEST_STEP_SECONDS: Double = 0.05

/** Which of the designers' two loose feathers a feather is: the wing's blue or the tail's light blue. */
enum class FeatherKind {
    WING,
    TAIL,
}

/** Where a feather is in its short life. */
enum class FeatherState {
    FALLING,
    RESTING,
    FADING,
}

/**
 * One feather. Its place is in the layer's pixels: [x] is the middle of its path (the swing goes to each side of it)
 * and [y] its height; it lands on the edge from [edgeLeft] to [edgeRight] at [edgeY] (no edge when [hasEdge] is false).
 */
class Feather(
    val kind: FeatherKind,
    var x: Double,
    var y: Double,
    var sideSpeed: Double,
    var fallSpeed: Double,
    var swayPlace: Double,
    val hasEdge: Boolean,
    val edgeLeft: Double,
    val edgeRight: Double,
    val edgeY: Double,
    val lyingTilt: Double,
) {
    var state: FeatherState = FeatherState.FALLING
    var timeInState: Double = 0.0

    /** Its tilt now, in degrees clockwise (0 upright). */
    var tilt: Double = 0.0

    /** Its opacity now, from 1 (whole) to 0 (gone). */
    var opacity: Double = 1.0

    // Its tilt when it landed (it lies down from there).
    var landTilt: Double = 0.0
}

/**
 * The stage's falling feathers. [dp] is how many of the layer's pixels a dp is; [random] spreads the feathers (a test
 * gives a seeded one).
 */
class Feathers(private val dp: Double, private val random: Random = Random.Default) {

    // The feathers on the screen now.
    private val alive: MutableList<Feather> = ArrayList()

    /** The feathers on the screen now, for drawing: where each one is shown is shownX, y, tilt and opacity. */
    val shown: List<Feather>
        get() {
            return alive
        }

    /**
     * Drops [count] feathers from his body at ([x], [y]), the layer's pixels. [pushX] and [pushY] are how he was
     * moving (pixels per second): a feather starts with a little of his speed. They land on his card's top edge, from
     * [edgeLeft] to [edgeRight] at [edgeY]. A feather that would be the fourth on the screen is not dropped.
     */
    fun drop(x: Double, y: Double, count: Int, pushX: Double, edgeLeft: Double, edgeRight: Double, edgeY: Double) {
        for (number in 0 until count) {
            if (alive.size >= FEATHERS_AT_MOST) {
                return
            }
            alive.add(newFeather(x, y, number, pushX, edgeLeft, edgeRight, edgeY))
        }
    }

    // One new feather. The feathers of one drop spread apart: each starts a little to one side, with its own push and
    // its own place in the swing. Two in three are the wing's blue (the designers drew two of those to one light one).
    private fun newFeather(
        x: Double,
        y: Double,
        number: Int,
        pushX: Double,
        edgeLeft: Double,
        edgeRight: Double,
        edgeY: Double,
    ): Feather {
        var side = 1.0
        if (number % 2 == 0) {
            side = -1.0
        }
        var kind = FeatherKind.WING
        if (random.nextInt(3) == 0) {
            kind = FeatherKind.TAIL
        }
        val startX = x + side * (6.0 + number * 4.0) * dp
        val sideSpeed = pushX * PUSH_SHARE + side * (20.0 + random.nextDouble() * 20.0) * dp
        val fallSpeed = -POP_SPEED_DP * dp * (0.7 + random.nextDouble() * 0.5)
        val lying = side * (78.0 + random.nextDouble() * 10.0)
        return Feather(
            kind, startX, y, sideSpeed, fallSpeed, random.nextDouble() * 2.0 * PI,
            true, edgeLeft, edgeRight, edgeY, lying,
        )
    }

    /** Moves every feather on by [seconds] (the time since the last frame); faded feathers are taken away. */
    fun step(seconds: Double) {
        val time = min(seconds, LONGEST_STEP_SECONDS)
        if (time <= 0.0) {
            return
        }
        val gone: MutableList<Feather> = ArrayList()
        for (feather in alive) {
            feather.timeInState = feather.timeInState + time
            if (feather.state == FeatherState.FALLING) {
                fall(feather, time)
            } else if (feather.state == FeatherState.RESTING) {
                rest(feather)
            } else {
                fade(feather)
            }
            if (feather.opacity <= 0.0) {
                gone.add(feather)
            }
        }
        alive.removeAll(gone)
    }

    /** Where [feather] is drawn across: the middle of its path and its swing to the side (none once it has landed). */
    fun shownX(feather: Feather): Double {
        if (feather.state != FeatherState.FALLING) {
            return feather.x
        }
        return feather.x + SWAY_WIDTH_DP * dp * sin(feather.swayPlace)
    }

    /** Takes every feather away at once ("Remove animations" came on). */
    fun clear() {
        alive.clear()
    }

    // A falling feather: it slows its pop, sinks at its float speed, drifts and sways; it lands when it reaches the
    // card's top edge, or fades in the air when it has fallen too long.
    private fun fall(feather: Feather, time: Double) {
        // Gravity, until it sinks at its float speed.
        val before = feather.y + halfHeight() * 0.5
        feather.fallSpeed = min(FLOAT_SPEED_DP * dp, feather.fallSpeed + GRAVITY_DP * dp * time)
        feather.y = feather.y + feather.fallSpeed * time

        // The sideways push dies away in the air.
        feather.sideSpeed = feather.sideSpeed * max(0.0, 1.0 - DRAG * time)
        feather.x = feather.x + feather.sideSpeed * time

        // The swing: left and right around its path, tilting with the swing.
        feather.swayPlace = feather.swayPlace + (2.0 * PI / SWAY_SECONDS) * time
        feather.tilt = SWAY_TILT * cos(feather.swayPlace)

        // It lands when its lowest point crosses the edge on the way down, over the card (its round corners left out).
        val swungX = shownX(feather)
        val lowest = feather.y + halfHeight() * 0.5
        val overCard = feather.hasEdge && swungX > feather.edgeLeft + 8.0 * dp && swungX < feather.edgeRight - 8.0 * dp
        if (overCard && feather.fallSpeed > 0.0 && before < feather.edgeY && lowest >= feather.edgeY) {
            feather.x = swungX
            feather.landTilt = feather.tilt
            feather.state = FeatherState.RESTING
            feather.timeInState = 0.0
            return
        }
        if (feather.timeInState > LONGEST_FALL_SECONDS) {
            feather.x = swungX
            feather.state = FeatherState.FADING
            feather.timeInState = 0.0
        }
    }

    // A landed feather lies down on the edge (its middle sinks to just above it), then rests.
    private fun rest(feather: Feather) {
        val lying = min(1.0, feather.timeInState / LIE_SECONDS)
        feather.tilt = feather.landTilt + (feather.lyingTilt - feather.landTilt) * lying
        // Lying down, it is about a third as tall as standing: its middle sits that far above the edge.
        feather.y = feather.edgeY - halfHeight() * 0.35
        if (feather.timeInState > REST_SECONDS) {
            feather.state = FeatherState.FADING
            feather.timeInState = 0.0
        }
    }

    // A fading feather: its opacity goes from 1 to 0.
    private fun fade(feather: Feather) {
        feather.opacity = max(0.0, 1.0 - feather.timeInState / FADE_SECONDS)
    }

    // Half a feather's length, in the layer's pixels.
    private fun halfHeight(): Double {
        return FEATHER_LENGTH_DP * dp / 2.0
    }
}
