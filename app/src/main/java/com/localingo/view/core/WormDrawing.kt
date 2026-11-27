package com.localingo.view.core

// WormDrawing.kt
//
// What this file does: it draws the worm snack's inchworm and the soft puff of crumbs where Gallito's beak takes it.
// The worm is seven round segments in two leaf greens, tail first and head last, with a face on the head (a dot eye
// with a glint, a blush, a small smile) tilted along its neck; it is drawn from its shape (core WormShape) at its place
// (core Worm), mirrored when its head points right, and scaled from worm units to pixels.
//
// How it fits: BugMove calls drawWorm from drawExtras before Gallito is drawn (the layer cuts it at the card's top
// edge, so the worm rises from behind the card) and drawCrumbs after him. The colors are theme tokens (gallito_worm_*).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.localingo.R
import com.localingo.model.app.rig.Worm
import com.localingo.model.app.rig.WormPose
import com.localingo.model.app.rig.WormShape
import kotlin.math.atan2
import kotlin.math.max

// How long the puff of crumbs lasts, in milliseconds.
const val CRUMBS_MS: Long = 380L

// The three crumbs: where each flies to, in worm units from the beak (x, y pairs).
private val CRUMB_FLIGHT: FloatArray = floatArrayOf(-10f, -8f, 9f, -10f, 2f, -14f)

// A crumb's radius, in worm units.
private const val CRUMB_RADIUS: Float = 3f

/** Draws the worm and the crumbs with the worm's colors (read once from [context]). */
class WormDrawing(context: Context) {

    private val light: Paint = fill(context.getColor(R.color.gallito_worm_light))
    private val dark: Paint = fill(context.getColor(R.color.gallito_worm_dark))
    private val blush: Paint = fill(context.getColor(R.color.gallito_worm_blush))
    private val eye: Paint = fill(context.getColor(R.color.gallito_worm_eye))
    private val glint: Paint = fill(context.getColor(R.color.gallito_worm_glint))
    private val crumb: Paint = fill(context.getColor(R.color.gallito_worm_crumb))
    private val smile: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val smilePath: Path = Path()
    private val oval: RectF = RectF()

    init {
        smile.style = Paint.Style.STROKE
        smile.color = context.getColor(R.color.gallito_worm_eye)
        smile.strokeWidth = 0.8f
        smile.strokeCap = Paint.Cap.ROUND
        // The smile, in worm units around the head's middle (facing left).
        smilePath.moveTo(-3.9f, 1.2f)
        smilePath.quadTo(-3.0f, 2.4f, -1.8f, 1.6f)
    }

    /** Draws [worm] at [now] (milliseconds) on [canvas]; nothing when it is gone. */
    fun drawWorm(canvas: Canvas, worm: Worm, now: Long) {
        if (worm.gone) {
            return
        }
        val pose: WormPose = WormShape.pose(worm.mode, worm.secondsAt(now), worm.travel, worm.rise, worm.lay)
        val unit = worm.unitPx.toFloat()
        // Sliding back down behind the card: the whole worm goes down by its height (the layer cuts it at the edge).
        val sinkPx = worm.sunk * (WormShape.LENGTH + 10.0) * worm.unitPx
        canvas.save()
        canvas.translate(worm.x.toFloat(), (worm.groundY - worm.lift + sinkPx).toFloat())
        if (worm.headLeft) {
            canvas.scale(unit, unit)
        } else {
            canvas.scale(-unit, unit)
        }
        // The segments, tail first, so the head is drawn last, over the others.
        val radii = WormShape.RADII
        var index = radii.size - 1
        while (index >= 0) {
            var paint = light
            if (index % 2 == 1) {
                paint = dark
            }
            canvas.drawCircle(pose.xs[index].toFloat(), pose.ys[index].toFloat(), radii[index].toFloat(), paint)
            index = index - 1
        }
        // The face on the head, tilted along the neck (a little less than the neck itself).
        val neckDx = pose.xs[1] - pose.xs[0]
        val neckDy = pose.ys[1] - pose.ys[0]
        val tilt = Math.toDegrees(atan2(neckDy, neckDx)) * 0.6
        canvas.translate(pose.xs[0].toFloat(), pose.ys[0].toFloat())
        canvas.rotate(tilt.toFloat())
        oval.set(0.4f - 1.9f, 1.6f - 1.1f, 0.4f + 1.9f, 1.6f + 1.1f)
        canvas.drawOval(oval, blush)
        canvas.drawCircle(-1.9f, -1.3f, 1.3f, eye)
        canvas.drawCircle(-1.5f, -1.8f, 0.45f, glint)
        canvas.drawPath(smilePath, smile)
        canvas.restore()
    }

    /**
     * Draws the puff of crumbs at ([x], [y]) (the beak, layer pixels), [elapsed] milliseconds after the beak closed,
     * with [unitPx] pixels to a worm unit: three crumbs fly a little apart, grow and fade.
     */
    fun drawCrumbs(canvas: Canvas, x: Float, y: Float, elapsed: Long, unitPx: Float) {
        if (elapsed < 0L || elapsed >= CRUMBS_MS) {
            return
        }
        val progress = elapsed.toFloat() / CRUMBS_MS
        val eased = 1f - (1f - progress) * (1f - progress)
        crumb.alpha = max(0, (242f * (1f - progress)).toInt())
        val radius = CRUMB_RADIUS * unitPx * (0.6f + 0.5f * eased)
        var at = 0
        while (at < CRUMB_FLIGHT.size) {
            val crumbX = x + CRUMB_FLIGHT[at] * unitPx * eased
            val crumbY = y + CRUMB_FLIGHT[at + 1] * unitPx * eased
            canvas.drawCircle(crumbX, crumbY, radius, crumb)
            at = at + 2
        }
    }

    // A paint that fills with [color], with smooth edges.
    private fun fill(color: Int): Paint {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = color
        return paint
    }
}
