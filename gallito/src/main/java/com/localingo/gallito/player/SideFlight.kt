package com.localingo.gallito.player

// SideFlight.kt
//
// What this file does: it is Gallito's way to the place beside a key (BesideKey.kt: by the record key, on the pencil,
// on a switch) and back to his perch, without passing over the page's words, as the old app's guide did (he left
// through the top and came in by the key). To the key: he takes off from his perch, flies up and out of the top of his
// room, stays away a moment, then comes in from past the window's right edge, at the key's height, and lands beside
// the key (or on it). Back: he takes off from there, flies out past the window's right edge, stays away a moment, then
// comes down from above his room onto his perch. Taking off from beside a key (low in the card, under its words), the
// takeoff's spring never lifts his comb over where it was as he stood there (RoomCeiling.feetUnderLine). Each landing
// ends with the hop's own landing (a small squash). When the key he flies back from leaves the page (a new step, whose
// words may come where he stood, or another page), his takeoff and his way out play faster (KEY_GONE_SPEED), so he is
// out of sight before the new words show. When his aim changes on the way (the hint ends before he is there), he goes
// on out of sight first, or, when he is already coming in, turns back out the way he came; then he comes in to the
// new place. A takeoff whose new aim is the place he is taking off from simply ends: he is still there.
//
// How it fits: GallitoActor starts it when he goes to or from a place beside a key (a place number below zero), tells
// it where the place he flies to is at every frame (a scroll moves it), gives it a new aim when the place changes on
// the way, tells it when the key he flies back from has left the page (keyLeft), and draws the frames it gives; when it
// gives none, he stands on that place and the actor plays his mood there. The clips are gallito_flight_takeoff,
// gallito_flight_flap and gallito_stage_hop (SIDE_FLIGHT_CLIPS); the takeoff's numbers are PeekMove's and
// CloseUpMove's, the landing's GallitoActor's hop.

import com.localingo.gallito.R
import com.localingo.gallito.engine.ClipPainter
import com.localingo.gallito.engine.STANDING_HEIGHT

/** The clips a flight to or from a key plays, read before it starts so it never waits for a file. */
internal val SIDE_FLIGHT_CLIPS: IntArray = intArrayOf(
    R.raw.gallito_flight_takeoff, R.raw.gallito_flight_flap, R.raw.gallito_stage_hop,
)

// The takeoff is played from TAKEOFF_FROM (so he lifts soon after the hint starts or ends); he leaves the ground at
// TAKEOFF_LEAVES and rises TAKEOFF_RISE of his size until the clip ends.
private const val TAKEOFF_FROM: Double = 19.0
private const val TAKEOFF_LEAVES: Double = 27.0
private const val TAKEOFF_RISE: Float = 0.12f

// How long he flies out of sight, stays away and comes in, in milliseconds; his size in the air, against his size on
// the place he flies from or to.
private const val OUT_MS: Long = 400L
private const val AWAY_MS: Long = 200L
private const val IN_MS: Long = 450L
private const val FLIGHT_SIZE: Float = 0.8f

// Out of sight: his feet this many of his sizes above the room's top (all of him above it), or past the window's
// right edge (all of him past it), and there a little higher than the place he leaves or comes to.
private const val ABOVE_ROOM: Float = 1.3f
private const val PAST_RIGHT: Float = 0.8f
private const val SIDE_RISE: Float = 0.4f

// When the key he flies back from has left the page, his takeoff and his way out of sight play this many times faster
// (about 60 and 70 milliseconds instead of 350 and 400): a new step's words that come where he stood show only once he
// is out of sight (they come within about 150 milliseconds; Task 3's working step puts its title right there).
private const val KEY_GONE_SPEED: Float = 6.0f

// The landing: the frames of the hop clip from his touch down (GallitoActor's HOP_LANDING) until he stands in his own
// shape again (its HOP_SETTLED).
private const val LAND_FROM: Double = 62.0
private const val LAND_UNTIL: Double = 81.0

/** Where the flight is. */
private enum class FlightPhase {
    // Taking off from the place he leaves.
    TAKEOFF,

    // Flying out of sight (up through the top of his room, or past the window's right edge).
    OUT,

    // Out of sight for a moment.
    AWAY,

    // Coming in to the place he flies to (from past the right edge, or from above his room).
    IN,

    // The landing's small squash on that place.
    LAND,
}

/** Gallito's flight to the place beside a key and back; [painter] gives the clips' lengths and rates. */
internal class SideFlight(private val painter: ClipPainter) {

    private val clock: MoveClock = MoveClock()

    // Keeps his comb under where it was while he takes off from beside a key.
    private val ceiling: RoomCeiling = RoomCeiling(painter)

    // Whether a flight runs, its phase and when the phase started (the steady clock).
    private var isRunning: Boolean = false
    private var phase: FlightPhase = FlightPhase.TAKEOFF
    private var phaseAt: Long = 0L

    // The place he takes off from (its number), and where his feet were then and his size there.
    private var fromPlace: Int = 0
    private var fromX: Float = 0f
    private var fromY: Float = 0f
    private var fromSize: Float = 0f

    // The way out: where it starts (his feet and size), and where it ends, out of sight.
    private var outStartX: Float = 0f
    private var outStartY: Float = 0f
    private var outSize: Float = 0f
    private var outEndX: Float = 0f
    private var outEndY: Float = 0f

    // The place he flies to, and whether he comes in to it from past the right edge (to a key) or from above (home).
    private var target: PerchSpot? = null
    private var inFromRight: Boolean = false

    // The window's right edge (canvas pixels): he flies out and in past it.
    private var roomRight: Float = 0f

    // Where he was drawn last (feet and size), for a turn back out while he comes in.
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var lastSize: Float = 0f

    // Whether he hurries out of sight, faster (KEY_GONE_SPEED): the key he flies back from has left the page.
    private var hurried: Boolean = false

    /** True while a flight runs (from the takeoff until he has landed). */
    val running: Boolean
        get() {
            return isRunning
        }

    /**
     * The flight starts at [now] from where his feet are ([feetX], [feetY]) at his size [sizePx], on the place numbered
     * [placeNumber], to the place [to]; [toKey] is true when that place is beside a key (he leaves up through the top
     * and comes in from the right), false when it is his perch (he leaves past the right edge and comes down from
     * above). [right] is the window's right edge. Gives back nothing.
     */
    fun start(
        now: Long,
        feetX: Float,
        feetY: Float,
        sizePx: Float,
        placeNumber: Int,
        to: PerchSpot,
        toKey: Boolean,
        right: Float,
    ) {
        isRunning = true
        fromPlace = placeNumber
        fromX = feetX
        fromY = feetY
        fromSize = sizePx
        roomRight = right
        target = to
        inFromRight = toKey
        lastX = feetX
        lastY = feetY
        lastSize = sizePx
        hurried = false
        // The clock starts, at the takeoff.
        phaseAt = clock.start(now)
        phase = FlightPhase.TAKEOFF
    }

    /**
     * His aim changed at [now]: he flies to the place [to] instead ([toKey] as in start). Taking off, he goes on out
     * of sight, or stays where he is when [to] is the place he takes off from; out of sight he simply comes in to the
     * new place; coming in or landing, he turns back out the way he came first. Gives back nothing; [running] is
     * false afterwards when he stayed where he was.
     */
    fun newAim(now: Long, to: PerchSpot, toKey: Boolean) {
        if (!isRunning) {
            return
        }
        val time = clock.at(now)
        // Still taking off from the place he is aimed back at: he stays there.
        if (phase == FlightPhase.TAKEOFF && to.placeNumber == fromPlace) {
            finish()
            return
        }
        // Coming in or landing, in sight: he turns back out to where he came in from, then comes in to the new place.
        if (phase == FlightPhase.IN || phase == FlightPhase.LAND) {
            val old = target
            if (old != null) {
                startOut(time, lastX, lastY, lastSize)
                setOutEndToEntryOf(old)
            }
        }
        target = to
        inFromRight = toKey
    }

    /**
     * The key he flies back from (the place he took off from, beside that key) has left the page at [now]: a new step
     * came, or another page. From here on his takeoff and his way out of sight play KEY_GONE_SPEED times faster, going
     * on from where he is, so the words that may come where he stood are clear soon. Only a flight from beside a key
     * home hurries so, and only until he is out of sight. Gives back nothing.
     */
    fun keyLeft(now: Long) {
        // Only a flight from beside a key to his perch, not yet out of sight, and only once.
        if (!isRunning || hurried || fromPlace >= 0 || inFromRight) {
            return
        }
        if (phase != FlightPhase.TAKEOFF && phase != FlightPhase.OUT) {
            return
        }
        // The phase goes on from where it is, only faster: its start moves so that what has played stays the same.
        val time = clock.at(now)
        val played = time - phaseAt
        phaseAt = time - (played / KEY_GONE_SPEED).toLong()
        hurried = true
    }

    /** The number of the place he takes off from (beside a key: below zero, BesideKey.kt). */
    val fromPlaceNumber: Int
        get() {
            return fromPlace
        }

    /**
     * Tells where the place he flies to is now ([spot]: the same place, maybe moved by a scroll). Gives back nothing.
     */
    fun targetMoved(spot: PerchSpot) {
        val aim = target
        if (!isRunning || aim == null || aim.placeNumber != spot.placeNumber) {
            return
        }
        target = spot
    }

    /** Ends the flight at once (a close-up starts, or the animations are removed). Gives back nothing. */
    fun cancel() {
        finish()
    }

    /** Takes the time [now]; gives back the frame to draw, or null once he has landed (the flight is over). */
    fun frame(now: Long): DrawnFrame? {
        val aim = target
        if (!isRunning || aim == null) {
            return null
        }
        val time = clock.at(now)
        // The takeoff from the place he leaves: in the clip's last frames he lifts off a little.
        if (phase == FlightPhase.TAKEOFF) {
            val clip = R.raw.gallito_flight_takeoff
            val at = TAKEOFF_FROM + framesSince(clip, time)
            if (at < painter.frames(clip)) {
                var air = (at - TAKEOFF_LEAVES) / (painter.frames(clip) - TAKEOFF_LEAVES)
                if (air < 0.0) {
                    air = 0.0
                }
                val lift = TAKEOFF_RISE * fromSize * air.toFloat()
                val size = fromSize * (1f - (1f - FLIGHT_SIZE) * air.toFloat())
                var y = fromY - lift
                // From beside a key (a place numbered below zero), the spring stretches him no higher than his comb
                // was as he stood there: the card's words over the key stay clear.
                if (fromPlace < 0) {
                    val standingTop = fromY - STANDING_HEIGHT * fromSize
                    y = ceiling.feetUnderLine(clip, at, y, size, standingTop)
                }
                return drawn(DrawnFrame(clip, at, fromX, y, size))
            }
            // Off the ground: out of sight, up through the top when he leaves his perch for a key, past the right
            // edge when he leaves the key for his perch.
            startOut(time, lastX, lastY, lastSize)
            if (inFromRight) {
                outEndX = lastX
                outEndY = aim.roomTop - ABOVE_ROOM * lastSize
            } else {
                outEndX = roomRight + PAST_RIGHT * lastSize
                outEndY = lastY - SIDE_RISE * lastSize
            }
        }
        // Out of sight, faster and faster.
        if (phase == FlightPhase.OUT) {
            val progress = playedMs(time) / OUT_MS
            if (progress < 1f) {
                val eased = progress * progress
                val x = outStartX + (outEndX - outStartX) * eased
                val y = outStartY + (outEndY - outStartY) * eased
                return drawn(flapping(time, x, y, outSize))
            }
            begin(FlightPhase.AWAY, time)
        }
        // Away a moment, where nobody sees him.
        if (phase == FlightPhase.AWAY) {
            if (time - phaseAt < AWAY_MS) {
                return drawn(flapping(time, outEndX, outEndY, outSize))
            }
            begin(FlightPhase.IN, time)
        }
        // In to the place he flies to, slower and slower, growing to his size there.
        if (phase == FlightPhase.IN) {
            val progress = (time - phaseAt).toFloat() / IN_MS
            if (progress < 1f) {
                val eased = 1f - (1f - progress) * (1f - progress)
                val startX = entryX(aim)
                val startY = entryY(aim)
                val x = startX + (aim.feetX - startX) * eased
                val y = startY + (aim.feetY - startY) * eased
                val size = aim.sizePx * (FLIGHT_SIZE + (1f - FLIGHT_SIZE) * eased)
                return drawn(flapping(time, x, y, size))
            }
            begin(FlightPhase.LAND, time)
        }
        // The landing's squash on the place; then the flight is over.
        val land = R.raw.gallito_stage_hop
        val at = LAND_FROM + framesSince(land, time)
        if (at < LAND_UNTIL) {
            return drawn(DrawnFrame(land, at, aim.feetX, aim.feetY, aim.sizePx))
        }
        finish()
        return null
    }

    // The way out starts at [time] from his feet ([x], [y]) at his flying size (from [size]); where it ends is set by
    // the caller.
    private fun startOut(time: Long, x: Float, y: Float, size: Float) {
        outStartX = x
        outStartY = y
        outSize = size
        begin(FlightPhase.OUT, time)
    }

    // The way back out ends where he came in to [place] from (out of sight).
    private fun setOutEndToEntryOf(place: PerchSpot) {
        outEndX = entryX(place)
        outEndY = entryY(place)
    }

    // Where his feet are (x, then y) when he starts coming in to [place], out of sight: past the right edge, a little
    // above its height (to a key), or above his room straight over it (home).
    private fun entryX(place: PerchSpot): Float {
        if (inFromRight) {
            return roomRight + PAST_RIGHT * place.sizePx
        }
        return place.feetX
    }

    private fun entryY(place: PerchSpot): Float {
        if (inFromRight) {
            return place.feetY - SIDE_RISE * place.sizePx
        }
        return place.roomTop - ABOVE_ROOM * place.sizePx
    }

    // The flap clip at [time] (it goes round), his feet at ([x], [y]) and his size [size].
    private fun flapping(time: Long, x: Float, y: Float, size: Float): DrawnFrame {
        val flap = R.raw.gallito_flight_flap
        val at = framesSince(flap, time) % painter.frames(flap)
        return DrawnFrame(flap, at, x, y, size)
    }

    // Keeps where [frame] draws him (for a turn back out) and gives it back.
    private fun drawn(frame: DrawnFrame): DrawnFrame {
        lastX = frame.feetX
        lastY = frame.feetY
        lastSize = frame.sizePx
        return frame
    }

    // The phase [next] starts at [time] (the steady clock).
    private fun begin(next: FlightPhase, time: Long) {
        phase = next
        phaseAt = time
    }

    // How many frames of [clip] have played since the phase started, at [time].
    private fun framesSince(clip: Int, time: Long): Double {
        return playedMs(time) * painter.frameRate(clip) / 1000.0
    }

    // How long the phase has played at [time], in milliseconds: faster while he hurries out of sight (KEY_GONE_SPEED,
    // in the takeoff and the way out only; away, coming in and landing are as always).
    private fun playedMs(time: Long): Float {
        val since = (time - phaseAt).toFloat()
        val hurrying = hurried && (phase == FlightPhase.TAKEOFF || phase == FlightPhase.OUT)
        if (hurrying) {
            return since * KEY_GONE_SPEED
        }
        return since
    }

    // The flight is over: nothing runs any more.
    private fun finish() {
        isRunning = false
        target = null
    }
}
