package com.localingo.view.core

// TapMove.kt
//
// What this file does: it is Gallito's answer to a tap on him. One tap and he giggles: a squash, three small wiggles that fade, happy eyes and a blush (0.5 s). Three
// quick taps (within 1.2 s) and, after the giggle, he spins round once, gets dizzy with three little stars circling
// over his head, and shakes it off (2.1 s): an easter egg that changes nothing else. A tap counts only on his body
// above his card's top edge while he stands on his perch,
// where no control of the screen ever is, so no tap meant for the app is lost; with a screen reader's touch exploration
// the layer keeps no touch at all.
//
// How it fits: StageGallito starts it when a touch lands on him (tapOnBody) on his perch, and gives it the taps on him
// while it runs (takesTouch); the layer keeps those touches. The clips are react_giggle and react_spin, then the shared
// gallito_dizzy and gallito_dizzy_shake_off (gallito3d/clips/react.py and clips/critters.py); the stars are
// the shared DizzyStars, circling over the place core CritterPaths gives for the dizzy clip (agreed with the
// distractions work: one dizzy for the tail chase and the taps).

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import com.localingo.R

// Three taps within this time make him dizzy, in milliseconds.
private const val TAPS_FOR_DIZZY: Int = 3
private const val TAPS_WITHIN_MS: Long = 1_200L

// When a touch ends the dizzy spell early, the stars fade out over this time (milliseconds) instead of vanishing.
private const val STARS_FADE_MS: Long = 200L


// His body, for a tap: an oval around his middle (disc diameters from his feet), cut at his card's top edge.
private const val BODY_MIDDLE_ABOVE_FEET: Float = 0.5f
private const val BODY_HALF_WIDTH: Float = 0.34f
private const val BODY_HALF_HEIGHT: Float = 0.52f

/**
 * True when a tap at ([x], [y]) is on Gallito's body above his card's top edge ([edgeY]), with his feet at ([feetX],
 * [feetY]) and his size [sizePx] (layer pixels): the only place a tap on him counts.
 */
fun tapOnBody(x: Float, y: Float, feetX: Float, feetY: Float, sizePx: Float, edgeY: Float): Boolean {
    if (y > edgeY) {
        return false
    }
    val dx = (x - feetX) / (BODY_HALF_WIDTH * sizePx)
    val dy = (y - (feetY - BODY_MIDDLE_ABOVE_FEET * sizePx)) / (BODY_HALF_HEIGHT * sizePx)
    return dx * dx + dy * dy <= 1f
}

/** Where the tap reaction is. */
private enum class TapPhase {
    GIGGLE,
    SPIN,
    DIZZY,
    SHAKE,
}

/** Gallito's tap reactions; [context] gives the clips, the colors and the screen's density. */
class TapMove(private val context: Context) : GallitoMove {

    override val name: String = "tap"
    override val gapMs: Long = 0L
    override val oncePerDay: Boolean = false

    private val points: StagePoints = StagePoints(context)
    private val clock: MoveClock = MoveClock()
    private val dp: Float = context.resources.displayMetrics.density

    // Where he stands, the card's top edge, the phase, when it started, when the last taps came, whether he gets dizzy
    // after the giggle, and when the dizzy started (for the stars).
    private var place: StagePlace? = null
    private var edgeY: Float = 0f
    private var phase: TapPhase = TapPhase.GIGGLE
    private var phaseAt: Long = 0L
    private val taps: MutableList<Long> = ArrayList()
    private var dizzyNext: Boolean = false

    // The dizzy stars (shared with the tail chase's dizzy).
    private val stars: DizzyStars = DizzyStars(context)

    // When a touch ended the dizzy spell early: the frame of the dizzy clip it ended at and when (steady clock); the
    // stars fade out from there. 0 when they did not.
    private var starsStoppedFrame: Double = 0.0
    private var starsStoppedAt: Long = 0L

    /** It needs only his perch. */
    override fun ready(stage: StageSpots): Boolean {
        return true
    }

    /**
     * A tap on him at [now], on his perch on [stage]: he giggles; when it is the third quick tap (the last ones came
     * just before, during a giggle that has ended), he spins at once.
     */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        place = StagePlace(stage.perchX, stage.perchY, stage.sizePx)
        edgeY = stage.cardTop.top
        phaseAt = clock.start(points.preload(intArrayOf(R.raw.gallito_react_giggle, R.raw.gallito_react_spin,
            R.raw.gallito_dizzy, R.raw.gallito_dizzy_shake_off)))
        dizzyNext = false
        starsStoppedAt = 0L
        countTap(phaseAt)
        if (taps.size >= TAPS_FOR_DIZZY) {
            taps.clear()
            phase = TapPhase.SPIN
        } else {
            phase = TapPhase.GIGGLE
        }
    }

    /** The frame to draw at [now]; null once he is back at rest. */
    override fun frame(now: Long): MoveFrame? {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val where = place
        if (where == null) {
            return null
        }
        val raw = rawOf(phase)
        val at = (time - phaseAt) * points.frameRate(raw) / 1000.0
        if (at < points.frames(raw)) {
            return MoveFrame(raw, at, where.feetX, where.feetY, where.sizePx, faceQuiet = phase != TapPhase.GIGGLE,
                bubbleAway = false)
        }
        // The next part: after the giggle the spin (when three taps came), then the dizzy and the shake; else rest.
        var next: TapPhase? = null
        if (phase == TapPhase.GIGGLE && dizzyNext) {
            next = TapPhase.SPIN
        } else if (phase == TapPhase.SPIN) {
            next = TapPhase.DIZZY
        } else if (phase == TapPhase.DIZZY) {
            next = TapPhase.SHAKE
        }
        if (next == null) {
            place = null
            return null
        }
        phase = next
        phaseAt = time
        val nextRaw = rawOf(next)
        return MoveFrame(nextRaw, 0.0, where.feetX, where.feetY, where.sizePx, faceQuiet = true, bubbleAway = false)
    }

    /**
     * Draws the little stars circling over his head while he is dizzy (as the shared dizzy clip's path says); when a
     * touch ended the dizzy spell early, they go on circling for a moment while they fade out.
     */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        val where = place
        if (under || where == null) {
            return
        }
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val raw = R.raw.gallito_dizzy
        var frame = 0.0
        var fade = 1f
        if (phase == TapPhase.DIZZY) {
            frame = (time - phaseAt) * points.frameRate(raw) / 1000.0
        } else if (phase == TapPhase.SHAKE && starsStoppedAt != 0L && time - starsStoppedAt < STARS_FADE_MS) {
            // The early end: the stars keep circling from where they were, fading out.
            frame = starsStoppedFrame + (time - starsStoppedAt) * points.frameRate(raw) / 1000.0
            fade = 1f - (time - starsStoppedAt).toFloat() / STARS_FADE_MS
        } else {
            return
        }
        val star = critterPaths(context).placeAt("dizzy", frame)
        if (star == null) {
            return
        }
        canvas.save()
        points.placeCanvas(canvas, raw, where)
        stars.draw(canvas, star.x, star.y, frame, star.shown.toFloat() * fade)
        canvas.restore()
    }

    /** A tap on him while he reacts is his too: it counts toward the dizzy (during the giggle), and the layer keeps it. */
    override fun takesTouch(x: Float, y: Float): Boolean {
        val where = place
        if (where == null || !tapOnBody(x, y, where.feetX, where.feetY, where.sizePx, edgeY)) {
            return false
        }
        if (phase == TapPhase.GIGGLE && !dizzyNext) {
            countTap(clock.at(SystemClock.uptimeMillis()))
            if (taps.size >= TAPS_FOR_DIZZY) {
                taps.clear()
                dizzyNext = true
            }
        }
        return true
    }

    // A tap on him at [now] is counted; only the taps of the last 1.2 s are kept.
    private fun countTap(now: Long) {
        taps.add(now)
        val recent = ArrayList<Long>()
        for (tap in taps) {
            if (now - tap <= TAPS_WITHIN_MS) {
                recent.add(tap)
            }
        }
        taps.clear()
        taps.addAll(recent)
    }

    /** A touch elsewhere: the giggle ends by itself; a dizzy spell shakes off at once. */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        dizzyNext = false
        if (phase == TapPhase.DIZZY) {
            // The stars fade out from where they are (GallitoLayer eases his pose into the shake).
            starsStoppedFrame = (time - phaseAt) * points.frameRate(R.raw.gallito_dizzy) / 1000.0
            starsStoppedAt = time
            phase = TapPhase.SHAKE
            phaseAt = time
        }
    }

    /** Ends at once (a screen change, the layer hidden, animations removed). */
    override fun cancel() {
        place = null
        dizzyNext = false
    }

    // The clip of the phase [part].
    private fun rawOf(part: TapPhase): Int {
        return when (part) {
            TapPhase.GIGGLE -> R.raw.gallito_react_giggle
            TapPhase.SPIN -> R.raw.gallito_react_spin
            TapPhase.DIZZY -> R.raw.gallito_dizzy
            TapPhase.SHAKE -> R.raw.gallito_dizzy_shake_off
        }
    }
}
