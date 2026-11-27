package com.localingo.view.core

// WingFiveMove.kt
//
// What this file does: it is Gallito's wing-five. When the learner finishes something he raises his left wing, palm to the
// learner, and waits up to 2.5 seconds. A tap on the wing is a high five: the wing pushes toward the learner, a small
// burst flies out of it once, he squashes with happy eyes and the wing comes down. With no tap (or a touch elsewhere, or
// a screen reader that keeps no touch) he gives himself the five: a clap in front of his chest, happy eyes. It is short:
// 0.27 s up, then 0.53 s or 0.67 s.
//
// How it fits: StageGallito starts it as the celebration a done page asks for (celebrateOnStage). The layer keeps a
// touch on the raised wing (takesTouch) and draws the burst (drawExtras). The clips are gallito3d/clips/react.py's
// (react_five_*); SLAP_FRAME and CLAP_FRAME are copied from there.

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import com.localingo.R

// The frame of react_five_slap where the wing hits, and of react_five_self where the wings clap (clips/react.py).
private const val SLAP_FRAME: Double = 5.0
private const val CLAP_FRAME: Double = 10.0

// How long he waits for the tap, in milliseconds.
private const val WAIT_MS: Long = 2_500L

// The burst: how long it flies out, in milliseconds; its size, in disc diameters (the slap's and the clap's).
private const val BURST_MS: Long = 280L
private const val SLAP_BURST: Float = 0.2f
private const val CLAP_BURST: Float = 0.16f

// The tap zone on the raised wing: at least this many dp across (a tappable part), or this part of his size.
private const val WING_ZONE_DP: Float = 56f
private const val WING_ZONE_SIZE: Float = 0.36f

// His shoulder on the canvas (the wing's pivot): the zone is half way from the wing's tip to it.
private const val SHOULDER_X: Float = 344f
private const val SHOULDER_Y: Float = 630f

// The canvas point of his chest, where the clap's burst flies out.
private const val CHEST_X: Float = 500f
private const val CHEST_Y: Float = 720f

/** Where the wing-five is. */
private enum class FivePhase {
    UP,
    WAITING,
    SLAP,
    SELF,
}

/** Gallito's wing-five; [context] gives the clips, the colors and the screen's density. */
class WingFiveMove(private val context: Context) : GallitoMove {

    override val name: String = "five"
    override val gapMs: Long = 0L
    override val oncePerDay: Boolean = false

    private val points: StagePoints = StagePoints(context)
    private val clock: MoveClock = MoveClock()
    private val dp: Float = context.resources.displayMetrics.density

    // Where he stands (his perch), the phase, when it started, and where the burst flies out and when.
    private var place: StagePlace? = null
    private var phase: FivePhase = FivePhase.UP
    private var phaseAt: Long = 0L
    private var burstX: Float = 0f
    private var burstY: Float = 0f
    private var burstSize: Float = 0f
    private var burstAt: Long = 0L

    // The burst's two colors and its paint; a point reused for every question.
    private val burstColors: IntArray = intArrayOf(
        context.getColor(R.color.gallito_burst_1),
        context.getColor(R.color.gallito_burst_2),
    )
    private val burstPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val found: FloatArray = FloatArray(3)

    init {
        burstPaint.style = Paint.Style.STROKE
        burstPaint.strokeCap = Paint.Cap.ROUND
    }

    /** It needs only his perch. */
    override fun ready(stage: StageSpots): Boolean {
        return true
    }

    /** The wing goes up at [now], on his perch on [stage]. */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        place = StagePlace(stage.perchX, stage.perchY, stage.sizePx)
        phase = FivePhase.UP
        phaseAt = clock.start(points.preload(intArrayOf(R.raw.gallito_react_five_up, R.raw.gallito_react_five_wait,
            R.raw.gallito_react_five_slap, R.raw.gallito_react_five_self)))
        burstAt = 0L
    }

    /** The frame to draw at [now]; null once the wing is down again. */
    override fun frame(now: Long): MoveFrame? {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val where = place
        if (where == null) {
            return null
        }
        // The wing up, then the wait (until a tap or its time is up), then the five or the one he gives himself.
        if (phase == FivePhase.UP) {
            val at = framesSince(R.raw.gallito_react_five_up, time)
            if (at >= points.frames(R.raw.gallito_react_five_up)) {
                phase = FivePhase.WAITING
                phaseAt = time
            } else {
                return frameOf(R.raw.gallito_react_five_up, at, where)
            }
        }
        if (phase == FivePhase.WAITING) {
            if (time - phaseAt >= WAIT_MS) {
                begin(FivePhase.SELF, time)
            } else {
                val loop = points.frames(R.raw.gallito_react_five_wait)
                return frameOf(R.raw.gallito_react_five_wait, framesSince(R.raw.gallito_react_five_wait, time) % loop,
                    where)
            }
        }
        var raw = R.raw.gallito_react_five_self
        if (phase == FivePhase.SLAP) {
            raw = R.raw.gallito_react_five_slap
        }
        val at = framesSince(raw, time)
        if (at >= points.frames(raw)) {
            place = null
            return null
        }
        // The burst flies out once: at the slap from his wing, at the clap from his chest.
        if (burstAt == 0L && phase == FivePhase.SLAP && at >= SLAP_FRAME) {
            points.attach(raw, SLAP_FRAME, "wing_L_tip", where, found)
            startBurst(found[0], found[1], SLAP_BURST * where.sizePx, time)
        }
        if (burstAt == 0L && phase == FivePhase.SELF && at >= CLAP_FRAME) {
            points.canvasPoint(raw, CHEST_X, CHEST_Y, where, found)
            startBurst(found[0], found[1], CLAP_BURST * where.sizePx, time)
        }
        return frameOf(raw, at, where)
    }

    /** Draws the burst, over him, while it flies out: six short strokes that grow and fade once. */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        if (under || burstAt == 0L) {
            return
        }
        val progress = (time - burstAt).toFloat() / BURST_MS
        if (progress >= 1f) {
            return
        }
        val eased = 1f - (1f - progress) * (1f - progress) * (1f - progress)
        val inner = burstSize * (0.2f + 0.7f * eased)
        val outer = burstSize * (0.35f + 0.65f * eased)
        burstPaint.strokeWidth = 3f * dp
        for (index in 0 until 6) {
            val angle = index / 6.0 * 2.0 * Math.PI + 0.3
            burstPaint.color = burstColors[index % 2]
            burstPaint.alpha = ((1f - progress * progress) * 255f).toInt()
            val cosine = Math.cos(angle).toFloat()
            val sine = Math.sin(angle).toFloat()
            canvas.drawLine(burstX + cosine * inner, burstY + sine * inner, burstX + cosine * outer,
                burstY + sine * outer, burstPaint)
        }
    }

    /** A touch on the raised wing, while he waits for it, is the learner's high five: the layer keeps it. */
    override fun takesTouch(x: Float, y: Float): Boolean {
        val where = place
        if (where == null || (phase != FivePhase.UP && phase != FivePhase.WAITING)) {
            return false
        }
        // The zone: a circle half way from the wing's tip to his shoulder, in the wing's pose.
        var raw = R.raw.gallito_react_five_wait
        var at = 0.0
        if (phase == FivePhase.UP) {
            raw = R.raw.gallito_react_five_up
            at = points.frames(raw)
        }
        points.attach(raw, at, "wing_L_tip", where, found)
        val tipX = found[0]
        val tipY = found[1]
        points.canvasPoint(raw, SHOULDER_X, SHOULDER_Y, where, found)
        val middleX = (tipX + found[0]) / 2f
        val middleY = (tipY + found[1]) / 2f
        val radius = maxOf(WING_ZONE_DP * dp, WING_ZONE_SIZE * where.sizePx) / 2f
        val dx = x - middleX
        val dy = y - middleY
        if (dx * dx + dy * dy > radius * radius) {
            return false
        }
        begin(FivePhase.SLAP, clock.at(SystemClock.uptimeMillis()))
        return true
    }

    /** Any other touch while his wing is up: he gives himself the five, at once. */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        if (phase == FivePhase.UP || phase == FivePhase.WAITING) {
            begin(FivePhase.SELF, time)
        }
    }

    /** Ends at once (a screen change, the layer hidden, animations removed). */
    override fun cancel() {
        place = null
        burstAt = 0L
    }

    // The phase [next] starts at [now].
    private fun begin(next: FivePhase, now: Long) {
        phase = next
        phaseAt = now
    }

    // The burst flies out of ([x], [y]) at [now], [size] pixels across at its widest.
    private fun startBurst(x: Float, y: Float, size: Float, now: Long) {
        burstX = x
        burstY = y
        burstSize = size
        burstAt = now
    }

    // How many frames of the clip [raw] have played since the phase started, at [now].
    private fun framesSince(raw: Int, now: Long): Double {
        return (now - phaseAt) * points.frameRate(raw) / 1000.0
    }

    // The frame [at] of the clip [raw] with him at [where], on his perch (Today's bubble stays).
    private fun frameOf(raw: Int, at: Double, where: StagePlace): MoveFrame {
        return MoveFrame(raw, at, where.feetX, where.feetY, where.sizePx, bubbleAway = false)
    }
}
