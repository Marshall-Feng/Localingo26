package com.localingo.view.core

// KnockMove.kt
//
// What this file does: it is "peck the glass", an idle move of the living stage. On his perch Gallito squares up to the learner, leans back and knocks twice on the screen with his
// beak, as if the glass were a window between them, then tilts his head with interest. At each knock a small ring
// spreads where his beak meets the glass, with a breath of fog that fades. He keeps his size. The
// whole move takes 1.4 seconds; a touch lets it finish three times faster, with no more marks.
//
// How it fits: GallitoLayer registers it with one line in its StageGallito's moves; the director (core
// GallitoDirector) starts it when the app is calm. The layer draws the frames it gives (MoveFrame) and calls
// drawExtras for the marks (over him). The clip is gallito3d/clips/playful.py's (res/raw/gallito_playful_knock.json);
// the frames of the knocks are copied from there, and the marks are placed at the clip's beak attach point.

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.localingo.R
import com.localingo.model.app.rig.RigComp
import com.localingo.model.app.rig.RigEvaluator
import com.localingo.view.ui.RigDrawable

// The frames where his beak meets the glass (KNOCK_FRAMES in gallito3d/clips/playful.py).
private val KNOCK_FRAMES: DoubleArray = doubleArrayOf(27.0, 43.0)

// The two rings of a knock: their width and height in his disc diameters (the design reference's 20 by 14 and 32 by
// 22 pixels next to a Gallito of 182), when each starts after the knock and how long it spreads, in milliseconds.
private const val RING_SMALL_WIDTH: Float = 0.11f
private const val RING_SMALL_HEIGHT: Float = 0.077f
private const val RING_BIG_WIDTH: Float = 0.176f
private const val RING_BIG_HEIGHT: Float = 0.121f
private const val RING_SMALL_MS: Long = 320L
private const val RING_BIG_DELAY_MS: Long = 40L
private const val RING_BIG_MS: Long = 420L

// The fog: its width and height in disc diameters, and how long it shows.
private const val FOG_WIDTH: Float = 0.165f
private const val FOG_HEIGHT: Float = 0.11f
private const val FOG_MS: Long = 1_400L

// The rings' line, in dp (a light line over a thin dark one, so it reads on any color under it).
private const val RING_LINE_DP: Float = 2f
private const val RING_EDGE_DP: Float = 1f

// How much faster the rest of the move plays after a touch.
private const val HURRY: Double = 3.0

/** Peck the glass. [context] gives the clip and the marks' colors. */
class KnockMove(private val context: Context) : GallitoMove {

    override val name: String = "knock"

    // The director's own rules are enough: no extra gap of its own.
    override val gapMs: Long = 0L

    override val oncePerDay: Boolean = false

    private val density: Float = context.resources.displayMetrics.density
    private val points: StagePoint = StagePoint()
    private val point: FloatArray = FloatArray(2)
    private val ringPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fogPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval: RectF = RectF()

    // How see-through the rings' dark edge is at full strength (from its color).
    private val edgeAlpha: Int = Color.alpha(context.getColor(R.color.gallito_knock_edge))

    // Where his beak is at each knock, in the clip's canvas pixels (read once from the clip).
    private var measured: Boolean = false
    private val beakX: FloatArray = FloatArray(KNOCK_FRAMES.size)
    private val beakY: FloatArray = FloatArray(KNOCK_FRAMES.size)

    // The move: whether it runs, his place and size, when it started, and after a touch, when the hurry began and the
    // clip's frame then (0: no touch).
    private var running: Boolean = false
    private var feetX: Float = 0f
    private var feetY: Float = 0f
    private var sizePx: Float = 0f
    private var startedAt: Long = 0L
    private var hurriedAt: Long = 0L
    private var hurriedFrom: Double = 0.0

    // When each knock happened (0: not yet), and where its marks are on the layer.
    private val knockedAt: LongArray = LongArray(KNOCK_FRAMES.size)
    private val markX: FloatArray = FloatArray(KNOCK_FRAMES.size)
    private val markY: FloatArray = FloatArray(KNOCK_FRAMES.size)

    init {
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = RING_LINE_DP * density
        ringPaint.color = context.getColor(R.color.gallito_knock_ring)
        edgePaint.style = Paint.Style.STROKE
        edgePaint.strokeWidth = (RING_LINE_DP + 2f * RING_EDGE_DP) * density
        edgePaint.color = context.getColor(R.color.gallito_knock_edge)
    }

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
        for (index in KNOCK_FRAMES.indices) {
            knockedAt[index] = 0L
            points.toLayer(beakX[index], beakY[index], feetX, feetY, sizePx, false, point)
            markX[index] = point[0]
            markY[index] = point[1]
        }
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
        // A knock happens when the clip reaches it (none after a touch).
        for (index in KNOCK_FRAMES.indices) {
            if (knockedAt[index] == 0L && hurriedAt == 0L && at >= KNOCK_FRAMES[index]) {
                knockedAt[index] = now
            }
        }
        return MoveFrame(
            raw = R.raw.gallito_playful_knock,
            frame = at,
            feetX = feetX,
            feetY = feetY,
            sizePx = sizePx,
            faceQuiet = true,
            bubbleAway = false,
        )
    }

    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        if (under) {
            return
        }
        for (index in KNOCK_FRAMES.indices) {
            val knocked = knockedAt[index]
            if (knocked == 0L) {
                continue
            }
            val since = now - knocked
            drawFog(canvas, markX[index], markY[index], since)
            drawRing(canvas, markX[index], markY[index], since, RING_SMALL_WIDTH, RING_SMALL_HEIGHT, RING_SMALL_MS)
            drawRing(canvas, markX[index], markY[index], since - RING_BIG_DELAY_MS, RING_BIG_WIDTH, RING_BIG_HEIGHT,
                RING_BIG_MS)
        }
    }

    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        if (!running || hurriedAt != 0L) {
            return
        }
        // The rest plays three times faster, from the frame he is at: he is back at rest at once, with no jump.
        hurriedFrom = frameAt(now, clipFile())
        hurriedAt = now
    }

    override fun cancel() {
        running = false
        for (index in KNOCK_FRAMES.indices) {
            knockedAt[index] = 0L
        }
    }

    // A ring [since] milliseconds after its knock, at ([x], [y]): it grows from half its size to one and a half times
    // over [length] milliseconds and fades out. Nothing before it starts or after it ends.
    private fun drawRing(canvas: Canvas, x: Float, y: Float, since: Long, width: Float, height: Float, length: Long) {
        if (since < 0L || since >= length) {
            return
        }
        val progress = since.toFloat() / length
        val eased = 1f - (1f - progress) * (1f - progress)
        val scale = 0.5f + eased
        val halfWidth = width * sizePx * scale / 2f
        val halfHeight = height * sizePx * scale / 2f
        oval.set(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight)
        val alpha = ((1f - progress) * 0.95f * 255f).toInt()
        edgePaint.alpha = alpha * edgeAlpha / 255
        ringPaint.alpha = alpha
        canvas.drawOval(oval, edgePaint)
        canvas.drawOval(oval, ringPaint)
    }

    // The breath of fog [since] milliseconds after its knock, at ([x], [y]): it comes up quickly and fades slowly.
    private fun drawFog(canvas: Canvas, x: Float, y: Float, since: Long) {
        if (since < 0L || since >= FOG_MS) {
            return
        }
        val progress = since.toFloat() / FOG_MS
        var strength = 1f - (progress - 0.12f) / 0.88f
        if (progress < 0.12f) {
            strength = progress / 0.12f
        }
        val halfWidth = FOG_WIDTH * sizePx / 2f
        val halfHeight = FOG_HEIGHT * sizePx / 2f
        val fog = context.getColor(R.color.gallito_knock_fog)
        val clear = fog and 0x00FFFFFF
        fogPaint.shader = RadialGradient(x, y, halfWidth, fog, clear, Shader.TileMode.CLAMP)
        fogPaint.alpha = (strength * 255f).toInt()
        canvas.save()
        canvas.scale(1f, halfHeight / halfWidth, x, y)
        canvas.drawCircle(x, y, halfWidth, fogPaint)
        canvas.restore()
    }

    // The clip's frame at [now]: its own pace, or after a touch, three times faster from where it was.
    private fun frameAt(now: Long, file: RigComp): Double {
        if (hurriedAt != 0L) {
            return hurriedFrom + (now - hurriedAt) * file.frameRate * HURRY / 1000.0
        }
        return (now - startedAt) * file.frameRate / 1000.0
    }

    // The clip, read once and kept (as the layer reads it).
    private fun clipFile(): RigComp {
        return RigDrawable.fileOnStage(context, R.raw.gallito_playful_knock)
    }

    // Reads, once, where his beak is at each knock (the clip's beak attach point).
    private fun measure() {
        if (measured) {
            return
        }
        val evaluator = RigEvaluator(clipFile())
        for (index in KNOCK_FRAMES.indices) {
            val beak = evaluator.attachPoint("beak", KNOCK_FRAMES[index])
            if (beak != null) {
                beakX[index] = beak[0].toFloat()
                beakY[index] = beak[1].toFloat()
            }
        }
        measured = true
    }
}
