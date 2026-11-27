package com.localingo.model.app.rig

// FlightPlan.kt
//
// What this file does: it plans Gallito's playful flight, the chosen design "A. Swoop and loop". From
// his perch on the card's top edge he takes off straight up, swoops low across the open sky above the card, loops the
// loop near the far side, flies home and lands where he took off. It also plans the short way home when a touch cuts a
// flight (with a startled little flip first when the touch hit him). Everything stays in the sky: his comb under the
// sky's top, his tucked feet above the card, so he never covers the card's words or buttons.
//
// A plan is two timelines of the same length, counted in frames (60 a second): the legs (where his middle goes, how
// big he is, which way he faces, his face, the feathers that fall) and the clips (which clip plays, from which of its
// frames). The clips join only where the pipeline made them join (gallito3d/clips/flight.py): the takeoff ends on the
// flap's frame 0; the flap and the glide meet at the flap's frame GLIDE_FROM; the landing starts at the flap's frame 0.
//
// How it fits: FlightMotion plays a plan; the app's FlightMove asks whether a flight fits the stage (flightFits) and
// starts one. Plain Kotlin, no Android.

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The clips' lengths and joining frames, as gallito3d/clips/flight.py makes them.
const val FLIGHT_BEAT_FRAMES: Int = 16
const val FLIGHT_FLAP_FRAMES: Int = 32
const val FLIGHT_GLIDE_FRAMES: Int = 48
const val FLIGHT_GLIDE_FROM: Int = 2
const val FLIGHT_TAKEOFF_FRAMES: Int = 20
const val FLIGHT_TAKEOFF_LEAVES: Int = 8
const val FLIGHT_LAND_FRAMES: Int = 28
const val FLIGHT_LAND_TOUCH: Int = 10

/** His middle (the point a flight turns him about) is this many of his sizes above his feet. */
const val MIDDLE_ABOVE_FEET: Double = 0.445

// How long each leg of the flight lasts, in frames. The swoop glides one glide loop (after two frames of flap that
// bring the wings to the glide); the loop and the way home flap from the glide's end to a beat's start, so the landing
// begins on the flap's frame 0: 2 + 48 + 46 = 6 beats.
private const val SWOOP_FRAMES: Double = 50.0
private const val LOOP_FRAMES: Double = 48.0
private const val HOME_FRAMES: Double = 46.0

// The way home after a touch: the startled flip, and the shortest flight home before the landing.
private const val STARTLED_FRAMES: Double = 24.0
private const val WAY_HOME_FRAMES: Double = 36.0

// His size in the air, as a part of his perch's size (the sky above a card is too low for him to loop at full size);
// at most this part of the sky's height.
private const val FLIGHT_SIZE_OF_PERCH: Double = 0.58
private const val FLIGHT_SIZE_OF_SKY: Double = 0.47

// How far above his middle his comb's top is, and how far below it his tucked feet are, in his sizes.
private const val COMB_ABOVE_MIDDLE: Double = 0.625
private const val TUCKED_FEET_BELOW_MIDDLE: Double = 0.40

// How far his wings reach to each side of his middle, in his sizes.
private const val WINGS_REACH: Double = 0.45

// The loop's radius, as a part of his flight size; the smallest a loop may be (else the flight does not fit).
private const val LOOP_RADIUS_OF_SIZE: Double = 0.55
private const val SMALLEST_LOOP_OF_SIZE: Double = 0.3

// How high he rises on takeoff, and how far he drops to land, in his perch's sizes.
private const val LIFT_OF_PERCH: Double = 0.5
private const val DROP_OF_PERCH: Double = 0.35

// How far he keeps from the sky's sides and from the card, in dp.
private const val SIDE_MARGIN_DP: Double = 8.0
private const val CARD_GAP_DP: Double = 2.0

/** The names of gallito-face's quick expressions that a flight asks for. */
const val HAPPY_QUICK: String = "happy_quick"
const val SURPRISE_QUICK: String = "surprise_quick"

/**
 * The stage a flight is planned on, in the layer's pixels: his perch (his feet at [perchX], [perchY], his size
 * [perchSize]), the free sky above his card ([skyLeft], [skyTop], [skyRight], [skyBottom]: the bottom is the card's
 * top edge), and [dp], how many pixels a dp is.
 */
class FlightPlace(
    val perchX: Double,
    val perchY: Double,
    val perchSize: Double,
    val skyLeft: Double,
    val skyTop: Double,
    val skyRight: Double,
    val skyBottom: Double,
    val dp: Double,
)

/** A point in the layer's pixels. */
class FlightPoint(val x: Double, val y: Double)

/** The clips a flight plays (the app maps each one to its file in res/raw). */
enum class FlightClip {
    TAKEOFF,
    FLAP,
    GLIDE,
    LAND,
}

/** A piece of the clip timeline: [clip] plays from its frame [firstFrame] for [frames] frames. */
class ClipPiece(val clip: FlightClip, val firstFrame: Double, val frames: Double)

/** How a leg's time is spread along its path: evenly, slow at the start, slow at the end, or slow at both. */
enum class Ease {
    EVEN,
    SLOW_START,
    SLOW_END,
    SLOW_BOTH,
}

/** A path his middle follows, from progress 0 (the leg's start) to 1 (its end). */
interface FlightPath {
    /** The point at [progress] (0 to 1). */
    fun pointAt(progress: Double): FlightPoint
}

/** A smooth curve from [start] to [end], pulled toward [pull1] and then [pull2] (a cubic Bezier curve). */
class CurvePath(
    private val start: FlightPoint,
    private val pull1: FlightPoint,
    private val pull2: FlightPoint,
    private val end: FlightPoint,
) : FlightPath {
    override fun pointAt(progress: Double): FlightPoint {
        val rest = 1.0 - progress
        val a = rest * rest * rest
        val b = 3.0 * rest * rest * progress
        val c = 3.0 * rest * progress * progress
        val d = progress * progress * progress
        return FlightPoint(
            a * start.x + b * pull1.x + c * pull2.x + d * end.x,
            a * start.y + b * pull1.y + c * pull2.y + d * end.y,
        )
    }
}

/**
 * A loop-the-loop: once round a circle of [radius] whose lowest point is [bottom]. [toward] is the way he moves at the
 * bottom (-1 left, 1 right): he goes up on that side, over the top and down the other side, back to the bottom.
 */
class LoopPath(private val bottom: FlightPoint, private val radius: Double, private val toward: Int) : FlightPath {
    override fun pointAt(progress: Double): FlightPoint {
        // At the bottom the angle is 90 degrees (y grows downward); moving left the angle grows, moving right it falls.
        val angle = (90.0 - toward * 360.0 * progress) * PI / 180.0
        return FlightPoint(bottom.x + radius * cos(angle), bottom.y - radius + radius * sin(angle))
    }
}

/**
 * One leg of a flight, [frames] long:
 * - [path] is where his middle goes, with its time spread by [ease]; it starts at the part [pathBegin] of the leg (the
 *   takeoff crouches on the card first) and is done at the part [pathEnd] (the landing touches the card there);
 * - his size goes from [sizeFrom] to [sizeTo] between the parts [sizeBegin] and [sizeEnd] of the leg;
 * - [loop]: he turns all the way round with his path; else he tilts a little with it, when [tilts];
 * - [faces]: -1 he faces left, 1 right, 0 the way he moves;
 * - [expression]: a face clip by name between the parts [expressionBegin] and [expressionEnd], or null; [faceQuiet]:
 *   no random blinks or looks during the leg; [bubbleAway]: Today's bubble is faded during the leg;
 * - [featherCount] feathers fall at the part [featherAt] of the leg (0: none).
 * [name] is for people reading a plan ("take off", "swoop", "loop", "home", "land", "startled").
 */
class FlightLeg(
    val name: String,
    val frames: Double,
    val path: FlightPath,
    val ease: Ease = Ease.EVEN,
    val pathBegin: Double = 0.0,
    val pathEnd: Double = 1.0,
    val sizeFrom: Double,
    val sizeTo: Double,
    val sizeBegin: Double = 0.0,
    val sizeEnd: Double = 1.0,
    val loop: Boolean = false,
    val tilts: Boolean = true,
    val faces: Int = 0,
    val expression: String? = null,
    val expressionBegin: Double = 0.0,
    val expressionEnd: Double = 1.0,
    val faceQuiet: Boolean = false,
    val bubbleAway: Boolean = true,
    val featherAt: Double = 0.0,
    val featherCount: Int = 0,
) {
    /** Where his middle is at the part [part] of the leg (0 to 1). */
    fun middleAt(part: Double): FlightPoint {
        var along = (part - pathBegin) / (pathEnd - pathBegin)
        along = min(1.0, max(0.0, along))
        return path.pointAt(eased(ease, along))
    }

    /** His size at the part [part] of the leg (0 to 1), changing smoothly. */
    fun sizeAt(part: Double): Double {
        var along = (part - sizeBegin) / (sizeEnd - sizeBegin)
        along = min(1.0, max(0.0, along))
        return sizeFrom + (sizeTo - sizeFrom) * eased(Ease.SLOW_BOTH, along)
    }
}

/** A flight: its [legs] and its [clips], two timelines of the same length. */
class FlightPlan(val legs: List<FlightLeg>, val clips: List<ClipPiece>) {
    /** How long the flight is, in frames. */
    val frames: Double
        get() {
            var total = 0.0
            for (leg in legs) {
                total = total + leg.frames
            }
            return total
        }
}

/** [progress] (0 to 1) spread as [ease] says. */
fun eased(ease: Ease, progress: Double): Double {
    if (ease == Ease.SLOW_START) {
        return progress * progress
    }
    if (ease == Ease.SLOW_END) {
        return 1.0 - (1.0 - progress) * (1.0 - progress)
    }
    if (ease == Ease.SLOW_BOTH) {
        return 0.5 - 0.5 * cos(PI * progress)
    }
    return progress
}

/** His size in the air on [place], in pixels. */
fun flightSize(place: FlightPlace): Double {
    val skyHeight = place.skyBottom - place.skyTop
    return min(FLIGHT_SIZE_OF_PERCH * place.perchSize, FLIGHT_SIZE_OF_SKY * skyHeight)
}

/** True when the swoop and loop fits the sky of [place]: room for the loop above the card and across the sky. */
fun flightFits(place: FlightPlace): Boolean {
    val size = flightSize(place)
    if (size <= 0.0) {
        return false
    }
    val radius = loopRadius(place, size)
    if (radius < SMALLEST_LOOP_OF_SIZE * size) {
        return false
    }
    // The loop with his wings and the margin on both sides, and half his size more to swoop into it.
    val needed = 2.0 * (radius + WINGS_REACH * size + SIDE_MARGIN_DP * place.dp) + 0.5 * size
    return place.skyRight - place.skyLeft >= needed
}

/**
 * The swoop and loop on [place]: take off, swoop, loop, home, land. A [celebrate] flight (a screen's work is done)
 * drops two feathers at the top of the loop instead of one; the screen's own happy mood follows the landing.
 */
fun planFlight(place: FlightPlace, celebrate: Boolean): FlightPlan {
    val size = flightSize(place)
    val perchSize = place.perchSize
    val perch = perchMiddle(place)
    val bottom = lowestMiddle(place, size)
    val radius = loopRadius(place, size)

    // He flies toward the side of the sky with more room, and loops near that side.
    var toward = 1
    if (place.perchX > (place.skyLeft + place.skyRight) / 2.0) {
        toward = -1
    }
    val loopReach = radius + WINGS_REACH * size + SIDE_MARGIN_DP * place.dp
    var loopX = place.skyRight - loopReach
    if (toward < 0) {
        loopX = place.skyLeft + loopReach
    }
    // He rises no higher than his comb allows at his perch's size: he shrinks to his flight size on the way up.
    val liftOff = FlightPoint(
        perch.x,
        clampValue(perch.y - LIFT_OF_PERCH * perchSize, highestMiddle(place, perchSize), bottom),
    )
    val loopBottom = FlightPoint(loopX, bottom)
    val across = abs(loopX - liftOff.x)
    val landStart = landingStart(place)

    val legs: MutableList<FlightLeg> = ArrayList()
    // Take off: a crouch on the card, then straight up, shrinking to his flight size; a feather as he leaves.
    val leaves = FLIGHT_TAKEOFF_LEAVES.toDouble() / FLIGHT_TAKEOFF_FRAMES
    legs.add(
        FlightLeg(
            name = "take off", frames = FLIGHT_TAKEOFF_FRAMES.toDouble(),
            path = CurvePath(perch, FlightPoint(perch.x, (perch.y + liftOff.y) / 2.0), liftOff, liftOff),
            ease = Ease.SLOW_END, pathBegin = leaves, sizeFrom = perchSize, sizeTo = size, sizeBegin = leaves,
            faces = -1, featherAt = leaves + 0.05, featherCount = 1,
        ),
    )
    // The swoop: low across the sky, gathering speed for the loop.
    legs.add(
        FlightLeg(
            name = "swoop", frames = SWOOP_FRAMES,
            path = CurvePath(
                liftOff, FlightPoint(liftOff.x + toward * 0.35 * across, bottom),
                FlightPoint(loopX - toward * 0.3 * across, bottom), loopBottom,
            ),
            ease = Ease.SLOW_START, sizeFrom = size, sizeTo = size,
        ),
    )
    // The loop-the-loop: all the way round, happy at the top, where a feather falls on the fast turn (two to celebrate).
    var loopFeathers = 1
    if (celebrate) {
        loopFeathers = 2
    }
    legs.add(
        FlightLeg(
            name = "loop", frames = LOOP_FRAMES, path = LoopPath(loopBottom, radius, toward),
            sizeFrom = size, sizeTo = size, loop = true, faces = toward,
            expression = HAPPY_QUICK, expressionBegin = 0.25, faceQuiet = true,
            featherAt = 0.5, featherCount = loopFeathers,
        ),
    )
    // Home: up and back over the sky to above his perch, growing back to his perch's size.
    legs.add(
        FlightLeg(
            name = "home", frames = HOME_FRAMES,
            path = CurvePath(
                loopBottom, FlightPoint(loopX + toward * 0.8 * radius, bottom - 1.2 * radius),
                FlightPoint(perch.x + toward * 0.6 * perchSize, highestMiddle(place, perchSize)), landStart,
            ),
            ease = Ease.SLOW_END, sizeFrom = size, sizeTo = perchSize, sizeBegin = 0.5,
        ),
    )
    legs.add(landing(place, landStart))

    val clips: MutableList<ClipPiece> = ArrayList()
    clips.add(ClipPiece(FlightClip.TAKEOFF, 0.0, FLIGHT_TAKEOFF_FRAMES.toDouble()))
    clips.add(ClipPiece(FlightClip.FLAP, 0.0, FLIGHT_GLIDE_FROM.toDouble()))
    clips.add(ClipPiece(FlightClip.GLIDE, 0.0, FLIGHT_GLIDE_FRAMES.toDouble()))
    clips.add(ClipPiece(FlightClip.FLAP, FLIGHT_GLIDE_FROM.toDouble(), LOOP_FRAMES + HOME_FRAMES))
    clips.add(ClipPiece(FlightClip.LAND, 0.0, FLIGHT_LAND_FRAMES.toDouble()))
    return FlightPlan(legs, clips)
}

/**
 * The way home on [place] from [from] (his middle now), at the size [size], his flap at its frame [flapFrame] (of a
 * beat), facing [facing] (-1 left, 1 right): when [startled], first a quick flip on the spot with two feathers; then
 * home, timed so that the landing starts at a beat's start; then the landing.
 */
fun planWayHome(
    place: FlightPlace,
    from: FlightPoint,
    size: Double,
    flapFrame: Double,
    facing: Int,
    startled: Boolean,
): FlightPlan {
    val perchSize = place.perchSize
    val landStart = landingStart(place)
    val legs: MutableList<FlightLeg> = ArrayList()
    var flapping = 0.0
    if (startled) {
        legs.add(
            FlightLeg(
                name = "startled", frames = STARTLED_FRAMES, path = LoopPath(from, 0.25 * size, facing),
                sizeFrom = size, sizeTo = size, loop = true, faces = facing,
                expression = SURPRISE_QUICK, faceQuiet = true, featherAt = 0.0, featherCount = 2,
            ),
        )
        flapping = STARTLED_FRAMES
    }
    // Home: long enough, and ending at a beat's start (where the landing joins the flap).
    val phase = (flapFrame + flapping + WAY_HOME_FRAMES) % FLIGHT_BEAT_FRAMES
    var homeFrames = WAY_HOME_FRAMES
    if (phase > 0.001) {
        homeFrames = homeFrames + (FLIGHT_BEAT_FRAMES - phase)
    }
    val rise = FlightPoint(from.x, max(highestMiddle(place, size), from.y - 0.25 * size))
    val above = FlightPoint(landStart.x, max(highestMiddle(place, perchSize), landStart.y - 0.3 * perchSize))
    legs.add(
        FlightLeg(
            name = "home", frames = homeFrames, path = CurvePath(from, rise, above, landStart),
            ease = Ease.SLOW_END, sizeFrom = size, sizeTo = perchSize, sizeBegin = 0.5,
        ),
    )
    legs.add(landing(place, landStart))

    val clips: MutableList<ClipPiece> = ArrayList()
    clips.add(ClipPiece(FlightClip.FLAP, flapFrame, flapping + homeFrames))
    clips.add(ClipPiece(FlightClip.LAND, 0.0, FLIGHT_LAND_FRAMES.toDouble()))
    return FlightPlan(legs, clips)
}

// The landing: straight down from [landStart] onto the perch, touching it at the landing's touch frame, facing left as
// on his perch (the rest pose's way), with no tilt.
private fun landing(place: FlightPlace, landStart: FlightPoint): FlightLeg {
    val perch = perchMiddle(place)
    val touch = FLIGHT_LAND_TOUCH.toDouble() / FLIGHT_LAND_FRAMES
    return FlightLeg(
        name = "land", frames = FLIGHT_LAND_FRAMES.toDouble(), path = CurvePath(landStart, landStart, perch, perch),
        ease = Ease.SLOW_START, pathEnd = touch, sizeFrom = place.perchSize, sizeTo = place.perchSize,
        tilts = false, faces = -1,
    )
}

// Where the landing starts: above the perch, at most a drop of DROP_OF_PERCH, with his comb under the sky's top.
private fun landingStart(place: FlightPlace): FlightPoint {
    val perch = perchMiddle(place)
    val highest = highestMiddle(place, place.perchSize)
    var y = max(perch.y - DROP_OF_PERCH * place.perchSize, highest)
    if (y > perch.y) {
        y = perch.y
    }
    return FlightPoint(perch.x, y)
}

// His middle when he stands on his perch.
private fun perchMiddle(place: FlightPlace): FlightPoint {
    return FlightPoint(place.perchX, place.perchY - MIDDLE_ABOVE_FEET * place.perchSize)
}

/** The highest his middle may be on [place] at [size], in pixels: his comb under the sky's top. */
internal fun highestMiddle(place: FlightPlace, size: Double): Double {
    return place.skyTop + COMB_ABOVE_MIDDLE * size
}

/** The lowest his middle may be in the air on [place] at [size], in pixels: his tucked feet above the card. */
internal fun lowestMiddle(place: FlightPlace, size: Double): Double {
    return place.skyBottom - CARD_GAP_DP * place.dp - TUCKED_FEET_BELOW_MIDDLE * size
}

// The loop's radius at the flight size [size]: as big as the sky between his highest and lowest middle allows.
private fun loopRadius(place: FlightPlace, size: Double): Double {
    val room = lowestMiddle(place, size) - highestMiddle(place, size)
    return min(LOOP_RADIUS_OF_SIZE * size, room / 2.0)
}

// [value] kept between [low] and [high] (the low wins when they cross).
private fun clampValue(value: Double, low: Double, high: Double): Double {
    return max(low, min(high, value))
}
