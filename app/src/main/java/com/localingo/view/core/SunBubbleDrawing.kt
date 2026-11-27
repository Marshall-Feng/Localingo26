package com.localingo.view.core

// SunBubbleDrawing.kt
//
// What this file does: it draws the sun bubble of the morning crow: a small white bubble like Today's question
// bubble, with a clay sun rising in it over a strip of morning ground, its rays turning slowly. The bubble pops in with
// a small overshoot and pops out. The sun takes the stage's morning sun color (StageColors), so the sky and the bubble
// agree; the bubble is the card's white on the card's ledge.
//
// How it fits: CrowMove calls draw from drawExtras, over Gallito, while he crows.

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.localingo.R
import com.localingo.view.ui.StageColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The bubble's size, in his disc diameters (the design reference's 86 by 74 pixels next to a Gallito of 182). */
const val SUN_BUBBLE_WIDTH: Float = 0.47f
const val SUN_BUBBLE_HEIGHT: Float = 0.41f

// Its corners and its ledge, in disc diameters.
private const val CORNER: Float = 0.12f
private const val LEDGE: Float = 0.022f
private const val TAIL: Float = 0.062f

// The sun: its radius, its rays (from, to, how thick), the strip of ground, in disc diameters; how fast the rays turn
// (degrees a second) and how long the sun takes to rise (milliseconds).
private const val SUN_RADIUS: Float = 0.1f
private const val RAY_FROM: Float = 0.135f
private const val RAY_TO: Float = 0.165f
private const val RAY_WIDTH: Float = 0.016f
private const val GROUND: Float = 0.08f
private const val RAYS_PER_SECOND: Float = 60f
private const val RISE_MS: Long = 450L

/** Draws the morning crow's sun bubble. [context] gives the colors. */
class SunBubbleDrawing(context: Context) {

    private val bubblePaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ledgePaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sunPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadePaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lightPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rayPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val groundPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box: RectF = RectF()
    private val outline: Path = Path()
    private val tail: Path = Path()

    // How see-through the sun's shade and its light are at full strength (from their colors).
    private val shadeAlpha: Int
    private val lightAlpha: Int

    init {
        val morning = StageColors.morning(context)
        bubblePaint.color = context.getColor(R.color.card)
        ledgePaint.color = context.getColor(R.color.card_ledge)
        sunPaint.color = morning.sun
        shadePaint.color = context.getColor(R.color.gallito_sun_shade)
        lightPaint.color = context.getColor(R.color.gallito_sun_light)
        rayPaint.color = morning.sun
        rayPaint.style = Paint.Style.STROKE
        rayPaint.strokeCap = Paint.Cap.ROUND
        groundPaint.color = morning.ground
        shadeAlpha = shadePaint.alpha
        lightAlpha = lightPaint.alpha
    }

    /**
     * Draws the bubble with its top left corner at ([left], [top]) for a Gallito of size [sizePx]; its tail points to
     * the side of [tailRight] (true: the right side) toward ([toX], [toY]), his beak. [shown] is how far it has popped
     * in (0 to 1, a little over 1 in the overshoot) and [since] how long it has shown, in milliseconds (the sun rises,
     * the rays turn).
     */
    fun draw(canvas: Canvas, left: Float, top: Float, sizePx: Float, tailRight: Boolean, toX: Float, toY: Float,
             shown: Float, since: Long) {
        if (shown <= 0f) {
            return
        }
        val width = SUN_BUBBLE_WIDTH * sizePx
        val height = SUN_BUBBLE_HEIGHT * sizePx
        val corner = CORNER * sizePx
        // It pops in from the corner nearest his beak.
        var pivotX = left
        if (tailRight) {
            pivotX = left + width
        }
        val pivotY = top + height
        canvas.save()
        canvas.scale(0.4f + 0.6f * shown, 0.4f + 0.6f * shown, pivotX, pivotY)
        val alpha = (255f * minOf(1f, shown)).toInt()
        bubblePaint.alpha = alpha
        ledgePaint.alpha = alpha
        // The ledge under the bubble, then the bubble and its tail.
        box.set(left, top + LEDGE * sizePx, left + width, top + height + LEDGE * sizePx)
        canvas.drawRoundRect(box, corner, corner, ledgePaint)
        box.set(left, top, left + width, top + height)
        canvas.drawRoundRect(box, corner, corner, bubblePaint)
        drawTail(canvas, left, top, width, height, sizePx, tailRight, toX, toY)
        // Inside the bubble: the ground strip and the sun rising over it, cut to the bubble's rounded shape.
        outline.reset()
        outline.addRoundRect(box, corner, corner, Path.Direction.CW)
        canvas.clipPath(outline)
        groundPaint.alpha = alpha
        canvas.drawRect(left, top + height - GROUND * sizePx, left + width, top + height, groundPaint)
        drawSun(canvas, left + width / 2f, top, height, sizePx, since, alpha)
        canvas.restore()
    }

    // The tail: a small rounded square turned 45 degrees at the bubble's lower side nearer his beak.
    private fun drawTail(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, sizePx: Float,
                         tailRight: Boolean, toX: Float, toY: Float) {
        val half = TAIL * sizePx
        var x = left
        if (tailRight) {
            x = left + width
        }
        val y = top + height * 0.68f
        // Leaned a little toward his beak.
        val lean = Math.toDegrees(atan2((toY - y).toDouble(), (toX - x).toDouble())).toFloat()
        tail.reset()
        tail.addRoundRect(-half, -half, half, half, half * 0.3f, half * 0.3f, Path.Direction.CW)
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(45f + lean * 0.1f)
        canvas.drawPath(tail, bubblePaint)
        canvas.restore()
    }

    // The sun at the bubble's middle ([middleX]), rising from below the bubble's bottom to its place over [RISE_MS],
    // with its rays turning.
    private fun drawSun(canvas: Canvas, middleX: Float, top: Float, height: Float, sizePx: Float, since: Long,
                        alpha: Int) {
        val radius = SUN_RADIUS * sizePx
        var rise = since.toFloat() / RISE_MS
        if (rise > 1f) {
            rise = 1f
        }
        val eased = 1f - (1f - rise) * (1f - rise) * (1f - rise)
        val restY = top + height * 0.42f
        val lowY = top + height + radius
        val middleY = lowY + (restY - lowY) * eased
        // The rays, turning slowly.
        rayPaint.strokeWidth = RAY_WIDTH * sizePx
        rayPaint.alpha = alpha
        val turn = since / 1000f * RAYS_PER_SECOND
        for (index in 0 until 8) {
            val angle = Math.toRadians((turn + 45f * index).toDouble())
            val fromX = middleX + (RAY_FROM * sizePx * cos(angle)).toFloat()
            val fromY = middleY + (RAY_FROM * sizePx * sin(angle)).toFloat()
            val toX = middleX + (RAY_TO * sizePx * cos(angle)).toFloat()
            val toY = middleY + (RAY_TO * sizePx * sin(angle)).toFloat()
            canvas.drawLine(fromX, fromY, toX, toY, rayPaint)
        }
        // The clay sun: its ledge (the same color, shaded), its face, a small light.
        sunPaint.alpha = alpha
        shadePaint.alpha = shadeAlpha * alpha / 255
        lightPaint.alpha = lightAlpha * alpha / 255
        canvas.drawCircle(middleX, middleY + radius * 0.14f, radius, sunPaint)
        canvas.drawCircle(middleX, middleY + radius * 0.14f, radius, shadePaint)
        canvas.drawCircle(middleX, middleY, radius, sunPaint)
        canvas.drawCircle(middleX - radius * 0.32f, middleY - radius * 0.32f, radius * 0.27f, lightPaint)
    }
}
