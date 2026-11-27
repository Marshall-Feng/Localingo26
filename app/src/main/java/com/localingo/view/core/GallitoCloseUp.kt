package com.localingo.view.core

// GallitoCloseUp.kt
//
// What this file does: it is Gallito's close-up. When the
// learner starts recording he first leaves: he takes off from his perch and flies up out of the screen; then he comes
// back closer and bigger: while the learner holds the record button he rises huge from the bottom of the screen, a little
// tilted, with a little perspective (the near side of his face larger), and the screen dims a little behind him. He
// stays below the top of the words heard (drawn again over him) or of the record button's area, so the words above (the
// question the learner answers) stay clear, and he is as big as fits there with his eyes on the screen; the record
// button and the stop button glide to the side, clear of him. For a big moment he comes face to face: front on, filling
// the screen, then backs away. This file says, at each moment, where his feet are and how big he is (from his perch to
// the close framing and back), how much he is tilted and turned toward the viewer, how much the screen dims, and where
// the record button's disc and the stop button go.
//
// How it fits: StageGallito owns one: starts it (start), ends it (end) and asks place for his feet and size;
// GallitoLayer draws the dim and his clip with tilt, turnY and turnX; MicDock moves aside as glideDock says.
// The framings are given on a 412 by 915 screen (the reference phone) and scaled to the layer.

import android.view.View
import com.localingo.view.ui.BODY_SIZE
import com.localingo.view.ui.MicDock

// The reference phone, in its own pixels: the framings below are measured on it.
private const val FRAME_WIDTH: Float = 412f
private const val FRAME_HEIGHT: Float = 915f

// Where the full-body canvas has his feet's middle and his face's middle (canvas pixels): the stage view's middle
// (DiscCrop's BODY_LEFT and STAGE_FEET, read back into the canvas) and the face (the model's face bone).
private const val FEET_CANVAS_X: Float = 517.5f
private const val FEET_CANVAS_Y: Float = 940.3f
private const val FACE_CANVAS_X: Float = 500f
private const val FACE_CANVAS_Y: Float = 560f

// How long he takes to come close and to go back, in milliseconds.
private const val COMING_MS: Long = 450L
private const val GOING_MS: Long = 400L

// Before he comes close for the learner speaking, he leaves: LEAVE_MS in all, his flight's takeoff clip, which leaves
// the ground at LEAVE_LIFTS_MS (its frame 8 at 60 a second, gallito3d/clips/flight.py), then he rises out of the top
// of the screen. He comes back from below the screen's bottom edge, already at his close size: his feet start
// RISE_BELOW of his size under the edge, so all of him is out of sight.
private const val LEAVE_MS: Long = 350L
private const val LEAVE_LIFTS_MS: Long = 133L
private const val RISE_BELOW: Float = 1.1f

// How far above the screen's top edge his feet go as he leaves (a part of his size), so all of him is out of sight.
private const val LEAVE_ABOVE: Float = 0.2f

// How much the overshoot of his coming is (1.5: a small one).
private const val OVERSHOOT: Float = 1.5f

/** What the close-up is for: the learner speaks (he listens close by), or a big moment (face to face). */
enum class CloseUpKind {
    SPEAKING,
    BIG_MOMENT,
}

/**
 * One close framing: where his face's middle is ([faceX], [faceY]: the reference phone pixels), how many of the
 * phone's pixels one canvas pixel takes ([scale]), his [tilt] (degrees, clockwise), his turn toward the viewer
 * ([turnY], [turnX]: degrees of perspective) and the screen's [dim] (0 to 1).
 */
private class Framing(
    val faceX: Float,
    val faceY: Float,
    val scale: Float,
    val tilt: Float,
    val turnY: Float,
    val turnX: Float,
    val dim: Float,
)

// The learner speaks: he rises huge from the bottom left. His face is a
// little further left than in the design reference (88, not 128): on the phone, turned about his face, his comb otherwise
// reached over the record button. Its height and size are not fixed: speakingFraming fits them below the record
// button's area (faceY and scale here are the most he may have).
private val SPEAKING_FRAMING: Framing = Framing(88f, 724f, 1.2f, 9f, 14f, 0f, 0.07f)

// His comb's top above his face's middle, and the lowest edge of his eyes below it, in canvas pixels, with the
// close-up's tilt and perspective (measured on the emulator: from his comb's top to the bottom of his
// eyes is 330 to 370 canvas pixels, depending on his size; 390 keeps his eyes whole).
private const val COMB_ABOVE_FACE: Float = 277f
private const val EYES_BELOW_FACE: Float = 113f

// How far his head reaches right of his face's middle (canvas pixels, measured the same way), and the most it may
// reach (the reference phone pixels): left of the record button's disc, which glides to the right at its own height.
private const val HEAD_RIGHT_OF_FACE: Float = 265f
private const val HEAD_RIGHT_LIMIT: Float = 320f

// How long the line he stays below takes to follow the screen when it moves (the first words heard push the record
// button down, or a box of words appears), in milliseconds, so he does not jump.
private const val CLEAR_EASE_MS: Float = 250f

// How far down the screen his eyes may reach in the close-up (a part of the layer's height): above the gesture bar.
private const val LOWEST_EYES: Float = 0.97f

// A big moment: front on, filling the screen.
private val BIG_MOMENT_FRAMING: Framing = Framing(206f, 440f, 1.36f, 0f, 0f, -8f, 0.18f)

// Where the record button's disc and the stop button go while he listens close by (the reference phone pixels): the
// disc to the right at its own height, a little smaller, and the stop button just under it.
private const val DISC_X: Float = 360f
private const val DISC_SCALE: Float = 0.8f
private const val CLOSE_X: Float = 360f
private const val CLOSE_BELOW_DISC: Float = 72f

/** Gallito's close-up. Times are the phone's uptime clock, in milliseconds. */
class GallitoCloseUp {

    /** What the close-up is for, or null when he is not close (nor on his way). */
    var kind: CloseUpKind? = null
        private set

    // The line he stays below while the learner speaks (layer pixels), as it follows the screen, and when it last
    // moved; negative before the first.
    private var shownClearTop: Float = -1f
    private var clearTopAt: Long = 0L

    // The move under way: from [from] to [to] (0 on his perch, 1 close), started at [moveStart], for [moveLength].
    private var from: Float = 0f
    private var to: Float = 0f
    private var moveStart: Long = 0L
    private var moveLength: Long = 1L

    // True while he leaves and comes back from below (the learner speaking, from his perch, with animations): he left
    // at [leaveStart], and the coming close starts at moveStart, LEAVE_MS later. [endWished]: the learner let go before
    // he was close; he goes home once he has arrived (settle), so nothing jumps.
    private var fromBelow: Boolean = false
    private var leaveStart: Long = 0L
    private var endWished: Boolean = false

    /** True when he leaves the screen first and comes back from below (StageGallito plays his takeoff meanwhile). */
    val leavesFirst: Boolean
        get() {
            return fromBelow
        }

    /** True while he is close or on his way there or back. */
    val active: Boolean
        get() {
            return kind != null
        }

    /**
     * He comes close at [now] for [what]; at once when not [animated] ("Remove animations"). For the learner speaking,
     * from his perch, he first leaves the screen (LEAVE_MS) and comes back from below.
     */
    fun start(what: CloseUpKind, now: Long, animated: Boolean) {
        from = progressAt(now, animated)
        val fromPerch = kind == null
        if (fromPerch) {
            from = 0f
        }
        kind = what
        to = 1f
        moveStart = now
        shownClearTop = -1f
        moveLength = COMING_MS
        endWished = false
        fromBelow = false
        if (!animated) {
            moveLength = 1L
            return
        }
        if (what == CloseUpKind.SPEAKING && fromPerch) {
            fromBelow = true
            leaveStart = now
            moveStart = now + LEAVE_MS
        }
    }

    /**
     * He goes back to his perch from [now]; at once when not [animated]. While he still leaves or comes back from
     * below, he first arrives close, then goes (endWished: settle does it), so he never jumps.
     */
    fun end(now: Long, animated: Boolean) {
        if (kind == null) {
            return
        }
        if (fromBelow && animated && now < moveStart + moveLength) {
            endWished = true
            return
        }
        fromBelow = false
        endWished = false
        from = progressAt(now, animated)
        to = 0f
        moveStart = now
        moveLength = GOING_MS
        if (!animated) {
            moveLength = 1L
        }
    }

    /** True while the learner has let go but he goes home only once he has arrived close (settle). */
    val endWaits: Boolean
        get() {
            return endWished
        }

    /**
     * Called at each moment [now] of his life: a going home that waited (the learner let go while he came) starts once
     * he has arrived. Gives back true when it started now.
     */
    fun settle(now: Long, animated: Boolean): Boolean {
        if (!endWished || now < moveStart + moveLength) {
            return false
        }
        endWished = false
        end(now, animated)
        return true
    }

    /** True when he has gone all the way back to his perch (the close-up can be forgotten). */
    fun backHome(now: Long): Boolean {
        return to == 0f && now - moveStart >= moveLength
    }

    /** Forgets the close-up at once (the screen changed). */
    fun clear() {
        kind = null
        from = 0f
        to = 0f
        fromBelow = false
        endWished = false
    }

    /**
     * How close he is at [now]: 0 on his perch, 1 close (a little more for a moment as he arrives). Coming close
     * eases out with a small overshoot; going back eases in and out.
     */
    fun progressAt(now: Long, animated: Boolean): Float {
        if (kind == null) {
            return 0f
        }
        var amount = (now - moveStart).toFloat() / moveLength.toFloat()
        if (!animated || amount > 1f) {
            amount = 1f
        }
        if (amount < 0f) {
            amount = 0f
        }
        var eased: Float
        if (to > from) {
            // Eases out with a small overshoot.
            val back = amount - 1f
            eased = 1f + (OVERSHOOT + 1f) * back * back * back + OVERSHOOT * back * back
        } else {
            // Eases in and out.
            if (amount < 0.5f) {
                eased = 4f * amount * amount * amount
            } else {
                val rest = -2f * amount + 2f
                eased = 1f - rest * rest * rest / 2f
            }
        }
        return from + (to - from) * eased
    }

    /**
     * His feet and size at [now] ([out]: feet x, feet y, size in layer pixels), between his perch (feet at
     * [perchX], [perchY], size [perchSize]) and the close framing on a layer [width] by [height] pixels. While the
     * learner speaks, [clearTop] is the line he stays below (layer pixels): the top of the words heard or of the record
     * button's area; when it moves, his place follows it within CLEAR_EASE_MS.
     */
    fun place(perchX: Float, perchY: Float, perchSize: Float, width: Float, height: Float, clearTop: Float,
              now: Long, animated: Boolean, out: FloatArray) {
        val framing = framing()
        val amount = progressAt(now, animated)
        // The close framing on this layer: one canvas pixel is [closeScale] of the layer's pixels.
        val unit = width / FRAME_WIDTH
        var closeScale = framing.scale * unit
        val faceX = framing.faceX * width / FRAME_WIDTH
        var faceY = framing.faceY * height / FRAME_HEIGHT
        if (kind == CloseUpKind.SPEAKING) {
            // The line follows the screen smoothly: the first time at once, then a part of the way each frame.
            if (shownClearTop < 0f || !animated) {
                shownClearTop = clearTop
            } else {
                var part = (now - clearTopAt).toFloat() / CLEAR_EASE_MS
                if (part > 1f) {
                    part = 1f
                }
                if (part < 0f) {
                    part = 0f
                }
                shownClearTop = shownClearTop + (clearTop - shownClearTop) * part
            }
            clearTopAt = now
            // As big as fits: his comb no higher than that line with his eyes at their lowest place, his head left of
            // the disc, and never bigger than the framing's scale.
            val fitting = (LOWEST_EYES * height - shownClearTop) / (COMB_ABOVE_FACE + EYES_BELOW_FACE)
            if (fitting < closeScale) {
                closeScale = fitting
            }
            val headFitting = (HEAD_RIGHT_LIMIT * unit - faceX) / HEAD_RIGHT_OF_FACE
            if (headFitting < closeScale) {
                closeScale = headFitting
            }
            // He peeks up from the bottom: his eyes at their lowest place.
            faceY = LOWEST_EYES * height - EYES_BELOW_FACE * closeScale
        }
        val closeSize = closeScale * 1000f / BODY_SIZE
        val closeX = faceX + (FEET_CANVAS_X - FACE_CANVAS_X) * closeScale
        val closeY = faceY + (FEET_CANVAS_Y - FACE_CANVAS_Y) * closeScale
        if (fromBelow) {
            if (now < moveStart) {
                // Leaving: on his perch while the takeoff crouches, then up and out of the top of the screen, faster
                // and faster.
                var lift = (now - leaveStart - LEAVE_LIFTS_MS).toFloat() / (LEAVE_MS - LEAVE_LIFTS_MS).toFloat()
                if (lift < 0f) {
                    lift = 0f
                }
                if (lift > 1f) {
                    lift = 1f
                }
                val eased = lift * lift
                out[0] = perchX
                out[1] = perchY - eased * (perchY + LEAVE_ABOVE * perchSize)
                out[2] = perchSize
                return
            }
            // Coming back: already at his close size, he rises from below the bottom edge into the close framing.
            val startY = height + RISE_BELOW * closeSize
            out[0] = closeX
            out[1] = startY + (closeY - startY) * amount
            out[2] = closeSize
            return
        }
        // Between the perch and the framing: the place in a straight line, the size by its ratio (it grows evenly).
        out[0] = perchX + (closeX - perchX) * amount
        out[1] = perchY + (closeY - perchY) * amount
        val ratio = closeSize / perchSize
        out[2] = perchSize * Math.pow(ratio.toDouble(), amount.toDouble()).toFloat()
    }

    /** Where his face's middle is, given his feet ([feetX], [feetY]) and [size]: the perspective turns about it. */
    fun faceMiddle(feetX: Float, feetY: Float, size: Float, out: FloatArray) {
        val scale = size * BODY_SIZE / 1000f
        out[0] = feetX - (FEET_CANVAS_X - FACE_CANVAS_X) * scale
        out[1] = feetY - (FEET_CANVAS_Y - FACE_CANVAS_Y) * scale
    }

    /** His tilt at [now], in degrees clockwise. */
    fun tilt(now: Long, animated: Boolean): Float {
        return framing().tilt * progressAt(now, animated)
    }

    /** His turn about the vertical axis at [now] (degrees of perspective: the left side of his face nearer). */
    fun turnY(now: Long, animated: Boolean): Float {
        return framing().turnY * clamped(now, animated)
    }

    /** His turn about the horizontal axis at [now] (degrees of perspective). */
    fun turnX(now: Long, animated: Boolean): Float {
        return framing().turnX * clamped(now, animated)
    }

    /** How much the screen dims behind him at [now] (0 to 1). */
    fun dim(now: Long, animated: Boolean): Float {
        return framing().dim * clamped(now, animated)
    }

    /**
     * Moves the record button's disc and the stop button of [dock] aside at [now] while he listens close by, so he
     * never covers them all ([layer] is the layer he is drawn on, over the whole window). Only for the learner
     * speaking; back in place when he goes home.
     */
    fun glideDock(dock: MicDock, layer: View, now: Long, animated: Boolean) {
        var amount = 0f
        if (kind == CloseUpKind.SPEAKING) {
            amount = clamped(now, animated)
        }
        val width = layer.width.toFloat()
        val height = layer.height.toFloat()
        val me = IntArray(2)
        layer.getLocationInWindow(me)
        // Where the disc and the stop button rest, in the layer (their place in the window without their glide).
        val disc = FloatArray(2)
        val close = FloatArray(2)
        dock.restingMiddles(disc, close)
        // The disc goes to the right at its own height; the stop button just under where the disc is.
        val discX = (DISC_X * width / FRAME_WIDTH - (disc[0] - me[0])) * amount
        val discY = 0f
        val closeX = (CLOSE_X * width / FRAME_WIDTH - (close[0] - me[0])) * amount
        val closeY = (disc[1] + CLOSE_BELOW_DISC * height / FRAME_HEIGHT - close[1]) * amount
        val scale = 1f + (DISC_SCALE - 1f) * amount
        dock.glide(discX, discY, scale, closeX, closeY, 1f - amount)
    }

    // The framing of the close-up that plays.
    private fun framing(): Framing {
        if (kind == CloseUpKind.BIG_MOMENT) {
            return BIG_MOMENT_FRAMING
        }
        return SPEAKING_FRAMING
    }

    // How close he is at [now], kept between 0 and 1 (no overshoot: for the turns, the dim and the glide).
    private fun clamped(now: Long, animated: Boolean): Float {
        val amount = progressAt(now, animated)
        if (amount < 0f) {
            return 0f
        }
        if (amount > 1f) {
            return 1f
        }
        return amount
    }
}
