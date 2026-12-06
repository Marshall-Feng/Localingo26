package com.localingo.gallito.player

// ShowcaseHold.kt
//
// What this file does: it holds what Gallito needs to hold two parts of the page on his open wings, like a waiter's
// trays (the old app's Look page, its ShowcaseMove): the three clips he plays (his wings come up, he holds the parts
// and shows them off, his wings come down), how much of the parts shows at each frame of them (they grow in as his
// wings come up and shrink away as they come down), and where each part rests: on the tray point just inside the tip
// of each wing, level, moved out until it clears his body, a little bigger or smaller with him. The parts themselves
// are the page's (pictures of its own composables, HeldParts.kt); this file only says where they go.
//
// How it fits: GallitoActor plays the clips while he is calm and the page gives him parts (holdsParts), and after each
// drawing asks findTrays where the parts rest now; GallitoDrawing.kt draws the parts' pictures there. The clips are
// gallito_look_show, gallito_look_hold and gallito_look_hide, built by the 3D pipeline in the front view
// (gallito3d/clips/feelings_cube_reactions.py, look_*). The numbers below are the old app's ShowcaseMove.kt, measured
// on its clips; the new clips hold the wings at the same angle (82.4 degrees at the tips), so they stay.

import com.localingo.gallito.R
import com.localingo.gallito.engine.ClipPainter
import com.localingo.gallito.engine.bodyCanvasScale

/** His wings come up with the parts (30 frames). */
internal val LOOK_SHOW: Int = R.raw.gallito_look_show

/** He holds the parts and shows them off, eyes first (a loop of 240 frames). */
internal val LOOK_HOLD: Int = R.raw.gallito_look_hold

/** His wings come down, the parts gone (30 frames). */
internal val LOOK_HIDE: Int = R.raw.gallito_look_hide

/** The clips of holding, read before he first holds anything, so it never waits for a file. */
internal val LOOK_CLIPS: IntArray = intArrayOf(LOOK_SHOW, LOOK_HOLD, LOOK_HIDE)

// Where a part rests on his open wing: from the attach point at the wing's tip, TRAY_BACK canvas pixels in toward his
// shoulder and TRAY_UP pixels up, in the wing's own frame; it tilts with the wing's angle away from HOLD_ANGLE (level
// while he holds it). A wide part moves out until its inner edge is BODY_CLEAR canvas pixels from his middle.
private const val TRAY_BACK: Float = 40f
private const val TRAY_UP: Float = 24f
private const val HOLD_ANGLE: Float = 82.4f
private const val BODY_CLEAR: Float = 170f

// His size (a disc diameter, in dp) at which the parts are drawn at their own size: they grow and shrink with him, but
// never below MIN_PART_SCALE of their size, so their words stay readable.
private const val NORMAL_SIZE_DP: Float = 150f
private const val MIN_PART_SCALE: Float = 0.9f

// As his wings come up, the parts grow in from this frame of LOOK_SHOW over GROW_FRAMES frames; as they come down, the
// parts shrink away over the first HIDE_FRAMES frames of LOOK_HIDE.
private const val GROW_FROM: Double = 2.0
private const val GROW_FRAMES: Double = 10.0
private const val HIDE_FRAMES: Double = 6.0

/**
 * Where the two parts he holds rest now, in the pixels of the canvas he is drawn on: [amount] says how much of them
 * shows (0 none, 1 all); for each wing ([left] on the screen's left, [right]) the tray point (the middle of the part's
 * bottom edge goes there), the part's tilt in degrees (clockwise) and the line its inner edge stays outside of (his
 * body); [scale] is how large the parts are drawn against their own size.
 */
internal class TrayPlaces {
    var amount: Float = 0f
    var leftX: Float = 0f
    var leftY: Float = 0f
    var leftTilt: Float = 0f
    var leftClear: Float = 0f
    var rightX: Float = 0f
    var rightY: Float = 0f
    var rightTilt: Float = 0f
    var rightClear: Float = 0f
    var scale: Float = 1f

    // The attach point the painter gives (x, y, angle), reused for every drawing.
    val point: FloatArray = FloatArray(3)
}

/**
 * Takes [painter] (it knows his clips), the [frame] just drawn of him, [density] (pixels in a dp) and the [trays] to
 * fill; finds where the parts rest at that frame and how much of them shows, and puts it into [trays] (amount 0 when
 * the frame is not one of holding). Gives back nothing.
 */
internal fun findTrays(painter: ClipPainter, frame: DrawnFrame, density: Float, trays: TrayPlaces) {
    trays.amount = partsAmountAt(frame.clip, frame.frame)
    if (trays.amount <= 0f) {
        return
    }
    val pixel = bodyCanvasScale(frame.sizePx)
    // The left wing's tray, then the right one's; without the tips in the clip, no parts are shown.
    val point = trays.point
    if (!painter.attachPoint(frame.clip, frame.frame, "wing_L_tip", frame.feetX, frame.feetY, frame.sizePx, point)) {
        trays.amount = 0f
        return
    }
    trays.leftX = trayX(point, -1f, pixel)
    trays.leftY = trayY(point, -1f, pixel)
    trays.leftTilt = point[2] - HOLD_ANGLE
    if (!painter.attachPoint(frame.clip, frame.frame, "wing_R_tip", frame.feetX, frame.feetY, frame.sizePx, point)) {
        trays.amount = 0f
        return
    }
    trays.rightX = trayX(point, 1f, pixel)
    trays.rightY = trayY(point, 1f, pixel)
    trays.rightTilt = point[2] + HOLD_ANGLE
    // His body, which the parts' inner edges stay clear of.
    trays.leftClear = frame.feetX - BODY_CLEAR * pixel
    trays.rightClear = frame.feetX + BODY_CLEAR * pixel
    // The parts' size: their own at his normal size, bigger or smaller with him, never below MIN_PART_SCALE.
    var scale = frame.sizePx / (NORMAL_SIZE_DP * density)
    if (scale < MIN_PART_SCALE) {
        scale = MIN_PART_SCALE
    }
    trays.scale = scale
}

// Takes the frame [at] of [clip]; gives back how much of the parts shows then: growing in as his wings come up, all of
// them while he holds them, shrinking away as his wings come down, none in any other clip.
private fun partsAmountAt(clip: Int, at: Double): Float {
    if (clip == LOOK_HOLD) {
        return 1f
    }
    if (clip == LOOK_SHOW) {
        return between0And1(((at - GROW_FROM) / GROW_FRAMES).toFloat())
    }
    if (clip == LOOK_HIDE) {
        return 1f - between0And1((at / HIDE_FRAMES).toFloat())
    }
    return 0f
}

// The tray point's x from the wing tip [point] (x, y, angle) on the side [side] (-1 the screen's left, 1 its right),
// with [pixel] page pixels in a canvas pixel: in toward his shoulder and up from the wing, turned with the wing.
private fun trayX(point: FloatArray, side: Float, pixel: Float): Float {
    val angle = Math.toRadians(point[2].toDouble())
    val across = side * TRAY_UP * pixel
    val back = TRAY_BACK * pixel
    return point[0] + Math.cos(angle).toFloat() * across + Math.sin(angle).toFloat() * back
}

// The tray point's y, the same way as trayX.
private fun trayY(point: FloatArray, side: Float, pixel: Float): Float {
    val angle = Math.toRadians(point[2].toDouble())
    val across = side * TRAY_UP * pixel
    val back = TRAY_BACK * pixel
    return point[1] + Math.sin(angle).toFloat() * across - Math.cos(angle).toFloat() * back
}

// [value] kept between 0 and 1.
private fun between0And1(value: Float): Float {
    if (value < 0f) {
        return 0f
    }
    if (value > 1f) {
        return 1f
    }
    return value
}
