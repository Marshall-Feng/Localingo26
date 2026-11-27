package com.localingo.model.app.rig

// DizzyStarCircle.kt
//
// What this file does: it places the three little stars that circle over Gallito's head while he is dizzy (after the
// tail chase, and after the three-tap spin of the tap reactions). They go round an oval about once a second, a third
// of the way apart, a little bigger at the front of the oval than at the back, each slowly turning. Nothing flashes:
// they only move.
//
// How it fits: the app's DizzyStars draws a star at each place it gives; the middle of the oval comes from the critter
// paths (CritterPaths, the clip "dizzy"), which ride his comb. Plain Kotlin, no Android.

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** How many stars circle over his head. */
const val DIZZY_STAR_COUNT: Int = 3

/** A star's outer and inner radius, in canvas pixels of his full-body clips (a five-pointed star). */
const val DIZZY_STAR_OUTER: Double = 24.0
const val DIZZY_STAR_INNER: Double = 10.5

// The oval they circle on: its half width and half height, and how far its middle sits above the given middle, in
// canvas pixels.
private const val OVAL_HALF_WIDTH: Double = 115.0
private const val OVAL_HALF_HEIGHT: Double = 28.0
private const val OVAL_RAISE: Double = 16.0

// Frames (60 a second) for one turn round the oval, and how fast each star turns, in degrees a frame.
private const val FRAMES_PER_TURN: Double = 60.0
private const val SPIN_PER_FRAME: Double = 4.0

/** Where one dizzy star is: ([x], [y]) in canvas pixels, its [scale] (1 is its size) and its [spin] in degrees. */
class DizzyStar(val x: Double, val y: Double, val scale: Double, val spin: Double)

/**
 * The dizzy stars at frame [frame] of the clip "dizzy", circling over the point ([middleX], [middleY]) in canvas
 * pixels (above his head). Gives DIZZY_STAR_COUNT stars, the back ones first, so the front ones are drawn over them.
 */
fun dizzyStars(middleX: Double, middleY: Double, frame: Double): List<DizzyStar> {
    val stars = ArrayList<DizzyStar>()
    for (index in 0 until DIZZY_STAR_COUNT) {
        // Each star's place round the oval: below 0 its sine is at the back, above 0 at the front.
        val angle = 2.0 * PI * frame / FRAMES_PER_TURN + index * 2.0 * PI / DIZZY_STAR_COUNT
        val depth = sin(angle)
        val x = middleX + OVAL_HALF_WIDTH * cos(angle)
        val y = middleY - OVAL_RAISE + OVAL_HALF_HEIGHT * depth
        val scale = 0.85 + 0.2 * depth
        val star = DizzyStar(x, y, scale, frame * SPIN_PER_FRAME)
        // Kept in order from the back (smallest) to the front: it goes in before the first one in front of it.
        var place = 0
        while (place < stars.size && stars[place].scale <= star.scale) {
            place = place + 1
        }
        stars.add(place, star)
    }
    return stars
}
