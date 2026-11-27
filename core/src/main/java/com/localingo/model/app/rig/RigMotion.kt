package com.localingo.model.app.rig

// RigMotion.kt
//
// What this file does: it computes Gallito's motion on the designers' rig: inverse kinematics (a chain of bones turned
// so that a part's tip touches a point, within joint limits: Reach), a flight path (a rising arc from one point to
// another: arcPoint), a flapping pose for flight (flapPose), and the split of a frame into the parts drawn behind an
// element and the parts drawn in front of it (splitDepth).
//
// How it fits: the guide planner (GuidePlanner.kt) solves the reach for each place it tries; the guide's motion
// (GuideMotion.kt) flies and flaps; the view's GallitoLayer splits each frame to stand behind a button.

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

/**
 * One joint of a chain: the pose [channel] that turns it ("wingL_front_rot.r"), its [bone], and its limits in degrees
 * ([min] to [max]).
 */
class Joint(val channel: String, val bone: String, val min: Double, val max: Double)

/**
 * Reaching with one part: a [chain] of joints from the body outward, and the [part] whose tip must touch the target.
 * The tip is the point of the part's drawing farthest from the last joint's anchor (a wing's tip), found once when the
 * reach is made. [rig] measures him.
 */
class Reach(private val rig: RigEvaluator, val chain: List<Joint>, val part: String) {

    // The tip, in the part's own space.
    private val tip: DoubleArray = farthestPoint()

    /**
     * Turns the joints of [pose] so the tip touches [target] (canvas pixels), each joint kept within its limits, and
     * writes the angles into [pose]. It uses CCD ("cyclic coordinate descent"): from the outer joint back to the body,
     * each joint turns so the tip points at the target, for up to [rounds] rounds, at frame [t]. Gives back the distance
     * left in pixels: about 0 when the target is in reach, more when the limits stop the chain.
     */
    fun solve(pose: Pose, target: DoubleArray, rounds: Int = 16, t: Double = 0.0): Double {
        for (round in 1..rounds) {
            for (index in chain.indices.reversed()) {
                val joint = chain[index]
                val pivot = pivotOf(joint, pose, t)
                val tipNow = tipAt(pose, t)
                val wanted = atan2(target[1] - pivot[1], target[0] - pivot[0])
                val current = atan2(tipNow[1] - pivot[1], tipNow[0] - pivot[0])
                // The turn that brings the tip's direction onto the target's, the short way round (from -180 to 180).
                var delta = Math.toDegrees(wanted - current)
                delta = ((delta + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
                // The joint's angle now: the pose's, or the file's own until the pose sets it.
                val posed = pose.valueOf(joint.channel)
                val angle: Double
                if (posed != null) {
                    angle = posed[0]
                } else {
                    angle = restAngle(joint, t)
                }
                // coerceIn keeps the new angle between the joint's limits.
                pose.set(joint.channel, (angle + delta).coerceIn(joint.min, joint.max))
            }
            val tipNow = tipAt(pose, t)
            if (hypot(target[0] - tipNow[0], target[1] - tipNow[1]) < 0.25) {
                return 0.0
            }
        }
        val tipNow = tipAt(pose, t)
        return hypot(target[0] - tipNow[0], target[1] - tipNow[1])
    }

    /** Where the tip is, in canvas pixels, in [pose] at frame [t]: an array [x, y]. */
    fun tipAt(pose: Pose, t: Double = 0.0): DoubleArray {
        val matrix = rig.matrix(part, t, pose)
        if (matrix == null) {
            throw IllegalArgumentException("no part $part")
        }
        return doubleArrayOf(matrix.x(tip[0], tip[1]), matrix.y(tip[0], tip[1]))
    }

    // Where [joint] turns, in canvas pixels: its anchor point carried by its own matrix.
    private fun pivotOf(joint: Joint, pose: Pose, t: Double): DoubleArray {
        val matrix = rig.matrix(joint.bone, t, pose)
        if (matrix == null) {
            throw IllegalArgumentException("no bone ${joint.bone}")
        }
        val anchor = rig.anchor(joint.bone, t, pose) as DoubleArray
        return doubleArrayOf(matrix.x(anchor[0], anchor[1]), matrix.y(anchor[0], anchor[1]))
    }

    // The file's own angle of [joint] at frame [t], used until the pose sets it (0 when the file does not rotate it).
    private fun restAngle(joint: Joint, t: Double): Double {
        val name = joint.channel.substringBefore(".")
        val layer = layerNamed(name)
        val rotation = layer.transform.rotation
        if (rotation == null) {
            return 0.0
        }
        return rotation.valueAt(rig.comp.inPoint + t)[0]
    }

    // The first layer of the file named [name]. Throws NoSuchElementException when there is none.
    private fun layerNamed(name: String): RigLayer {
        for (layer in rig.comp.allLayers()) {
            if (layer.name == name) {
                return layer
            }
        }
        throw NoSuchElementException("the rig has no layer $name")
    }

    // The tip: the vertex of the part's paths farthest from the last joint's anchor, in the part's own space (the first
    // one when two are as far). The anchor itself when the part has no vertex.
    private fun farthestPoint(): DoubleArray {
        val layer = layerNamed(part)
        var anchor = rig.anchor(chain[chain.size - 1].bone)
        if (anchor == null) {
            anchor = doubleArrayOf(0.0, 0.0)
        }
        val points = ArrayList<DoubleArray>()
        collectVertices(layer.shapes, points)
        if (points.isEmpty()) {
            return anchor
        }
        var farthest = points[0]
        var farthestDistance = hypot(farthest[0] - anchor[0], farthest[1] - anchor[1])
        for (index in 1 until points.size) {
            val point = points[index]
            val distance = hypot(point[0] - anchor[0], point[1] - anchor[1])
            if (farthestDistance < distance) {
                farthest = point
                farthestDistance = distance
            }
        }
        return farthest
    }

    // Adds the vertices of every path in [items] (and their groups) to [points].
    private fun collectVertices(items: List<ShapeItem>, points: MutableList<DoubleArray>) {
        for (item in items) {
            if (item is ShapeItem.Group) {
                collectVertices(item.items, points)
            } else if (item is ShapeItem.PathItem) {
                points.addAll(item.path.vertices)
            }
        }
    }
}

/**
 * A point on the arc from [from] to [to] that rises [lift] pixels above the higher end, at [u] from 0 to 1 (a quadratic
 * curve through the midpoint raised by [lift]).
 */
fun arcPoint(from: DoubleArray, to: DoubleArray, lift: Double, u: Double): DoubleArray {
    val controlX = (from[0] + to[0]) / 2
    val controlY = minOf(from[1], to[1]) - lift
    val weightFrom = (1 - u) * (1 - u)
    val weightControl = 2 * (1 - u) * u
    val weightTo = u * u
    return doubleArrayOf(
        weightFrom * from[0] + weightControl * controlX + weightTo * to[0],
        weightFrom * from[1] + weightControl * controlY + weightTo * to[1],
    )
}

/**
 * The flapping pose of flight at [phase] (radians): both wings between about 2 and 104 degrees (the designers' happy
 * jump flaps between these), the legs tucked, the body stretched as in their jump.
 */
fun flapPose(phase: Double): Pose {
    val angle = 53 + 51 * sin(phase)
    val pose = Pose()
    pose.set("wingR_rot.r", -angle)
    pose.set("wingL_front_rot.r", angle)
    pose.set("leg_R_rot.r", 6.0)
    pose.set("leg_L_rot.r", -6.0)
    pose.set("leg_R_move.p.y", -12.0)
    pose.set("leg_L_move.p.y", -12.0)
    pose.set("body_scale.s", 97.0, 104.0)
    return pose
}

/** A frame split in two: the parts drawn [behind] an element (clipped out of it) and the [front] parts drawn over it. */
class DepthSplit(val behind: List<RigOp>, val front: List<RigOp>)

/** Splits [frame]: the shapes of the parts named in [front] go in front, all the others behind (each keeps its order). */
fun splitDepth(frame: List<RigOp>, front: Set<String>): DepthSplit {
    val behind = ArrayList<RigOp>()
    val inFront = ArrayList<RigOp>()
    for (op in frame) {
        if (op.layer in front) {
            inFront.add(op)
        } else {
            behind.add(op)
        }
    }
    return DepthSplit(behind, inFront)
}

/** The near wing's reaching chain on the full-body rig: the body leans, then the near wing turns at the shoulder. */
val NEAR_WING_REACH: List<Joint> = listOf(
    Joint("body_lean.r", "body_lean", -12.0, 12.0),
    Joint("wingL_front_rot.r", "wingL_front_rot", -80.0, 195.0),
)
