package com.localingo.gallito.engine

// RigEvaluator.kt
//
// What this file does: it turns a rig file, a frame and a pose into the list of filled shapes to draw (a "frame"): each
// shape's cubic paths in canvas pixels, its color and opacity, its fill rule, and the masks that clip it (a mask's
// outline at that frame: Gallito v2's soft body moves the outline that clips his eyes and belly), bottom shape first,
// the way Lottie computes the same file. It draws nothing itself. It also gives any bone's matrix and anchor, for the
// reach and for placing things on Gallito. A pose's channels replace the file's values of the same name (a slant too:
// "<name>.sk" and "<name>.sa"); everything else is the file's own animation at that frame.
//
// How it fits: ClipPainter asks it for the shapes of each frame and draws them on a Canvas with RigCanvas. The
// pipeline's Python copy of it is gallito3d/tools/lottie_reader.py (Comp.frame): the two draw the same shapes.

import kotlin.math.atan2

/** A path in canvas pixels: the start point (x, y), then 6 numbers for each cubic segment (control 1, control 2, end). */
internal class RigPath(val coords: DoubleArray, val closed: Boolean)

/**
 * One filled shape: the name of its part's [layer], its [paths], its color ([red], [green], [blue] from 0 to 1) and
 * [alpha] (0 to 1), its fill rule ([evenOdd], else nonzero), and the [masks] that clip it (each mask is a list of paths).
 */
internal class RigOp(
    val layer: String,
    val paths: List<RigPath>,
    val red: Double,
    val green: Double,
    val blue: Double,
    val alpha: Double,
    val evenOdd: Boolean,
    val masks: List<List<RigPath>>,
)

/** Draws and measures the file [comp]. */
internal class RigEvaluator(val comp: RigComp) {

    /** The shapes of frame [t] (counted from the file's first frame) in [pose], the bottom one first. */
    fun frame(t: Double, pose: Pose = Pose()): List<RigOp> {
        val out = ArrayList<RigOp>()
        drawComposition(comp.layers, comp.inPoint + t, Affine.IDENTITY, 1.0, emptyList(), pose, out)
        return out
    }

    /**
     * The matrix of the layer named [name] (a bone or a part), in canvas pixels, at frame [t] in [pose]. It looks in the
     * root layers first, then inside the precompositions. Null when no layer has that name.
     */
    fun matrix(name: String, t: Double = 0.0, pose: Pose = Pose()): Affine? {
        return findMatrix(comp.layers, name, comp.inPoint + t, Affine.IDENTITY, pose)
    }

    /**
     * Where Gallito's attach point [name] is at frame [t] in [pose]: an array (x, y, angle) in canvas pixels and
     * degrees (the angle of the bone that carries it, clockwise), or null when the file has no such point. Every
     * Gallito file has the points "beak", "wing_L_tip", "wing_R_tip", "foot_L" and "foot_R" (null layers named
     * attach_<name>, written by the 3D pipeline), so a later feature can pin a carried object to one of them.
     */
    fun attachPoint(name: String, t: Double = 0.0, pose: Pose = Pose()): DoubleArray? {
        val placed = matrix("attach_$name", t, pose)
        if (placed == null) {
            return null
        }
        val angle = Math.toDegrees(atan2(placed.b, placed.a))
        return doubleArrayOf(placed.e, placed.f, angle)
    }

    /** The anchor point of the layer named [name] in its own space (where a bone turns), or null when there is none. */
    fun anchor(name: String, t: Double = 0.0, pose: Pose = Pose()): DoubleArray? {
        for (layer in comp.allLayers()) {
            if (layer.name == name) {
                val value = channelValue(pose, "$name.a", layer.transform.anchor, comp.inPoint + t)
                if (value == null) {
                    return doubleArrayOf(0.0, 0.0)
                }
                return value
            }
        }
        return null
    }

    // The matrix of the layer [name] among [layers] (and the compositions they hold), under the matrix [outer].
    private fun findMatrix(layers: List<RigLayer>, name: String, frame: Double, outer: Affine, pose: Pose): Affine? {
        val byIndex = layersByIndex(layers)
        for (layer in layers) {
            if (layer.name == name) {
                return outer.multiply(layerMatrix(layer, byIndex, frame, pose))
            }
        }
        for (layer in layers) {
            if (layer.type != 0) {
                continue
            }
            val inner = comp.assets[layer.ref]
            if (inner == null) {
                continue
            }
            val found = findMatrix(inner, name, frame, outer.multiply(layerMatrix(layer, byIndex, frame, pose)), pose)
            if (found != null) {
                return found
            }
        }
        return null
    }

    // The layers of one composition by their index (a later layer with the same index wins, as in a map).
    private fun layersByIndex(layers: List<RigLayer>): Map<Int, RigLayer> {
        val byIndex = LinkedHashMap<Int, RigLayer>()
        for (layer in layers) {
            byIndex[layer.index] = layer
        }
        return byIndex
    }

    // The matrix of a layer within its composition: its own transform after its parent's, up the chain of parents.
    private fun layerMatrix(layer: RigLayer, byIndex: Map<Int, RigLayer>, frame: Double, pose: Pose): Affine {
        val own = transformAt(layer.name, layer.transform, frame, pose)
        val parentIndex = layer.parent
        if (parentIndex == null) {
            return own
        }
        val parent = byIndex[parentIndex]
        if (parent == null) {
            return own
        }
        return layerMatrix(parent, byIndex, frame, pose).multiply(own)
    }

    // The matrix of one transform named [name]: the pose's channels first ("name.r"), then the file's values at [frame].
    private fun transformAt(name: String, transform: Transform, frame: Double, pose: Pose): Affine {
        var anchor = channelValue(pose, "$name.a", transform.anchor, frame)
        if (anchor == null) {
            anchor = doubleArrayOf(0.0, 0.0)
        }
        var scale = channelValue(pose, "$name.s", transform.scale, frame)
        if (scale == null) {
            scale = doubleArrayOf(100.0, 100.0)
        }
        var rotation = channelValue(pose, "$name.r", transform.rotation, frame)
        if (rotation == null) {
            rotation = doubleArrayOf(0.0)
        }
        var position = channelValue(pose, "$name.p", transform.position, frame)
        if (position == null) {
            position = doubleArrayOf(0.0, 0.0)
        }
        // A copy of two numbers, so one axis can be set alone below without changing the file's value.
        val point = position.copyOf(2)
        // One axis of the position may be set alone, by the pose or by a split position of the file.
        val x = axisValue(pose, "$name.p.x", transform.x, frame)
        if (x != null) {
            point[0] = x
        }
        val y = axisValue(pose, "$name.p.y", transform.y, frame)
        if (y != null) {
            point[1] = y
        }
        // The slant: the pose's, else the file's (the designers' files have none), else none.
        var skew = channelValue(pose, "$name.sk", transform.skew, frame)
        if (skew == null) {
            skew = doubleArrayOf(0.0)
        }
        var skewAxis = channelValue(pose, "$name.sa", transform.skewAxis, frame)
        if (skewAxis == null) {
            skewAxis = doubleArrayOf(0.0)
        }
        return transformMatrix(anchor, point, scale, rotation[0], skew[0], skewAxis[0])
    }

    // One axis set alone: the pose's [channel] when it sets it, else the file's split axis [prop] at [frame]; null when
    // neither says.
    private fun axisValue(pose: Pose, channel: String, prop: Prop?, frame: Double): Double? {
        val posed = pose.valueOf(channel)
        if (posed != null) {
            return posed[0]
        }
        if (prop != null) {
            return prop.valueAt(frame)[0]
        }
        return null
    }

    // The pose's value of [channel], else the value of [prop] at [frame], else null.
    private fun channelValue(pose: Pose, channel: String, prop: Prop?, frame: Double): DoubleArray? {
        val posed = pose.valueOf(channel)
        if (posed != null) {
            return posed
        }
        if (prop != null) {
            return prop.valueAt(frame)
        }
        return null
    }

    // The opacity (0 to 1) of the transform named [name]: 1 without a transform.
    private fun opacityOf(name: String, transform: Transform?, frame: Double, pose: Pose): Double {
        if (transform == null) {
            return 1.0
        }
        var opacity = channelValue(pose, "$name.o", transform.opacity, frame)
        if (opacity == null) {
            opacity = doubleArrayOf(100.0)
        }
        return opacity[0] / 100.0
    }

    // Draws the layers of one composition into [out], the bottom layer (the last in the file) first. [outer] and
    // [alpha] are those of the composition; [masks] clip everything drawn.
    private fun drawComposition(
        layers: List<RigLayer>,
        frame: Double,
        outer: Affine,
        alpha: Double,
        masks: List<List<RigPath>>,
        pose: Pose,
        out: MutableList<RigOp>,
    ) {
        val byIndex = layersByIndex(layers)
        for (index in layers.indices.reversed()) {
            val layer = layers[index]
            // A bone draws nothing, and a layer is drawn only between its first and last frame.
            if (layer.type == 3 || frame < layer.inPoint || frame >= layer.outPoint) {
                continue
            }
            val matrix = outer.multiply(layerMatrix(layer, byIndex, frame, pose))
            val layerAlpha = alpha * opacityOf(layer.name, layer.transform, frame, pose)
            if (layerAlpha <= 0.001) {
                continue
            }
            // The layer's own masks join the ones it is drawn in; each outline as it is at this frame.
            val layerMasks = ArrayList<List<RigPath>>(masks)
            for (mask in layer.masks) {
                layerMasks.add(listOf(toPath(mask.pathAt(frame), matrix)))
            }
            if (layer.type == 4) {
                drawItems(layer.name, layer.shapes, matrix, layerAlpha, frame, layerMasks, pose, out)
            } else {
                val inner = comp.assets[layer.ref]
                if (inner == null) {
                    throw IllegalArgumentException("no composition ${layer.ref}")
                }
                // A precomposition is clipped to its own width and height: a box from corner to corner, each side a
                // cubic segment whose first control point is the corner it starts from and whose second is its end.
                val corners = listOf(
                    doubleArrayOf(0.0, 0.0), doubleArrayOf(layer.width, 0.0), doubleArrayOf(layer.width, layer.height),
                    doubleArrayOf(0.0, layer.height), doubleArrayOf(0.0, 0.0),
                )
                val box = DoubleArray(2 + 6 * 4)
                box[0] = matrix.x(0.0, 0.0)
                box[1] = matrix.y(0.0, 0.0)
                for (side in 1..4) {
                    val end = corners[side]
                    val start = corners[side - 1]
                    val at = 2 + 6 * (side - 1)
                    box[at] = matrix.x(start[0], start[1])
                    box[at + 1] = matrix.y(start[0], start[1])
                    box[at + 2] = matrix.x(end[0], end[1])
                    box[at + 3] = matrix.y(end[0], end[1])
                    box[at + 4] = matrix.x(end[0], end[1])
                    box[at + 5] = matrix.y(end[0], end[1])
                }
                val innerMasks = ArrayList<List<RigPath>>(layerMasks)
                innerMasks.add(listOf(RigPath(box, true)))
                drawComposition(inner, frame, matrix, layerAlpha, innerMasks, pose, out)
            }
        }
    }

    // Draws a list of shape items of the part [layer] into [out], and gives back their paths. A fill paints every path
    // before it in the same list, the paths of the groups before it included. Items earlier in the list are on top, so
    // the drawn units (a fill, or a group's shapes) are added to [out] from the last to the first.
    private fun drawItems(
        layer: String,
        items: List<ShapeItem>,
        matrix: Affine,
        alpha: Double,
        frame: Double,
        masks: List<List<RigPath>>,
        pose: Pose,
        out: MutableList<RigOp>,
    ): List<RigPath> {
        val paths = ArrayList<RigPath>()
        val units = ArrayList<List<RigOp>>()
        for (item in items) {
            if (item is ShapeItem.PathItem) {
                paths.add(toPath(item.pathAt(frame), matrix))
            } else if (item is ShapeItem.Group) {
                val key = "$layer>${item.name}"
                var groupMatrix = matrix
                val groupTransform = item.transform
                if (groupTransform != null) {
                    groupMatrix = matrix.multiply(transformAt(key, groupTransform, frame, pose))
                }
                val groupAlpha = alpha * opacityOf(key, item.transform, frame, pose)
                val groupOps = ArrayList<RigOp>()
                paths.addAll(drawItems(layer, item.items, groupMatrix, groupAlpha, frame, masks, pose, groupOps))
                units.add(groupOps)
            } else if (item is ShapeItem.Fill) {
                val color = item.color.valueAt(frame)
                val fillAlpha = alpha * item.opacity.valueAt(frame)[0] / 100.0
                if (paths.isNotEmpty() && fillAlpha > 0.001) {
                    val op = RigOp(layer, ArrayList(paths), color[0], color[1], color[2], fillAlpha, item.evenOdd, masks)
                    units.add(listOf(op))
                }
            }
        }
        for (index in units.indices.reversed()) {
            out.addAll(units[index])
        }
        return paths
    }

    // A path of the file carried into canvas pixels by [matrix].
    private fun toPath(path: PathData, matrix: Affine): RigPath {
        val count = path.count
        // A closed path has a segment back to its first point.
        var segments = count - 1
        if (path.closed) {
            segments = count
        }
        val coords = DoubleArray(2 + 6 * maxOf(segments, 0))
        coords[0] = matrix.x(path.vertexX(0), path.vertexY(0))
        coords[1] = matrix.y(path.vertexX(0), path.vertexY(0))
        for (segment in 0 until segments) {
            // The segment goes from vertex number "segment" to the next one (the first one again, for the last segment
            // of a closed path).
            val next = (segment + 1) % count
            val control1X = path.vertexX(segment) + path.outX(segment)
            val control1Y = path.vertexY(segment) + path.outY(segment)
            val control2X = path.vertexX(next) + path.inX(next)
            val control2Y = path.vertexY(next) + path.inY(next)
            val at = 2 + 6 * segment
            coords[at] = matrix.x(control1X, control1Y)
            coords[at + 1] = matrix.y(control1X, control1Y)
            coords[at + 2] = matrix.x(control2X, control2Y)
            coords[at + 3] = matrix.y(control2X, control2Y)
            coords[at + 4] = matrix.x(path.vertexX(next), path.vertexY(next))
            coords[at + 5] = matrix.y(path.vertexX(next), path.vertexY(next))
        }
        return RigPath(coords, path.closed)
    }
}
