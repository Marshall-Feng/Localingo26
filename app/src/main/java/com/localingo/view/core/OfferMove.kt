package com.localingo.view.core

// OfferMove.kt
//
// What this file does: it is Gallito bringing the learner the screen's main button, as one style of his hint
//. From his
// perch he takes off, flies to the button, grips its top edge with his feet, lifts it a little toward the learner twice
// ("here!": 14 dp up, a small tilt, a little bigger), sets it down and flies home. About 2.4 seconds. The button never
// leaves its place: it moves through its own animation matrix (PartNudge), keeps working, and goes back at once when
// anything touches the screen; the touch still reaches the app. Gallito never taps it, and never covers text: he
// brings it only when all of him holding it up, and the room it rises into, are clear of every text and icon (else the
// hint shows its own way).
//
// How it fits: the hint's logic (the ui-intuitive work: when, and which button) calls GallitoLayer.offerButton, which
// asks StageGallito to start this move with the button (aim). It plays the flight's clips as they are
// (gallito3d/clips/flight.py: the takeoff, the flap loop, the landing; their frame numbers are copied from there).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import android.view.View
import com.localingo.R
import com.localingo.view.ui.boundsInWindow
import com.localingo.view.ui.readScene

// The takeoff leaves the ground at this frame; the landing touches down at this one; the flap's beat is this many
// frames, and the flight changes clips only on a beat (clips/flight.py).
private const val TAKEOFF_LEAVES: Double = 8.0
private const val LAND_TOUCH: Double = 10.0
private const val BEAT_FRAMES: Double = 16.0

// The flight, in beats of the flap: to the button, the two lifts, and home.
private const val BEATS_TO: Double = 2.0
private const val BEATS_LIFT: Double = 2.0
private const val BEATS_HOME: Double = 2.0

// His size in the air, against his size on the perch; how high the flights arc, in disc diameters.
private const val FLIGHT_SIZE: Float = 0.8f
private const val ARC: Float = 0.3f

// The lift: how high (dp), how far it tilts (degrees), how much bigger the button grows, and how much smaller the
// second lift is.
private const val LIFT_DP: Float = 14f
private const val LIFT_TILT: Float = 2.5f
private const val LIFT_GROW: Float = 0.04f
private const val SECOND_LIFT: Float = 0.8f

// His feet hold the button this far into its top edge, in dp.
private const val GRIP_DP: Float = 3f

// What of him the flap draws around the point his feet grip (the middle of his two foot points), in canvas pixels
// (measured on every frame of gallito_flight_flap, rounded out; not flipped): his wings reach this far to the left and
// to the right, his comb this far up and his toes this far down.
private const val HOLD_LEFT: Float = 315f
private const val HOLD_RIGHT: Float = 365f
private const val HOLD_UP: Float = 645f
private const val HOLD_DOWN: Float = 12f

/** Where the offer is. */
private enum class OfferPhase {
    TAKEOFF,
    FLIGHT,
    LAND,
}

/** Gallito offering a button; [context] gives the clips and the density, [layer] is GallitoLayer (its place). */
class OfferMove(private val context: Context, private val layer: View) : GallitoMove {

    override val name: String = "offer"
    override val gapMs: Long = 0L
    override val oncePerDay: Boolean = false

    private val points: StagePoints = StagePoints(context)
    private val clock: MoveClock = MoveClock()
    private val dp: Float = context.resources.displayMetrics.density

    // The button and what to do when the learner touches it; set by aim before the move starts.
    private var target: View? = null
    private var onTapped: (() -> Unit)? = null

    // His perch, the phase, when it started, when the flight goes home (the uptime clock), where the flight home starts,
    // where he was last drawn, and the matrix the button is moved by.
    private var perch: StagePlace? = null
    private var phase: OfferPhase = OfferPhase.TAKEOFF
    private var phaseAt: Long = 0L
    private var homeAt: Long = 0L
    private var homeEarly: Boolean = false
    private var homeFromX: Float = 0f
    private var homeFromY: Float = 0f
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var lastSize: Float = 0f
    private val nudge: Matrix = Matrix()
    private val found: FloatArray = FloatArray(3)
    private val other: FloatArray = FloatArray(3)
    private val me: IntArray = IntArray(2)

    // The button's face when the offer began (layer pixels, the zoom of its card counted), where the whole button was
    // then and is now in the window (to follow a scroll), and how many layer pixels one of the button's own pixels is
    // (CardZoom draws a screen larger than it lays it out).
    private val keyFace: RectF = RectF()
    private val keyAtStart: RectF = RectF()
    private val keyNow: RectF = RectF()
    private var zoom: Float = 1f

    /** The button [view] he will bring; [tapped] runs when the learner touches it while he does. */
    fun aim(view: View, tapped: () -> Unit) {
        target = view
        onTapped = tapped
    }

    /**
     * True when the offer fits [stage]: the button is wholly on the screen, and all of him while he holds it up (his
     * wings, his comb, the lift's height) and the room the button rises into are inside the window and clear of every
     * text and icon, as the guide planner reads them.
     */
    override fun ready(stage: StageSpots): Boolean {
        val view = target
        if (view == null || stage.sizePx <= 0f || view.width == 0 || view.height == 0) {
            return false
        }
        val scene = readScene(layer, view)
        if (scene == null) {
            return false
        }
        val keyLeft = scene.element.left.toFloat()
        val keyTop = scene.element.top.toFloat()
        val keyRight = scene.element.right.toFloat()
        // The button's zoom on the screen: its drawn height over its own height.
        keyInWindow(view, keyNow)
        val zoomNow = keyNow.height() / view.height
        // How far the button's top edge rises in a lift (the lift, and half of its growth about its middle), how far a
        // tilt raises its corners and how far the growth widens it, in layer pixels.
        val rise = (LIFT_DP * dp + LIFT_GROW * view.height / 2f) * zoomNow
        val tiltRise = Math.sin(Math.toRadians(LIFT_TILT.toDouble())).toFloat() * (keyRight - keyLeft) / 2f
        val widen = LIFT_GROW * (keyRight - keyLeft) / 2f
        // All of him while his feet grip the middle of the button's top edge, lifted: his reach to each side (flipped
        // when the button is to the right of his perch: he flies there facing it), his comb and his toes.
        val gripX = (keyLeft + keyRight) / 2f
        val holdY = keyTop + GRIP_DP * dp
        val scale = points.canvasScale(stage.sizePx * FLIGHT_SIZE)
        var reachLeft = HOLD_LEFT * scale
        var reachRight = HOLD_RIGHT * scale
        if (gripX > stage.perchX) {
            reachLeft = HOLD_RIGHT * scale
            reachRight = HOLD_LEFT * scale
        }
        val himLeft = gripX - reachLeft
        val himTop = holdY - HOLD_UP * scale - rise
        val himRight = gripX + reachRight
        val himBottom = holdY + HOLD_DOWN * scale
        if (!roomIsFree(himLeft, himTop, himRight, himBottom, scene)) {
            return false
        }
        // The band over the button that it rises into.
        if (!roomIsFree(keyLeft - widen, keyTop - rise - tiltRise, keyRight + widen, keyTop, scene)) {
            return false
        }
        keyFace.set(keyLeft, keyTop, keyRight, scene.element.bottom.toFloat())
        zoom = zoomNow
        return true
    }

    /** The offer starts at [now] from his perch on [stage]. */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        val view = target
        if (view != null) {
            keyInWindow(view, keyAtStart)
        }
        perch = StagePlace(stage.perchX, stage.perchY, stage.sizePx)
        phase = OfferPhase.TAKEOFF
        phaseAt = clock.start(points.preload(intArrayOf(R.raw.gallito_flight_takeoff, R.raw.gallito_flight_flap,
            R.raw.gallito_flight_land)))
        homeAt = 0L
        homeEarly = false
        lastX = stage.perchX
        lastY = stage.perchY
        lastSize = stage.sizePx
    }

    /** The frame to draw at [now]; null once he has landed on his perch again. */
    override fun frame(now: Long): MoveFrame? {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val home = perch
        val view = target
        if (home == null || view == null) {
            finish()
            return null
        }
        val flap = R.raw.gallito_flight_flap
        val beat = BEAT_FRAMES * 1000.0 / points.frameRate(flap)
        // The takeoff: still on the perch until he leaves the ground, then a little up as he shrinks.
        if (phase == OfferPhase.TAKEOFF) {
            val raw = R.raw.gallito_flight_takeoff
            val frame = framesSince(raw, time)
            if (frame < points.frames(raw)) {
                val air = maxOf(0.0, (frame - TAKEOFF_LEAVES) / (points.frames(raw) - TAKEOFF_LEAVES)).toFloat()
                val size = home.sizePx * (1f - (1f - FLIGHT_SIZE) * air)
                return drawn(raw, frame, home.feetX, home.feetY - 0.12f * home.sizePx * air, size, false)
            }
            phase = OfferPhase.FLIGHT
            phaseAt = time
            homeFromX = lastX
            homeFromY = lastY
            homeAt = time + ((BEATS_TO + BEATS_LIFT) * beat).toLong()
            // Sent home while he took off: he turns home at once.
            if (homeEarly) {
                homeAt = time
            }
        }
        if (phase == OfferPhase.FLIGHT) {
            return flight(time, home, view, beat)
        }
        // The landing: down onto the perch by the touchdown, then he settles.
        val raw = R.raw.gallito_flight_land
        val frame = framesSince(raw, time)
        if (frame >= points.frames(raw)) {
            finish()
            return null
        }
        val down = minOf(1.0, frame / LAND_TOUCH).toFloat()
        val eased = 1f - (1f - down) * (1f - down) * (1f - down)
        val x = homeFromX + (home.feetX - homeFromX) * eased
        val y = homeFromY + (home.feetY - homeFromY) * eased
        val size = lastSize + (home.sizePx - lastSize) * eased
        return drawn(raw, frame, x, y, size, false)
    }

    /** The offer draws nothing of its own (the button is the screen's own view). */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
    }

    /** The offer keeps no touch: a touch on the button reaches the app (interrupt tells the hint). */
    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    /**
     * A touch at ([x], [y]) at [now]: the button goes back at once and he flies home; a touch on the button also tells
     * the hint (the touch itself reaches the app).
     */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val view = target
        if (view != null && onButton(view, x, y)) {
            val tapped = onTapped
            if (tapped != null) {
                tapped()
            }
        }
        goHome(time)
    }

    /** The hint's need cleared at [now] with no touch: the button goes back at once and he flies home. */
    fun goHome(now: Long) {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val view = target
        if (view != null) {
            PartNudge.release(view)
        }
        // Still taking off: he flies home as soon as he is in the air.
        if (phase == OfferPhase.TAKEOFF) {
            homeEarly = true
        }
        // Still on the way or lifting: home from where he is, on the next beat after a short flight.
        if (phase == OfferPhase.FLIGHT && time < homeAt) {
            val beat = BEAT_FRAMES * 1000.0 / points.frameRate(R.raw.gallito_flight_flap)
            val beatsDone = Math.ceil((time - phaseAt) / beat)
            homeAt = phaseAt + (beatsDone * beat).toLong()
            homeFromX = lastX
            homeFromY = lastY
        }
    }

    /** Ends at once: the button goes back (a screen change, the layer hidden, animations removed). */
    override fun cancel() {
        finish()
    }

    // The flight at [now] ([beat]: one flap beat in milliseconds): to the button, the two lifts, home.
    private fun flight(now: Long, home: StagePlace, view: View, beat: Double): MoveFrame {
        val flap = R.raw.gallito_flight_flap
        val frame = framesSince(flap, now) % points.frames(flap)
        val size = home.sizePx * FLIGHT_SIZE
        val grip = topMiddleOf(view)
        val toEnd = phaseAt + (BEATS_TO * beat).toLong()
        val landAt = homeAt + (BEATS_HOME * beat).toLong()
        if (now >= landAt) {
            // Home: the landing starts on the beat, from where the flight left him.
            PartNudge.release(view)
            phase = OfferPhase.LAND
            phaseAt = now
            homeFromX = lastX
            homeFromY = lastY
            lastSize = size
            return drawn(R.raw.gallito_flight_land, 0.0, lastX, lastY, size, false)
        }
        if (now >= homeAt) {
            // Home: from where he left the button to just above his perch, on an arc.
            PartNudge.release(view)
            val t = ((now - homeAt).toDouble() / (landAt - homeAt)).toFloat()
            val eased = smooth(t)
            val toX = home.feetX
            val toY = home.feetY - 0.2f * home.sizePx
            val x = homeFromX + (toX - homeFromX) * eased
            val y = homeFromY + (toY - homeFromY) * eased - ARC * home.sizePx * Math.sin(Math.PI * t).toFloat()
            return drawn(flap, frame, x, y, size, toX > homeFromX)
        }
        if (now < toEnd) {
            // To the button: from where the takeoff left him to where his feet grip it, on an arc.
            val t = ((now - phaseAt).toDouble() / (toEnd - phaseAt)).toFloat()
            val eased = smooth(t)
            val feet = feetToHold(frame, size, grip[0] > home.feetX, grip[0], grip[1])
            val x = homeFromX + (feet[0] - homeFromX) * eased
            val y = homeFromY + (feet[1] - homeFromY) * eased - ARC * home.sizePx * Math.sin(Math.PI * t).toFloat()
            return drawn(flap, frame, x, y, size, grip[0] > home.feetX)
        }
        // The two lifts: the button rises toward the learner and comes back, twice (the second a little less).
        val t = ((now - toEnd).toDouble() / (homeAt - toEnd)).toFloat()
        var lift = Math.sin(Math.PI * ((2f * t) % 1f)).toFloat()
        if (t >= 0.5f) {
            lift = lift * SECOND_LIFT
        }
        val up = LIFT_DP * dp * lift
        nudge.reset()
        nudge.postScale(1f + LIFT_GROW * lift, 1f + LIFT_GROW * lift, view.width / 2f, view.height / 2f)
        nudge.postRotate(LIFT_TILT * Math.sin(4.0 * Math.PI * t).toFloat(), view.width / 2f, 0f)
        nudge.postTranslate(0f, -up)
        PartNudge.nudge(view, nudge)
        // The lift is in the button's own pixels; on the layer it is drawn at the button's zoom.
        val feet = feetToHold(frame, size, grip[0] > home.feetX, grip[0], grip[1] - up * zoom)
        homeFromX = feet[0]
        homeFromY = feet[1]
        return drawn(flap, frame, feet[0], feet[1], size, grip[0] > home.feetX)
    }

    // Where his feet must be so that the middle of his two foot points, in the flap's [frame] at his size [size] (flipped
    // when [mirrored]), grips the point ([x], [y]). Gives back x and y.
    private fun feetToHold(frame: Double, size: Float, mirrored: Boolean, x: Float, y: Float): FloatArray {
        val origin = StagePlace(0f, 0f, size, mirrored)
        points.attach(R.raw.gallito_flight_flap, frame, "foot_L", origin, found)
        points.attach(R.raw.gallito_flight_flap, frame, "foot_R", origin, other)
        val holdX = (found[0] + other[0]) / 2f
        val holdY = (found[1] + other[1]) / 2f
        return floatArrayOf(x - holdX, y + GRIP_DP * dp - holdY)
    }

    // The middle of the top edge of [view]'s face, in the layer's pixels: where it was when the offer began, moved as
    // far as the button moved since (a scroll).
    private fun topMiddleOf(view: View): FloatArray {
        keyInWindow(view, keyNow)
        val dx = keyNow.left - keyAtStart.left
        val dy = keyNow.top - keyAtStart.top
        return floatArrayOf((keyFace.left + keyFace.right) / 2f + dx, keyFace.top + dy)
    }

    // True when ([x], [y]) (layer pixels) is on [view].
    private fun onButton(view: View, x: Float, y: Float): Boolean {
        keyInWindow(view, keyNow)
        return keyNow.contains(x, y)
    }

    // Puts into [out] where [view] is in the layer's pixels (the zoom of its card counted).
    private fun keyInWindow(view: View, out: RectF) {
        if (!boundsInWindow(view, out)) {
            return
        }
        layer.getLocationInWindow(me)
        out.offset(-me[0].toFloat(), -me[1].toFloat())
    }

    // The frame of [raw] at [frame] with his feet at ([x], [y]) and size [size], flipped when [mirrored]; kept as where
    // he was last drawn. Today's bubble stays in view during a hint (the chosen design).
    private fun drawn(
        raw: Int,
        frame: Double,
        x: Float,
        y: Float,
        size: Float,
        mirrored: Boolean,
    ): MoveFrame {
        lastX = x
        lastY = y
        lastSize = size
        return MoveFrame(raw, frame, x, y, size, mirrored = mirrored, bubbleAway = false)
    }

    // The button back as it was, and the move forgotten.
    private fun finish() {
        val view = target
        if (view != null) {
            PartNudge.release(view)
        }
        perch = null
        target = null
        onTapped = null
    }

    // How many frames of the clip [raw] have played since the phase started, at [now].
    private fun framesSince(raw: Int, now: Long): Double {
        return (now - phaseAt) * points.frameRate(raw) / 1000.0
    }

    // Slow at both ends: a smooth step of [t] (0 to 1).
    private fun smooth(t: Float): Float {
        val clamped = minOf(1f, maxOf(0f, t))
        return clamped * clamped * (3f - 2f * clamped)
    }
}
