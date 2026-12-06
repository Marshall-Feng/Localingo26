package com.localingo.gallito.engine

// RigFile.kt
//
// What this file does: it reads one of the designers' Gallito files (a Lottie JSON animation, as their Figma plugin
// writes it) into plain data the rig engine uses: compositions of layers. A null layer is a bone (a transform with no
// drawing), a shape layer is a drawn part (groups of cubic paths and fills), and a precomposition layer holds another
// composition. It reads exactly the features the Gallito files use: transforms with animated or still values (a
// position may be split into x and y, and a transform may slant: skew), linear, eased and hold keyframes, paths (still,
// or animated: the same points moving from key to key, as the 3D pipeline writes the beak and his soft body), fills,
// and masks in "add" mode, whose outline may be animated too (Gallito v2's soft body clips his eyes and belly).
// Anything else fails with a message that names it, so a new feature is never drawn wrong in silence.
//
// A Gallito v2 clip has a key on every half frame for most of its parts: tens of thousands of keys and hundreds of
// thousands of path points. So a property finds the key of a frame by halving its list of keys (not by looking
// through it from the first key), and a path keeps all its numbers in one array.
//
// How it fits: ClipFiles reads each clip of res/raw with readRig; the evaluator (RigEvaluator.kt) draws a RigComp, and
// the poses (RigPose.kt) sample it. It began as the app's old RigFile.kt.

// How many numbers a path keeps for each of its points: the vertex (x, y), its in tangent (x, y) and its out tangent
// (x, y).
private const val NUMBERS_PER_POINT: Int = 6

// The easing handles of a key that has none (the last key of a property, or a key that moves in a straight line): one
// shared array each, so the thousands of such keys of a clip do not each make their own. Nothing changes them.
private val LINEAR_OUT: DoubleArray = doubleArrayOf(0.0)
private val LINEAR_IN: DoubleArray = doubleArrayOf(1.0)

/**
 * Finds the key of [frame] among the key frames [keyFrames] (in order, from the first key to the last): gives back the
 * index of the last key at or before [frame]. The caller has made sure [frame] is not before the first key. It halves
 * the part of the list where the key can be until one key is left (a list of 4,000 keys takes 12 steps).
 */
internal fun keyIndexAt(keyFrames: DoubleArray, frame: Double): Int {
    // The key is always between low and high (both included).
    var low = 0
    var high = keyFrames.size - 1
    while (low < high) {
        // The middle, rounded up, so the part always gets shorter.
        val middle = (low + high + 1) / 2
        if (keyFrames[middle] <= frame) {
            low = middle
        } else {
            high = middle - 1
        }
    }
    return low
}


/**
 * One keyframe: its [frame], its [value], whether it [hold]s until the next key, and its easing handles: [outX],
 * [outY] (the "o" of the file) and [inX], [inY] (the "i"), each with one number per dimension or one for all.
 */
internal class Key(
    val frame: Double,
    val value: DoubleArray,
    val hold: Boolean,
    val outX: DoubleArray,
    val outY: DoubleArray,
    val inX: DoubleArray,
    val inY: DoubleArray,
)

/** A property: its [keys] when it is animated, else its [still] value. A single number is an array of one. */
internal class Prop(val keys: List<Key>, val still: DoubleArray) {

    // The frames of the keys, in order, to find the key of a frame by halving (keyIndexAt).
    private val keyFrames: DoubleArray = DoubleArray(keys.size)

    init {
        for (index in keys.indices) {
            keyFrames[index] = keys[index].frame
        }
    }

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
        // The key at or before the frame; at or after the last key, the last key's value.
        val index = keyIndexAt(keyFrames, frame)
        if (index >= keys.size - 1) {
            return keys[keys.size - 1].value
        }
        val key = keys[index]
        val next = keys[index + 1]
        if (key.hold) {
            return key.value
        }
        // How far the frame is from this key to the next (0 to 1), eased by this key's handles, for each number.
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
internal class Transform(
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
 * A cubic path in its own space, open or [closed]. All its numbers are in one array, [numbers]: six for each point,
 * the vertex (x, y), its in tangent (x, y) and its out tangent (x, y), the tangents relative to the vertex. One array
 * for a whole path takes far less memory than a small array for each point, and Float numbers half the memory of
 * Double ones; Android draws paths in Float numbers anyway (a Float is exact to a ten-thousandth of a canvas pixel).
 */
internal class PathData(val numbers: FloatArray, val closed: Boolean) {

    /** How many points the path has. */
    val count: Int
        get() {
            return numbers.size / NUMBERS_PER_POINT
        }

    /** The x of the vertex of point number [point]. */
    fun vertexX(point: Int): Double {
        return numbers[point * NUMBERS_PER_POINT].toDouble()
    }

    /** The y of the vertex of point number [point]. */
    fun vertexY(point: Int): Double {
        return numbers[point * NUMBERS_PER_POINT + 1].toDouble()
    }

    /** The x of the in tangent of point number [point] (relative to its vertex). */
    fun inX(point: Int): Double {
        return numbers[point * NUMBERS_PER_POINT + 2].toDouble()
    }

    /** The y of the in tangent of point number [point] (relative to its vertex). */
    fun inY(point: Int): Double {
        return numbers[point * NUMBERS_PER_POINT + 3].toDouble()
    }

    /** The x of the out tangent of point number [point] (relative to its vertex). */
    fun outX(point: Int): Double {
        return numbers[point * NUMBERS_PER_POINT + 4].toDouble()
    }

    /** The y of the out tangent of point number [point] (relative to its vertex). */
    fun outY(point: Int): Double {
        return numbers[point * NUMBERS_PER_POINT + 5].toDouble()
    }
}

/**
 * One keyframe of a path whose points change (an animated path): its [frame], its [path], whether it [hold]s until
 * the next key, and its easing handles ([outX], [outY], [inX], [inY]: one number, the same for every point).
 */
internal class PathKey(
    val frame: Double,
    val path: PathData,
    val hold: Boolean,
    val outX: Double,
    val outY: Double,
    val inX: Double,
    val inY: Double,
)

/** A shape item: a group (its items and transform), a path, or a fill. The three classes below are the only kinds. */
internal sealed class ShapeItem {
    /** A group named [name], with its [items] and its [transform] (null when it has none). */
    class Group(val name: String, val items: List<ShapeItem>, val transform: Transform?) : ShapeItem()

    /**
     * A path: [path] is its shape at the first frame (its only shape when it does not change), and [keys] are its
     * keyframes when its points change from frame to frame (empty otherwise). The Gallito files of the 3D pipeline
     * animate the beak this way (its outline changes as he turns), and in Gallito v2 his soft body too. A mask's
     * outline is read as a path item as well (RigLayer.masks): still, or keyed in the same way.
     */
    class PathItem(val path: PathData, val keys: List<PathKey>) : ShapeItem() {

        // The frames of the keys, in order, to find the key of a frame by halving (keyIndexAt).
        private val keyFrames: DoubleArray = DoubleArray(keys.size)

        init {
            for (index in keys.indices) {
                keyFrames[index] = keys[index].frame
            }
        }

        /** The path at [frame]: before the first key the first key's path, after the last the last's, eased between. */
        fun pathAt(frame: Double): PathData {
            if (keys.isEmpty() || frame <= keys[0].frame) {
                return path
            }
            // The key at or before the frame; at or after the last key, the last key's path.
            val index = keyIndexAt(keyFrames, frame)
            if (index >= keys.size - 1) {
                return keys[keys.size - 1].path
            }
            val key = keys[index]
            val next = keys[index + 1]
            if (key.hold) {
                return key.path
            }
            // One easing for all the points (the key's handles), then every number mixed by it.
            val progress = (frame - key.frame) / (next.frame - key.frame)
            val eased = ease(progress, key.outX, key.outY, key.inX, key.inY)
            return mixPaths(key.path, next.path, eased)
        }

        // The path a part of the way ([amount], 0 to 1) from [first] to [second], number by number. Both have the same
        // number of points (the file is read only when they do).
        private fun mixPaths(first: PathData, second: PathData, amount: Double): PathData {
            val mixed = FloatArray(first.numbers.size)
            for (index in mixed.indices) {
                val start = first.numbers[index].toDouble()
                val end = second.numbers[index].toDouble()
                mixed[index] = (start + (end - start) * amount).toFloat()
            }
            return PathData(mixed, first.closed)
        }
    }

    /** A fill of [color] (red, green, blue from 0 to 1) and [opacity] (0 to 100), with the even-odd rule or nonzero. */
    class Fill(val color: Prop, val opacity: Prop, val evenOdd: Boolean) : ShapeItem()
}

/**
 * A layer: its [index] and [name], its [type] (3 is a bone, a null layer; 4 a drawn part, a shape layer; 0 a
 * precomposition), its [parent]'s index (or null), the frames it is shown ([inPoint] up to [outPoint]), its
 * [transform], its [shapes] and [masks] (each mask's outline as a path item: still, or keyed), and for a
 * precomposition the id [ref] of the composition it holds, clipped to [width] x [height].
 */
internal class RigLayer(
    val index: Int,
    val name: String,
    val type: Int,
    val parent: Int?,
    val inPoint: Double,
    val outPoint: Double,
    val transform: Transform,
    val shapes: List<ShapeItem>,
    val masks: List<ShapeItem.PathItem>,
    val ref: String?,
    val width: Double,
    val height: Double,
)

/**
 * A whole file: its root [layers], its precompositions by id ([assets]), its canvas size ([width] x [height]), its
 * [frameRate] and its frames ([inPoint] up to [outPoint]).
 */
internal class RigComp(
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

/**
 * Reads a Gallito file's JSON [text]. Throws IllegalArgumentException naming a feature the engine does not read, and
 * JsonException when the text is not valid JSON. The file is read one layer at a time (each layer's plain values are
 * made, turned into a RigLayer and let go), so a large clip never has all its plain values in memory at once.
 */
internal fun readRig(text: String): RigComp {
    val parser = JsonParser(text)
    // The file's own numbers, its root layers and its precompositions (every asset that has layers, by its id).
    var width: Any? = null
    var height: Any? = null
    var frameRate: Any? = null
    var inPoint: Any? = null
    var outPoint: Any? = null
    var layers: List<RigLayer> = emptyList()
    val assets = LinkedHashMap<String, List<RigLayer>>()
    // The fields of the file, one by one; a field the engine does not use is read and left.
    parser.openObject()
    var field = parser.nextFieldName()
    while (field != null) {
        if (field == "layers") {
            layers = readLayersOneByOne(parser)
        } else if (field == "assets") {
            readAssets(parser, assets)
        } else if (field == "w") {
            width = parser.readValue()
        } else if (field == "h") {
            height = parser.readValue()
        } else if (field == "fr") {
            frameRate = parser.readValue()
        } else if (field == "ip") {
            inPoint = parser.readValue()
        } else if (field == "op") {
            outPoint = parser.readValue()
        } else {
            parser.readValue()
        }
        field = parser.nextFieldName()
    }
    parser.finish()
    return RigComp(layers, assets, number(width), number(height), number(frameRate), number(inPoint), number(outPoint))
}

// The layers of the array the parser is at, read one at a time.
private fun readLayersOneByOne(parser: JsonParser): List<RigLayer> {
    val result = ArrayList<RigLayer>()
    parser.openArray()
    while (parser.nextItem()) {
        val layer = parser.readValue()
        if (layer !is Map<*, *>) {
            throw IllegalArgumentException("a layer must be a JSON object")
        }
        result.add(readLayer(layer))
    }
    return result
}

// The assets of the array the parser is at: each asset that has layers (a precomposition) is put in [assets] by its
// id. An asset without layers (an image, which the Gallito files never have) is read and left.
private fun readAssets(parser: JsonParser, assets: MutableMap<String, List<RigLayer>>) {
    parser.openArray()
    while (parser.nextItem()) {
        var id: Any? = null
        var assetLayers: List<RigLayer>? = null
        parser.openObject()
        var field = parser.nextFieldName()
        while (field != null) {
            if (field == "id") {
                id = parser.readValue()
            } else if (field == "layers") {
                assetLayers = readLayersOneByOne(parser)
            } else {
                parser.readValue()
            }
            field = parser.nextFieldName()
        }
        if (assetLayers != null) {
            assets[id.toString()] = assetLayers
        }
    }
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
    val masks = ArrayList<ShapeItem.PathItem>()
    val maskList = map["masksProperties"]
    if (maskList is List<*>) {
        for (mask in maskList) {
            val maskMap = mask as Map<*, *>
            // Only "add" masks that are not inverted, at full strength.
            if (maskMap["mode"] != "a" || maskMap["inv"] == true) {
                throw IllegalArgumentException("layer $name: mask mode")
            }
            val maskOpacity = readProp(maskMap["o"])
            if (maskOpacity != null && (maskOpacity.isAnimated || maskOpacity.still[0] != 100.0)) {
                throw IllegalArgumentException("layer $name: mask opacity")
            }
            // The outline: still, or keyed (Gallito v2's soft body), read as a path's is.
            masks.add(readPathItem(maskMap["pt"] as Map<*, *>))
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
        // A key without "o" and "i" moves in a straight line to the next key (or it is the last key, whose easing is
        // never used): the shared linear handles stand in for them.
        var outX = LINEAR_OUT
        var outY = LINEAR_OUT
        if (outHandle is Map<*, *>) {
            outX = numbers(outHandle["x"])
            outY = numbers(outHandle["y"])
        }
        var inX = LINEAR_IN
        var inY = LINEAR_IN
        if (inHandle is Map<*, *>) {
            inX = numbers(inHandle["x"])
            inY = numbers(inHandle["y"])
        }
        keys.add(Key(frame, start, hold, outX, outY, inX, inY))
    }
    return Prop(keys, keys[0].value)
}

// A path: its vertices ("v"), in tangents ("i"), out tangents ("o"), and whether it is closed ("c"), with the numbers
// of each point side by side in one array (PathData).
private fun readPath(map: Map<*, *>): PathData {
    val vertices = map["v"] as List<*>
    val inTangents = map["i"] as List<*>
    val outTangents = map["o"] as List<*>
    val pathNumbers = FloatArray(vertices.size * NUMBERS_PER_POINT)
    for (point in vertices.indices) {
        val vertex = numbers(vertices[point])
        val inTangent = numbers(inTangents[point])
        val outTangent = numbers(outTangents[point])
        val at = point * NUMBERS_PER_POINT
        pathNumbers[at] = vertex[0].toFloat()
        pathNumbers[at + 1] = vertex[1].toFloat()
        pathNumbers[at + 2] = inTangent[0].toFloat()
        pathNumbers[at + 3] = inTangent[1].toFloat()
        pathNumbers[at + 4] = outTangent[0].toFloat()
        pathNumbers[at + 5] = outTangent[1].toFloat()
    }
    return PathData(pathNumbers, map["c"] == true)
}

// A path property (a shape's "ks", a mask's "pt") as a path item: still, or with keyframes when its "a" is 1.
private fun readPathItem(map: Map<*, *>): ShapeItem.PathItem {
    val animated = map["a"]
    if (animated is Number && animated.toInt() == 1) {
        val keys = readPathKeys(map["k"] as List<*>)
        return ShapeItem.PathItem(keys[0].path, keys)
    }
    return ShapeItem.PathItem(readPath(map["k"] as Map<*, *>), emptyList())
}

// The keyframes of an animated path: each key's "s" holds one path. Throws IllegalArgumentException when a key has a
// different number of points from the first key (the points could not be mixed).
private fun readPathKeys(list: List<*>): List<PathKey> {
    val keys = ArrayList<PathKey>()
    for (key in list) {
        val keyMap = key as Map<*, *>
        val path = readPath((keyMap["s"] as List<*>)[0] as Map<*, *>)
        if (keys.isNotEmpty() && path.count != keys[0].path.count) {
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
        return readPathItem(map["ks"] as Map<*, *>)
    }
    if (type == "fl") {
        val rule = map["r"]
        return ShapeItem.Fill(readProp(map["c"]) as Prop, readProp(map["o"]) as Prop, rule is Number && rule.toInt() == 2)
    }
    throw IllegalArgumentException("shape item $type is not read")
}
