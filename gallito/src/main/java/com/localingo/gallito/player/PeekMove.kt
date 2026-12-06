package com.localingo.gallito.player

// PeekMove.kt
//
// What this file does: it is Gallito's hint "Peek" (his v2 design): he takes off from his perch and flies up and out of
// the top of his room, stays away a moment, then peeks out from behind the key the learner should press: he rises
// behind it, flings his wings over its top edge and leans on it as on a railing, pats it, and waits calmly. When the
// hint ends he ducks behind the key, rises behind the thing he stands on and hops up onto his perch. His parts below an
// edge are hidden by it (DrawnFrame.behind), except his wings while they lean on the key (DrawnFrame.front). With the
// phone's animations removed he is shown still, leaning on the key (the peek's last frame), until the hint ends; then
// he is on his perch at once.
//
// When the learner taps the key he shows and the page asks for his joy (a phrase kept), he goes home the same way, in
// a hurry (gladHome: also when the touch has just ended the hint and he has begun to duck), and without the hop up's
// last bounce: he has landed on his perch about 0.55 seconds after the tap, never over the page's words, and his joy
// goes on there from its jump (GallitoActor), so all of it is seen before the page moves on.
//
// He follows his perch while the peek runs: when the thing he stands on moves (a card moves up for the keyboard), he
// rises behind it and hops onto it where it is now. When his key leaves the page, or his perch becomes another one (a
// new step), he hurries home: he ducks behind the key where it was last (it leaves with its step; once it has left,
// his duck is faster still, so he is under its edge before it has faded out), rises behind his perch (the new one)
// and hops up, all of it HURRY_SPEED times faster, so he is on his perch within about 0.7 seconds
// (back to Today, where the leaving card lowers over Today's lower card and takes his key down with it, he drops out
// of sight behind the key at once and waits hidden under the new edge until that card has gone down past it, so he is
// never drawn over its words: LOWERING_CARD_MS)
// and never jumps from the key to the perch (but when a new page's card rises from below over the key while he shows
// over it, the actor has him step up onto the key and hop onto the card's edge instead: standOnKeyFor). When the new
// step's mood is more than calm (a working page: he thinks), the peek ends as he lands, without the hop up's last
// bounce, so the mood shows about 0.55 seconds after the step changed. The hop up's own jump never takes his comb
// out of the top of the window (RoomCeiling).
//
// Behind a key he is small (his hint size, PerchSpot.hintSizePx: the old app's peek), near the key's right end, away
// from its centered words. When a new page's card rises over the key while he ducks behind it, the card hides him too.
//
// The page is drawn by Compose, so this move does not read the page's texts: it only checks that what shows of him
// over the key stays inside his room, and that the key's straight top edge is wide enough to hide his body (it makes
// him a little smaller for a narrow key, down to MIN_PEEK_SIZE of his hint size). A round or small key has no such
// edge: there he stands beside it or on it instead (BesideKey.kt). A page keeps the room just above its hint key free
// of text, as it keeps a key's surroundings free anyway.
//
// How it fits: GallitoActor starts it when the shown mood is HINT and a key is marked (or, in his own box, behind the
// box's bottom edge), tells it where the key and his perch are at every frame (a scroll moves the key), sends it home
// when the mood changes (or in a hurry to a new perch), and draws the frames it gives. The clips are gallito_hint_peek, gallito_hint_wait, gallito_hint_duck and
// gallito_react_hop_up, and the flight's takeoff and flap (gallito3d/clips/helper_cube.py and
// feelings_cube_reactions.py; the lines and frames below are copied from there or measured on the built clips). The
// actor has them read before a peek starts (HINT_CLIPS). It began as the app's old PeekMove.kt, with the key given as a
// box instead of a view.

import android.graphics.Path
import android.graphics.RectF
import com.localingo.gallito.R
import com.localingo.gallito.engine.ClipPainter
import com.localingo.gallito.engine.bodyCanvasScale

/** The clips a peek plays, read before it starts so it never waits for a file. */
internal val HINT_CLIPS: IntArray = intArrayOf(
    R.raw.gallito_flight_takeoff, R.raw.gallito_flight_flap, R.raw.gallito_hint_peek,
    R.raw.gallito_hint_wait, R.raw.gallito_hint_duck, R.raw.gallito_react_hop_up,
)

// The takeoff leaves the ground at this frame (helper_cube.py TAKEOFF).
private const val TAKEOFF_LEAVES: Double = 27.0

// The flight out of his room and the time away, in milliseconds; his size in the air, against his perch's.
private const val FLY_OUT_MS: Long = 450L
private const val AWAY_MS: Long = 400L
private const val FLIGHT_SIZE: Float = 0.8f

// Where he is behind an edge, as canvas lines on it: peeking (the rail line he leans on: the peek clip itself raises
// him to it from HIDDEN_DROP below, so the line stays on the key's edge all through the peek) and hidden (his comb's
// top under it: the rail line HIDDEN_DROP lower). FEET_LINE is where the canvas is put on the edge's line.
private const val PEEK_LINE: Float = 650f
private const val HIDDEN_DROP: Float = 410f
private const val HIDDEN_LINE: Float = PEEK_LINE - HIDDEN_DROP
private const val FEET_LINE: Float = 940f

// His comb's top at its highest while he peeks (the pop as he arrives), in canvas pixels (measured on every half frame
// of gallito_hint_peek, gallito_hint_wait and gallito_hint_duck); what shows of him over the key reaches up to it.
private const val HEAD_TOP_LINE: Float = 165f

// How far he reaches from his feet (canvas x 500) under the key's edge, in canvas pixels: to his left (his body), and
// to his right (his tail, which reaches further: seen poking past a key's end as he rose). The key must hide what of
// him is under its edge, so his feet stay this far from its ends (on his right also DUCK_SIDE, for he ducks away to his
// right), and a key's straight top edge must be as wide as all of it. His wings lean on the key's face and his head
// shows over it, so they may reach further.
private const val BODY_LEFT_REACH: Float = 260f
private const val TAIL_RIGHT_REACH: Float = 310f

// His wings are drawn in front of the key from this frame of the peek, all through the wait, and until this frame of
// the duck (they lean on the key's top edge; then they flick up off it).
private const val WINGS_FRONT_FROM: Double = 36.0
private const val WINGS_FRONT_UNTIL: Double = 6.0
private val WINGS: Set<String> = setOf("wing_L", "wing_R")

// The duck lowers him on an arc that speeds up over these frames (DUCK_SIDE canvas pixels away from the key's middle,
// to his right, at an even speed, and HIDDEN_DROP down, faster and faster: a ball rolling off a table).
private const val DUCK_FRAMES: Double = 14.0
private const val DUCK_SIDE: Float = 50f

// The rise behind his card takes this long (milliseconds); the hop up carries him between these frames and rises this
// much (disc diameters).
private const val RISE_MS: Long = 200L
private const val HOP_TAKEOFF: Double = 14.0
private const val HOP_LANDING: Double = 30.0
private const val HOP_RISE: Float = 0.14f

// How many times faster the way home plays when he hurries (his key left the page, or his perch changed): the duck,
// the rise and the hop up take about 0.7 seconds in all instead of 1.2.
private const val HURRY_SPEED: Float = 1.8f

// When his key has left the page (its step fades out in about 0.09 seconds, fast at first), the duck plays this many
// times faster again (7.2 times its own speed in all): he is under the key's edge about 0.03 seconds (two frames)
// after the key left, so he goes down behind a key that is still seen, and never shows over an edge that is gone.
private const val KEY_GONE_DUCK_SPEED: Float = 4.0f

// Back to Today, the page that leaves lowers its card off the window (in 0.42 seconds, slow at first) over Today's
// card, whose top edge is lower than the one he stood on. He waits hidden under his new perch's edge this long
// (milliseconds, from the change), until that card has gone down past the edge, and only then rises behind it: so he
// is never drawn over the leaving card's words. A new perch counts as lower when its top edge is more than
// LOWER_EDGE_SIZES of his size under the old one (a new step of the same card has the same edge).
private const val LOWERING_CARD_MS: Long = 250L
private const val LOWER_EDGE_SIZES: Float = 0.1f

// The smallest he may become to fit behind a narrow key, against his hint size.
private const val MIN_PEEK_SIZE: Float = 0.6f

// How far below its edge the outline of a key or of his card reaches, in his sizes (all of him under the edge).
private const val OUTLINE_DEPTH: Float = 4f

/** Where the peek is. */
private enum class PeekPhase {
    // With the animations removed: still, peeking over the key, until it ends.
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

/**
 * Where he would peek from behind a key: his size there ([sizePx]) and how far from the key's left his feet are
 * ([alongKey]), both in canvas pixels.
 */
internal class PeekPlace(val sizePx: Float, val alongKey: Float)

/** Gallito's peek from behind a key; [painter] gives the clips' lengths and rates. */
internal class PeekMove(private val painter: ClipPainter) {

    private val clock: MoveClock = MoveClock()

    // Keeps his comb in the window while the hop up's own jump lifts him.
    private val ceiling: RoomCeiling = RoomCeiling(painter)

    // His perch when the peek began, or null when no peek runs; the outline of what he stands on and its top edge.
    private var home: PerchSpot? = null
    private val card: Path = Path()
    private var cardEdge: Float = 0f

    // The key now (canvas pixels), which key it is (the host's number for it), its corners, how far from its left his
    // feet are, and his size behind it.
    private val key: RectF = RectF()
    private var keyNumber: Int = 0
    private var keyRadius: Float = 0f
    private var alongKey: Float = 0f
    private var peekSize: Float = 0f

    // Whether he hurries home, and when the hurry began (the steady clock): from then on the peek's time runs
    // HURRY_SPEED times faster, and the key stays where it was last.
    private var hurrying: Boolean = false
    private var hurryFrom: Long = 0L

    // The phase and when it started (the steady clock), and where the takeoff left him.
    private var phase: PeekPhase = PeekPhase.TAKEOFF
    private var phaseAt: Long = 0L
    private var lastY: Float = 0f

    // Whether this peek goes home into a joy (gladHome): he hurries, and the peek ends as he lands.
    private var gladAtHome: Boolean = false

    // Whether the peek ends as he lands on his perch (a joy, or a new step's mood that is more than calm), without the
    // hop up's last bounce.
    private var endAtLanding: Boolean = false

    // The key's outline, made again for every frame; and, when a new card covers the key, the key's and the card's
    // outlines together.
    private val keyPath: Path = Path()
    private val keyAndCard: Path = Path()

    // Whether a new page's card is coming up over the key (it hides him too while he ducks behind the key).
    private var cardCoversKey: Boolean = false

    // Whether his key has left the page (its step fades out): he ducks behind it the faster.
    private var keyGone: Boolean = false

    // Back to Today: the steady time until which he waits hidden under his new perch's edge before he rises (0: no
    // wait), while the card that leaves lowers over it.
    private var riseNotBefore: Long = 0L

    /** True while a peek runs (from the takeoff until he is home again). */
    val running: Boolean
        get() {
            return home != null
        }

    /**
     * True when the last peek went home into a joy (gladHome): the joy then goes on from its jump, for the way home
     * was its start.
     */
    val endedForJoy: Boolean
        get() {
            return gladAtHome
        }

    /** True while a still peek is shown (animations removed). */
    val holdsStill: Boolean
        get() {
            return home != null && phase == PeekPhase.STILL
        }

    /**
     * Finds where he would peek from behind [keyBox] (canvas pixels; its corners [radius] round), starting from his
     * perch [perch] and keeping his feet near [along] of the key's width (0 its left, 1 its right). Gives back the
     * place, or null when the key's straight top edge is too short even for a smaller Gallito (a round or small key)
     * or what shows of him would leave his room.
     */
    fun placeFor(perch: PerchSpot, keyBox: RectF, radius: Float, along: Float): PeekPlace? {
        if (perch.hintSizePx <= 0f || keyBox.width() <= 0f) {
            return null
        }
        // His size: his hint size, or smaller for a narrow key (his body must fit under the key's straight top edge,
        // between its rounded corners).
        val straightEdge = keyBox.width() - 2f * radius
        val widthPerSize = bodyCanvasScale(1f) * (BODY_LEFT_REACH + TAIL_RIGHT_REACH + DUCK_SIDE)
        var size = perch.hintSizePx
        if (size * widthPerSize > straightEdge) {
            size = straightEdge / widthPerSize
        }
        if (size < MIN_PEEK_SIZE * perch.hintSizePx) {
            return null
        }
        // Where his feet go along the key: at [along] of its width, moved toward the middle when his body or his tail
        // would reach past the key's end (there the key no longer hides him).
        val scale = bodyCanvasScale(size)
        val lowest = keyBox.left + BODY_LEFT_REACH * scale
        val highest = keyBox.right - (TAIL_RIGHT_REACH + DUCK_SIDE) * scale
        var feetX = keyBox.left + along * keyBox.width()
        if (feetX > highest) {
            feetX = highest
        }
        if (feetX < lowest) {
            feetX = lowest
        }
        // What shows of him over the edge (from his comb's top down) must be inside his room.
        val headTop = keyBox.top - (PEEK_LINE - HEAD_TOP_LINE) * scale
        if (headTop < perch.roomTop) {
            return null
        }
        return PeekPlace(size, feetX - keyBox.left)
    }

    /**
     * The peek starts at [now] from his perch [perch], behind [keyBox] (its corners [radius] round; the host's number
     * for it [number]) at the place [place]; [still] when the animations are removed (he is shown still over the key,
     * with no flight). Gives back nothing.
     */
    fun start(
        now: Long,
        perch: PerchSpot,
        keyBox: RectF,
        radius: Float,
        number: Int,
        place: PeekPlace,
        still: Boolean,
    ) {
        home = perch
        // What he stands on, as an outline reaching far below its top edge: he rises behind it on his way home.
        makeCardPath(perch)
        key.set(keyBox)
        keyNumber = number
        keyRadius = radius
        alongKey = place.alongKey
        peekSize = place.sizePx
        hurrying = false
        cardCoversKey = false
        keyGone = false
        riseNotBefore = 0L
        gladAtHome = false
        endAtLanding = false
        phase = PeekPhase.TAKEOFF
        if (still) {
            phase = PeekPhase.STILL
        }
        // The clips (HINT_CLIPS) are read already: the actor starts a peek only then. The clock starts.
        phaseAt = clock.start(now)
        lastY = perch.feetY
    }

    /**
     * Tells where the hint key is now ([keyBox], canvas pixels, and the host's [number] for it), or null when no key
     * is on the page. When his key has left (none, or another key with another number: a new step's), he hurries home,
     * ducking behind his key where it was last, the faster (it fades out with its step); while he hurries, it stays
     * there. Gives back nothing.
     */
    fun keyMoved(keyBox: RectF?, number: Int, now: Long) {
        // His key left the page (none, or another step's): from now on he ducks behind it the faster, also when he
        // already hurries home to a new step's perch (it comes with the new step).
        if (keyBox == null || number != keyNumber) {
            keyGone = true
        }
        // Hurrying home: the key he ducks behind stays where it was (it is leaving with its step).
        if (hurrying) {
            return
        }
        // His key left the page: he hurries home.
        if (keyBox == null || number != keyNumber) {
            hurryHome(now)
            return
        }
        key.set(keyBox)
    }

    /**
     * Tells where his perch is now ([perch], canvas pixels): the same place, maybe moved (a card that moves up for the
     * keyboard). His way home follows it, so he rises behind the thing he stands on where it is now. Gives back
     * nothing.
     */
    fun perchMoved(perch: PerchSpot) {
        // No peek runs: there is nothing to follow.
        if (home == null) {
            return
        }
        home = perch
        makeCardPath(perch)
    }

    /**
     * His perch became another one ([perch], a new step) at [now]: he hurries home to it, from wherever he is in the
     * peek (from behind the key he ducks first). [quick] true (the new step's mood is more than calm): the peek ends as
     * he lands, without the hop up's last bounce. When the new perch's edge is lower than the one he stood on (back to
     * Today, while the leaving card lowers over it), he drops out of sight behind the key at once and waits hidden
     * under that edge for LOWERING_CARD_MS before he rises.
     * Gives back nothing; [running] is false afterwards when the peek ended at once (it had only just started, or was
     * still).
     */
    fun newPerch(perch: PerchSpot, now: Long, quick: Boolean) {
        // Whether the new perch's edge is lower than the one he stood on (read before the new perch is taken).
        val lowerEdge = perch.edge.top > cardEdge + LOWER_EDGE_SIZES * perch.sizePx
        perchMoved(perch)
        if (quick) {
            endAtLanding = true
        }
        // A new page's card that comes up from below the key (it rises over the old page) will pass over the key: from
        // then on it hides him as well, for he is behind the key, and the key is under the new card.
        if (perch.edge.top > key.top) {
            cardCoversKey = true
        }
        // Back to Today: Today's card, lower than the card he stood on, is under the leaving card while that lowers.
        // He rises behind Today's edge only once the leaving card has gone down past it.
        if (lowerEdge && !cardCoversKey) {
            riseNotBefore = clock.at(now) + LOWERING_CARD_MS
        }
        hurryHome(now)
        // There his key goes down with the leaving card at once, so he drops out of sight behind it at once, with no
        // duck (his comb would stay a moment over the place the key has left), and waits under Today's edge.
        if (lowerEdge && !cardCoversKey && phase == PeekPhase.DUCK) {
            begin(PeekPhase.RISE, peekTime(now))
        }
    }

    /**
     * Takes his new perch [perch] (a new page's). When its card comes up from below the key while he shows over the
     * key (he peeks or waits there), puts into [out] where he would stand on the key's top edge (his feet's x and y,
     * and his size behind it) and gives back true: the actor then has him step up onto the key and hop onto the rising
     * card's edge from there, small at first and riding it up (as in the old app), instead of ducking behind the
     * key and the card. Gives back false otherwise (no peek runs, he is in the air, away, ducking or rising, or the new
     * card does not come from below the key); [out] is then left as it was.
     */
    fun standOnKeyFor(perch: PerchSpot, out: FloatArray): Boolean {
        // Only while he shows over the key.
        if (home == null) {
            return false
        }
        if (phase != PeekPhase.PEEK && phase != PeekPhase.WAIT) {
            return false
        }
        // Only for a new card that comes up from below the key (it will pass over it).
        if (perch.edge.top <= key.top) {
            return false
        }
        out[0] = key.left + alongKey
        out[1] = key.top
        out[2] = peekSize
        return true
    }

    /** Takes the time [now]; gives back the frame to draw, or null once he is back on his perch (the peek is over). */
    fun frame(now: Long): DrawnFrame? {
        val perch = home
        if (perch == null) {
            return null
        }
        // The steady clock (faster while he hurries home): a busy moment slows the move, never skips a part.
        val time = peekTime(now)
        // With the animations removed: still over the key, at the peek's last frame.
        if (phase == PeekPhase.STILL) {
            return stillOverKey()
        }
        // Off his perch: a takeoff, then up and out of the top of his room.
        if (phase == PeekPhase.TAKEOFF) {
            val clip = R.raw.gallito_flight_takeoff
            val at = framesSince(clip, time)
            if (at < painter.frames(clip)) {
                val air = maxOf(0.0, (at - TAKEOFF_LEAVES) / (painter.frames(clip) - TAKEOFF_LEAVES)).toFloat()
                lastY = perch.feetY - 0.12f * perch.sizePx * air
                return DrawnFrame(clip, at, perch.feetX, lastY, perch.sizePx * (1f - (1f - FLIGHT_SIZE) * air))
            }
            begin(PeekPhase.FLY_OUT, time)
        }
        if (phase == PeekPhase.FLY_OUT) {
            val progress = (time - phaseAt).toFloat() / FLY_OUT_MS
            if (progress < 1f) {
                // Up and out: his feet end his height above the room's top.
                val eased = progress * progress
                val outY = perch.roomTop - 1.3f * perch.sizePx
                val flap = R.raw.gallito_flight_flap
                val at = framesSince(flap, time) % painter.frames(flap)
                return DrawnFrame(flap, at, perch.feetX, lastY + (outY - lastY) * eased, perch.sizePx * FLIGHT_SIZE)
            }
            begin(PeekPhase.AWAY, time)
        }
        if (phase == PeekPhase.AWAY) {
            if (time - phaseAt < AWAY_MS) {
                return outOfSight(perch)
            }
            begin(PeekPhase.PEEK, time)
        }
        // Behind the key: the peek (he rises), the wait, the duck (he sinks).
        if (phase == PeekPhase.PEEK || phase == PeekPhase.WAIT || phase == PeekPhase.DUCK) {
            val frame = behindKey(time)
            if (frame != null) {
                return frame
            }
        }
        // Behind what he stands on: he rises, in the hop up's first pose (the duck ends in it), then hops up onto his
        // perch.
        if (phase == PeekPhase.RISE) {
            // Back to Today, while the leaving card still lowers over his new perch's edge: he waits under the edge,
            // hidden (a whole size deeper than where his comb's top would touch it, so not a speck of him shows), and
            // the rise starts again from its beginning at every frame until the wait is over.
            if (clock.at(now) < riseNotBefore) {
                begin(PeekPhase.RISE, time)
                val waiting = lineOn(cardEdge, HIDDEN_LINE, perch.sizePx) + perch.sizePx
                return DrawnFrame(R.raw.gallito_react_hop_up, 0.0, perch.feetX, waiting, perch.sizePx, card)
            }
            val progress = minOf(1f, (time - phaseAt).toFloat() / RISE_MS)
            if (progress < 1f) {
                val hidden = lineOn(cardEdge, HIDDEN_LINE, perch.sizePx)
                val peeking = lineOn(cardEdge, PEEK_LINE, perch.sizePx)
                val eased = 1f - (1f - progress) * (1f - progress) * (1f - progress)
                return DrawnFrame(
                    R.raw.gallito_react_hop_up, 0.0, perch.feetX, hidden + (peeking - hidden) * eased, perch.sizePx,
                    card,
                )
            }
            begin(PeekPhase.HOP, time)
        }
        // The hop up onto his perch; then the peek is over (into a joy, as soon as he has landed: the joy goes on from
        // there instead of the hop's last bounce).
        val clip = R.raw.gallito_react_hop_up
        val at = framesSince(clip, time)
        if (at >= painter.frames(clip) || ((gladAtHome || endAtLanding) && at >= HOP_LANDING)) {
            finish()
            return null
        }
        if (at >= HOP_LANDING) {
            return DrawnFrame(clip, at, perch.feetX, perch.feetY, perch.sizePx)
        }
        val progress = minOf(1f, maxOf(0f, ((at - HOP_TAKEOFF) / (HOP_LANDING - HOP_TAKEOFF)).toFloat()))
        val smooth = progress * progress * (3f - 2f * progress)
        val from = lineOn(cardEdge, PEEK_LINE, perch.sizePx)
        val arc = HOP_RISE * perch.sizePx * Math.sin(Math.PI * progress).toFloat()
        var y = from + (perch.feetY - from) * smooth - arc
        // The clip's own jump never takes his comb out of the top of the window.
        y = ceiling.feetUnderCeiling(clip, at, y, perch.sizePx, perch.roomTop)
        return DrawnFrame(clip, at, perch.feetX, y, perch.sizePx, card)
    }

    /**
     * Sends him home at [now] (the hint ended): from behind the key he ducks first; from the sky he comes back behind
     * what he stands on; a still peek ends at once. Gives back nothing.
     */
    fun goHome(now: Long) {
        turnHome(peekTime(now))
    }

    /**
     * Sends him home at [now] into a joy (the learner tapped the key he shows, and the page is glad): the way home of
     * any hint, in a hurry (from behind the key he ducks, or goes on ducking, rises behind his card and hops up), and
     * the peek ends as he lands. Gives back nothing.
     */
    fun gladHome(now: Long) {
        gladAtHome = true
        hurryHome(now)
    }

    /** Ends at once, with no way home (the animations removed): he is simply back. Gives back nothing. */
    fun cancel() {
        finish()
    }

    // He hurries home from [now] (his key left the page, or his perch changed): from now on the peek's time runs
    // HURRY_SPEED times faster and the key stays where it was last; then he goes home as at the end of a hint. A
    // hurry that has begun goes on as it is.
    private fun hurryHome(now: Long) {
        if (home == null || hurrying) {
            return
        }
        // The hurry starts at the steady time of now, so the peek's time goes on from there without a jump.
        hurryFrom = clock.at(now)
        hurrying = true
        turnHome(hurryFrom)
    }

    // He turns home at [time] (the peek's time): from behind the key he ducks first; from the sky he comes back
    // behind what he stands on; a peek that has only just started, or a still one, ends at once. On his way home
    // already (the duck, the rise, the hop up), he goes on.
    private fun turnHome(time: Long) {
        if (phase == PeekPhase.TAKEOFF || phase == PeekPhase.STILL) {
            finish()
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

    // Behind the key at [time]: the frame of the peek, the wait or the duck, his parts under the key's edge hidden by
    // it (but his wings while they lean on it); null once the duck is over (the next phase has begun).
    private fun behindKey(time: Long): DrawnFrame? {
        makeKeyPath()
        val hiding = hidingOutline()
        val x = key.left + alongKey
        val hidden = lineOn(key.top, HIDDEN_LINE, peekSize)
        val peeking = lineOn(key.top, PEEK_LINE, peekSize)
        // The peek: the clip raises him itself, from behind the key up to the rail line; his wings come over the edge.
        if (phase == PeekPhase.PEEK) {
            val clip = R.raw.gallito_hint_peek
            val at = framesSince(clip, time)
            if (at < painter.frames(clip)) {
                var front: Set<String> = emptySet()
                if (at >= WINGS_FRONT_FROM) {
                    front = WINGS
                }
                return DrawnFrame(clip, at, x, peeking, peekSize, hiding, front)
            }
            begin(PeekPhase.WAIT, time)
        }
        // The wait: leaning on the key, his wings on it.
        if (phase == PeekPhase.WAIT) {
            val clip = R.raw.gallito_hint_wait
            val at = framesSince(clip, time) % painter.frames(clip)
            return DrawnFrame(clip, at, x, peeking, peekSize, hiding, WINGS)
        }
        // The duck: his wings flick up off the key, and he drops away behind it on an arc that speeds up (the faster
        // when the key has left the page and fades out).
        val clip = R.raw.gallito_hint_duck
        var at = framesSince(clip, time)
        if (keyGone) {
            at = at * KEY_GONE_DUCK_SPEED
        }
        if (at < painter.frames(clip)) {
            val sink = minOf(1.0, at / DUCK_FRAMES).toFloat()
            val side = DUCK_SIDE * sink * bodyCanvasScale(peekSize)
            val y = peeking + (hidden - peeking) * sink * sink
            // His wings stay in front of the key for the duck's first frames, but never in front of a new card.
            var front: Set<String> = emptySet()
            if (at < WINGS_FRONT_UNTIL && !cardCoversKey) {
                front = WINGS
            }
            return DrawnFrame(clip, at, x + side, y, peekSize, hiding, front)
        }
        begin(PeekPhase.RISE, time)
        return null
    }

    // The still peek over the key: the peek's last frame at the peek line, cut by the key's outline, his wings on it.
    private fun stillOverKey(): DrawnFrame {
        makeKeyPath()
        // Just before the clip's end (at its end every part is past its last frame, and nothing is drawn).
        val clip = R.raw.gallito_hint_peek
        val last = painter.frames(clip) - 0.001
        val y = lineOn(key.top, PEEK_LINE, peekSize)
        return DrawnFrame(clip, last, key.left + alongKey, y, peekSize, keyPath, WINGS)
    }

    // The key's outline where the key is now, reaching far below its top edge (all of him under the edge is hidden).
    private fun makeKeyPath() {
        keyPath.reset()
        keyPath.addRoundRect(
            key.left, key.top, key.right, key.top + OUTLINE_DEPTH * peekSize, keyRadius, keyRadius,
            Path.Direction.CW,
        )
    }

    // What hides him behind the key: the key's outline, and while a new page's card comes up over the key, the card's
    // outline too (every part of him inside either one is not drawn; the duck also keeps his wings behind a new card).
    private fun hidingOutline(): Path {
        if (!cardCoversKey) {
            return keyPath
        }
        keyAndCard.reset()
        keyAndCard.addPath(keyPath)
        keyAndCard.addPath(card)
        return keyAndCard
    }

    // What he stands on ([perch]'s edge), as an outline reaching far below its top edge: on his way home he rises
    // behind it, and his parts inside it are hidden.
    private fun makeCardPath(perch: PerchSpot) {
        cardEdge = perch.edge.top
        card.reset()
        card.addRect(
            perch.edge.left, cardEdge, perch.edge.right, cardEdge + OUTLINE_DEPTH * perch.sizePx,
            Path.Direction.CW,
        )
    }

    // The peek's own time at [now]: the steady clock, running HURRY_SPEED times faster from the moment he hurries
    // home (so the time goes on from there without a jump, only faster).
    private fun peekTime(now: Long): Long {
        val time = clock.at(now)
        if (!hurrying) {
            return time
        }
        val hurried = (time - hurryFrom) * HURRY_SPEED
        return hurryFrom + hurried.toLong()
    }

    // Out of sight above his room, while he is away.
    private fun outOfSight(perch: PerchSpot): DrawnFrame {
        val y = perch.roomTop - 3f * perch.sizePx
        return DrawnFrame(R.raw.gallito_flight_flap, 0.0, perch.feetX, y, perch.sizePx * FLIGHT_SIZE)
    }

    // Where his feet are when the canvas line [line] is on the edge at [edge], with his size [sizePx].
    private fun lineOn(edge: Float, line: Float, sizePx: Float): Float {
        return edge + (FEET_LINE - line) * bodyCanvasScale(sizePx)
    }

    // The phase [next] starts at [time] (the steady clock).
    private fun begin(next: PeekPhase, time: Long) {
        phase = next
        phaseAt = time
    }

    // How many frames of [clip] have played since the phase started, at [time].
    private fun framesSince(clip: Int, time: Long): Double {
        return (time - phaseAt) * painter.frameRate(clip) / 1000.0
    }

    // The peek is over: nothing runs any more.
    private fun finish() {
        home = null
        hurrying = false
        endAtLanding = false
    }
}
