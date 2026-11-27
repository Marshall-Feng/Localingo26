package com.localingo.view.core

// StagePoints.kt
//
// What this file does: it finds where a point of Gallito's drawing is on the layer while he plays a clip on the stage:
// one of his attach points (a wing tip, his beak, a foot) or any point of his canvas, at a frame of a clip, for a given
// place of his feet, size, flip and turn. It places the point exactly as GallitoLayer places the clip (the stage view
// he would stand in, the file placed in it as DiscCrop says, flipped about his feet, turned about his middle), so what
// a reaction draws at his wing tip stays in his wing.
//
// How it fits: the reaction moves (WingFiveMove, ConfettiMove, NotesMove, TapMove, OfferMove) ask it for the places of
// what they draw or hold. It reads the clips of res/raw through RigDrawable and the core rig engine (RigEvaluator).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.os.SystemClock
import com.localingo.model.app.rig.RigEvaluator
import com.localingo.view.ui.BODY_SIZE
import com.localingo.view.ui.RigDrawable
import com.localingo.view.ui.STAGE_FEET
import com.localingo.view.ui.STAGE_WIDTH
import com.localingo.view.ui.placeOnStage

// His middle, the point a turn turns him about, in disc diameters above his feet (as GallitoLayer turns him).
private const val MIDDLE_ABOVE_FEET: Float = 0.445f

/**
 * Where Gallito is drawn: his feet ([feetX], [feetY], layer pixels), his size ([sizePx], the diameter of the disc he
 * would have), flipped when [mirrored], turned [rotation] degrees clockwise about his middle. As in a MoveFrame.
 */
class StagePlace(
    val feetX: Float,
    val feetY: Float,
    val sizePx: Float,
    val mirrored: Boolean = false,
    val rotation: Float = 0f,
)

/** Finds points of his clips on the layer; [context] gives the files of res/raw. Main thread only. */
class StagePoints(private val context: Context) {

    // The evaluator of each clip (by raw file), made once, and a matrix and a point reused for every question.
    private val evaluators: MutableMap<Int, RigEvaluator> = HashMap()
    private val placing: Matrix = Matrix()
    private val point: FloatArray = FloatArray(2)

    /**
     * The attach point [name] ("wing_L_tip", "wing_R_tip", "beak", "foot_L", "foot_R") of the clip [raw] at [frame], with
     * him at [place]: written into [out] as x, y (layer pixels) and its angle (degrees, clockwise). Gives back false when
     * the clip has no such point.
     */
    fun attach(raw: Int, frame: Double, name: String, place: StagePlace, out: FloatArray): Boolean {
        val found = evaluator(raw).attachPoint(name, frame)
        if (found == null) {
            return false
        }
        canvasPoint(raw, found[0].toFloat(), found[1].toFloat(), place, out)
        // The angle turns with him, and a flipped drawing mirrors it.
        var angle = found[2].toFloat()
        if (place.mirrored) {
            angle = 180f - angle
        }
        out[2] = angle + place.rotation
        return true
    }

    /**
     * The point ([x], [y]) of the canvas of the clip [raw] (a full-body file's canvas pixels: his feet are at 500, 940),
     * with him at [place]: written into [out] as x, y in layer pixels.
     */
    fun canvasPoint(raw: Int, x: Float, y: Float, place: StagePlace, out: FloatArray) {
        val file = RigDrawable.fileOnStage(context, raw)
        // The stage view he would stand in: 2 disc diameters wide, his feet at its middle, STAGE_FEET under its top.
        val viewWidth = STAGE_WIDTH * place.sizePx
        val left = place.feetX - viewWidth / 2f
        val top = place.feetY - STAGE_FEET * place.sizePx
        placeOnStage(placing, viewWidth.toInt(), file.width.toInt(), file.width > file.height)
        point[0] = x
        point[1] = y
        placing.mapPoints(point)
        var atX = left + point[0]
        var atY = top + point[1]
        // Flipped about his feet.
        if (place.mirrored) {
            atX = 2f * place.feetX - atX
        }
        // Turned about his middle, clockwise as the canvas turns.
        if (place.rotation != 0f) {
            val middleY = place.feetY - MIDDLE_ABOVE_FEET * place.sizePx
            val radians = Math.toRadians(place.rotation.toDouble())
            val cosine = Math.cos(radians).toFloat()
            val sine = Math.sin(radians).toFloat()
            val dx = atX - place.feetX
            val dy = atY - middleY
            atX = place.feetX + dx * cosine - dy * sine
            atY = middleY + dx * sine + dy * cosine
        }
        out[0] = atX
        out[1] = atY
    }

    /**
     * Places [canvas] as GallitoLayer places the clip [raw] with his feet and size at [place] (not flipped or turned):
     * then a drawing in the clip's canvas pixels lands on him (the dizzy stars). The caller saves and restores the
     * canvas around it.
     */
    fun placeCanvas(canvas: Canvas, raw: Int, place: StagePlace) {
        val file = RigDrawable.fileOnStage(context, raw)
        val viewWidth = STAGE_WIDTH * place.sizePx
        placeOnStage(placing, viewWidth.toInt(), file.width.toInt(), file.width > file.height)
        canvas.translate(place.feetX - viewWidth / 2f, place.feetY - STAGE_FEET * place.sizePx)
        canvas.concat(placing)
    }

    /** How many layer pixels one canvas pixel of a full-body file is when he has the size [sizePx]. */
    fun canvasScale(sizePx: Float): Float {
        return BODY_SIZE * sizePx / 1000f
    }

    /**
     * Reads the clips [raws] now (each file is read once and kept), and gives back the clock's time after reading
     * (uptime milliseconds): a move that starts reads its clips first and starts its clock then, so the first reading
     * of a file never eats the move's first frames.
     */
    fun preload(raws: IntArray): Long {
        for (raw in raws) {
            evaluator(raw)
        }
        return SystemClock.uptimeMillis()
    }

    /** How many frames the clip [raw] has. */
    fun frames(raw: Int): Double {
        return RigDrawable.fileOnStage(context, raw).frames
    }

    /** How many frames a second the clip [raw] plays. */
    fun frameRate(raw: Int): Double {
        return RigDrawable.fileOnStage(context, raw).frameRate
    }

    // The evaluator of the clip [raw], made the first time.
    private fun evaluator(raw: Int): RigEvaluator {
        val made = evaluators[raw]
        if (made != null) {
            return made
        }
        val evaluator = RigEvaluator(RigDrawable.fileOnStage(context, raw))
        evaluators[raw] = evaluator
        return evaluator
    }
}
