package com.localingo.model.app.rig

// WormShape.kt
//
// What this file does: it gives the shape of the worm snack's inchworm at one moment: where each of its seven round
// segments is, head first. The worm faces left; (0, 0) is on the ground under the middle of its body; one unit is a
// dp at the size of the design reference (the drawing scales it with Gallito). It inches like the team
// chose: the head holds while the tail comes up behind it into an arch, then the head reaches forward. It
// can also stand still and breathe, lift its head and look around, and peek: stand straight up on its tail behind the
// card, then bend down onto the card's edge.
//
// How it fits: Worm.kt says what the worm does (its mode, how far it has gone, how far it has risen and bent);
// WormDrawing (app) asks this file for the segments and draws them. Plain Kotlin, no Android.

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** What the worm is doing, for its shape. */
enum class WormMode {
    /** Lying on the edge, breathing. */
    STILL,

    /** Inching along. */
    CRAWL,

    /** Inching along fast (it was tapped). */
    DASH,

    /** Lying on the edge with its head lifted, looking around. */
    LOOK,
}

/** The segments' places at one moment: [xs] and [ys] in worm units, head first (index 0 is the head). */
class WormPose(val xs: DoubleArray, val ys: DoubleArray)

/** The inchworm's shape. */
object WormShape {

    /** The segments' radii, head first, in worm units. */
    val RADII: DoubleArray = doubleArrayOf(4.6, 4.0, 4.0, 4.0, 4.0, 3.8, 3.5)

    /** The distance between two segments' middles, lying straight. */
    const val GAP: Double = 4.4

    // How far one inching step takes it, as a part of its length.
    private const val STRIDE: Double = 0.48

    // How far the head lifts when it looks around, and the next segment with it.
    private const val LOOK_HEAD: Double = 7.0
    private const val LOOK_NECK: Double = 3.0

    // How far below the edge it starts when it peeks (a part of its length plus this many units).
    private const val PEEK_DEPTH: Double = 14.0

    /** The worm's length from the head's middle to the tail's middle, lying straight. */
    val LENGTH: Double = GAP * (RADII.size - 1)

    /**
     * The shape in [mode] at [seconds] since the worm appeared, [travel] worm units after it began to move (which sets
     * the inching steps), [rise] (0 to 1: how far it has come up from behind the card) and [lay] (0: standing straight
     * up on its tail, 1: lying on the edge). Gives the segments' places.
     */
    fun pose(mode: WormMode, seconds: Double, travel: Double, rise: Double, lay: Double): WormPose {
        val count = RADII.size
        val xs = DoubleArray(count)
        val ys = DoubleArray(count)
        // Lying on the edge: the head and the tail on the ground, the middle arched by an inching step.
        var headAhead = 0.0
        var tailAhead = 0.0
        val moving = mode == WormMode.CRAWL || mode == WormMode.DASH
        if (moving) {
            // Measured against a point that moves steadily by [travel]: the tail catches up first (the head holds), then
            // the head reaches forward (the tail holds).
            val stride = LENGTH * STRIDE
            val steps = travel / stride
            val progress = steps - floor(steps)
            var headMove = 0.0
            var tailMove = stride
            if (progress < 0.5) {
                tailMove = stride * easeInOut(progress / 0.5)
            } else {
                headMove = stride * easeInOut((progress - 0.5) / 0.5)
            }
            headAhead = headMove - progress * stride
            tailAhead = tailMove - progress * stride
        }
        val headX = -LENGTH / 2.0 - headAhead
        val tailX = LENGTH / 2.0 - tailAhead
        val chord = tailX - headX
        // The arch: the body keeps its length, so a shorter chord bends it up.
        val arch = 0.5 * sqrt(max(0.0, LENGTH * LENGTH - chord * chord))
        for (index in 0 until count) {
            val along = index.toDouble() / (count - 1)
            xs[index] = headX + along * chord
            ys[index] = -RADII[index] - arch * sin(PI * along)
        }
        // Still or looking: a slow breath runs along the body. Looking: the head lifts and looks around.
        if (mode == WormMode.STILL || mode == WormMode.LOOK) {
            for (index in 0 until count) {
                ys[index] = ys[index] - 0.5 * max(0.0, sin(seconds * 2.2 - index * 0.5))
            }
        }
        if (mode == WormMode.LOOK) {
            ys[0] = ys[0] - LOOK_HEAD
            xs[0] = xs[0] + 2.0 + 1.4 * sin(seconds * 3.1)
            ys[1] = ys[1] - LOOK_NECK
            xs[1] = xs[1] + 0.8
        }
        // Peeking: standing straight up on its tail, risen by [rise], then bending down to the left onto the edge.
        if (lay < 1.0) {
            val baseX = LENGTH / 2.0
            val tailRadius = RADII[count - 1]
            val bend = easeInOut(lay)
            val angle = PI / 2.0 * (1.0 - bend)
            val sink = (1.0 - rise) * (LENGTH + PEEK_DEPTH)
            for (index in 0 until count) {
                val along = (count - 1 - index) * GAP
                val sway = 1.2 * sin(seconds * 4.0) * (along / LENGTH) * (1.0 - bend)
                val turnedX = baseX - cos(angle) * along + sway
                val turnedY = -tailRadius - sin(angle) * along + sink
                val flatX = baseX - along
                val flatY = -tailRadius
                xs[index] = turnedX + (xs[index] - flatX) * bend
                ys[index] = turnedY + (ys[index] - flatY) * bend
            }
        }
        return WormPose(xs, ys)
    }

    /** Slow at both ends (cubic), for 0 to 1. */
    fun easeInOut(progress: Double): Double {
        if (progress < 0.5) {
            return 4.0 * progress * progress * progress
        }
        val inverse = -2.0 * progress + 2.0
        return 1.0 - inverse * inverse * inverse / 2.0
    }
}
