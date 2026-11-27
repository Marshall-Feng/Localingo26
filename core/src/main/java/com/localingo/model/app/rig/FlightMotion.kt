package com.localingo.model.app.rig

// FlightMotion.kt
//
// What this file does: it plays one of Gallito's playful flights (FlightPlan.kt) over time. At any moment it says
// which clip plays and its frame, where his feet are, how big he is, which way he faces and how far he is turned (a
// little with his path, all the way round in the loop), which face he makes, whether Today's bubble is faded, and how
// many feathers fall from him now. A touch cuts the flight: he goes straight home (after a startled flip when the touch
// hit him). A cancel ends it at once.
//
// How it fits: the app's FlightMove (an idle move of the stage's Gallito) makes a FlightMotion for each flight and
// turns its frames into the layer's MoveFrame. Times are the phone's uptime clock in milliseconds; the clips run at 60
// frames a second. Plain Kotlin, no Android.

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// Frames a second, as the clips are made.
private const val FRAMES_PER_SECOND: Double = 60.0

// How far he tilts with his path at most, in degrees (in the loop he turns all the way round).
private const val MOST_TILT: Double = 24.0

// The speed at which he tilts all the way to MOST_TILT, in his sizes per frame (slower, he tilts less).
private const val FULL_TILT_SPEED: Double = 0.04

// How many frames before and after a moment his speed is measured over.
private const val SPEED_SPAN_FRAMES: Double = 1.5

// He faces the way he moves only when he moves sideways at least this part of his speed (else his leg's way).
private const val SIDEWAYS_SHARE: Double = 0.3

/**
 * One moment of a flight: the [clip] and its frame [clipFrame]; his feet ([feetX], [feetY], the layer's pixels) and his
 * [size]; [mirrored] when he faces right (the flight clips face left); his [rotation] in degrees clockwise about his
 * middle; the face clip [expression] (or null) and [faceQuiet]; [bubbleAway] when Today's bubble is faded; how many
 * feathers fall from him now ([featherDrops]) and how fast he moves ([speedX], [speedY], pixels a second: the feathers
 * start with a little of it).
 */
class FlightFrame(
    val clip: FlightClip,
    val clipFrame: Double,
    val feetX: Double,
    val feetY: Double,
    val size: Double,
    val mirrored: Boolean,
    val rotation: Double,
    val expression: String?,
    val faceQuiet: Boolean,
    val bubbleAway: Boolean,
    val featherDrops: Int,
    val speedX: Double,
    val speedY: Double,
)

/** Plays flights on [place] (the stage when the flight starts). */
class FlightMotion(private val place: FlightPlace) {

    // The flight that plays, or null; when it started; and the frame up to which its feathers have been dropped (a
    // frame is asked for more than once: each feather falls once).
    private var plan: FlightPlan? = null
    private var startedAt: Long = 0L
    private var droppedUpTo: Double = -1.0

    // True once he is on his way home after a touch (a second touch changes nothing).
    private var goingHome: Boolean = false

    /** Starts the swoop and loop at [now]; [celebrate] when a screen's work is done (two feathers in the loop). */
    fun start(now: Long, celebrate: Boolean) {
        plan = planFlight(place, celebrate)
        startedAt = now
        droppedUpTo = -1.0
        goingHome = false
    }

    /** The moment of the flight at [now]; null when it is over (he is back on his perch) or there is none. */
    fun frameAt(now: Long): FlightFrame? {
        val shown = plan
        if (shown == null) {
            return null
        }
        val at = framesSince(now)
        if (at >= shown.frames) {
            plan = null
            return null
        }
        // Where he is in the legs.
        var legStart = 0.0
        var leg = shown.legs[shown.legs.size - 1]
        for (each in shown.legs) {
            if (at < legStart + each.frames) {
                leg = each
                break
            }
            legStart = legStart + each.frames
        }
        val part = min(1.0, max(0.0, (at - legStart) / leg.frames))
        val size = leg.sizeAt(part)
        val middle = inSky(leg, leg.middleAt(part), size)

        // How fast he moves, measured over a few frames around now (across the legs' joins).
        val before = middleAt(shown, max(0.0, at - SPEED_SPAN_FRAMES))
        val after = middleAt(shown, min(shown.frames - 0.001, at + SPEED_SPAN_FRAMES))
        val span = min(shown.frames - 0.001, at + SPEED_SPAN_FRAMES) - max(0.0, at - SPEED_SPAN_FRAMES)
        var perFrameX = 0.0
        var perFrameY = 0.0
        if (span > 0.0) {
            perFrameX = (after.x - before.x) / span
            perFrameY = (after.y - before.y) / span
        }
        val facing = facingOf(leg, perFrameX, perFrameY)
        val rotation = rotationOf(leg, facing, perFrameX, perFrameY, size)

        // The face: the leg's expression during its part of the leg.
        var expression: String? = null
        if (leg.expression != null && part >= leg.expressionBegin && part < leg.expressionEnd) {
            expression = leg.expression
        }

        // The feathers whose moment came since the last frame asked for.
        val drops = feathersBetween(shown, droppedUpTo, at)
        droppedUpTo = max(droppedUpTo, at)

        val clipAt = clipAt(shown, at)
        return FlightFrame(
            clipAt.clip, clipAt.frame, middle.x, middle.y + MIDDLE_ABOVE_FEET * size, size, facing > 0, rotation,
            expression, leg.faceQuiet, leg.bubbleAway, drops,
            perFrameX * FRAMES_PER_SECOND, perFrameY * FRAMES_PER_SECOND,
        )
    }

    /**
     * A touch at [now] cuts the flight: he goes straight home, after a startled flip when it hit him ([onHim]). Before
     * his feet leave the card the flight simply ends; on his way home (or landing) nothing changes.
     */
    fun interrupt(now: Long, onHim: Boolean) {
        val shown = plan
        if (shown == null || goingHome) {
            return
        }
        val at = framesSince(now)
        var legStart = 0.0
        var leg = shown.legs[shown.legs.size - 1]
        for (each in shown.legs) {
            if (at < legStart + each.frames) {
                leg = each
                break
            }
            legStart = legStart + each.frames
        }
        // Still crouching on the card: no flight at all.
        if (leg.name == "take off" && at < FLIGHT_TAKEOFF_LEAVES) {
            plan = null
            return
        }
        // Already on the way home or landing: he goes on.
        if (leg.name == "home" || leg.name == "land") {
            return
        }
        val part = min(1.0, max(0.0, (at - legStart) / leg.frames))
        val middle = leg.middleAt(part)
        val size = leg.sizeAt(part)
        val before = middleAt(shown, max(0.0, at - SPEED_SPAN_FRAMES))
        val after = middleAt(shown, min(shown.frames - 0.001, at + SPEED_SPAN_FRAMES))
        val facing = facingOf(leg, after.x - before.x, after.y - before.y)
        val flapFrame = flapFrameAt(shown, at)
        plan = planWayHome(place, middle, size, flapFrame, facing, onHim)
        startedAt = now
        droppedUpTo = -1.0
        goingHome = true
    }

    /** Ends the flight at once, with no way home (a screen change, the layer hidden, animations removed). */
    fun cancel() {
        plan = null
        goingHome = false
    }

    // [middle] kept in the sky at [size] on [leg]: his comb never above the sky's top; in the air (not while he takes
    // off from or lands on the card) his tucked feet never below the card's top edge.
    private fun inSky(leg: FlightLeg, middle: FlightPoint, size: Double): FlightPoint {
        var y = max(middle.y, highestMiddle(place, size))
        if (leg.name != "take off" && leg.name != "land") {
            y = min(y, lowestMiddle(place, size))
        }
        return FlightPoint(middle.x, y)
    }

    // How many frames have passed since the flight (or its way home) started at [now].
    private fun framesSince(now: Long): Double {
        return (now - startedAt) * FRAMES_PER_SECOND / 1000.0
    }

    // His middle at the frame [at] of [shown].
    private fun middleAt(shown: FlightPlan, at: Double): FlightPoint {
        var legStart = 0.0
        for (leg in shown.legs) {
            if (at < legStart + leg.frames) {
                return leg.middleAt((at - legStart) / leg.frames)
            }
            legStart = legStart + leg.frames
        }
        val last = shown.legs[shown.legs.size - 1]
        return last.middleAt(1.0)
    }

    // Which way he faces on [leg], moving by ([moveX], [moveY]) a frame: the leg's own way when it has one; else the
    // way he moves sideways, when he does; else left (the way the flight clips face).
    private fun facingOf(leg: FlightLeg, moveX: Double, moveY: Double): Int {
        if (leg.faces != 0) {
            return leg.faces
        }
        val speed = sqrt(moveX * moveX + moveY * moveY)
        if (speed > 0.0 && abs(moveX) >= SIDEWAYS_SHARE * speed) {
            if (moveX > 0.0) {
                return 1
            }
            return -1
        }
        // Moving up or down: the way of the leg as a whole.
        val start = leg.middleAt(0.0)
        val end = leg.middleAt(1.0)
        if (end.x > start.x) {
            return 1
        }
        return -1
    }

    // How far he is turned (degrees clockwise) on [leg], facing [facing], moving by ([moveX], [moveY]) a frame at the
    // size [size]: all the way round with his path in a loop; else a little, more when he is faster.
    private fun rotationOf(leg: FlightLeg, facing: Int, moveX: Double, moveY: Double, size: Double): Double {
        if (!leg.tilts && !leg.loop) {
            return 0.0
        }
        val speed = sqrt(moveX * moveX + moveY * moveY)
        if (speed <= 0.0) {
            return 0.0
        }
        // The way he heads, in degrees (0 to the right, 90 down). A clip facing left heads at 180 when not turned.
        val heading = atan2(moveY, moveX) * 180.0 / Math.PI
        var turn = normalAngle(heading)
        if (facing < 0) {
            turn = normalAngle(heading - 180.0)
        }
        if (leg.loop) {
            return turn
        }
        val strength = min(1.0, speed / (FULL_TILT_SPEED * size))
        return max(-MOST_TILT, min(MOST_TILT, turn)) * strength
    }

    // How many feathers fall in [shown] after the frame [after] and up to the frame [upTo].
    private fun feathersBetween(shown: FlightPlan, after: Double, upTo: Double): Int {
        var count = 0
        var legStart = 0.0
        for (leg in shown.legs) {
            if (leg.featherCount > 0) {
                val moment = legStart + leg.featherAt * leg.frames
                if (moment > after && moment <= upTo) {
                    count = count + leg.featherCount
                }
            }
            legStart = legStart + leg.frames
        }
        return count
    }

    // The clip at the frame [at] of [shown], and its own frame (a loop's frames come round; a one-shot stops on its
    // last).
    private fun clipAt(shown: FlightPlan, at: Double): ClipMoment {
        var pieceStart = 0.0
        var piece = shown.clips[shown.clips.size - 1]
        for (each in shown.clips) {
            if (at < pieceStart + each.frames) {
                piece = each
                break
            }
            pieceStart = pieceStart + each.frames
        }
        if (at >= pieceStart + piece.frames) {
            pieceStart = shown.frames - piece.frames
        }
        var frame = piece.firstFrame + (at - pieceStart)
        if (piece.clip == FlightClip.FLAP) {
            frame = frame % FLIGHT_FLAP_FRAMES
        } else if (piece.clip == FlightClip.GLIDE) {
            frame = frame % FLIGHT_GLIDE_FRAMES
        } else {
            frame = min(frame, lengthOf(piece.clip) - 0.001)
        }
        return ClipMoment(piece.clip, frame)
    }

    // The flap's frame within a beat at the frame [at] of [shown]: where the way home picks the flap up (a glide is
    // picked up at the frame it joins the flap, a takeoff at the flap's start).
    private fun flapFrameAt(shown: FlightPlan, at: Double): Double {
        val moment = clipAt(shown, at)
        if (moment.clip == FlightClip.FLAP) {
            return moment.frame % FLIGHT_BEAT_FRAMES
        }
        if (moment.clip == FlightClip.GLIDE) {
            return FLIGHT_GLIDE_FROM.toDouble()
        }
        return 0.0
    }

    // The length of a clip that plays once, in frames.
    private fun lengthOf(clip: FlightClip): Double {
        if (clip == FlightClip.TAKEOFF) {
            return FLIGHT_TAKEOFF_FRAMES.toDouble()
        }
        if (clip == FlightClip.LAND) {
            return FLIGHT_LAND_FRAMES.toDouble()
        }
        if (clip == FlightClip.GLIDE) {
            return FLIGHT_GLIDE_FRAMES.toDouble()
        }
        return FLIGHT_FLAP_FRAMES.toDouble()
    }

    // An angle brought into -180 to 180 degrees.
    private fun normalAngle(degrees: Double): Double {
        var angle = degrees % 360.0
        if (angle > 180.0) {
            angle = angle - 360.0
        }
        if (angle < -180.0) {
            angle = angle + 360.0
        }
        return angle
    }
}

/** A clip and its own frame at one moment of a flight. */
class ClipMoment(val clip: FlightClip, val frame: Double)
