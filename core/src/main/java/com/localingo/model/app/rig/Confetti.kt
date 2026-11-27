package com.localingo.model.app.rig

// Confetti.kt
//
// What this file does: it keeps the handful of confetti Gallito throws for a milestone. At the toss's release the pieces fly up from his two wing tips, spread out, turn
// slowly and flutter down; each one lands on the top edge of his card, rests a moment and fades. It is a small particle
// system, like the feathers: a list of pieces, each moved a little at every frame. The pieces stay in the sky above the
// card and stop on its edge, so they never cover the card's words. A piece turns over at most about once a second, so
// nothing flashes.
//
// How it fits: the app's ConfettiMove makes one Confetti for a toss, throws it at the release frame, steps it at every
// frame and draws its pieces (in the colors of gallito_react_colors.xml). The numbers are the design reference's.
// Plain Kotlin, no Android.

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** How many pieces fly from each wing tip. */
const val CONFETTI_PER_WING: Int = 8

// How fast a piece flies up at the throw, in dp per second: at least this, and up to this much more.
private const val THROW_SPEED_DP: Double = 250.0
private const val THROW_SPEED_MORE_DP: Double = 170.0

// How fast a piece flies outward at the throw (away from his middle), in dp per second: at least this, up to this much
// more, and a random push either way.
private const val SPREAD_DP: Double = 30.0
private const val SPREAD_MORE_DP: Double = 120.0
private const val SPREAD_JITTER_DP: Double = 30.0

// The pull down, in dp per second each second; how much sideways speed is lost each second.
private const val GRAVITY_DP: Double = 900.0
private const val DRAG: Double = 1.6

// A piece of paper flutters: it never falls faster than this, in dp per second, and comes back to it this fast.
private const val FLUTTER_SPEED_DP: Double = 120.0
private const val FLUTTER_BRAKE: Double = 4.0

// How fast a piece turns in the screen's plane, at most, in degrees per second; how fast it turns over (its flip), in
// turns per second, at least and at most (under 1.5: no flashing).
private const val SPIN_MOST: Double = 270.0
private const val FLIP_LEAST: Double = 0.6
private const val FLIP_MOST: Double = 1.3

// After landing: how long it rests and how long it takes to fade, in seconds.
private const val REST_SECONDS: Double = 0.5
private const val FADE_SECONDS: Double = 0.4

// A piece that has not landed by then fades where it is, in seconds.
private const val LONGEST_FALL_SECONDS: Double = 2.4

// The longest step a frame may take, in seconds: after a pause the pieces go on, they do not jump.
private const val LONGEST_STEP_SECONDS: Double = 0.05

/** The shape of a piece: a tall strip, a short wide strip, or a dot. */
enum class ConfettiShape {
    STRIP,
    WIDE,
    DOT,
}

/**
 * One piece of confetti, in the layer's pixels: its [shape], its [color] (an index into the layer's confetti colors),
 * its place ([x], [y]), its turn in the screen's plane ([angle], degrees), how far it has turned over ([flip], turns:
 * its height is drawn times the cosine of it), how long it has flown ([age], seconds), and after landing how long it
 * has rested ([landedFor], seconds; negative while it flies).
 */
class ConfettiPiece(
    val shape: ConfettiShape,
    val color: Int,
    var x: Double,
    var y: Double,
    var speedX: Double,
    var speedY: Double,
    var angle: Double,
    val spin: Double,
    var flip: Double,
    val flipRate: Double,
) {
    var age: Double = 0.0
    var landedFor: Double = -1.0

    /** How much of the piece is drawn, 0 to 1: it fades after its rest. */
    val opacity: Double
        get() {
            if (landedFor < 0.0) {
                if (age > LONGEST_FALL_SECONDS) {
                    return max(0.0, 1.0 - (age - LONGEST_FALL_SECONDS) / FADE_SECONDS)
                }
                return 1.0
            }
            if (landedFor < REST_SECONDS) {
                return 1.0
            }
            return max(0.0, 1.0 - (landedFor - REST_SECONDS) / FADE_SECONDS)
        }

    /** How tall the piece is drawn, against its own height: it turns over as it falls, and lies flat once it lands. */
    val height: Double
        get() {
            if (landedFor >= 0.0) {
                return 1.0
            }
            return max(0.25, abs(cos(flip * 2.0 * Math.PI)))
        }
}

/**
 * The confetti of one toss, in the layer's pixels. [dp] is how many of the layer's pixels a dp is; the pieces land on
 * the edge from [edgeLeft] to [edgeRight] at [edgeY] (his card's top edge) and stay between its two ends; [colors] is
 * how many colors the layer has for them; [random] draws their speeds (a test gives a seeded one).
 */
class Confetti(
    private val dp: Double,
    private val edgeLeft: Double,
    private val edgeRight: Double,
    private val edgeY: Double,
    private val colors: Int,
    private val random: Random = Random.Default,
) {
    /** The pieces in the air or on the edge (the layer draws them). */
    val pieces: MutableList<ConfettiPiece> = ArrayList()

    /** True while a piece is still drawn. */
    val showing: Boolean
        get() {
            return pieces.isNotEmpty()
        }

    /**
     * Throws a handful from each of his wing tips: from ([leftX], [leftY]) they spread to the screen's left, from
     * ([rightX], [rightY]) to its right.
     */
    fun throwFrom(leftX: Double, leftY: Double, rightX: Double, rightY: Double) {
        var count = 0
        for (side in listOf(-1.0, 1.0)) {
            var x = rightX
            var y = rightY
            if (side < 0.0) {
                x = leftX
                y = leftY
            }
            for (index in 0 until CONFETTI_PER_WING) {
                // The three shapes and the colors take turns, so every handful has them all.
                val shape = ConfettiShape.entries[count % ConfettiShape.entries.size]
                val color = count % max(1, colors)
                val outward = side * (SPREAD_DP + random.nextDouble() * SPREAD_MORE_DP) * dp
                val jitter = (random.nextDouble() - 0.5) * 2.0 * SPREAD_JITTER_DP * dp
                val upward = -(THROW_SPEED_DP + random.nextDouble() * THROW_SPEED_MORE_DP) * dp
                val spin = (random.nextDouble() - 0.5) * 2.0 * SPIN_MOST
                val flipRate = FLIP_LEAST + random.nextDouble() * (FLIP_MOST - FLIP_LEAST)
                pieces.add(ConfettiPiece(shape, color, x, y, outward + jitter, upward, random.nextDouble() * 360.0,
                    spin, random.nextDouble(), flipRate))
                count = count + 1
            }
        }
    }

    /** Moves every piece on by [seconds]: it flies, flutters down, lands on the edge, rests and fades. */
    fun step(seconds: Double) {
        val dt = min(seconds, LONGEST_STEP_SECONDS)
        if (dt <= 0.0) {
            return
        }
        val kept = ArrayList<ConfettiPiece>()
        for (piece in pieces) {
            piece.age = piece.age + dt
            if (piece.landedFor >= 0.0) {
                piece.landedFor = piece.landedFor + dt
            } else {
                fly(piece, dt)
            }
            if (piece.opacity > 0.0) {
                kept.add(piece)
            }
        }
        pieces.clear()
        pieces.addAll(kept)
    }

    /** Takes every piece away at once (a screen change, "Remove animations"). */
    fun clear() {
        pieces.clear()
    }

    // One step of a piece in the air: the pull down, the air that slows a light piece of paper, the turns; it lands
    // when it comes down onto the edge.
    private fun fly(piece: ConfettiPiece, dt: Double) {
        piece.speedY = piece.speedY + GRAVITY_DP * dp * dt
        piece.speedX = piece.speedX * (1.0 - DRAG * dt)
        val flutter = FLUTTER_SPEED_DP * dp
        if (piece.speedY > flutter) {
            piece.speedY = piece.speedY - (piece.speedY - flutter) * FLUTTER_BRAKE * dt
        }
        // It stays above the card: between the edge's two ends.
        piece.x = min(edgeRight, max(edgeLeft, piece.x + piece.speedX * dt))
        piece.y = piece.y + piece.speedY * dt
        piece.angle = piece.angle + piece.spin * dt
        piece.flip = piece.flip + piece.flipRate * dt
        if (piece.speedY > 0.0 && piece.y >= edgeY) {
            // On the edge it lies flat, just above the line.
            piece.y = edgeY - 1.5 * dp
            piece.landedFor = 0.0
        }
    }
}
