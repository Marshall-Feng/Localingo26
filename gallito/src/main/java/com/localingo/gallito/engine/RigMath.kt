package com.localingo.gallito.engine

// RigMath.kt
//
// What this file does: it holds the small math of Gallito's rig engine: a 2D affine matrix (a move, turn and scale in
// one), the matrix of one transform of a Gallito file (anchor, position, scale, rotation, and a slant: skew), and the
// cubic easing curve of a keyframe.
//
// How it fits: the evaluator (RigEvaluator.kt) builds every bone's matrix with transformMatrix; the file's properties
// (RigFile.kt) ease with ease; ClipBlend moves a picture with Affine. Do not change the order of a calculation: the
// frames must stay the same to the last bit. It is the app's old RigMath.kt, unchanged but for its package.

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * A 2D affine matrix: a point (x, y) goes to (a x + c y + e, b x + d y + f). The six letters are the usual names of its
 * entries, as in the designers' files and in Android's Matrix: a, b, c, d turn and scale, e and f move.
 */
internal class Affine(
    val a: Double = 1.0,
    val b: Double = 0.0,
    val c: Double = 0.0,
    val d: Double = 1.0,
    val e: Double = 0.0,
    val f: Double = 0.0,
) {
    /** The matrix that applies [n] first, then this matrix. */
    fun multiply(n: Affine): Affine {
        return Affine(
            a * n.a + c * n.b,
            b * n.a + d * n.b,
            a * n.c + c * n.d,
            b * n.c + d * n.d,
            a * n.e + c * n.f + e,
            b * n.e + d * n.f + f,
        )
    }

    /** The x of the point ([px], [py]) after this matrix. */
    fun x(px: Double, py: Double): Double {
        return a * px + c * py + e
    }

    /** The y of the point ([px], [py]) after this matrix. */
    fun y(px: Double, py: Double): Double {
        return b * px + d * py + f
    }

    companion object {
        /** The matrix that changes nothing. */
        val IDENTITY: Affine = Affine()
    }
}

/**
 * The matrix of one transform of a Gallito file: move the [anchor] point to the origin, scale ([scale] in percent),
 * slant ([skew] degrees along the direction [skewAxis] degrees; Lottie's skew), rotate ([degrees], clockwise on the
 * screen because y grows downward), then move to the [position].
 */
internal fun transformMatrix(
    anchor: DoubleArray,
    position: DoubleArray,
    scale: DoubleArray,
    degrees: Double,
    skew: Double = 0.0,
    skewAxis: Double = 0.0,
): Affine {
    val radians = Math.toRadians(degrees)
    val toOrigin = Affine(e = -anchor[0], f = -anchor[1])
    val scaled = Affine(a = scale[0] / 100.0, d = scale[1] / 100.0)
    val turned = Affine(cos(radians), sin(radians), -sin(radians), cos(radians))
    val moved = Affine(e = position[0], f = position[1])
    // The products are made in this order: (moved x turned) x scaled, then x toOrigin. A slant goes between the turn
    // and the scale; without one the products are exactly those of a file with no slant.
    var matrix = moved.multiply(turned)
    if (skew != 0.0) {
        matrix = matrix.multiply(skewMatrix(skew, skewAxis))
    }
    matrix = matrix.multiply(scaled)
    matrix = matrix.multiply(toOrigin)
    return matrix
}

/**
 * Lottie's slant: turn the direction [axisDegrees] onto x, shift x by -tan([skewDegrees]) times y, turn back.
 */
internal fun skewMatrix(skewDegrees: Double, axisDegrees: Double): Affine {
    val axis = Math.toRadians(axisDegrees)
    val shift = -tan(Math.toRadians(skewDegrees))
    val toAxis = Affine(cos(axis), sin(axis), -sin(axis), cos(axis))
    val sheared = Affine(c = shift)
    val back = Affine(cos(axis), -sin(axis), sin(axis), cos(axis))
    // back x sheared x toAxis: the direction is turned onto x first.
    var matrix = back.multiply(sheared)
    matrix = matrix.multiply(toAxis)
    return matrix
}

/**
 * The eased progress for a linear progress [x] (0 to 1), on the curve from (0, 0) to (1, 1) with the control points
 * ([x1], [y1]) and ([x2], [y2]), as a keyframe's "o" and "i" give them. The curve's x grows with its parameter for
 * control points between 0 and 1, so the parameter is found by halving the interval 40 times (far below a pixel).
 */
internal fun ease(x: Double, x1: Double, y1: Double, x2: Double, y2: Double): Double {
    if (x <= 0.0) {
        return 0.0
    }
    if (x >= 1.0) {
        return 1.0
    }
    var low = 0.0
    var high = 1.0
    var t = x
    for (halving in 1..40) {
        t = (low + high) / 2
        // The x of the cubic curve at the parameter t.
        val curveX = 3 * (1 - t) * (1 - t) * t * x1 + 3 * (1 - t) * t * t * x2 + t * t * t
        if (curveX < x) {
            low = t
        } else {
            high = t
        }
    }
    // The y of the curve at that parameter.
    return 3 * (1 - t) * (1 - t) * t * y1 + 3 * (1 - t) * t * t * y2 + t * t * t
}
