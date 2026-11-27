package com.localingo.model.app.rig

// GuideMotion.kt
//
// What this file does: it plays Gallito's guide over time, on the place the planner chose (GuidePlanner.kt). He flies
// from his disc to the place on a rising arc, flapping; lands with a small squash; reaches the element and taps it
// once; then waits calmly (breathing, looking from the element to the learner and back) until he is sent home, when he
// flies back the same way.
//
// How it fits: the view's GallitoLayer makes a GuideMotion when a hint starts and asks for the frame of each moment
// (at); with "Remove animations" on it shows only the still frame.

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/** Where his body is on the screen (the centre of his drawing at rest, [x] and [y] in pixels) and his [scale]. */
class Spot(val x: Double, val y: Double, val scale: Double)

/** One moment of the guide: where the drawing goes ([place]), and the [pose] drawn there. */
class GuideFrame(val place: Placement, val pose: Pose)

// The phases after the flight, in milliseconds: landing, reaching, the tap.
private const val LAND: Double = 160.0
private const val REACH: Double = 280.0
private const val TAP: Double = 360.0

// The flap's phase per millisecond: a full beat (2 pi) every 250 ms, four beats a second.
private const val PHASE: Double = 2 * PI / 250

// The height of his eyes in the canvas (the pupils' anchors are at y 478 in the designers' file).
private const val EYES_Y: Double = 478.0

// The pupils' groups: their position moves the pupil inside the eye.
private val LOOK_CHANNELS: List<String> = listOf("eyeball_R>pupil_R_move.p", "eyeball_L>pupil_L_move.p")

// The upper lids' groups (their height: 0 at rest, -70 wide open, 150 closed for the smile, as the designers' happy jump
// closes them) and the smile arcs' opacity (0 off, 100 on).
private val LID_CHANNELS: List<String> = listOf("lids_R>lid_R_move.p", "lids_L>lid_L_move.p")
private val ARC_CHANNELS: List<String> = listOf("arch_R.o", "arch_L.o")
private const val LID_OPEN: Double = -70.0
private const val LID_CLOSED: Double = 150.0

// The designers' smile takes 7 frames at 60 frames a second (about 117 ms).
private const val SMILE: Double = 7 * 1000.0 / 60

/**
 * The guide from [home] (his disc) to [plan], timed in milliseconds from the start of the flight. [planner] gives the
 * rig and the body's centre. The plan can be replaced while he waits (move) when the page scrolls.
 */
class GuideMotion(private val planner: GuidePlanner, plan: GuidePlan, private val home: Spot) {

    /** The place he goes to, or stands at. */
    var plan: GuidePlan = plan
        private set

    // The moment he set off home, or "not a number" (NaN) while he has not.
    private var leftAt: Double = Double.NaN

    // The rest values of the channels the motion sets, so a mix starts and ends on the designers' rest pose. The
    // channels are taken once each, in this order.
    private val rest: Pose = restOf(planner.rig.comp, motionChannels(plan))

    /** The flight's length in milliseconds: longer for a longer way, at most a second. */
    val flight: Double = (450 + 0.3 * distance(spotOf(plan), home)).coerceAtMost(1000.0)

    /** The moment he stands still at the place, the tap done. */
    val arrived: Double
        get() {
            return flight + LAND + REACH + TAP
        }

    /** The still frame: at the place in the reaching pose, eyes on the element (all "Remove animations" shows). */
    val still: GuideFrame
        get() {
            return GuideFrame(plan.place, face(Pose().combinedWith(plan.pose), 0.0, 1.0))
        }

    /** Puts him at [next] from now on (the element moved; he does not fly there). */
    fun move(next: GuidePlan) {
        plan = next
    }

    /** Sends him home from the moment [ms]. A second call changes nothing. */
    fun leave(ms: Double) {
        if (leftAt.isNaN()) {
            leftAt = ms
        }
    }

    /** The frame at [ms]; null when he is back home (the view then shows him in his disc again). */
    fun at(ms: Double): GuideFrame? {
        // On the way home.
        if (!leftAt.isNaN()) {
            val progress = (ms - leftAt) / flight
            if (progress >= 1) {
                return null
            }
            return fly(spotOf(plan), home, ms - leftAt, motionEase(progress), 0.0)
        }
        // On the way there.
        if (ms < flight) {
            return fly(home, spotOf(plan), ms, motionEase(ms / flight), 1.0)
        }
        var t = ms - flight
        if (t < LAND) {
            // The wings fold from the flap to rest and the body squashes once (a sine: in and back out).
            val progress = t / LAND
            val squash = sin(PI * progress)
            val pose = face(Pose.mix(flapPose(PHASE * flight), rest, motionEase(progress)), 0.0, 1.0)
            pose.set("body_scale.s", 100 + 4 * squash, 100 - 5 * squash)
            return GuideFrame(plan.place, pose)
        }
        t -= LAND
        if (t < REACH) {
            return GuideFrame(plan.place, face(Pose.mix(rest, plan.pose, motionEase(t / REACH)), 0.0, 1.0))
        }
        t -= REACH
        // One tap: the tip goes into the element and back (half a sine).
        if (t < TAP) {
            return GuideFrame(plan.place, face(Pose.mix(plan.pose, plan.pressed, sin(PI * t / TAP)), 0.0, 1.0))
        }
        t -= TAP
        return GuideFrame(plan.place, waiting(t))
    }

    // The channels whose rest values the motion needs: those of the flap, of the plan's pose, the eyes, the lids and the
    // smile arcs, each once, in that order.
    private fun motionChannels(plan: GuidePlan): Set<String> {
        val channels = LinkedHashSet<String>()
        channels.addAll(flapPose(0.0).values.keys)
        channels.addAll(plan.pose.values.keys)
        channels.addAll(LOOK_CHANNELS)
        channels.addAll(LID_CHANNELS)
        channels.addAll(ARC_CHANNELS)
        return channels
    }

    // Waiting [t] ms after the tap: breathing (2.6 s a breath, the body 1.2 percent taller and narrower and back), and
    // every 6.4 s: 3.2 s with his eyes on the element, then 3.2 s smiling at the learner (the designers' smile: the lids
    // close and the smile arcs fade in, in about 117 ms; they open again at the end).
    private fun waiting(t: Double): Pose {
        val breath = 1.2 * sin(2 * PI * t / 2600)
        // Where he is in the 6.4 s cycle ("%" is the remainder of the division).
        val inCycle = t % 6400
        val smile: Double
        if (inCycle < 3200) {
            smile = 0.0
        } else if (inCycle < 3200 + SMILE) {
            smile = (inCycle - 3200) / SMILE
        } else if (inCycle < 6400 - SMILE) {
            smile = 1.0
        } else {
            smile = (6400 - inCycle) / SMILE
        }
        // The eyes turn to the element in 0.3 s at the start of each cycle (behind the closed lids while he smiles).
        var toElement = 0.0
        if (inCycle < 3200) {
            toElement = motionEase(minOf(1.0, inCycle / 300))
        }
        val pose = face(Pose().combinedWith(plan.pose), smile, toElement)
        pose.set("body_scale.s", 100 + breath, 100 - breath)
        return pose
    }

    // Sets his face on [pose] and gives the pose back: the lids open (raised 70 pixels: round, friendly eyes; at rest
    // they cut across the eyes and look stern) or, by [smile] from 0 to 1, closed with the smile arcs on; and the pupils
    // turned to the touch point by [look] from 0 to 1.
    private fun face(pose: Pose, smile: Double, look: Double): Pose {
        val lid = LID_OPEN + (LID_CLOSED - LID_OPEN) * smile
        for (channel in LID_CHANNELS) {
            pose.set(channel, 0.0, lid)
        }
        for (channel in ARC_CHANNELS) {
            pose.set(channel, 100 * smile)
        }
        // The direction to the touch point in his canvas, 8 canvas pixels long (a mirrored canvas flips it).
        val goal = plan.place.canvas(plan.touch[0], plan.touch[1])
        val dx = goal[0] - planner.center[0]
        val dy = goal[1] - EYES_Y
        val length = hypot(dx, dy).coerceAtLeast(1.0)
        for (channel in LOOK_CHANNELS) {
            pose.set(channel, 8 * dx / length * look, 8 * dy / length * look)
        }
        return pose
    }

    // Flying from [from] to [to] at [progress] (0 to 1, eased), [ms] into the flight: along an arc that rises a quarter
    // of the way's length, flapping four times a second, the size changing from one spot's to the other's, eyes open and
    // on the element by [look] (1 on the way there, 0 on the way home).
    private fun fly(from: Spot, to: Spot, ms: Double, progress: Double, look: Double): GuideFrame {
        val lift = 0.25 * distance(from, to)
        val point = arcPoint(doubleArrayOf(from.x, from.y), doubleArrayOf(to.x, to.y), lift, progress)
        val scale = from.scale + (to.scale - from.scale) * progress
        return GuideFrame(placeAt(point[0], point[1], scale), face(flapPose(PHASE * ms), 0.0, look))
    }

    // The placement that puts his body's centre at ([x], [y]) with [scale], facing as at the plan's place.
    private fun placeAt(x: Double, y: Double, scale: Double): Placement {
        val width = planner.rig.comp.width
        var centerX = planner.center[0]
        if (plan.place.mirror) {
            centerX = width - planner.center[0]
        }
        return Placement(x - centerX * scale, y - planner.center[1] * scale, scale, plan.place.mirror, width)
    }

    // Where his body's centre is at the place of [guidePlan].
    private fun spotOf(guidePlan: GuidePlan): Spot {
        val center = guidePlan.place.screen(planner.center[0], planner.center[1])
        return Spot(center[0], center[1], guidePlan.place.scale)
    }

    // The distance between two spots, in pixels.
    private fun distance(from: Spot, to: Spot): Double {
        return hypot(to.x - from.x, to.y - from.y)
    }

    // The motion's easing: Material's standard curve (0.4, 0, 0.2, 1), on a progress kept between 0 and 1.
    private fun motionEase(progress: Double): Double {
        return ease(progress.coerceIn(0.0, 1.0), 0.4, 0.0, 0.2, 1.0)
    }
}
