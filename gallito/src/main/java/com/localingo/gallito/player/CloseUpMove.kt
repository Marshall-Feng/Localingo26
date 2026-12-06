package com.localingo.gallito.player

// CloseUpMove.kt
//
// What this file does: it is Gallito's close-up while the learner speaks (the old app's GallitoCloseUp, its framing
// for the learner speaking): he first leaves the screen, then appears again, closer and bigger. When a page's mood
// becomes LISTENING he takes off from where he is (his perch, or behind a key in a hint) and flies up out
// of the top of the window; from beside a key (the record key, low in a card under its words) he flies out past the
// window's right edge instead, level, the takeoff's spring never lifting his comb over where it was there, so he
// crosses none of the page's words. Then he comes back huge: he rises from below the window's bottom edge at its
// bottom left in COME_MS with a small overshoot, tilted TILT_DEGREES, in his listening clips, while the page dims a
// little behind him (DIM, the module's gallito_scrim color). When the page's mood leaves LISTENING he crouches,
// springs up and flies back onto his perch, shrinking on the way while the tilt and the dim go, and lands with a small
// bounce. When the mood leaves while he is still on his way to the close framing, he first arrives, then goes home, so
// he never jumps. With the phone's animations removed he is shown still in the close framing, and the actor puts him
// back on his perch at once.
//
// The close framing is given in dp from the window's bottom left, the same on every phone, so pages can keep their
// words and keys clear of it: his size (disc diameter) is CLOSE_SIZE_DP and his face's middle is FACE_LEFT_DP in from
// the left and FACE_UP_DP up from the bottom. Over all of his listening clips he then reaches 243 dp in from the left
// and 233 dp up from the bottom, cut by the window's left and bottom edges (the old app's [0,681 244x232] on its
// 411 x 914 dp phone). Higher up he is narrower: at 200 to 233 dp up he reaches 158 dp in, at 180 to 200 dp up 181 dp
// in. As he arrives the overshoot lifts him about 19 dp higher for a moment.
//
// How it fits: GallitoActor starts it when a page's mood becomes LISTENING (never in Gallito's own box), tells it at
// every frame where his perch is and how big the page is, sends it home when the mood changes, and lets it draw its
// frames (draw: the dim, then him tilted about his face). The clips are gallito_flight_takeoff,
// gallito_listen_avatar_start and _loop, and gallito_react_hop_up (CLOSE_UP_CLIPS); the frame numbers below were
// measured on the built clips (Gallito v2). It began as the app's old GallitoCloseUp.kt, with its numbers; the old
// turn toward the viewer (3D perspective) is left out.

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.localingo.gallito.R
import com.localingo.gallito.engine.ClipPainter
import com.localingo.gallito.engine.STAGE_FEET
import com.localingo.gallito.engine.STANDING_HEIGHT

/** The clips a close-up plays, read before it starts so it never waits for a file. */
internal val CLOSE_UP_CLIPS: IntArray = intArrayOf(
    R.raw.gallito_flight_takeoff,
    R.raw.gallito_listen_avatar_start,
    R.raw.gallito_listen_avatar_loop,
    R.raw.gallito_react_hop_up,
)

// The close framing, in dp from the window's bottom left: his size (the diameter of the disc he would have; he stands
// about 1.07 of it tall), and where his face's middle is (in from the left, up from the bottom).
private const val CLOSE_SIZE_DP: Float = 280f
private const val FACE_LEFT_DP: Float = 110f
private const val FACE_UP_DP: Float = 87f

// Where his face's middle (between his eyes) is in the stage view, in disc diameters from its top (his feet are at
// STAGE_FEET, right under it), measured on his listening clips. His tilt turns about it.
private const val FACE_DOWN: Float = 0.915f

// His tilt in the close framing (degrees, clockwise) and how much the page dims behind him (0 to 1).
private const val TILT_DEGREES: Float = 9f
private const val DIM: Float = 0.07f

// The leave: the takeoff clip leaves the ground at TAKEOFF_LEAVES (as PeekMove's); it is played from TAKEOFF_FROM,
// so he lifts 133 ms after the tap, as in the old app, and is gone when the clip ends (350 ms). Once he lifts, his
// feet rise, faster and faster, to LEAVE_ABOVE of his size above the window's top edge (all of him out of sight).
private const val TAKEOFF_LEAVES: Double = 27.0
private const val TAKEOFF_FROM: Double = 19.0
private const val LEAVE_ABOVE: Float = 0.2f

// The leave from beside a key goes out past the window's right edge instead: his feet end this many of his sizes past
// it (all of him out of sight; SideFlight's way out).
private const val LEAVE_PAST_RIGHT: Float = 0.8f

// The coming: how long he takes to rise into the close framing (milliseconds), how big its overshoot is (1.5: a small
// one), and where his feet start: RISE_BELOW of his size under the window's bottom edge, so all of him is out of sight.
private const val COME_MS: Long = 450L
private const val OVERSHOOT: Float = 1.5f
private const val RISE_BELOW: Float = 1.1f

// The way home: the hop up clip is played from HOP_UP_FROM (its crouch begins there); he springs off at
// HOP_UP_TAKEOFF and lands on his perch at HOP_UP_LANDING (the frames PeekMove's hop uses), about 0.43 seconds after
// the mood changed; the clip's last frames are his small bounce on the perch.
private const val HOP_UP_FROM: Double = 4.0
private const val HOP_UP_TAKEOFF: Double = 14.0
private const val HOP_UP_LANDING: Double = 30.0

/** Where the close-up is. */
private enum class CloseUpPhase {
    // With the animations removed: still in the close framing.
    STILL,

    // Taking off and flying up out of the top of the window.
    LEAVE,

    // Rising from below the window's bottom edge into the close framing.
    COME,

    // Close, listening.
    LISTEN,

    // Springing back onto his perch.
    GO_HOME,
}

/**
 * Gallito's close-up while the learner speaks. [painter] gives the clips' lengths and rates and draws him; [dimColor]
 * is the color the page dims with (its alpha is set here).
 */
internal class CloseUpMove(private val painter: ClipPainter, dimColor: Int) {

    private val clock: MoveClock = MoveClock()

    // Keeps his comb under where it was while he leaves from beside a key.
    private val ceiling: RoomCeiling = RoomCeiling(painter)

    // The paint of the dim over the page.
    private val dimPaint: Paint = Paint()

    // Whether a close-up runs, its phase and when the phase started (the steady clock).
    private var isRunning: Boolean = false
    private var phase: CloseUpPhase = CloseUpPhase.LISTEN
    private var phaseAt: Long = 0L

    // Where he leaves from: his feet, his size, and the outline that hid a part of him then (a key in a hint) with the
    // parts drawn over it, kept while he takes off so nothing of him appears at once.
    private var fromX: Float = 0f
    private var fromY: Float = 0f
    private var fromSize: Float = 0f
    private var fromBehind: Path? = null
    private var fromFront: Set<String> = emptySet()

    // Whether he leaves out past the window's right edge (from beside a key) instead of up out of its top.
    private var leavesSideways: Boolean = false

    // When his listening clips started (the steady clock): their start part once, then their loop.
    private var listenFrom: Long = 0L

    // True when the mood left LISTENING while he was still on his way: he goes home once he is close.
    private var homeWished: Boolean = false

    // The page he is drawn over (canvas pixels) and its density (pixels per dp), told at every frame.
    private var pageWidth: Float = 0f
    private var pageHeight: Float = 0f
    private var density: Float = 1f

    // His tilt (degrees) and the page's dim (0 to 1) at the last frame.
    private var tilt: Float = 0f
    private var dim: Float = 0f

    init {
        dimPaint.color = dimColor
    }

    /** True while a close-up runs (from the takeoff until he is back on his perch). */
    val running: Boolean
        get() {
            return isRunning
        }

    /** True while a still close-up is shown (animations removed). */
    val holdsStill: Boolean
        get() {
            return isRunning && phase == CloseUpPhase.STILL
        }

    /**
     * The close-up starts at [now] from [from] (where he was last drawn: his feet, his size and what hid him); [still]
     * when the animations are removed (he is shown still in the close framing at once); [sideways] when he leaves from
     * beside a key (he flies out past the window's right edge, not up across the page). Gives back nothing.
     */
    fun start(now: Long, from: DrawnFrame, still: Boolean, sideways: Boolean) {
        val time = clock.start(now)
        isRunning = true
        homeWished = false
        leavesSideways = sideways
        fromX = from.feetX
        fromY = from.feetY
        fromSize = from.sizePx
        fromFront = from.front
        // A copy of the outline: its owner (a peek) may change its own one later.
        fromBehind = null
        val behind = from.behind
        if (behind != null) {
            fromBehind = Path(behind)
        }
        if (still) {
            begin(CloseUpPhase.STILL, time)
            return
        }
        begin(CloseUpPhase.LEAVE, time)
    }

    /**
     * The animations came back on at [now] while he was shown still and close: he goes on listening close, live (his
     * listening loop from its beginning). Gives back nothing.
     */
    fun goLive(now: Long) {
        if (!holdsStill) {
            return
        }
        val time = clock.start(now)
        begin(CloseUpPhase.LISTEN, time)
        listenFrom = time - painter.lengthMs(R.raw.gallito_listen_avatar_start)
    }

    /**
     * The mood left LISTENING at [now]: he goes back to his perch; while he is still on his way to the close framing,
     * he first arrives, then goes. Gives back nothing.
     */
    fun goHome(now: Long) {
        if (!isRunning) {
            return
        }
        if (phase == CloseUpPhase.LEAVE || phase == CloseUpPhase.COME) {
            homeWished = true
            return
        }
        if (phase == CloseUpPhase.LISTEN) {
            begin(CloseUpPhase.GO_HOME, clock.at(now))
        }
    }

    /**
     * The mood came back to LISTENING at [now] while he was to go home: a going home that waits is forgotten, and one
     * still in its crouch at the close framing turns back to listening. One that has sprung off goes on (the actor
     * starts a new close-up once he has landed). Gives back nothing.
     */
    fun comeBack(now: Long) {
        homeWished = false
        if (!isRunning || phase != CloseUpPhase.GO_HOME) {
            return
        }
        val time = clock.at(now)
        val clip = R.raw.gallito_react_hop_up
        if (HOP_UP_FROM + framesSince(clip, time) < HOP_UP_TAKEOFF) {
            begin(CloseUpPhase.LISTEN, time)
            listenFrom = time - painter.lengthMs(R.raw.gallito_listen_avatar_start)
        }
    }

    /** Ends at once, with no way home: he is simply back on his perch. Gives back nothing. */
    fun cancel() {
        isRunning = false
        homeWished = false
        fromBehind = null
        tilt = 0f
        dim = 0f
    }

    /**
     * Takes the time [now], his perch [perch] (where it is now: he goes home to it) and the page he is drawn over
     * ([width] by [height] canvas pixels, [pixelsPerDp] pixels in a dp). Gives back the frame to draw, or null once he
     * is back on his perch (the close-up is over).
     */
    fun frame(now: Long, perch: PerchSpot, width: Float, height: Float, pixelsPerDp: Float): DrawnFrame? {
        if (!isRunning) {
            return null
        }
        pageWidth = width
        pageHeight = height
        density = pixelsPerDp
        // The steady clock: a busy moment slows the move, never skips a part.
        val time = clock.at(now)
        // With the animations removed: still in the close framing, his listening loop's first frame.
        if (phase == CloseUpPhase.STILL) {
            tilt = TILT_DEGREES
            dim = DIM
            return DrawnFrame(R.raw.gallito_listen_avatar_loop, 0.0, closeX(), closeY(), closeSize())
        }
        // The leave: on his place while the takeoff crouches, then up and out of the top of the window.
        if (phase == CloseUpPhase.LEAVE) {
            val leaveFrame = leaveFrame(time)
            if (leaveFrame != null) {
                return leaveFrame
            }
            begin(CloseUpPhase.COME, time)
            listenFrom = time
            fromBehind = null
        }
        // The coming: from below the bottom edge up into the close framing, with a small overshoot.
        if (phase == CloseUpPhase.COME) {
            val comeFrame = comeFrame(time)
            if (comeFrame != null) {
                return comeFrame
            }
            // Close now: he goes home at once when the mood already left LISTENING, else he listens.
            if (homeWished) {
                homeWished = false
                begin(CloseUpPhase.GO_HOME, time)
            } else {
                begin(CloseUpPhase.LISTEN, time)
            }
        }
        // Close, listening.
        if (phase == CloseUpPhase.LISTEN) {
            tilt = TILT_DEGREES
            dim = DIM
            return listenFrame(time, closeY())
        }
        // The way home; then the close-up is over.
        val homeFrame = homeFrame(time, perch)
        if (homeFrame == null) {
            cancel()
        }
        return homeFrame
    }

    /**
     * Draws [frame] (the last one frame gave) on [canvas] at [now]: first the page dimmed a little behind him, then him
     * tilted about his face's middle. [animated] is false when the phone's animations are removed. Gives back nothing.
     */
    fun draw(canvas: Canvas, frame: DrawnFrame, now: Long, animated: Boolean) {
        // The dim, over the whole page and under him.
        if (dim > 0f) {
            dimPaint.alpha = (dim * 255f).toInt()
            canvas.drawRect(0f, 0f, pageWidth, pageHeight, dimPaint)
        }
        // His tilt turns about his face's middle, right above his feet.
        val faceY = frame.feetY - (STAGE_FEET - FACE_DOWN) * frame.sizePx
        canvas.save()
        canvas.rotate(tilt, frame.feetX, faceY)
        painter.draw(
            canvas, frame.clip, frame.frame, frame.feetX, frame.feetY, frame.sizePx, frame.behind, frame.front, now,
            animated,
        )
        canvas.restore()
    }

    // The leave at [time]: the takeoff from where he was, his feet rising out of the top of the window once he lifts
    // (from beside a key: going out past its right edge, level); null once the takeoff has played.
    private fun leaveFrame(time: Long): DrawnFrame? {
        val clip = R.raw.gallito_flight_takeoff
        val at = TAKEOFF_FROM + framesSince(clip, time)
        if (at >= painter.frames(clip)) {
            return null
        }
        tilt = 0f
        dim = 0f
        // How far out he is (0 to 1): nothing before he lifts, then faster and faster.
        var lift = ((at - TAKEOFF_LEAVES) / (painter.frames(clip) - TAKEOFF_LEAVES)).toFloat()
        if (lift < 0f) {
            lift = 0f
        }
        val eased = lift * lift
        // From beside a key: out past the window's right edge at the key's height, and the takeoff's spring stretches
        // him no higher than his comb was as he stood there, so the card's words over the key stay clear.
        if (leavesSideways) {
            val outX = pageWidth + LEAVE_PAST_RIGHT * fromSize
            val x = fromX + (outX - fromX) * eased
            val standingTop = fromY - STANDING_HEIGHT * fromSize
            val y = ceiling.feetUnderLine(clip, at, fromY, fromSize, standingTop)
            return DrawnFrame(clip, at, x, y, fromSize, fromBehind, fromFront)
        }
        val outY = -LEAVE_ABOVE * fromSize
        val y = fromY + (outY - fromY) * eased
        return DrawnFrame(clip, at, fromX, y, fromSize, fromBehind, fromFront)
    }

    // The coming at [time]: already at his close size, he rises from below the window's bottom edge into the close
    // framing, the tilt and the dim growing with him; null once he has arrived.
    private fun comeFrame(time: Long): DrawnFrame? {
        val progress = (time - phaseAt).toFloat() / COME_MS.toFloat()
        if (progress >= 1f) {
            return null
        }
        // Eased out with a small overshoot: he rises a little past his place and settles back.
        val back = progress - 1f
        val eased = 1f + (OVERSHOOT + 1f) * back * back * back + OVERSHOOT * back * back
        val startY = pageHeight + RISE_BELOW * closeSize()
        val y = startY + (closeY() - startY) * eased
        // The tilt follows the overshoot; the dim never goes past its own amount.
        tilt = TILT_DEGREES * eased
        var dimAmount = eased
        if (dimAmount > 1f) {
            dimAmount = 1f
        }
        if (dimAmount < 0f) {
            dimAmount = 0f
        }
        dim = DIM * dimAmount
        return listenFrame(time, y)
    }

    // His listening clips at [time] in the close framing's place across, his feet at [feetY]: the start part once from
    // listenFrom, then the loop again and again.
    private fun listenFrame(time: Long, feetY: Float): DrawnFrame {
        val start = R.raw.gallito_listen_avatar_start
        val loop = R.raw.gallito_listen_avatar_loop
        val played = time - listenFrom
        val startLength = painter.lengthMs(start)
        if (played < startLength) {
            val at = played * painter.frameRate(start) / 1000.0
            return DrawnFrame(start, at, closeX(), feetY, closeSize())
        }
        val inLoop = (played - startLength) * painter.frameRate(loop) / 1000.0
        val at = inLoop % painter.frames(loop)
        return DrawnFrame(loop, at, closeX(), feetY, closeSize())
    }

    // The way home at [time] to the perch [perch]: he crouches in the close framing, springs off and flies to his
    // perch while the tilt and the dim go, then lands with a small bounce; null once the hop up clip has played. He
    // rises and shrinks fast at first and slowly as he lands (his way across is even), so he is soon high and small:
    // he crosses the page's words quickly and small, and lands on his perch with only his feet near the title (as in
    // the old app).
    private fun homeFrame(time: Long, perch: PerchSpot): DrawnFrame? {
        val clip = R.raw.gallito_react_hop_up
        val at = HOP_UP_FROM + framesSince(clip, time)
        if (at >= painter.frames(clip)) {
            return null
        }
        // How far along the way he is (0 to 1): 0 in the crouch, 1 from his landing on, eased in and out between.
        var progress = ((at - HOP_UP_TAKEOFF) / (HOP_UP_LANDING - HOP_UP_TAKEOFF)).toFloat()
        if (progress < 0f) {
            progress = 0f
        }
        if (progress > 1f) {
            progress = 1f
        }
        val smooth = progress * progress * (3f - 2f * progress)
        // How far up and how much smaller he is (0 to 1): fast at first, slowly at the end (eased out).
        val soon = 1f - (1f - progress) * (1f - progress) * (1f - progress)
        // The place across evenly, the place up soon; the size by its ratio, soon too.
        val x = closeX() + (perch.feetX - closeX()) * smooth
        val y = closeY() + (perch.feetY - closeY()) * soon
        val ratio = perch.sizePx / closeSize()
        val size = closeSize() * Math.pow(ratio.toDouble(), soon.toDouble()).toFloat()
        tilt = TILT_DEGREES * (1f - smooth)
        dim = DIM * (1f - smooth)
        return DrawnFrame(clip, at, x, y, size)
    }

    // His size in the close framing, in canvas pixels.
    private fun closeSize(): Float {
        return CLOSE_SIZE_DP * density
    }

    // Where his feet are across in the close framing: under his face's middle.
    private fun closeX(): Float {
        return FACE_LEFT_DP * density
    }

    // Where his feet are down the page in the close framing: his face's middle FACE_UP_DP above the page's bottom,
    // his feet under it (below the bottom edge).
    private fun closeY(): Float {
        val faceY = pageHeight - FACE_UP_DP * density
        return faceY + (STAGE_FEET - FACE_DOWN) * closeSize()
    }

    // The phase [next] starts at [time] (the steady clock).
    private fun begin(next: CloseUpPhase, time: Long) {
        phase = next
        phaseAt = time
    }

    // How many frames of [clip] have played since the phase started, at [time].
    private fun framesSince(clip: Int, time: Long): Double {
        return (time - phaseAt) * painter.frameRate(clip) / 1000.0
    }
}
