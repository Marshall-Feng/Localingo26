package com.localingo.view.core

// WelcomeMove.kt
//
// What this file does: it is Gallito's welcome when the learner comes back after a while. He waits behind his card,
// rises until his eyes are just over its top edge (wide-eyed, his wings hidden), looks one way and the other, hops up
// onto his perch and waves. About 2 seconds. A hello only: nothing counts the time away.
//
// How it fits: StageGallito starts it when MainActivity says the app came back (welcomeBackNow in core decides) and he
// is on a perch. His parts below the card's edge are cut out by the card's outline (MoveFrame.behind), as the plays do.
// The clips are react_peek, react_hop_up and react_hello (gallito3d/clips/react.py; the peek's rise and the hop's
// takeoff and landing frames are copied from there).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import com.localingo.R

// The peek: the layer raises him over its first frames; the hop up carries him between these frames (clips/react.py).
private const val PEEK_RISE_FRAMES: Double = 14.0
private const val HOP_TAKEOFF: Double = 5.0
private const val HOP_LANDING: Double = 16.0

// Where he is behind the card, as canvas lines on the card's edge: hidden (his comb's top is under it) and peeking (his
// eyes are just over it). His feet are at canvas 940.
private const val HIDDEN_LINE: Float = 330f
private const val PEEK_LINE: Float = 590f
private const val FEET_LINE: Float = 940f

// How high the hop up rises over the straight way, in disc diameters.
private const val HOP_RISE: Float = 0.14f

/** Where the welcome is. */
private enum class WelcomePhase {
    PEEK,
    HOP,
    HELLO,
}

/** Gallito's welcome back; [context] gives the clips and the card's corner radius. */
class WelcomeMove(private val context: Context) : GallitoMove {

    override val name: String = "welcome"
    override val gapMs: Long = 0L
    override val oncePerDay: Boolean = false

    private val points: StagePoints = StagePoints(context)
    private val clock: MoveClock = MoveClock()
    private val cardRadius: Float = context.resources.getDimension(R.dimen.radius_stage_card)

    // His perch (where the welcome ends), the phase, when it started, where the hop starts, and the card's outline he is
    // behind (extended far down, so all of him under the edge is hidden).
    private var perch: StagePlace? = null
    private var phase: WelcomePhase = WelcomePhase.PEEK
    private var phaseAt: Long = 0L
    private var hopFromY: Float = 0f
    private var lastY: Float = 0f
    private val card: Path = Path()
    private var edgeY: Float = 0f

    /**
     * It needs his perch on a card that has its place: on the very first frame of a screen the card is not laid out
     * yet (its edge reads 0), and he would peek from the top of the screen.
     */
    override fun ready(stage: StageSpots): Boolean {
        return stage.sizePx > 0f && stage.cardTop.top > 0f && stage.perchY >= stage.cardTop.top
    }

    /** The welcome starts at [now]: he is hidden behind the card of his perch on [stage]. */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        perch = StagePlace(stage.perchX, stage.perchY, stage.sizePx)
        phase = WelcomePhase.PEEK
        phaseAt = clock.start(points.preload(intArrayOf(R.raw.gallito_react_peek, R.raw.gallito_react_hop_up,
            R.raw.gallito_react_hello)))
        edgeY = stage.cardTop.top
        card.reset()
        card.addRoundRect(stage.cardTop.left, edgeY, stage.cardTop.right, edgeY + 4f * stage.sizePx, cardRadius,
            cardRadius, Path.Direction.CW)
        lastY = lineOnEdge(HIDDEN_LINE, stage.sizePx)
    }

    /** The frame to draw at [now]; null once he has waved. */
    override fun frame(now: Long): MoveFrame? {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val home = perch
        if (home == null) {
            return null
        }
        if (phase == WelcomePhase.PEEK) {
            val at = framesSince(R.raw.gallito_react_peek, time)
            if (at < points.frames(R.raw.gallito_react_peek)) {
                // He rises from hidden to peeking (easing out), then looks one way and the other.
                val rise = minOf(1.0, at / PEEK_RISE_FRAMES).toFloat()
                val eased = 1f - (1f - rise) * (1f - rise) * (1f - rise)
                val hidden = lineOnEdge(HIDDEN_LINE, home.sizePx)
                val peeking = lineOnEdge(PEEK_LINE, home.sizePx)
                lastY = hidden + (peeking - hidden) * eased
                return behindCard(R.raw.gallito_react_peek, at, home, lastY)
            }
            beginHop(time)
        }
        if (phase == WelcomePhase.HOP) {
            val at = framesSince(R.raw.gallito_react_hop_up, time)
            if (at < points.frames(R.raw.gallito_react_hop_up)) {
                // Up on an arc from where he peeked to his perch, between the takeoff and the landing.
                val progress = ((at - HOP_TAKEOFF) / (HOP_LANDING - HOP_TAKEOFF)).toFloat()
                val t = minOf(1f, maxOf(0f, progress))
                val smooth = t * t * (3f - 2f * t)
                val arc = HOP_RISE * home.sizePx * Math.sin(Math.PI * t).toFloat()
                val y = hopFromY + (home.feetY - hopFromY) * smooth - arc
                if (at >= HOP_LANDING) {
                    // Landed: on his perch, his feet over the card's edge again.
                    return MoveFrame(R.raw.gallito_react_hop_up, at, home.feetX, home.feetY, home.sizePx,
                        bubbleAway = true)
                }
                return behindCard(R.raw.gallito_react_hop_up, at, home, y)
            }
            phase = WelcomePhase.HELLO
            phaseAt = time
        }
        val at = framesSince(R.raw.gallito_react_hello, time)
        if (at >= points.frames(R.raw.gallito_react_hello)) {
            perch = null
            return null
        }
        return MoveFrame(R.raw.gallito_react_hello, at, home.feetX, home.feetY, home.sizePx, bubbleAway = false)
    }

    /** The welcome draws nothing of its own. */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
    }

    /** The welcome keeps no touch: every touch goes to the app. */
    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    /** A touch while he peeks: he hops up at once (the wave is short and stays). */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        if (phase == WelcomePhase.PEEK) {
            beginHop(time)
        }
    }

    /** Ends at once (a screen change, the layer hidden, animations removed). */
    override fun cancel() {
        perch = null
    }

    // The hop up starts at [now] from where he peeks.
    private fun beginHop(now: Long) {
        phase = WelcomePhase.HOP
        phaseAt = now
        hopFromY = lastY
    }

    // Where his feet are when the canvas line [line] is on the card's edge, with his size [sizePx].
    private fun lineOnEdge(line: Float, sizePx: Float): Float {
        return edgeY + (FEET_LINE - line) * points.canvasScale(sizePx)
    }

    // The frame [at] of the clip [raw] with his feet at [feetY] under his perch, his parts under the edge hidden by
    // the card; Today's bubble waits meanwhile.
    private fun behindCard(raw: Int, at: Double, home: StagePlace, feetY: Float): MoveFrame {
        return MoveFrame(raw, at, home.feetX, feetY, home.sizePx, behind = card, bubbleAway = true)
    }

    // How many frames of the clip [raw] have played since the phase started, at [now].
    private fun framesSince(raw: Int, now: Long): Double {
        return (now - phaseAt) * points.frameRate(raw) / 1000.0
    }
}
