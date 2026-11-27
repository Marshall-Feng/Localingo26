package com.localingo.view.core

// CrowMove.kt
//
// What this file does: it is the morning crow. On the day's
// first calm moment on the stage between 5:00 and 10:59, Gallito rises on his toes, throws his head back and crows
// without a sound: four beats with his beak wide open, eyes shut with joy, his wings hidden, while
// a small sun rises in a bubble beside him. Today's question bubble fades meanwhile and comes back after. It takes 1.5
// seconds; a touch hides the sun bubble and lets the rest finish three times faster.
//
// How it fits: StageGallito starts it (not the director: it is a greeting, once a day, see StageGallito.refreshClock);
// the layer draws its frames and calls drawExtras for the bubble (over him). The clip is gallito3d/clips/playful.py's
// crow (res/raw/gallito_playful_crow.json); the frames when the bubble shows are copied from there. The bubble is
// drawn by SunBubbleDrawing.

import android.content.Context
import android.graphics.Canvas
import com.localingo.R
import com.localingo.model.app.rig.RigComp
import com.localingo.model.app.rig.RigEvaluator
import com.localingo.view.ui.RigDrawable
import kotlin.math.max
import kotlin.math.min

// When the sun bubble shows, in frames of the crow (SUN_FROM and SUN_UNTIL in gallito3d/clips/playful.py), and the
// frame where his beak is widest (the bubble's tail points there).
private const val SUN_FROM: Double = 16.0
private const val SUN_UNTIL: Double = 70.0
private const val WIDE_FRAME: Double = 40.0

// How long the bubble pops in and out, in milliseconds.
private const val POP_IN_MS: Long = 200L
private const val POP_OUT_MS: Long = 150L

// Where the bubble sits beside his head when the screen has no question bubble, in disc diameters from his feet.
private const val BESIDE: Float = 0.38f
private const val ABOVE: Float = 1.15f

// How much faster the rest of the crow plays after a touch.
private const val HURRY: Double = 3.0

/** The morning crow. [context] gives the clip and the bubble's colors. */
class CrowMove(private val context: Context) : GallitoMove {

    override val name: String = "crow"

    override val gapMs: Long = 0L

    override val oncePerDay: Boolean = true

    private val bubble: SunBubbleDrawing = SunBubbleDrawing(context)
    private val points: StagePoint = StagePoint()
    private val point: FloatArray = FloatArray(2)

    // Where his beak is when it is widest, in canvas pixels (read once).
    private var measured: Boolean = false
    private var beakX: Float = 0f
    private var beakY: Float = 0f

    // The crow: whether it runs, his place and size, when it started, after a touch when the hurry began and the frame
    // then (0: no touch), the bubble's top left corner and which side its tail is on, and when it popped in and out.
    private var running: Boolean = false
    private var feetX: Float = 0f
    private var feetY: Float = 0f
    private var sizePx: Float = 0f
    private var startedAt: Long = 0L
    private var hurriedAt: Long = 0L
    private var hurriedFrom: Double = 0.0
    private var bubbleLeft: Float = 0f
    private var bubbleTop: Float = 0f
    private var tailRight: Boolean = false
    private var beakOnLayerX: Float = 0f
    private var beakOnLayerY: Float = 0f
    private var poppedInAt: Long = 0L
    private var poppedOutAt: Long = 0L

    override fun ready(stage: StageSpots): Boolean {
        return stage.sizePx > 0f
    }

    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        measure()
        feetX = stage.perchX
        feetY = stage.perchY
        sizePx = stage.sizePx
        startedAt = now
        hurriedAt = 0L
        poppedInAt = 0L
        poppedOutAt = 0L
        points.toLayer(beakX, beakY, feetX, feetY, sizePx, false, point)
        beakOnLayerX = point[0]
        beakOnLayerY = point[1]
        placeBubble(stage)
        running = true
    }

    override fun frame(now: Long): MoveFrame? {
        if (!running) {
            return null
        }
        val file = clipFile()
        val at = frameAt(now, file)
        if (at >= file.frames) {
            running = false
            return null
        }
        // The bubble pops in at SUN_FROM and out at SUN_UNTIL (or at a touch).
        if (poppedInAt == 0L && hurriedAt == 0L && at >= SUN_FROM) {
            poppedInAt = now
        }
        if (poppedInAt != 0L && poppedOutAt == 0L && at >= SUN_UNTIL) {
            poppedOutAt = now
        }
        return MoveFrame(
            raw = R.raw.gallito_playful_crow,
            frame = at,
            feetX = feetX,
            feetY = feetY,
            sizePx = sizePx,
            faceQuiet = true,
            bubbleAway = true,
        )
    }

    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        if (under || poppedInAt == 0L) {
            return
        }
        // How far it has popped in: up with a small overshoot, and down again once it popped out.
        var shown = popIn(now - poppedInAt)
        if (poppedOutAt != 0L) {
            shown = min(shown, 1f - (now - poppedOutAt).toFloat() / POP_OUT_MS)
        }
        if (shown <= 0f) {
            return
        }
        bubble.draw(canvas, bubbleLeft, bubbleTop, sizePx, tailRight, beakOnLayerX, beakOnLayerY, shown,
            now - poppedInAt)
    }

    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        if (!running || hurriedAt != 0L) {
            return
        }
        // The bubble pops out, and the rest of the crow plays faster, from where he is: no jump.
        if (poppedInAt != 0L && poppedOutAt == 0L) {
            poppedOutAt = now
        }
        hurriedFrom = frameAt(now, clipFile())
        hurriedAt = now
    }

    override fun cancel() {
        running = false
        poppedInAt = 0L
        poppedOutAt = 0L
    }

    // The bubble's place: where Today's question bubble is (it fades meanwhile), else beside his head on the side with
    // room, inside the sky. Its tail is on the side toward him.
    private fun placeBubble(stage: StageSpots) {
        val width = SUN_BUBBLE_WIDTH * sizePx
        val height = SUN_BUBBLE_HEIGHT * sizePx
        val question = stage.bubble
        if (question != null) {
            bubbleLeft = question.left
            bubbleTop = question.top + (question.height() - height) / 2f
            tailRight = question.centerX() < feetX
            if (tailRight) {
                bubbleLeft = question.right - width
            }
        } else {
            bubbleLeft = feetX + BESIDE * sizePx
            tailRight = false
            if (bubbleLeft + width > stage.sky.right) {
                bubbleLeft = feetX - BESIDE * sizePx - width
                tailRight = true
            }
            bubbleTop = feetY - ABOVE * sizePx
        }
        bubbleTop = max(bubbleTop, stage.sky.top)
    }

    // How far the bubble has popped in [since] milliseconds after it began: 0 to 1 with a small overshoot.
    private fun popIn(since: Long): Float {
        val progress = min(1f, since.toFloat() / POP_IN_MS)
        val back = 1.6f
        val shifted = progress - 1f
        return 1f + (back + 1f) * shifted * shifted * shifted + back * shifted * shifted
    }

    // The clip's frame at [now]: its own pace, or after a touch three times faster from where it was.
    private fun frameAt(now: Long, file: RigComp): Double {
        if (hurriedAt != 0L) {
            return hurriedFrom + (now - hurriedAt) * file.frameRate * HURRY / 1000.0
        }
        return (now - startedAt) * file.frameRate / 1000.0
    }

    // The clip, read once and kept (as the layer reads it).
    private fun clipFile(): RigComp {
        return RigDrawable.fileOnStage(context, R.raw.gallito_playful_crow)
    }

    // Reads, once, where his beak is when it is widest (the clip's beak attach point).
    private fun measure() {
        if (measured) {
            return
        }
        val beak = RigEvaluator(clipFile()).attachPoint("beak", WIDE_FRAME)
        if (beak != null) {
            beakX = beak[0].toFloat()
            beakY = beak[1].toFloat()
        }
        measured = true
    }
}
