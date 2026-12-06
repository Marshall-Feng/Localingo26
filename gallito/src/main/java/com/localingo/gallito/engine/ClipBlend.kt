package com.localingo.gallito.engine

// ClipBlend.kt
//
// What this file does: it mixes two pictures of Gallito, shape by shape. When one of his clips is cut short (a tap, a
// hint or a new mood stops a perch show halfway, or a blink of his idle loop), the next clip starts from its own first
// pose, which may be far from the pose he had: drawn as it is, he would jump. For a moment the app draws a mix instead,
// from the picture where the cut came to the new clip's own frames. A shape of the same part in both pictures moves
// point by point from one to the other; a shape that is only in one of them fades in or out.
//
// How it fits: ClipPainter keeps the last picture it drew, carries it into the new clip's canvas pixels with
// movedPicture, and asks mixPictures for each frame of the blend (CUT_BLEND_MS long, eased by cutBlendAmount). Plain
// Kotlin, no Android. It is the app's old ClipBlend.kt, unchanged but for its package.

/** How long a blend from a cut lasts, in milliseconds: quick, so it reads as part of the next move. */
internal const val CUT_BLEND_MS: Long = 120L

/**
 * How far the blend from a cut has gone after [elapsedMs] milliseconds: 0 is the picture of the cut, 1 the new clip.
 * It starts fast and slows down at the end (a cubic ease out), so the new move answers at once.
 */
internal fun cutBlendAmount(elapsedMs: Long): Double {
    if (elapsedMs <= 0L) {
        return 0.0
    }
    if (elapsedMs >= CUT_BLEND_MS) {
        return 1.0
    }
    val left = 1.0 - elapsedMs.toDouble() / CUT_BLEND_MS.toDouble()
    return 1.0 - left * left * left
}

/**
 * The picture [ops] (the shapes of one frame, in the canvas pixels of its clip) carried by [matrix] into other pixels
 * (the canvas of the clip that comes next). Gives back new shapes; [ops] stays as it is.
 */
internal fun movedPicture(ops: List<RigOp>, matrix: Affine): List<RigOp> {
    val moved = ArrayList<RigOp>()
    for (op in ops) {
        val paths = ArrayList<RigPath>()
        for (path in op.paths) {
            paths.add(movedPath(path, matrix))
        }
        val masks = ArrayList<List<RigPath>>()
        for (mask in op.masks) {
            val maskPaths = ArrayList<RigPath>()
            for (path in mask) {
                maskPaths.add(movedPath(path, matrix))
            }
            masks.add(maskPaths)
        }
        moved.add(RigOp(op.layer, paths, op.red, op.green, op.blue, op.alpha, op.evenOdd, masks))
    }
    return moved
}

/**
 * The mix of the picture [from] and the picture [to] (both in the same canvas pixels, the bottom shape first) by
 * [amount]: 0 gives [from], 1 gives [to]. A shape of a part found in both (by its layer's name; in turn when a name
 * comes more than once) moves point by point and mixes its color and opacity; a shape only in [to] fades in; a shape
 * only in [from] fades out quickly (by the cube of what is left), drawn just above the shape that was under it in
 * [from]: it stays where it was while the rest of him moves on (an open eye's white when the new clip shows a happy
 * arch), so it must be gone before it shows apart from him. The order of [to] is kept.
 */
internal fun mixPictures(from: List<RigOp>, to: List<RigOp>, amount: Double): List<RigOp> {
    // For each shape of [to], the shape of [from] with the same name (the first one not yet taken), or -1.
    val taken = BooleanArray(from.size)
    val partner = IntArray(to.size)
    for (toIndex in to.indices) {
        partner[toIndex] = -1
        for (fromIndex in from.indices) {
            if (!taken[fromIndex] && from[fromIndex].layer == to[toIndex].layer) {
                taken[fromIndex] = true
                partner[toIndex] = fromIndex
                break
            }
        }
    }
    // Where each shape only in [from] goes: right after the shape of [to] whose partner lay under it in [from], or at
    // the bottom when no shape lay under it.
    val atBottom = ArrayList<Int>()
    val after = HashMap<Int, MutableList<Int>>()
    for (fromIndex in from.indices) {
        if (taken[fromIndex]) {
            continue
        }
        var under = fromIndex - 1
        while (under >= 0 && !taken[under]) {
            under = under - 1
        }
        if (under < 0) {
            atBottom.add(fromIndex)
            continue
        }
        var place = -1
        for (toIndex in to.indices) {
            if (partner[toIndex] == under) {
                place = toIndex
            }
        }
        var list = after[place]
        if (list == null) {
            list = ArrayList()
            after[place] = list
        }
        list.add(fromIndex)
    }
    // The mixed picture, bottom first.
    val mixed = ArrayList<RigOp>()
    val left = 1.0 - amount
    val leaving = left * left * left
    for (fromIndex in atBottom) {
        mixed.add(faded(from[fromIndex], leaving))
    }
    for (toIndex in to.indices) {
        val target = to[toIndex]
        val source = partner[toIndex]
        if (source < 0) {
            mixed.add(faded(target, amount))
        } else {
            mixed.add(mixedShape(from[source], target, amount))
        }
        val following = after[toIndex]
        if (following != null) {
            for (fromIndex in following) {
                mixed.add(faded(from[fromIndex], leaving))
            }
        }
    }
    return mixed
}

// The shape [op] with its opacity times [share] (0 to 1).
private fun faded(op: RigOp, share: Double): RigOp {
    return RigOp(op.layer, op.paths, op.red, op.green, op.blue, op.alpha * share, op.evenOdd, op.masks)
}

// The shape part of the way ([amount], 0 to 1) from [first] to [second], two shapes of the same part. When their
// outlines do not have the same points (they should), it shows [first] up to half way and [second] after.
private fun mixedShape(first: RigOp, second: RigOp, amount: Double): RigOp {
    if (!samePoints(first.paths, second.paths)) {
        if (amount < 0.5) {
            return first
        }
        return second
    }
    val paths = mixedPaths(first.paths, second.paths, amount)
    // The masks (the outline a part of his face is clipped by) move the same way when they match; else the new ones.
    var masks: List<List<RigPath>> = second.masks
    if (first.masks.size == second.masks.size) {
        var allMatch = true
        for (index in first.masks.indices) {
            if (!samePoints(first.masks[index], second.masks[index])) {
                allMatch = false
            }
        }
        if (allMatch) {
            val mixedMasks = ArrayList<List<RigPath>>()
            for (index in first.masks.indices) {
                mixedMasks.add(mixedPaths(first.masks[index], second.masks[index], amount))
            }
            masks = mixedMasks
        }
    }
    val red = first.red + (second.red - first.red) * amount
    val green = first.green + (second.green - first.green) * amount
    val blue = first.blue + (second.blue - first.blue) * amount
    val alpha = first.alpha + (second.alpha - first.alpha) * amount
    return RigOp(second.layer, paths, red, green, blue, alpha, second.evenOdd, masks)
}

// True when [first] and [second] have as many paths, each with as many numbers and closed alike.
private fun samePoints(first: List<RigPath>, second: List<RigPath>): Boolean {
    if (first.size != second.size) {
        return false
    }
    for (index in first.indices) {
        if (first[index].coords.size != second[index].coords.size || first[index].closed != second[index].closed) {
            return false
        }
    }
    return true
}

// The paths part of the way ([amount]) from [first] to [second] (paths with the same points), number by number.
private fun mixedPaths(first: List<RigPath>, second: List<RigPath>, amount: Double): List<RigPath> {
    val paths = ArrayList<RigPath>()
    for (index in first.indices) {
        val start = first[index].coords
        val end = second[index].coords
        val coords = DoubleArray(start.size)
        for (number in start.indices) {
            coords[number] = start[number] + (end[number] - start[number]) * amount
        }
        paths.add(RigPath(coords, second[index].closed))
    }
    return paths
}

// The path [path] with every point carried by [matrix].
private fun movedPath(path: RigPath, matrix: Affine): RigPath {
    val coords = DoubleArray(path.coords.size)
    var index = 0
    while (index + 1 < path.coords.size) {
        val x = path.coords[index]
        val y = path.coords[index + 1]
        coords[index] = matrix.x(x, y)
        coords[index + 1] = matrix.y(x, y)
        index = index + 2
    }
    return RigPath(coords, path.closed)
}
