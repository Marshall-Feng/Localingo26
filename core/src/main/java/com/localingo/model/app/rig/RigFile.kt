package com.localingo.model.app.rig

// RigFile.kt
//
// What this file does: it reads one of the designers' Gallito files (a Lottie JSON animation, as their Figma plugin
// writes it) into plain data the rig engine uses: compositions of layers. A null layer is a bone (a transform with no
// drawing), a shape layer is a drawn part (groups of cubic paths and fills), and a precomposition layer holds another
// composition. It reads exactly the features the Gallito files use: transforms with animated or still values (a
// position may be split into x and y, and a transform may slant: skew), linear, eased and hold keyframes, paths (still,
// or animated: the same points moving from key to key, as the 3D pipeline writes the beak), fills, and masks in "add"
// mode.
// Anything else fails with a message that names it, so a new feature is never drawn wrong in silence.
//
// How it fits: the view reads each file from res/raw with readRig (RigDrawable); the evaluator (RigEvaluator.kt) draws
// a RigComp, and the poses (RigPose.kt) sample it.

import com.localingo.ai.framework.Json

/**
 * One keyframe: its [frame], its [value], whether it [hold]s until the next key, and its easing handles: [outX],
 * [outY] (the "o" of the file) and [inX], [inY] (the "i"), each with one number per dimension or one for all.
 */
class Key(
    val frame: Double,
    val value: DoubleArray,
    val hold: Boolean,
    val outX: DoubleArray,
    val outY: DoubleArray,
    val inX: DoubleArray,
    val inY: DoubleArray,
)

/** A property: its [keys] when it is animated, else its [still] value. A single number is an array of one. */
class Prop(val keys: List<Key>, val still: DoubleArray) {

    /** True when the property has keyframes. */
    val isAnimated: Boolean
        get() {
            return keys.isNotEmpty()
        }

    /** The value at [frame]: before the first key the first key's value, after the last key the last one's, eased between. */
    fun valueAt(frame: Double): DoubleArray {
        if (keys.isEmpty()) {
            return still
        }
        if (frame <= keys[0].frame) {
            return keys[0].value
        }
        for (index in 0 until keys.size - 1) {
            val key = keys[index]
            val next = keys[index + 1]
            if (frame < key.frame || frame >= next.frame) {
                continue
            }
            if (key.hold) {
                return key.value
            }
            val progress = (frame - key.frame) / (next.frame - key.frame)
            val result = DoubleArray(key.value.size)
            for (dimension in result.indices) {
                val eased = ease(progress, pick(key.outX, dimension), pick(key.outY, dimension),
                    pick(key.inX, dimension), pick(key.inY, dimension))
                // The next key may have fewer numbers; a missing one keeps this key's value.
                var end = key.value[dimension]
                if (dimension < next.value.size) {
                    end = next.value[dimension]
                }
                result[dimension] = key.value[dimension] + (end - key.value[dimension]) * eased
            }
            return result
        }
        return keys[keys.size - 1].value
    }

    // The easing number of [dimension]: an easing array may have one entry for all dimensions, so its last entry is
    // used when it is shorter.
    private fun pick(numbers: DoubleArray, dimension: Int): Double {
        return numbers[minOf(dimension, numbers.size - 1)]
    }
}

/**
 * A transform (a layer's "ks" or a group's "tr"). [x] and [y] are set instead of [position] when the file splits the
 * position into two properties. [skew] and [skewAxis] (degrees) slant the shape; the designers' files never set them,
 * the 3D pipeline's files do (a flat part seen at an angle is slanted).
 */
class Transform(
    val anchor: Prop?,
    val position: Prop?,
    val x: Prop?,
    val y: Prop?,
    val scale: Prop?,
    val rotation: Prop?,
    val opacity: Prop?,
    val skew: Prop? = null,
    val skewAxis: Prop? = null,
)

/**
 * A cubic path in its own space: its [vertices], with in and out tangents relative to them ([inTangents],
 * [outTangents]), open or [closed]. Each point is an array [x, y].
 */
class PathData(
    val vertices: List<DoubleArray>,
    val inTangents: List<DoubleArray>,
    val outTangents: List<DoubleArray>,
    val closed: Boolean,
)

/**
 * One keyframe of a path whose points change (an animated path): its [frame], its [path], whether it [hold]s until
 * the next key, and its easing handles ([outX], [outY], [inX], [inY]: one number, the same for every point).
 */
class PathKey(
    val frame: Double,
    val path: PathData,
    val hold: Boolean,
    val outX: Double,
    val outY: Double,
    val inX: Double,
    val inY: Double,
)

/** A shape item: a group (its items and transform), a path, or a fill. The three classes below are the only kinds. */
sealed class ShapeItem {
    /** A group named [name], with its [items] and its [transform] (null when it has none). */
    class Group(val name: String, val items: List<ShapeItem>, val transform: Transform?) : ShapeItem()

    /**
     * A path: [path] is its shape at the first frame (its only shape when it does not change), and [keys] are its
     * keyframes when its points change from frame to frame (empty otherwise). The Gallito files of the 3D pipeline
     * animate the beak this way: its outline changes as he turns.
     */
    class PathItem(val path: PathData, val keys: List<PathKey>) : ShapeItem() {

        /** The path at [frame]: before the first key the first key's path, after the last the last's, eased between. */
        fun pathAt(frame: Double): PathData {
            if (keys.isEmpty() || frame <= keys[0].frame) {
                return path
            }
            for (index in 0 until keys.size - 1) {
                val key = keys[index]
                val next = keys[index + 1]
                if (frame < key.frame || frame >= next.frame) {
                    continue
                }
                if (key.hold) {
                    return key.path
                }
                val progress = (frame - key.frame) / (next.frame - key.frame)
                val eased = ease(progress, key.outX, key.outY, key.inX, key.inY)
                return mixPaths(key.path, next.path, eased)
            }
            return keys[keys.size - 1].path
        }

        // The path a part of the way ([amount], 0 to 1) from [first] to [second], point by point. Both have the same
        // number of points (the file is read only when they do).
        private fun mixPaths(first: PathData, second: PathData, amount: Double): PathData {
            return PathData(
                mixPoints(first.vertices, second.vertices, amount),
                mixPoints(first.inTangents, second.inTangents, amount),
                mixPoints(first.outTangents, second.outTangents, amount),
                first.closed,
            )
        }

        // The points a part of the way ([amount]) from [first] to [second].
        private fun mixPoints(first: List<DoubleArray>, second: List<DoubleArray>, amount: Double): List<DoubleArray> {
            val mixed = ArrayList<DoubleArray>(first.size)
            for (index in first.indices) {
                val start = first[index]
                val end = second[index]
                mixed.add(doubleArrayOf(start[0] + (end[0] - start[0]) * amount, start[1] + (end[1] - start[1]) * amount))
            }
            return mixed
        }
    }

    /** A fill of [color] (red, green, blue from 0 to 1) and [opacity] (0 to 100), with the even-odd rule or nonzero. */
    class Fill(val color: Prop, val opacity: Prop, val evenOdd: Boolean) : ShapeItem()
}

/**
 * A layer: its [index] and [name], its [type] (3 is a bone, a null layer; 4 a drawn part, a shape layer; 0 a
 * precomposition), its [parent]'s index (or null), the frames it is shown ([inPoint] up to [outPoint]), its
 * [transform], its [shapes] and [masks], and for a precomposition the id [ref] of the composition it holds, clipped to
 * [width] x [height].
 */
class RigLayer(
    val index: Int,
    val name: String,
    val type: Int,
    val parent: Int?,
    val inPoint: Double,
    val outPoint: Double,
    val transform: Transform,
    val shapes: List<ShapeItem>,
    val masks: List<PathData>,
    val ref: String?,
    val width: Double,
    val height: Double,
)

/**
 * A whole file: its root [layers], its precompositions by id ([assets]), its canvas size ([width] x [height]), its
 * [frameRate] and its frames ([inPoint] up to [outPoint]).
 */
class RigComp(
    val layers: List<RigLayer>,
    val assets: Map<String, List<RigLayer>>,
    val width: Double,
    val height: Double,
    val frameRate: Double,
    val inPoint: Double,
    val outPoint: Double,
) {
    /** How many frames the file has. */
    val frames: Double
        get() {
            return outPoint - inPoint
        }

    /** Every layer of the file: the root layers, then the layers of each precomposition. */
    fun allLayers(): List<RigLayer> {
        val all = ArrayList<RigLayer>(layers)
        for (inner in assets.values) {
            all.addAll(inner)
        }
        return all
    }
}

/** Reads a Gallito file's JSON [text]. Throws IllegalArgumentException naming a feature the engine does not read. */
fun readRig(text: String): RigComp {
    val root = Json.parse(text)
    if (root !is Map<*, *>) {
        throw IllegalArgumentException("a rig file must be a JSON object")
    }
    // The precompositions: every asset that has layers, by its id.
    val assets = LinkedHashMap<String, List<RigLayer>>()
    val assetList = root["assets"]
    if (assetList is List<*>) {
        for (asset in assetList) {
            if (asset is Map<*, *> && asset["layers"] != null) {
                assets[asset["id"].toString()] = readLayers(asset["layers"])
            }
        }
    }
    return RigComp(readLayers(root["layers"]), assets, number(root["w"]), number(root["h"]), number(root["fr"]),
        number(root["ip"]), number(root["op"]))
}

// [value] as a number. Throws IllegalArgumentException when it is not one.
private fun number(value: Any?): Double {
    if (value !is Number) {
        throw IllegalArgumentException("a number is missing")
    }
    return value.toDouble()
}

// [value] as an array of numbers: one number gives an array of one.
private fun numbers(value: Any?): DoubleArray {
    if (value is Number) {
        return doubleArrayOf(value.toDouble())
    }
    if (value is List<*>) {
        val result = DoubleArray(value.size)
        for (index in value.indices) {
            result[index] = (value[index] as Number).toDouble()
        }
        return result
    }
    throw IllegalArgumentException("a value is not a number or a list of numbers: $value")
}

// The layers of a list.
private fun readLayers(value: Any?): List<RigLayer> {
    val result = ArrayList<RigLayer>()
    for (layer in value as List<*>) {
        result.add(readLayer(layer as Map<*, *>))
    }
    return result
}

// One layer. Throws IllegalArgumentException, naming the layer, for a feature the engine does not read.
private fun readLayer(map: Map<*, *>): RigLayer {
    var name = ""
    val nameValue = map["nm"]
    if (nameValue != null) {
        name = nameValue.toString()
    }
    val type = number(map["ty"]).toInt()
    if (type != 0 && type != 3 && type != 4) {
        throw IllegalArgumentException("layer $name: type $type is not read")
    }
    // Track mattes ("tt"), time remapping ("tm") and effects ("ef") are not read.
    for (key in listOf("tt", "tm", "ef")) {
        if (map[key] != null) {
            throw IllegalArgumentException("layer $name: $key")
        }
    }
    val masks = ArrayList<PathData>()
    val maskList = map["masksProperties"]
    if (maskList is List<*>) {
        for (mask in maskList) {
            val maskMap = mask as Map<*, *>
            // Only "add" masks that are not inverted.
            if (maskMap["mode"] != "a" || maskMap["inv"] == true) {
                throw IllegalArgumentException("layer $name: mask mode")
            }
            masks.add(readPath((maskMap["pt"] as Map<*, *>)["k"] as Map<*, *>))
        }
    }
    val index = number(map["ind"]).toInt()
    var parent: Int? = null
    val parentValue = map["parent"]
    if (parentValue is Number) {
        parent = parentValue.toInt()
    }
    val inPoint = number(map["ip"])
    val outPoint = number(map["op"])
    val transform = readTransform(map["ks"] as Map<*, *>)
    val shapes = ArrayList<ShapeItem>()
    val shapeList = map["shapes"]
    if (shapeList is List<*>) {
        for (shape in shapeList) {
            shapes.add(readShape(shape as Map<*, *>))
        }
    }
    var ref: String? = null
    val refValue = map["refId"]
    if (refValue != null) {
        ref = refValue.toString()
    }
    return RigLayer(index, name, type, parent, inPoint, outPoint, transform, shapes, masks, ref,
        numberOrZero(map["w"]), numberOrZero(map["h"]))
}

// [value] as a number, or 0 when it is not one.
private fun numberOrZero(value: Any?): Double {
    if (value is Number) {
        return value.toDouble()
    }
    return 0.0
}

// A transform. A split position keeps x and y as two properties ({"s": true, "x": ..., "y": ...}).
private fun readTransform(map: Map<*, *>): Transform {
    val positionValue = map["p"]
    var positionMap: Map<*, *>? = null
    if (positionValue is Map<*, *>) {
        positionMap = positionValue
    }
    val split = positionMap != null && positionMap["s"] == true
    val anchor = readProp(map["a"])
    var position: Prop? = null
    var x: Prop? = null
    var y: Prop? = null
    // "split" is true only with a position object, so the compiler knows positionMap is not null here.
    if (split) {
        x = readProp(positionMap["x"])
        y = readProp(positionMap["y"])
    } else {
        position = readProp(positionMap)
    }
    val scale = readProp(map["s"])
    val rotation = readProp(map["r"])
    val opacity = readProp(map["o"])
    val skew = readProp(map["sk"])
    val skewAxis = readProp(map["sa"])
    return Transform(anchor, position, x, y, scale, rotation, opacity, skew, skewAxis)
}

// A property, or null when there is none. A property whose "a" is 1 is animated: its "k" is a list of keyframes.
private fun readProp(value: Any?): Prop? {
    if (value !is Map<*, *>) {
        return null
    }
    val animated = value["a"]
    if (animated !is Number || animated.toInt() != 1) {
        return Prop(emptyList(), numbers(value["k"]))
    }
    val keys = ArrayList<Key>()
    for (key in value["k"] as List<*>) {
        val keyMap = key as Map<*, *>
        val outHandle = keyMap["o"]
        val inHandle = keyMap["i"]
        val frame = number(keyMap["t"])
        val start = numbers(keyMap["s"])
        val holdValue = keyMap["h"]
        val hold = holdValue is Number && holdValue.toInt() == 1
        // A key without "o" and "i" is the last one (its easing is never used); a linear curve stands in for it.
        var outX = doubleArrayOf(0.0)
        var outY = doubleArrayOf(0.0)
        if (outHandle is Map<*, *>) {
            outX = numbers(outHandle["x"])
            outY = numbers(outHandle["y"])
        }
        var inX = doubleArrayOf(1.0)
        var inY = doubleArrayOf(1.0)
        if (inHandle is Map<*, *>) {
            inX = numbers(inHandle["x"])
            inY = numbers(inHandle["y"])
        }
        keys.add(Key(frame, start, hold, outX, outY, inX, inY))
    }
    return Prop(keys, keys[0].value)
}

// A path: its vertices ("v"), in tangents ("i"), out tangents ("o"), and whether it is closed ("c").
private fun readPath(map: Map<*, *>): PathData {
    return PathData(readPoints(map, "v"), readPoints(map, "i"), readPoints(map, "o"), map["c"] == true)
}

// The keyframes of an animated path: each key's "s" holds one path. Throws IllegalArgumentException when a key has a
// different number of points from the first key (the points could not be mixed).
private fun readPathKeys(list: List<*>): List<PathKey> {
    val keys = ArrayList<PathKey>()
    for (key in list) {
        val keyMap = key as Map<*, *>
        val path = readPath((keyMap["s"] as List<*>)[0] as Map<*, *>)
        if (keys.isNotEmpty() && path.vertices.size != keys[0].path.vertices.size) {
            throw IllegalArgumentException("an animated path changes its number of points")
        }
        val holdValue = keyMap["h"]
        val hold = holdValue is Number && holdValue.toInt() == 1
        // A key without "o" and "i" moves in a straight line to the next key (as for the other properties).
        var outX = 0.0
        var outY = 0.0
        val outHandle = keyMap["o"]
        if (outHandle is Map<*, *>) {
            outX = numbers(outHandle["x"])[0]
            outY = numbers(outHandle["y"])[0]
        }
        var inX = 1.0
        var inY = 1.0
        val inHandle = keyMap["i"]
        if (inHandle is Map<*, *>) {
            inX = numbers(inHandle["x"])[0]
            inY = numbers(inHandle["y"])[0]
        }
        keys.add(PathKey(number(keyMap["t"]), path, hold, outX, outY, inX, inY))
    }
    if (keys.isEmpty()) {
        throw IllegalArgumentException("an animated path has no keyframes")
    }
    return keys
}

// The points of the list [key] of [map].
private fun readPoints(map: Map<*, *>, key: String): List<DoubleArray> {
    val points = ArrayList<DoubleArray>()
    for (point in map[key] as List<*>) {
        points.add(numbers(point))
    }
    return points
}

// One shape item: a group ("gr"), a path ("sh") or a fill ("fl"). Throws IllegalArgumentException for anything else.
private fun readShape(map: Map<*, *>): ShapeItem {
    val type = map["ty"]
    if (type == "gr") {
        var name = ""
        val nameValue = map["nm"]
        if (nameValue != null) {
            name = nameValue.toString()
        }
        // The group's items; its transform is the item of type "tr" (the first one), the rest are its shapes.
        val items = ArrayList<Map<*, *>>()
        for (item in map["it"] as List<*>) {
            items.add(item as Map<*, *>)
        }
        var transformItem: Map<*, *>? = null
        for (item in items) {
            if (item["ty"] == "tr") {
                transformItem = item
                break
            }
        }
        val children = ArrayList<ShapeItem>()
        for (item in items) {
            if (item["ty"] != "tr") {
                children.add(readShape(item))
            }
        }
        var transform: Transform? = null
        if (transformItem != null) {
            transform = readTransform(transformItem)
        }
        return ShapeItem.Group(name, children, transform)
    }
    if (type == "sh") {
        val keyframes = map["ks"] as Map<*, *>
        val animated = keyframes["a"]
        if (animated is Number && animated.toInt() == 1) {
            val keys = readPathKeys(keyframes["k"] as List<*>)
            return ShapeItem.PathItem(keys[0].path, keys)
        }
        return ShapeItem.PathItem(readPath(keyframes["k"] as Map<*, *>), emptyList())
    }
    if (type == "fl") {
        val rule = map["r"]
        return ShapeItem.Fill(readProp(map["c"]) as Prop, readProp(map["o"]) as Prop, rule is Number && rule.toInt() == 2)
    }
    throw IllegalArgumentException("shape item $type is not read")
}
