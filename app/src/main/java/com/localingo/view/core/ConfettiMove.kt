package com.localingo.view.core

// ConfettiMove.kt
//
// What this file does: it is Gallito's confetti toss. On his perch he crouches with his wings low behind him and flings
// them up over his head ("ta-da"), and at the release a handful of confetti flies up from his two wing tips. The toss
// takes 1 second; the confetti then flutters down onto his card's top edge, rests a moment and fades, while he is
// already back in his mood (the layer keeps drawing it: drawsAfter). The pieces stay above the card, so they never
// cover its words.
//
// How it fits: StageGallito starts it when a screen asks for the confetti (confettiOnStage) and he is at rest. Core's
// Confetti moves the pieces; this file throws them, draws them in the theme colors gallito_confetti_* and plays the
// clip gallito_react_toss (gallito3d/clips/react.py; TOSS_RELEASE is copied from there).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.localingo.R
import com.localingo.model.app.rig.Confetti
import com.localingo.model.app.rig.ConfettiShape

// The frame of the toss where the confetti leaves his wings (clips/react.py).
private const val TOSS_RELEASE: Double = 16.0

// The size of a piece, in dp: a strip, a wide strip, a dot.
private const val STRIP_WIDTH_DP: Float = 6f
private const val STRIP_HEIGHT_DP: Float = 10f
private const val WIDE_WIDTH_DP: Float = 8f
private const val WIDE_HEIGHT_DP: Float = 4f
private const val DOT_DP: Float = 3f

/** Gallito's confetti toss; [context] gives the clip, the colors and the screen's density. */
class ConfettiMove(private val context: Context) : GallitoMove {

    override val name: String = "toss"
    override val gapMs: Long = 0L
    override val oncePerDay: Boolean = false

    private val points: StagePoints = StagePoints(context)
    private val clock: MoveClock = MoveClock()
    private val dp: Float = context.resources.displayMetrics.density

    // The confetti's colors (the app's tokens, so a theme recolors them) and the paint and box reused to draw a piece.
    private val colors: IntArray = intArrayOf(
        context.getColor(R.color.gallito_confetti_1),
        context.getColor(R.color.gallito_confetti_2),
        context.getColor(R.color.gallito_confetti_3),
        context.getColor(R.color.gallito_confetti_4),
        context.getColor(R.color.gallito_confetti_5),
        context.getColor(R.color.gallito_confetti_6),
    )
    private val paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box: RectF = RectF()
    private val found: FloatArray = FloatArray(3)

    // Where he stands, when the toss started, the confetti of this toss (null before the release) and when it last
    // moved on.
    private var place: StagePlace? = null
    private var startedAt: Long = 0L
    private var confetti: Confetti? = null
    private var movedAt: Long = 0L
    private var edgeLeft: Float = 0f
    private var edgeRight: Float = 0f
    private var edgeY: Float = 0f

    /** It needs only his perch. */
    override fun ready(stage: StageSpots): Boolean {
        return true
    }

    /** The toss starts at [now] on his perch on [stage]; the confetti will land on his card's top edge. */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        place = StagePlace(stage.perchX, stage.perchY, stage.sizePx)
        startedAt = clock.start(points.preload(intArrayOf(R.raw.gallito_react_toss)))
        confetti = null
        movedAt = 0L
        edgeLeft = stage.cardTop.left
        edgeRight = stage.cardTop.right
        edgeY = stage.cardTop.top
    }

    /** The toss's frame at [now]; null once it is over (the confetti may still fall: drawsAfter). */
    override fun frame(now: Long): MoveFrame? {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val where = place
        if (where == null) {
            return null
        }
        val raw = R.raw.gallito_react_toss
        val at = (time - startedAt) * points.frameRate(raw) / 1000.0
        // At the release the confetti leaves his two wing tips.
        if (confetti == null && at >= TOSS_RELEASE) {
            throwConfetti(raw, where, time)
        }
        if (at >= points.frames(raw)) {
            place = null
            return null
        }
        return MoveFrame(raw, at, where.feetX, where.feetY, where.sizePx, bubbleAway = false)
    }

    /** True while a piece of the confetti is still drawn. */
    override fun drawsAfter(now: Long): Boolean {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val shown = confetti
        if (shown == null) {
            return false
        }
        step(shown, time)
        return shown.showing
    }

    /** Draws the confetti, over him: each piece turned in the screen's plane and squeezed as it turns over. */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val shown = confetti
        if (under || shown == null) {
            return
        }
        step(shown, time)
        for (piece in shown.pieces) {
            paint.color = colors[piece.color % colors.size]
            paint.alpha = (piece.opacity * 255.0).toInt()
            canvas.save()
            canvas.translate(piece.x.toFloat(), piece.y.toFloat())
            canvas.rotate(piece.angle.toFloat())
            canvas.scale(1f, piece.height.toFloat())
            if (piece.shape == ConfettiShape.DOT) {
                canvas.drawCircle(0f, 0f, DOT_DP * dp, paint)
            } else {
                var width = STRIP_WIDTH_DP
                var height = STRIP_HEIGHT_DP
                if (piece.shape == ConfettiShape.WIDE) {
                    width = WIDE_WIDTH_DP
                    height = WIDE_HEIGHT_DP
                }
                box.set(-width / 2f * dp, -height / 2f * dp, width / 2f * dp, height / 2f * dp)
                canvas.drawRoundRect(box, dp, dp, paint)
            }
            canvas.restore()
        }
    }

    /** The toss keeps no touch: every touch goes to the app. */
    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    /** A touch changes nothing: the toss is over in a second and he is on his perch. */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
    }

    /** Ends at once and takes the confetti away (a screen change, the layer hidden, animations removed). */
    override fun cancel() {
        place = null
        val shown = confetti
        if (shown != null) {
            shown.clear()
        }
        confetti = null
    }

    // Throws the confetti from his wing tips at the release frame of the clip [raw], with him at [where], at [now].
    private fun throwConfetti(raw: Int, where: StagePlace, now: Long) {
        val made = Confetti(dp.toDouble(), edgeLeft.toDouble(), edgeRight.toDouble(), edgeY.toDouble(), colors.size)
        points.attach(raw, TOSS_RELEASE, "wing_L_tip", where, found)
        val leftX = found[0]
        val leftY = found[1]
        points.attach(raw, TOSS_RELEASE, "wing_R_tip", where, found)
        made.throwFrom(leftX.toDouble(), leftY.toDouble(), found[0].toDouble(), found[1].toDouble())
        confetti = made
        movedAt = now
    }

    // Moves the confetti on to [now] (once per moment, however often it is asked).
    private fun step(shown: Confetti, now: Long) {
        if (now <= movedAt) {
            return
        }
        shown.step((now - movedAt) / 1000.0)
        movedAt = now
    }
}
