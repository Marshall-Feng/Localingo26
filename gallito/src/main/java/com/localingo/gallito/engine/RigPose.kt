package com.localingo.gallito.engine

// RigPose.kt
//
// What this file does: it holds a pose of Gallito: values for the designers' named "channels". A channel names one
// property of a bone or a part: "body_lean.r" (a layer's rotation), "root_move.p.y" (one axis of a position),
// "body_scale.s" (a scale), "arch_R.o" (an opacity), "lids_R>lid_R_move.p" (the position of a group inside a drawn
// part). A pose holds only the channels it sets; the rest come from the file the rig is drawn from. The file also has
// the sampling of a clip (sampleClip: any of the designers' files as a pose at a frame), the mixing of two poses, and the
// rest pose of a file (restOf).
//
// How it fits: the evaluator (RigEvaluator.kt) draws a file in a pose; his face layer (GallitoFace.kt) builds the
// pose of his face over each clip. It is the app's old RigPose.kt, unchanged but for its package.

/**
 * A pose: channel name to value (one number for a rotation or an opacity, two for a position or a scale). [values]
 * keeps the order in which channels were set.
 */
internal class Pose(val values: MutableMap<String, DoubleArray> = LinkedHashMap()) {

    /** The value of [channel], or null when the pose does not set it. */
    fun valueOf(channel: String): DoubleArray? {
        return values[channel]
    }

    /** Sets [channel] to [value] (one or two numbers). */
    fun set(channel: String, vararg value: Double) {
        values[channel] = value
    }

    /** A new pose with this pose's channels, and [other]'s channels set over them. */
    fun combinedWith(other: Pose): Pose {
        val combined = LinkedHashMap(values)
        combined.putAll(other.values)
        return Pose(combined)
    }

    companion object {
        /**
         * The pose between [first] (weight 0) and [second] (weight 1), at [weight]: each channel set in both is mixed
         * linearly; a channel set in one only keeps that value. Angles mix linearly too: the rig's angles never wrap past
         * 180 degrees in a mix.
         */
        fun mix(first: Pose, second: Pose, weight: Double): Pose {
            val result = LinkedHashMap<String, DoubleArray>()
            for (entry in first.values.entries) {
                val firstValue = entry.value
                val secondValue = second.values[entry.key]
                if (secondValue == null) {
                    result[entry.key] = firstValue
                    continue
                }
                val mixed = DoubleArray(firstValue.size)
                for (index in mixed.indices) {
                    // A value with fewer numbers in the second pose keeps the first pose's number for the missing ones.
                    var target = firstValue[index]
                    if (index < secondValue.size) {
                        target = secondValue[index]
                    }
                    mixed[index] = firstValue[index] + (target - firstValue[index]) * weight
                }
                result[entry.key] = mixed
            }
            for (entry in second.values.entries) {
                if (!result.containsKey(entry.key)) {
                    result[entry.key] = entry.value
                }
            }
            return Pose(result)
        }
    }
}

/**
 * The pose of every animated channel of [clip] at frame [t] (counted from its first frame), named as Pose names them.
 * Played on the clip's own file, it gives the clip's frame; played on another file of the same rig, it moves the same
 * bones. The groups, and the layers of precompositions, are included by name.
 */
internal fun sampleClip(clip: RigComp, t: Double): Pose {
    val pose = Pose()
    val frame = clip.inPoint + t
    for (layer in clip.allLayers()) {
        val transform = layer.transform
        putIfAnimated(pose, "${layer.name}.a", transform.anchor, frame)
        putIfAnimated(pose, "${layer.name}.p", transform.position, frame)
        putIfAnimated(pose, "${layer.name}.p.x", transform.x, frame)
        putIfAnimated(pose, "${layer.name}.p.y", transform.y, frame)
        putIfAnimated(pose, "${layer.name}.s", transform.scale, frame)
        putIfAnimated(pose, "${layer.name}.r", transform.rotation, frame)
        putIfAnimated(pose, "${layer.name}.o", transform.opacity, frame)
        sampleGroups(layer.name, layer.shapes, frame, pose)
    }
    return pose
}

// Sets [channel] of [pose] to the value of [prop] at [frame], when the property is animated.
private fun putIfAnimated(pose: Pose, channel: String, prop: Prop?, frame: Double) {
    if (prop != null && prop.isAnimated) {
        pose.values[channel] = prop.valueAt(frame)
    }
}

// The animated channels of the groups in [items] (and their groups, at any depth) of the layer [layer], named
// "layer>group.key".
private fun sampleGroups(layer: String, items: List<ShapeItem>, frame: Double, pose: Pose) {
    for (item in items) {
        if (item !is ShapeItem.Group) {
            continue
        }
        val transform = item.transform
        if (transform != null) {
            val prefix = "$layer>${item.name}"
            putIfAnimated(pose, "$prefix.a", transform.anchor, frame)
            putIfAnimated(pose, "$prefix.p", transform.position, frame)
            putIfAnimated(pose, "$prefix.s", transform.scale, frame)
            putIfAnimated(pose, "$prefix.r", transform.rotation, frame)
            putIfAnimated(pose, "$prefix.o", transform.opacity, frame)
        }
        sampleGroups(layer, item.items, frame, pose)
    }
}

/**
 * The file's own values of [channels] (named as Pose names them) at its first frame: the rest pose of a rest file. A
 * property the file does not set has its default (rotation 0, opacity 100, scale 100, position 0). A channel of a layer
 * the file does not have is left out. Throws IllegalArgumentException for a channel with a key the rig does not know.
 */
internal fun restOf(comp: RigComp, channels: Collection<String>): Pose {
    return valuesAt(comp, channels, 0.0)
}

/**
 * The file's own values of [channels] (named as Pose names them) at frame [t] (counted from its first frame), as restOf
 * gives them at its first frame. The face layer (GallitoFace.kt) mixes a face clip over a body clip from these values.
 */
internal fun valuesAt(comp: RigComp, channels: Collection<String>, t: Double): Pose {
    val pose = Pose()
    val all = comp.allLayers()
    val frame = comp.inPoint + t
    for (channel in channels) {
        // "layer.key" or "layer>group.key"; the key is a, p, p.x, p.y, s, r or o.
        val owner = channel.substringBefore('.')
        val key = channel.substringAfter('.')
        val layerName = owner.substringBefore('>')
        val layer = layerFor(all, layerName, owner, key)
        if (layer == null) {
            continue
        }
        var transform: Transform? = layer.transform
        if (owner.contains('>')) {
            transform = null
            val group = findGroup(layer.shapes, owner.substringAfter('>'))
            if (group != null) {
                transform = group.transform
            }
        }
        pose.values[channel] = restValue(channel, key, transform, frame)
    }
    return pose
}

// The layer a channel reads, among [all] the layers named [layerName] (a part's bone layer may share the part's name):
// for a group's channel ([owner] is "layer>group"), the layer that has the group; for an opacity ([key] "o"), a drawn
// layer rather than a bone; else the first. Null when no layer has the name.
private fun layerFor(all: List<RigLayer>, layerName: String, owner: String, key: String): RigLayer? {
    var first: RigLayer? = null
    for (candidate in all) {
        if (candidate.name != layerName) {
            continue
        }
        if (first == null) {
            first = candidate
        }
        if (owner.contains('>')) {
            if (findGroup(candidate.shapes, owner.substringAfter('>')) != null) {
                return candidate
            }
        } else if (key == "o" && candidate.type == 4) {
            return candidate
        }
    }
    return first
}

// The value of [key] of [transform] at [frame], or the property's default when the file does not set it.
private fun restValue(channel: String, key: String, transform: Transform?, frame: Double): DoubleArray {
    if (key == "r") {
        return valueOrDefault(propertyOf(transform, "rotation"), frame, doubleArrayOf(0.0))
    }
    if (key == "o") {
        return valueOrDefault(propertyOf(transform, "opacity"), frame, doubleArrayOf(100.0))
    }
    if (key == "s") {
        return valueOrDefault(propertyOf(transform, "scale"), frame, doubleArrayOf(100.0, 100.0))
    }
    if (key == "p") {
        return valueOrDefault(propertyOf(transform, "position"), frame, doubleArrayOf(0.0, 0.0))
    }
    if (key == "a") {
        return valueOrDefault(propertyOf(transform, "anchor"), frame, doubleArrayOf(0.0, 0.0))
    }
    // One axis of a position: the split axis when the file splits it, else that axis of the position.
    if (key == "p.x" || key == "p.y") {
        var axis: Prop? = null
        if (transform != null) {
            if (key == "p.x") {
                axis = transform.x
            } else {
                axis = transform.y
            }
        }
        if (axis != null) {
            return axis.valueAt(frame)
        }
        var number = 0.0
        if (transform != null) {
            val position = transform.position
            if (position != null) {
                if (key == "p.x") {
                    number = position.valueAt(frame)[0]
                } else {
                    number = position.valueAt(frame)[1]
                }
            }
        }
        return doubleArrayOf(number)
    }
    throw IllegalArgumentException("the channel $channel has no key the rig knows")
}

// The property named [name] ("rotation", "opacity", "scale", "position" or "anchor") of [transform], or null when there
// is no transform.
private fun propertyOf(transform: Transform?, name: String): Prop? {
    if (transform == null) {
        return null
    }
    if (name == "rotation") {
        return transform.rotation
    }
    if (name == "opacity") {
        return transform.opacity
    }
    if (name == "scale") {
        return transform.scale
    }
    if (name == "position") {
        return transform.position
    }
    return transform.anchor
}

// The value of [prop] at [frame], or [default] when there is no property.
private fun valueOrDefault(prop: Prop?, frame: Double, default: DoubleArray): DoubleArray {
    if (prop == null) {
        return default
    }
    return prop.valueAt(frame)
}

// The group named [name] among [items], at any depth; null when there is none.
private fun findGroup(items: List<ShapeItem>, name: String): ShapeItem.Group? {
    for (item in items) {
        if (item is ShapeItem.Group) {
            if (item.name == name) {
                return item
            }
            val inner = findGroup(item.items, name)
            if (inner != null) {
                return inner
            }
        }
    }
    return null
}
