package com.localingo.view.core

// DizzyStars.kt
//
// What this file does: it draws the three little stars that circle over Gallito's head while he is dizzy: five-pointed
// stars in the goal yellow with a darker edge, going round an oval about once a second (core dizzyStars places them),
// fading in and out with the dizzy clip. It draws in canvas pixels of his full-body clips: the caller has placed the
// canvas as his clip is placed. Nothing flashes: the stars only move.
//
// How it fits: CritterMove draws them during the tail chase's dizzy clip, from drawExtras, after Gallito is drawn;
// the tap reactions' three-tap spin uses the same clip and the same stars. The middle of their oval rides his comb:
// it comes from the critter paths (core CritterPaths, the clip "dizzy"). The colors are theme tokens
// (gallito_critter_*).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.localingo.R
import com.localingo.model.app.rig.DIZZY_STAR_INNER
import com.localingo.model.app.rig.DIZZY_STAR_OUTER
import com.localingo.model.app.rig.dizzyStars
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// How much room the stars take round the middle of their oval, in canvas pixels (for fading them as a whole).
private const val ROOM: Float = 170f

/** Draws the dizzy stars, with their colors read once from [context]. */
class DizzyStars(context: Context) {

    private val starFill: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starEdge: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val star: Path = Path()

    init {
        starFill.style = Paint.Style.FILL
        starFill.color = context.getColor(R.color.gallito_critter_star)
        starEdge.style = Paint.Style.STROKE
        starEdge.color = context.getColor(R.color.gallito_critter_star_edge)
        starEdge.strokeWidth = 3.5f
        starEdge.strokeJoin = Paint.Join.ROUND
        // A five-pointed star round (0, 0), its first point up: outer and inner corners in turn.
        for (corner in 0 until 10) {
            val angle = -PI / 2.0 + corner * PI / 5.0
            var radius = DIZZY_STAR_INNER
            if (corner % 2 == 0) {
                radius = DIZZY_STAR_OUTER
            }
            val x = (radius * cos(angle)).toFloat()
            val y = (radius * sin(angle)).toFloat()
            if (corner == 0) {
                star.moveTo(x, y)
            } else {
                star.lineTo(x, y)
            }
        }
        star.close()
    }

    /**
     * Draws the stars at frame [frame] of the dizzy clip, circling over ([middleX], [middleY]) in canvas pixels, as
     * much as [shown] (0 to 1).
     */
    fun draw(canvas: Canvas, middleX: Double, middleY: Double, frame: Double, shown: Float) {
        if (shown <= 0f) {
            return
        }
        val x = middleX.toFloat()
        val y = middleY.toFloat()
        canvas.saveLayerAlpha(x - ROOM, y - ROOM, x + ROOM, y + ROOM, (255f * shown).toInt())
        for (place in dizzyStars(middleX, middleY, frame)) {
            canvas.save()
            canvas.translate(place.x.toFloat(), place.y.toFloat())
            canvas.rotate(place.spin.toFloat())
            canvas.scale(place.scale.toFloat(), place.scale.toFloat())
            canvas.drawPath(star, starFill)
            canvas.drawPath(star, starEdge)
            canvas.restore()
        }
        canvas.restore()
    }
}
