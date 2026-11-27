package com.localingo.model.app.rig

// GuidePlanner.kt
//
// What this file does: it is the planner of Gallito's guide: it finds where he stands to show the learner an element of
// the screen (a button). It tries places beside the element's corners and behind its top edge, nearest first; for each
// it solves the reach of his near wing (Reach, RigMotion.kt), measures his real drawing in that pose, and keeps the
// first place where nothing of him covers a text or an icon and all of him is on the screen. His parts behind the
// element are hidden by it (the view clips them out of its shape), so they may lie over the element's own label; the
// reaching wing is drawn in front and may not. He is either all beside the element or cleanly behind it, his eyes over
// its top edge. When no place is free it gives back null and no hint plays.
//
// How it fits: the view (GallitoLayer, GallitoAnchor) reads the boxes from its views into a GuideScene and asks plan;
// the guide's motion (GuideMotion.kt) plays the plan.

import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * What the planner reads from the screen: the [element] Gallito guides to and its corner [radius], the boxes of the
 * texts and icons he must not cover ([avoid]), and the [screen] he must stay on; all in the layer's pixels.
 */
class GuideScene(val element: Box, val radius: Double, val avoid: List<Box>, val screen: Box)

/** One filled part of his drawing on the screen ([box]), and whether it is drawn in [front] of the element. */
class Part(val box: Box, val front: Boolean)

/**
 * A chosen place:
 * - [place]: where the drawing goes;
 * - [pose]: the reach; [pressed]: the reach pushed into the element (the tap);
 * - [touch]: the screen point the wing touches (or points at, from farther away); [left]: canvas pixels between the
 *   wing's tip and that point;
 * - [parts]: his drawing there, kept to check the place again after a scroll.
 */
class GuidePlan(
    val place: Placement,
    val pose: Pose,
    val pressed: Pose,
    val touch: DoubleArray,
    val left: Double,
    val parts: List<Part>,
) {
    /** The same plan moved by ([dx], [dy]) screen pixels (the element scrolled with the page). */
    fun moved(dx: Double, dy: Double): GuidePlan {
        val movedParts = ArrayList<Part>()
        for (part in parts) {
            movedParts.add(Part(part.box.moved(dx, dy), part.front))
        }
        return GuidePlan(place.moved(dx, dy), pose, pressed, doubleArrayOf(touch[0] + dx, touch[1] + dy), left,
            movedParts)
    }
}

// A point he may touch on the element ([x], [y]), and whether it is on the element's [left] side (he then stands left
// of it, mirrored).
private class Touch(val x: Double, val y: Double, val left: Boolean)

// How far the shoulder stands from the touch point, in wing lengths: touching (with room to bend), then pointing from
// free space when no touching place is free.
private val DISTANCES: DoubleArray = doubleArrayOf(0.7, 1.6, 2.4)

// The directions of the shoulder from the touch point ("out" on his side, then down), of unit length: above and out
// first.
private val DIRECTIONS: List<DoubleArray> = listOf(
    doubleArrayOf(0.75, -0.65), doubleArrayOf(0.95, -0.2), doubleArrayOf(0.35, -0.95),
    doubleArrayOf(0.75, 0.65), doubleArrayOf(0.95, 0.2),
)

// His sizes, as parts of the scale asked for: full, then 85 and 70 percent.
private val SIZES: DoubleArray = doubleArrayOf(1.0, 0.85, 0.7)

// A shared area below a hundredth of a square pixel is rounding, not cover.
private const val COVER_EPSILON: Double = 0.01

// The parts that are his eyes: while the element hides some of him, they stay over its top edge.
private val EYES: Set<String> = setOf("sclera_L", "sclera_R")

/**
 * Plans places for the rest pose of [rig] (a full-body file at its first frame), reaching with [reach]; the parts named
 * in [front] are drawn in front of the element. Making a planner measures the shoulder, the wing and the body once.
 */
class GuidePlanner(val rig: RigEvaluator, private val reach: Reach, val front: Set<String>) {

    // The shoulder (the pivot of the chain's last joint) at rest, in canvas pixels.
    private val shoulder: DoubleArray = restShoulder()

    /** The wing's length at rest, shoulder to tip, in canvas pixels. */
    val wing: Double = restWingLength()

    // The box of the parts drawn behind the element at rest: a quick first test of a place.
    private val body: Box = restBody()

    /** His height at rest in canvas pixels (comb to feet): the view scales him by it. */
    val height: Double = body.bottom - body.top

    /** The centre of his body at rest in canvas pixels: the point a flight carries. */
    val center: DoubleArray = doubleArrayOf((body.left + body.right) / 2, (body.top + body.bottom) / 2)

    // The shoulder at rest: the anchor of the chain's last bone, carried by its matrix.
    private fun restShoulder(): DoubleArray {
        val bone = reach.chain[reach.chain.size - 1].bone
        val matrix = rig.matrix(bone) as Affine
        val anchor = rig.anchor(bone) as DoubleArray
        return doubleArrayOf(matrix.x(anchor[0], anchor[1]), matrix.y(anchor[0], anchor[1]))
    }

    // The distance from the shoulder to the wing's tip at rest.
    private fun restWingLength(): Double {
        val tip = reach.tipAt(Pose())
        return hypot(tip[0] - shoulder[0], tip[1] - shoulder[1])
    }

    // The box around every part drawn behind the element, at rest.
    private fun restBody(): Box {
        val boxes = ArrayList<Box>()
        for (op in rig.frame(0.0)) {
            if (op.layer in front) {
                continue
            }
            val box = boundsOf(op)
            if (box != null) {
                boxes.add(box)
            }
        }
        return unionOf(boxes)
    }

    /**
     * The first free place for [scene] at [scale] (screen pixels per canvas pixel), or, where none is free, at a smaller
     * scale (the plan's placement says which), with a tap [tap] screen pixels deep. Null when every place covers a text
     * or an icon or leaves the screen.
     */
    fun plan(scene: GuideScene, scale: Double, tap: Double): GuidePlan? {
        val touches = touchPoints(scene.element, scene.radius)
        // Touching before pointing; at each distance his full size first, then smaller where the screen is crowded.
        for (far in DISTANCES) {
            for (size in SIZES) {
                for (touch in touches) {
                    for (direction in DIRECTIONS) {
                        val plan = tryPlace(scene, scale * size, tap, far, touch, direction)
                        if (plan != null) {
                            return plan
                        }
                    }
                }
            }
        }
        return null
    }

    /** True when [plan] covers nothing of [scene] and stays on its screen (checked again after a scroll). */
    fun free(plan: GuidePlan, scene: GuideScene): Boolean {
        for (part in plan.parts) {
            if (!part.box.inside(scene.screen) || covers(part.box, part.front, scene)) {
                return false
            }
        }
        return true
    }

    // One candidate: the shoulder [far] wing lengths from the point [at], in [direction] ("out" on his side, then down);
    // null when it covers text, leaves the screen or (close up) cannot touch.
    private fun tryPlace(
        scene: GuideScene,
        scale: Double,
        tap: Double,
        far: Double,
        at: Touch,
        direction: DoubleArray,
    ): GuidePlan? {
        val touch = doubleArrayOf(at.x, at.y)
        // Unmirrored, his near wing reaches to the screen's left, so he stands right of a point on the element's right
        // and, mirrored, left of one on its left; "out" is then +x or -x on the screen.
        val mirror = at.left
        var out = 1.0
        if (mirror) {
            out = -1.0
        }
        val span = far * wing * scale
        val shoulderScreenX = touch[0] + out * direction[0] * span
        val shoulderScreenY = touch[1] + direction[1] * span
        var shoulderX = shoulder[0]
        if (mirror) {
            shoulderX = rig.comp.width - shoulder[0]
        }
        val place = Placement(shoulderScreenX - shoulderX * scale, shoulderScreenY - shoulder[1] * scale, scale, mirror,
            rig.comp.width)
        // The body at rest, shrunk by a sixth on each side (his outline is round), as a quick first test.
        val rough = place.box(body)
        val inset = (rough.right - rough.left) / 6
        if (!rough.inside(scene.screen)) {
            return null
        }
        val core = Box(rough.left + inset, rough.top + inset, rough.right - inset, rough.bottom - inset)
        if (covers(core, false, scene)) {
            return null
        }
        val pose = Pose()
        val left = reach.solve(pose, place.canvas(touch[0], touch[1]))
        // Close up he must touch (within two screen pixels); farther away he points.
        if (far < 1.0 && left * scale > 2.0) {
            return null
        }
        val parts = ArrayList<Part>()
        val eyes = ArrayList<Box>()
        for (op in rig.frame(0.0, pose)) {
            val box = boundsOf(op)
            if (box != null) {
                parts.add(Part(place.box(box), op.layer in front))
                if (op.layer in EYES) {
                    eyes.add(place.box(box))
                }
            }
        }
        for (part in parts) {
            if (!part.box.inside(scene.screen) || covers(part.box, part.front, scene)) {
                return null
            }
        }
        if (!cleanlyPlaced(parts, eyes, scene)) {
            return null
        }
        // The tap pushes the tip [tap] pixels from the touch point toward the element's centre.
        val element = scene.element
        val dx = (element.left + element.right) / 2 - touch[0]
        val dy = (element.top + element.bottom) / 2 - touch[1]
        val distance = hypot(dx, dy).coerceAtLeast(1.0)
        val pressed = Pose().combinedWith(pose)
        reach.solve(pressed, place.canvas(touch[0] + dx / distance * tap, touch[1] + dy / distance * tap))
        return GuidePlan(place, pose, pressed, touch, left, parts)
    }

    // True when he stands all beside the element of [scene] or cleanly behind it: [parts] is his drawing there, [eyes]
    // the boxes of his eyes. When the element hides a part of him, his eyes are over its top edge, and every part of
    // him (but those drawn in front) that reaches lower than that edge lies between its sides (inside its round
    // corners) and over its bottom: the element hides him as a wall would, and never all of him but a wing.
    private fun cleanlyPlaced(parts: List<Part>, eyes: List<Box>, scene: GuideScene): Boolean {
        val element = scene.element
        // Whether the element hides any part of him at all.
        var hidden = false
        for (part in parts) {
            if (part.front) {
                continue
            }
            if (part.box.overlap(element) > COVER_EPSILON) {
                hidden = true
            }
        }
        if (!hidden) {
            return true
        }
        // Behind it: his eyes show over its top edge.
        if (eyes.isEmpty()) {
            return false
        }
        for (eye in eyes) {
            if (eye.bottom > element.top) {
                return false
            }
        }
        // And what is lower than its top edge stays within its straight sides and above its bottom.
        val corner = scene.radius.coerceIn(0.0, minOf(element.right - element.left, element.bottom - element.top) / 2)
        for (part in parts) {
            if (part.front || part.box.bottom <= element.top) {
                continue
            }
            if (part.box.left < element.left + corner || part.box.right > element.right - corner) {
                return false
            }
            if (part.box.bottom > element.bottom) {
                return false
            }
        }
        return true
    }

    // True when [box] covers a text or an icon of [scene]. A part behind the element ([front] false) is hidden where the
    // element is, so the area it shares with a text inside the element does not count.
    private fun covers(box: Box, front: Boolean, scene: GuideScene): Boolean {
        for (avoided in scene.avoid) {
            var hidden = 0.0
            if (!front) {
                val behindElement = box.clip(scene.element)
                if (behindElement != null) {
                    hidden = behindElement.overlap(avoided)
                }
            }
            if (box.overlap(avoided) - hidden > COVER_EPSILON) {
                return true
            }
        }
        return false
    }
}

// The points he may touch on the element [element], in order of preference, right and left in turn: the top corners,
// then points of the top edge at 85, 70 and 55 percent of its width from either end (a wide button leaves no room beside
// it, so he stands behind it, his body hidden by it), then the bottom corners. A corner's point is at 45 degrees on its
// round outline: 1 - sqrt(1/2) is how far, per unit of radius, it lies inside the box's square corner on both axes. A
// radius larger than half a side is a pill's, and is limited to that.
private fun touchPoints(element: Box, radius: Double): List<Touch> {
    val r = radius.coerceIn(0.0, minOf(element.right - element.left, element.bottom - element.top) / 2)
    val k = r * (1 - sqrt(0.5))
    return listOf(
        Touch(element.right - k, element.top + k, false),
        Touch(element.left + k, element.top + k, true),
        Touch(edgePoint(element, r, 0.85), element.top, false),
        Touch(edgePoint(element, r, 0.15), element.top, true),
        Touch(edgePoint(element, r, 0.7), element.top, false),
        Touch(edgePoint(element, r, 0.3), element.top, true),
        Touch(edgePoint(element, r, 0.55), element.top, false),
        Touch(edgePoint(element, r, 0.45), element.top, true),
        Touch(element.right - k, element.bottom - k, false),
        Touch(element.left + k, element.bottom - k, true),
    )
}

// The x of a point of the top edge of [element] at [fraction] of its width, kept on its straight part (between the
// round corners of radius [r]).
private fun edgePoint(element: Box, r: Double, fraction: Double): Double {
    return (element.left + fraction * (element.right - element.left)).coerceIn(element.left + r, element.right - r)
}
