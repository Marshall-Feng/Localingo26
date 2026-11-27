package com.localingo.model.app.rig

// Worm.kt
//
// What this file does: it is the worm of the worm snack while it is out: where it is on the card's top edge and what
// it is busy with. It peeks up from behind the card (it rises standing on its tail, waits, then bends down onto the
// edge), inches to a place and looks around there, jumps and dashes away when the learner taps it, slides back down
// behind the card when the moment ends early, or is gone once Gallito has eaten it. Every place is in the layer's
// pixels; sizes and speeds are in worm units (WormShape.kt), turned into pixels with [unitPx].
//
// How it fits: BugMove (app) makes one when the worm snack starts, tells it where to go and calls update at every
// frame; WormDrawing (app) draws it from its fields with WormShape. Plain Kotlin, no Android.

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

// The peek, in milliseconds: rising, waiting standing up, bending down onto the edge, settling.
private const val RISE_MS: Long = 650L
private const val STAND_MS: Long = 550L
private const val BEND_MS: Long = 480L
private const val SETTLE_MS: Long = 200L

/** How long the peek takes, in milliseconds, before the worm can move. */
const val WORM_PEEK_MS: Long = RISE_MS + STAND_MS + BEND_MS + SETTLE_MS

// The jump of surprise when it is tapped: how long, and how high (worm units).
private const val JUMP_MS: Long = 160L
private const val JUMP_HEIGHT: Double = 6.0

// How long it takes to slide back down behind the card.
private const val SINK_MS: Long = 400L

/** How fast the worm inches, and how fast it dashes away when tapped, in worm units a second. */
const val WORM_CRAWL_SPEED: Double = 24.0
const val WORM_DASH_SPEED: Double = 150.0

// How high the middle of its body is over the ground, in worm units (for the beak and the touch).
private const val MIDDLE_HEIGHT: Double = 5.0

/** What the worm is busy with. */
enum class WormStep {
    /** Coming up from behind the card and lying down on its edge. */
    PEEK,

    /** Inching (or dashing) to a place. */
    MOVE,

    /** Lying where it got to, looking around. */
    LOOK,

    /** The jump of surprise before a dash. */
    JUMP,

    /** Sliding back down behind the card. */
    SINK,

    /** Eaten, or back behind the card: nothing to draw. */
    GONE,
}

/**
 * The worm: it appears at [startX] on the card's top edge [groundY] (layer pixels) at [start] (milliseconds), with
 * [unitPx] pixels to a worm unit, its head toward the left when [headLeft].
 */
class Worm(startX: Double, val groundY: Double, val unitPx: Double, headLeft: Boolean, private val start: Long) {

    /** Where the ground point under the middle of its body is, across the layer (pixels). */
    var x: Double = startX
        private set

    /** True when its head points to the left (its shape is drawn mirrored when false). */
    var headLeft: Boolean = headLeft
        private set

    /** What it is busy with now. */
    var step: WormStep = WormStep.PEEK
        private set

    /** The shape's mode now (still, crawling, dashing or looking). */
    var mode: WormMode = WormMode.STILL
        private set

    /** How far it has come up from behind the card (0 to 1) and how far it has bent down onto the edge (0 to 1). */
    var rise: Double = 0.0
        private set
    var lay: Double = 0.0
        private set

    /** How far it has inched since it began to move, in worm units (sets its inching steps). */
    var travel: Double = 0.0
        private set

    /** How high its jump of surprise lifts it now (pixels) and how far it has slid back down (0 to 1). */
    var lift: Double = 0.0
        private set
    var sunk: Double = 0.0
        private set

    // The step that runs: when it started, and for a move where from, where to, how fast (units a second), and the
    // travel when it began.
    private var stepStart: Long = start
    private var moveFrom: Double = startX
    private var moveTo: Double = startX
    private var moveSpeed: Double = WORM_CRAWL_SPEED
    private var travelBefore: Double = 0.0

    // A dash waiting for the jump of surprise to end: where to, or null.
    private var dashAfterJump: Double? = null

    /** True once the peek is over (it lies on the edge and can move). */
    val ready: Boolean
        get() {
            return step != WormStep.PEEK && step != WormStep.GONE
        }

    /** True when it lies still where it was going (looking around). */
    val arrived: Boolean
        get() {
            return step == WormStep.LOOK
        }

    /** True when there is nothing left to draw. */
    val gone: Boolean
        get() {
            return step == WormStep.GONE
        }

    /** The seconds since it appeared, for its breathing and looking around. */
    fun secondsAt(now: Long): Double {
        return (now - start) / 1000.0
    }

    /** The middle of its body, across (x) and down (y) the layer, in pixels. */
    fun middleX(): Double {
        return x
    }

    fun middleY(): Double {
        return groundY - MIDDLE_HEIGHT * unitPx - lift
    }

    /** Inches to [targetX] (layer pixels) from [now], when it is ready; its head turns that way. */
    fun crawlTo(targetX: Double, now: Long) {
        beginMove(targetX, now, WORM_CRAWL_SPEED, WormMode.CRAWL)
    }

    /** The learner tapped it at [now]: it jumps, turns toward [targetX] and dashes there. */
    fun dashTo(targetX: Double, now: Long) {
        if (step == WormStep.PEEK || step == WormStep.GONE || step == WormStep.SINK) {
            return
        }
        update(now)
        headLeft = targetX < x
        dashAfterJump = targetX
        step = WormStep.JUMP
        stepStart = now
    }

    /** The moment ended early at [now]: it slides back down behind the card. */
    fun sink(now: Long) {
        if (step == WormStep.GONE || step == WormStep.SINK) {
            return
        }
        update(now)
        step = WormStep.SINK
        mode = WormMode.LOOK
        stepStart = now
    }

    /** Gallito ate it: nothing more to draw. */
    fun eaten() {
        step = WormStep.GONE
    }

    /** Moves it on to [now] (milliseconds). */
    fun update(now: Long) {
        val elapsed = now - stepStart
        if (step == WormStep.PEEK) {
            // Up from behind the card, a wait standing up, then down onto the edge.
            rise = easeOut(fraction(elapsed, RISE_MS))
            lay = fraction(elapsed - RISE_MS - STAND_MS, BEND_MS)
            if (elapsed >= WORM_PEEK_MS) {
                rise = 1.0
                lay = 1.0
                step = WormStep.LOOK
                mode = WormMode.STILL
            }
            return
        }
        if (step == WormStep.MOVE) {
            // At a steady speed from where it started to where it goes; the distance sets its inching steps.
            val distance = abs(moveTo - moveFrom)
            val duration = distance / (moveSpeed * unitPx) * 1000.0
            var progress = 1.0
            if (duration > 0.0) {
                progress = min(1.0, elapsed / duration)
            }
            x = moveFrom + (moveTo - moveFrom) * progress
            travel = travelBefore + distance * progress / unitPx
            if (progress >= 1.0) {
                step = WormStep.LOOK
                mode = WormMode.LOOK
            }
            return
        }
        if (step == WormStep.JUMP) {
            // A little hop of surprise, then the dash.
            val progress = fraction(elapsed, JUMP_MS)
            lift = sin(PI * progress) * JUMP_HEIGHT * unitPx
            if (progress >= 1.0) {
                lift = 0.0
                val target = dashAfterJump
                dashAfterJump = null
                if (target != null) {
                    beginMove(target, stepStart + JUMP_MS, WORM_DASH_SPEED, WormMode.DASH)
                    update(now)
                }
            }
            return
        }
        if (step == WormStep.SINK) {
            sunk = easeOut(fraction(elapsed, SINK_MS))
            if (elapsed >= SINK_MS) {
                step = WormStep.GONE
            }
        }
    }

    // Starts a move to [targetX] at [now] with [speed] (units a second) in [moveMode]; its head turns that way.
    private fun beginMove(targetX: Double, now: Long, speed: Double, moveMode: WormMode) {
        if (step == WormStep.PEEK || step == WormStep.GONE || step == WormStep.SINK) {
            return
        }
        headLeft = targetX < x
        moveFrom = x
        moveTo = targetX
        moveSpeed = speed
        travelBefore = travel
        mode = moveMode
        step = WormStep.MOVE
        stepStart = now
    }

    // How far [elapsed] milliseconds are into [length], from 0 to 1.
    private fun fraction(elapsed: Long, length: Long): Double {
        if (elapsed <= 0L) {
            return 0.0
        }
        if (elapsed >= length) {
            return 1.0
        }
        return elapsed.toDouble() / length
    }

    // Slow at the end (cubic), for 0 to 1.
    private fun easeOut(progress: Double): Double {
        val inverse = 1.0 - progress
        return 1.0 - inverse * inverse * inverse
    }
}
