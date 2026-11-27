package com.localingo.view.core

// PeekMove.kt
//
// What this file does: it is Gallito's hint "Peek, then lift", first part: when the
// learner stalls, he takes off from his perch and flies up and out of the top of the window, stays away a moment, then
// peeks out from behind the key he wants pressed: he rises until his eyes are just over its top edge, looks down at the
// key and up at the learner, and waits calmly. When the key is tapped, or the hint ends, he ducks behind the key, rises
// behind his own card and hops up onto his perch. His parts below an edge are hidden by it (MoveFrame.behind), his wings
// stay hidden, he never covers text (the room his head and tail take over the key must be free, and the key wide
// enough to hide the rest of him) and Today's bubble stays in view. With "Remove animations" he is shown still,
// peeking over the key (the peek's last frame), until the key is tapped or the hint ends; then he is on his perch at
// once.
//
// How it fits: the hints' logic (GallitoHint, the ui-intuitive work's) calls GallitoLayer.peekBehind and endPeek;
// StageGallito starts this move with the key (aim) and sends it home (goHome). The clips are gallito_hint_peek,
// gallito_hint_wait, gallito_hint_duck and gallito_react_hop_up (gallito3d/clips/react.py; the lines and frames below
// are copied from there), and the flight's takeoff and flap.

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.localingo.R
import com.localingo.view.ui.boundsInWindow
import com.localingo.view.ui.readScene

// The takeoff leaves the ground at this frame (clips/flight.py).
private const val TAKEOFF_LEAVES: Double = 8.0

// The flight out of the window and the time away, in milliseconds; his size in the air, against his perch's.
private const val FLY_OUT_MS: Long = 450L
private const val AWAY_MS: Long = 400L
private const val FLIGHT_SIZE: Float = 0.8f

// Where he is behind an edge, as canvas lines on it: hidden (his comb's top under it) and peeking (his eyes just over
// it). His feet are at canvas 940.
private const val HIDDEN_LINE: Float = 330f
private const val PEEK_LINE: Float = 590f
private const val FEET_LINE: Float = 940f

// What of him is over the key's edge while he peeks, waits and ducks, in canvas pixels (measured on every frame of
// gallito_hint_peek, gallito_hint_wait and gallito_hint_duck, rounded out; his feet are at canvas x 500): his head and
// body, from his comb's top (247) down to the edge, and his tail on his right, lower. From HEAD_LEFT to TAIL_RIGHT is
// all of him, so a key at least that wide (inside its rounded corners) hides every part of him under its edge.
private const val CANVAS_MIDDLE: Float = 500f
private const val HEAD_TOP_LINE: Float = 245f
private const val HEAD_LEFT: Float = 300f
private const val HEAD_RIGHT: Float = 700f
private const val TAIL_TOP_LINE: Float = 445f
private const val TAIL_RIGHT: Float = 840f

// The peek raises him over these frames; the duck lowers him over these; the rise behind his card takes this long
// (milliseconds); the hop up carries him between these frames and rises this much (disc diameters).
private const val PEEK_RISE_FRAMES: Double = 14.0
private const val DUCK_FRAMES: Double = 12.0
private const val RISE_MS: Long = 200L
private const val HOP_TAKEOFF: Double = 5.0
private const val HOP_LANDING: Double = 16.0
private const val HOP_RISE: Float = 0.14f

// Where he likes to peek along the key (from its left, a part of its width: away from its centered label). He moves
// toward the middle when his tail would reach past the key's right corner there.
private const val ALONG_KEY: Float = 0.8f

/** Where the peek is. */
private enum class PeekPhase {
    // With "Remove animations": still, peeking over the key, until it ends.
    STILL,
    TAKEOFF,
    FLY_OUT,
    AWAY,
    PEEK,
    WAIT,
    DUCK,
    RISE,
    HOP,
}

/** Gallito's peek from behind a key; [context] gives the clips, [layer] is GallitoLayer (its place, and posting). */
class PeekMove(private val context: Context, private val layer: View) : GallitoMove {

    override val name: String = "peek"
    override val gapMs: Long = 0L
    override val oncePerDay: Boolean = false

    private val points: StagePoints = StagePoints(context)
    private val clock: MoveClock = MoveClock()

    // The key and what to do when the learner touches it; set by aim before the move starts.
    private var target: View? = null
    private var onTapped: (() -> Unit)? = null

    // His perch, his card's outline and edge, the key's face when the peek began (layer pixels), its corners and how
    // far from its left his feet are, where the key's face was then in the window (to follow a scroll), the phase and
    // when it started, where the flight out starts, and what runs once he is home.
    private var perch: StagePlace? = null
    private val card: Path = Path()
    private var cardEdge: Float = 0f
    private val keyFace: RectF = RectF()
    private var keyRadius: Float = 0f
    private var alongKey: Float = 0f
    private val keyAtStart: RectF = RectF()
    private var phase: PeekPhase = PeekPhase.TAKEOFF
    private var phaseAt: Long = 0L
    private var lastY: Float = 0f
    private var whenHome: (() -> Unit)? = null

    // Reused for every frame.
    private val keyPath: Path = Path()
    private val keyNow: RectF = RectF()
    private val me: IntArray = IntArray(2)

    // True when this peek is shown still ("Remove animations").
    private var stillPeek: Boolean = false

    /**
     * The key [view] he will peek from; [tapped] runs when the learner touches it while he peeks; [still] with "Remove
     * animations" (he is shown still over the key, with no flight).
     */
    fun aim(view: View, tapped: () -> Unit, still: Boolean) {
        target = view
        onTapped = tapped
        whenHome = null
        stillPeek = still
    }

    /** True while a still peek is shown ("Remove animations"): the layer keeps it although no move plays then. */
    val holdsStill: Boolean
        get() {
            return perch != null && phase == PeekPhase.STILL
        }

    /**
     * True when the peek fits [stage]: the key is wholly on the screen and wide enough to hide all of him under its
     * edge, and what of him shows over its edge (his head and body, his tail) is inside the window and free of text
     * and icons, as the guide planner reads them.
     */
    override fun ready(stage: StageSpots): Boolean {
        val view = target
        if (view == null || stage.sizePx <= 0f) {
            return false
        }
        val scene = readScene(layer, view)
        if (scene == null) {
            return false
        }
        val scale = points.canvasScale(stage.sizePx)
        val keyLeft = scene.element.left.toFloat()
        val keyRight = scene.element.right.toFloat()
        val edge = scene.element.top.toFloat()
        val radius = scene.radius.toFloat()
        // Where his feet go along the key: at ALONG_KEY of its width, moved toward the middle when a part of him would
        // be past a rounded corner (there the key no longer hides him). A key too narrow for him gets no peek.
        val lowest = keyLeft + radius + (CANVAS_MIDDLE - HEAD_LEFT) * scale
        val highest = keyRight - radius - (TAIL_RIGHT - CANVAS_MIDDLE) * scale
        if (lowest > highest) {
            return false
        }
        var feetX = keyLeft + ALONG_KEY * (keyRight - keyLeft)
        if (feetX > highest) {
            feetX = highest
        }
        if (feetX < lowest) {
            feetX = lowest
        }
        // His head and body over the edge, then his tail: each inside the window and clear of every text and icon.
        val headLeft = feetX + (HEAD_LEFT - CANVAS_MIDDLE) * scale
        val headRight = feetX + (HEAD_RIGHT - CANVAS_MIDDLE) * scale
        val headTop = edge - (PEEK_LINE - HEAD_TOP_LINE) * scale
        if (!roomIsFree(headLeft, headTop, headRight, edge, scene)) {
            return false
        }
        val tailLeft = headRight
        val tailRight = feetX + (TAIL_RIGHT - CANVAS_MIDDLE) * scale
        val tailTop = edge - (PEEK_LINE - TAIL_TOP_LINE) * scale
        if (!roomIsFree(tailLeft, tailTop, tailRight, edge, scene)) {
            return false
        }
        // The key's face and corners, and his place along it, kept for the cut that hides him behind it.
        keyFace.set(keyLeft, edge, keyRight, scene.element.bottom.toFloat())
        keyRadius = radius
        alongKey = feetX - keyLeft
        return true
    }

    /** The peek starts at [now]: he takes off from his perch on [stage]. */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        perch = StagePlace(stage.perchX, stage.perchY, stage.sizePx)
        cardEdge = stage.cardTop.top
        card.reset()
        card.addRoundRect(stage.cardTop.left, cardEdge, stage.cardTop.right, cardEdge + 4f * stage.sizePx,
            context.resources.getDimension(R.dimen.radius_stage_card),
            context.resources.getDimension(R.dimen.radius_stage_card), Path.Direction.CW)
        val view = target
        if (view != null) {
            keyInWindow(view, keyAtStart)
        }
        phase = PeekPhase.TAKEOFF
        if (stillPeek) {
            phase = PeekPhase.STILL
        }
        phaseAt = clock.start(points.preload(intArrayOf(R.raw.gallito_flight_takeoff, R.raw.gallito_flight_flap,
            R.raw.gallito_hint_peek, R.raw.gallito_hint_wait, R.raw.gallito_hint_duck, R.raw.gallito_react_hop_up)))
        lastY = stage.perchY
    }

    /** The frame to draw at [now]; null once he is back on his perch. */
    override fun frame(now: Long): MoveFrame? {
        val home = perch
        if (home == null) {
            return null
        }
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        // With "Remove animations": still over the key, the peek's last frame.
        if (phase == PeekPhase.STILL) {
            val view = target
            if (view == null) {
                finish(true)
                return null
            }
            return stillOverKey(view, home)
        }
        // Off his perch: a takeoff, then up and out of the top of the window.
        if (phase == PeekPhase.TAKEOFF) {
            val raw = R.raw.gallito_flight_takeoff
            val at = framesSince(raw, time)
            if (at < points.frames(raw)) {
                val air = maxOf(0.0, (at - TAKEOFF_LEAVES) / (points.frames(raw) - TAKEOFF_LEAVES)).toFloat()
                lastY = home.feetY - 0.12f * home.sizePx * air
                return MoveFrame(raw, at, home.feetX, lastY, home.sizePx * (1f - (1f - FLIGHT_SIZE) * air),
                    bubbleAway = false)
            }
            begin(PeekPhase.FLY_OUT, time)
        }
        if (phase == PeekPhase.FLY_OUT) {
            val t = (time - phaseAt).toFloat() / FLY_OUT_MS
            if (t < 1f) {
                // Up and out: his feet end his height above the window's top.
                val eased = t * t
                val outY = -1.3f * home.sizePx
                val flap = R.raw.gallito_flight_flap
                val at = framesSince(flap, time) % points.frames(flap)
                return MoveFrame(flap, at, home.feetX, lastY + (outY - lastY) * eased, home.sizePx * FLIGHT_SIZE,
                    bubbleAway = false)
            }
            begin(PeekPhase.AWAY, time)
        }
        if (phase == PeekPhase.AWAY) {
            if (time - phaseAt < AWAY_MS) {
                return outOfSight(home)
            }
            begin(PeekPhase.PEEK, time)
        }
        // Behind the key: the peek (he rises), the wait, the duck (he sinks).
        val view = target
        if (phase == PeekPhase.PEEK || phase == PeekPhase.WAIT || phase == PeekPhase.DUCK) {
            if (view == null) {
                begin(PeekPhase.RISE, time)
            } else {
                val frame = behindKey(view, home, time)
                if (frame != null) {
                    return frame
                }
            }
        }
        // Behind his card: he rises, then hops up onto his perch.
        if (phase == PeekPhase.RISE) {
            val t = minOf(1f, (time - phaseAt).toFloat() / RISE_MS)
            if (t < 1f) {
                val hidden = lineOn(cardEdge, HIDDEN_LINE, home.sizePx)
                val peeking = lineOn(cardEdge, PEEK_LINE, home.sizePx)
                val eased = 1f - (1f - t) * (1f - t) * (1f - t)
                return MoveFrame(R.raw.gallito_hint_wait, 0.0, home.feetX, hidden + (peeking - hidden) * eased,
                    home.sizePx, behind = card, bubbleAway = false)
            }
            begin(PeekPhase.HOP, time)
        }
        val raw = R.raw.gallito_react_hop_up
        val at = framesSince(raw, time)
        if (at >= points.frames(raw)) {
            finish(true)
            return null
        }
        if (at >= HOP_LANDING) {
            return MoveFrame(raw, at, home.feetX, home.feetY, home.sizePx, bubbleAway = false)
        }
        val progress = minOf(1f, maxOf(0f, ((at - HOP_TAKEOFF) / (HOP_LANDING - HOP_TAKEOFF)).toFloat()))
        val smooth = progress * progress * (3f - 2f * progress)
        val from = lineOn(cardEdge, PEEK_LINE, home.sizePx)
        val y = from + (home.feetY - from) * smooth - HOP_RISE * home.sizePx * Math.sin(Math.PI * progress).toFloat()
        return MoveFrame(raw, at, home.feetX, y, home.sizePx, behind = card, bubbleAway = false)
    }

    /** The peek draws nothing of its own. */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
    }

    /** The peek draws nothing of its own: the layer may draw its calm wait less often while he hardly moves. */
    override fun drawsOnlyHim(now: Long): Boolean {
        return true
    }

    /** The peek keeps no touch: a touch on the key reaches the app (interrupt tells the hint). */
    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    /**
     * A touch at ([x], [y]) at [now]: on the key it tells the hint and he goes home (the touch itself reaches the app);
     * elsewhere nothing changes (the hint's logic decides).
     */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        val view = target
        if (view == null || !onKey(view, x, y)) {
            return
        }
        val tapped = onTapped
        if (tapped != null) {
            tapped()
        }
        goHome(now, null)
    }

    /**
     * Sends him home at [now] (the key was tapped, or the hint ended); [then], when given, runs once he is on his perch:
     * from behind the key he ducks first; from the sky he comes back behind his card; on his perch he stays.
     */
    fun goHome(now: Long, then: (() -> Unit)?) {
        if (then != null) {
            whenHome = then
        }
        val time = clock.at(now)
        if (phase == PeekPhase.TAKEOFF || phase == PeekPhase.STILL) {
            finish(true)
            return
        }
        if (phase == PeekPhase.FLY_OUT || phase == PeekPhase.AWAY) {
            begin(PeekPhase.RISE, time)
            return
        }
        if (phase == PeekPhase.PEEK || phase == PeekPhase.WAIT) {
            begin(PeekPhase.DUCK, time)
        }
    }

    /** Ends at once (a screen change, the layer hidden, animations removed); what waited for him home is dropped. */
    override fun cancel() {
        whenHome = null
        finish(false)
    }

    // Behind the key at [time]: the frame of the peek, the wait or the duck, his parts under the key's edge hidden by
    // it; null once the duck is over (the next phase has begun).
    private fun behindKey(view: View, home: StagePlace, time: Long): MoveFrame? {
        // The key's face now: where it was when the peek began, moved as far as the key moved since (a scroll).
        keyInWindow(view, keyNow)
        val dx = keyNow.left - keyAtStart.left
        val dy = keyNow.top - keyAtStart.top
        val left = keyFace.left + dx
        val top = keyFace.top + dy
        val right = keyFace.right + dx
        keyPath.reset()
        keyPath.addRoundRect(left, top, right, top + 4f * home.sizePx, keyRadius, keyRadius, Path.Direction.CW)
        val x = left + alongKey
        val hidden = lineOn(top, HIDDEN_LINE, home.sizePx)
        val peeking = lineOn(top, PEEK_LINE, home.sizePx)
        if (phase == PeekPhase.PEEK) {
            val raw = R.raw.gallito_hint_peek
            val at = framesSince(raw, time)
            if (at < points.frames(raw)) {
                val rise = minOf(1.0, at / PEEK_RISE_FRAMES).toFloat()
                val eased = 1f - (1f - rise) * (1f - rise) * (1f - rise)
                return behind(raw, at, x, hidden + (peeking - hidden) * eased, home)
            }
            begin(PeekPhase.WAIT, time)
        }
        if (phase == PeekPhase.WAIT) {
            val raw = R.raw.gallito_hint_wait
            return behind(raw, framesSince(raw, time) % points.frames(raw), x, peeking, home)
        }
        val raw = R.raw.gallito_hint_duck
        val at = framesSince(raw, time)
        if (at < points.frames(raw)) {
            val sink = minOf(1.0, at / DUCK_FRAMES).toFloat()
            return behind(raw, at, x, peeking + (hidden - peeking) * sink * sink, home)
        }
        begin(PeekPhase.RISE, time)
        return null
    }

    // The still peek over [view] (the peek's last frame at the peek line), cut by the key's outline, following the key.
    private fun stillOverKey(view: View, home: StagePlace): MoveFrame {
        keyInWindow(view, keyNow)
        val dx = keyNow.left - keyAtStart.left
        val dy = keyNow.top - keyAtStart.top
        val left = keyFace.left + dx
        val top = keyFace.top + dy
        val right = keyFace.right + dx
        keyPath.reset()
        keyPath.addRoundRect(left, top, right, top + 4f * home.sizePx, keyRadius, keyRadius, Path.Direction.CW)
        // The peek's last frame: just before the clip's end (at its end every part is past its last frame, and the
        // engine draws nothing).
        val raw = R.raw.gallito_hint_peek
        val last = points.frames(raw) - 0.001
        return behind(raw, last, left + alongKey, lineOn(top, PEEK_LINE, home.sizePx), home)
    }

    // The frame [at] of [raw] with his feet at ([x], [y]), at his perch's size, cut by the key's outline.
    private fun behind(raw: Int, at: Double, x: Float, y: Float, home: StagePlace): MoveFrame {
        return MoveFrame(raw, at, x, y, home.sizePx, behind = keyPath, bubbleAway = false)
    }

    // Out of sight above the window, while he is away.
    private fun outOfSight(home: StagePlace): MoveFrame {
        return MoveFrame(R.raw.gallito_flight_flap, 0.0, home.feetX, -3f * home.sizePx, home.sizePx * FLIGHT_SIZE,
            bubbleAway = false)
    }

    // Where his feet are when the canvas line [line] is on the edge at [edge], with his size [sizePx].
    private fun lineOn(edge: Float, line: Float, sizePx: Float): Float {
        return edge + (FEET_LINE - line) * points.canvasScale(sizePx)
    }

    // Puts into [out] where [view] is in the layer's pixels.
    private fun keyInWindow(view: View, out: RectF) {
        if (!boundsInWindow(view, out)) {
            return
        }
        layer.getLocationInWindow(me)
        out.offset(-me[0].toFloat(), -me[1].toFloat())
    }

    // True when ([x], [y]) (layer pixels) is on [view].
    private fun onKey(view: View, x: Float, y: Float): Boolean {
        keyInWindow(view, keyNow)
        return keyNow.contains(x, y)
    }

    // The phase [next] starts at [time] (the steady clock).
    private fun begin(next: PeekPhase, time: Long) {
        phase = next
        phaseAt = time
    }

    // How many frames of the clip [raw] have played since the phase started, at [time].
    private fun framesSince(raw: Int, time: Long): Double {
        return (time - phaseAt) * points.frameRate(raw) / 1000.0
    }

    // The move is over; when [home] (he is on his perch), what waited for that runs after this frame.
    private fun finish(home: Boolean) {
        perch = null
        target = null
        onTapped = null
        val then = whenHome
        whenHome = null
        if (home && then != null) {
            layer.post({ then() })
        }
        // A still peek has no clock that draws him again: the layer is drawn once more, with him home.
        layer.postInvalidate()
    }
}
