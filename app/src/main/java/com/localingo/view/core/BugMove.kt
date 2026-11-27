package com.localingo.view.core

// BugMove.kt
//
// What this file does: it is the worm snack, an idle move of the living stage. While the app sits calm, a little inchworm pops up from behind the card Gallito stands on and
// inches toward him. He notices it (a head tilt, a narrowed look, down into a crouch), stalks it in three tiptoe
// steps, wiggles, pecks it up with a quick dive (a soft puff of crumbs), chews with full cheeks like the team's
// reference, gulps, pats his belly and hops back to his place. A tap on the worm while he stalks makes it dash away,
// and he hops after it before he pecks. Any other touch ends the moment early: the worm slides back behind the card
// and he goes home. His wings stay hidden while he moves, as in all his moves of his own.
//
// The worm comes from his right, or from his left (his clips drawn mirrored) when only that side has the room. How
// far a step or a chase hop takes him and where his beak closes on the worm are read from the clips' attach points
// (foot_R and beak), so the worm stops right under his beak.
//
// How it fits: GallitoLayer registers it with one line in its StageGallito's moves; the director (core
// GallitoDirector) starts it at most once a day when the app is calm. The layer draws the frames it gives (MoveFrame),
// calls drawExtras for the worm (under Gallito, cut at the card's top edge) and the crumbs (over him), and passes
// touches to takesTouch and interrupt. The clips are gallito3d/clips/bug.py's (res/raw/gallito_bug_*.json); the worm
// is core's Worm and WormShape, drawn by WormDrawing.

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.os.SystemClock
import com.localingo.R
import com.localingo.model.app.rig.RigComp
import com.localingo.model.app.rig.RigEvaluator
import com.localingo.model.app.rig.Worm
import com.localingo.view.ui.BODY_SIZE
import com.localingo.view.ui.RigDrawable
import com.localingo.view.ui.STAGE_FEET
import com.localingo.view.ui.STAGE_WIDTH
import com.localingo.view.ui.placeOnStage
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// Frames of the clips, copied from gallito3d/clips/bug.py: where the beak closes on the worm in bug_pounce
// (CATCH_FRAME), and when bug_hop is in the air (HOP_AIR).
private const val CATCH_FRAME: Double = 31.0
private const val HOP_AIR_START: Double = 10.0
private const val HOP_AIR_END: Double = 34.0

// How many tiptoe steps he stalks, and the most hops a chase takes.
private const val STEPS: Int = 3
private const val MOST_CHASE_HOPS: Int = 5

// The worm's size: canvas pixels of his full-body file to one worm unit (the design reference drew 1000 canvas
// pixels as 281.4 dp and the worm in dp, so it keeps that size next to him).
private const val CANVAS_PER_WORM_UNIT: Double = 1000.0 / 281.4

// Where the worm peeks up, in worm units from his feet (less when the card ends sooner), and how close it stays to the
// card's end.
private const val WORM_START: Double = 203.0
private const val CARD_MARGIN: Double = 12.0

// The least way the worm crawls before it stops under his beak, in worm units (part of the room the move needs).
private const val CRAWL_ROOM: Double = 40.0

// A chase takes the worm at least this many worm units further than it was.
private const val CHASE_MORE: Double = 40.0

// A touch this close to the middle of the worm, in dp, is a tap on it (a 48 dp touch area).
private const val TOUCH_RADIUS_DP: Float = 24f

// Farther than this from his place (in his disc diameters), he hops home in two hops.
private const val TWO_HOPS: Float = 0.55f

/** The parts of the worm snack, in order. */
private enum class Beat {
    /** Standing while the worm pops up (bug_wait). */
    WAIT,

    /** Noticing it, down into the crouch (bug_notice). */
    NOTICE,

    /** One tiptoe step (bug_step), played STEPS times. */
    STALK,

    /** One hop after the dashing worm (bug_chase_hop). */
    CHASE,

    /** Crouched, waiting for the worm to reach its place under his beak (bug_step's first frame). */
    WAIT_WORM,

    /** The wiggle and the dive that takes the worm (bug_pounce). */
    POUNCE,

    /** Chewing with full cheeks (bug_chew). */
    CHEW,

    /** The gulp and the pat on the belly (bug_gulp). */
    GULP,

    /** Standing up from the crouch when the moment ended early (bug_stand). */
    STAND,

    /** One hop home (bug_hop). */
    HOME,
}

/** The worm snack. [context] gives the clips and the worm's colors. */
class BugMove(private val context: Context) : GallitoMove {

    override val name: String = "worm"

    // The director's own rules (2 minutes after any idle move) are enough: no extra gap of its own.
    override val gapMs: Long = 0L

    override val oncePerDay: Boolean = true

    private val drawing: WormDrawing = WormDrawing(context)
    private val density: Float = context.resources.displayMetrics.density
    private val placing: Matrix = Matrix()
    private val point: FloatArray = FloatArray(2)

    // What the clips say, in their canvas pixels (read once): one tiptoe step, one chase hop, and where the beak is
    // when it closes on the worm.
    private var measured: Boolean = false
    private var stepCanvas: Float = 0f
    private var chaseCanvas: Float = 0f
    private var beakCanvasX: Float = 0f
    private var beakCanvasY: Float = 0f

    // The scene: whether it runs, the beat that plays and when it began, and which way he faces (1: right, -1: left).
    private var running: Boolean = false
    private var beat: Beat = Beat.WAIT
    private var beatStart: Long = 0L
    private var facing: Int = 1

    // His place (feet on the perch), his size, his feet now, and the card's ends (layer pixels).
    private var perchX: Float = 0f
    private var perchY: Float = 0f
    private var sizePx: Float = 0f
    private var feetX: Float = 0f
    private var cardLeft: Float = 0f
    private var cardRight: Float = 0f

    // In layer pixels at his size: one step, one chase hop, and where the beak closes from his feet (ahead toward the
    // worm, and down); and the worm's unit.
    private var stepPx: Float = 0f
    private var chasePx: Float = 0f
    private var beakAheadPx: Float = 0f
    private var beakDownPx: Float = 0f
    private var unitPx: Float = 0f

    // Steps taken, hops the chase needs and has made, and the hops home: how many, how many made, and where the one in
    // the air started and lands.
    private var stepsDone: Int = 0
    private var hopsNeeded: Int = 0
    private var hopsDone: Int = 0
    private var homeHops: Int = 1
    private var homeHopsDone: Int = 0
    private var hopFromX: Float = 0f
    private var hopToX: Float = 0f

    // The worm (null when there is none), where it stops under his beak, and whether it has begun to crawl.
    private var worm: Worm? = null
    private var wormStopX: Float = 0f
    private var crawling: Boolean = false

    // The learner tapped the worm (the chase), or touched elsewhere (the moment ends early).
    private var tapped: Boolean = false
    private var leaving: Boolean = false

    // When and where the beak closed on the worm (for the crumbs), or -1 before it did.
    private var bitAt: Long = -1L
    private var biteX: Float = 0f
    private var biteY: Float = 0f

    override fun ready(stage: StageSpots): Boolean {
        measure()
        val size = stage.sizePx
        if (size <= 0f) {
            return false
        }
        // The room it needs on one side of him: his steps, the reach of his beak, a little way for the worm to crawl and
        // the margin at the card's end.
        val unit = wormUnitFor(size)
        val need = STEPS * distanceFor(stepCanvas, size) + aheadFor(size) + ((CRAWL_ROOM + CARD_MARGIN) * unit).toFloat()
        val roomRight = stage.cardTop.right - stage.perchX
        val roomLeft = stage.perchX - stage.cardTop.left
        return roomRight >= need || roomLeft >= need
    }

    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        measure()
        perchX = stage.perchX
        perchY = stage.perchY
        sizePx = stage.sizePx
        feetX = perchX
        cardLeft = stage.cardTop.left
        cardRight = stage.cardTop.right
        unitPx = wormUnitFor(sizePx).toFloat()
        stepPx = distanceFor(stepCanvas, sizePx)
        chasePx = distanceFor(chaseCanvas, sizePx)
        beakAheadPx = aheadFor(sizePx)
        beakDownPx = downFor(sizePx)
        // The worm comes from his right when that side has the room it needs, else from his left.
        val need = STEPS * stepPx + beakAheadPx + ((CRAWL_ROOM + CARD_MARGIN) * unitPx)
        val roomRight = cardRight - perchX
        val roomLeft = perchX - cardLeft
        facing = 1
        var room = roomRight
        if (roomRight < need && roomLeft > roomRight) {
            facing = -1
            room = roomLeft
        }
        // It peeks up a little way from him (closer when the card ends sooner) and will stop right under his beak
        // after his three steps.
        val startDistance = min((WORM_START * unitPx).toFloat(), room - (CARD_MARGIN * unitPx).toFloat())
        val wormStartX = perchX + facing * startDistance
        wormStopX = perchX + facing * (STEPS * stepPx + beakAheadPx)
        // Its head points toward him.
        worm = Worm(wormStartX.toDouble(), stage.cardTop.top.toDouble(), unitPx.toDouble(), facing > 0, now)
        crawling = false
        tapped = false
        leaving = false
        bitAt = -1L
        stepsDone = 0
        hopsNeeded = 0
        hopsDone = 0
        homeHops = 1
        homeHopsDone = 0
        hopFromX = perchX
        hopToX = perchX
        running = true
        beat = Beat.WAIT
        beatStart = now
    }

    override fun frame(now: Long): MoveFrame? {
        if (!running) {
            return null
        }
        // The worm moves on; once it lies on the edge it inches toward its place under his beak (unless it was tapped
        // or the moment is ending).
        val shownWorm = worm
        if (shownWorm != null) {
            shownWorm.update(now)
            if (!crawling && shownWorm.ready && !tapped && !leaving) {
                shownWorm.crawlTo(wormStopX.toDouble(), now)
                crawling = true
            }
        }
        // A touch elsewhere while the worm was popping up: once it is back behind the card, he is simply home.
        if (beat == Beat.WAIT && leaving && (shownWorm == null || shownWorm.gone)) {
            finish()
            return null
        }
        // The beats that are over give way to the next (more than one when a frame comes late).
        var file = clipFile(clipOf(beat))
        var guard = 0
        while (elapsedFrames(now, file) >= file.frames && running && guard < 8) {
            nextBeat(beatStart + durationMs(file))
            if (!running) {
                return null
            }
            file = clipFile(clipOf(beat))
            guard = guard + 1
        }
        // The crouch while the worm still comes: as soon as it is in place (or he was tapped, or is leaving), on.
        if (beat == Beat.WAIT_WORM) {
            afterWaiting(now)
            file = clipFile(clipOf(beat))
        }
        var at = elapsedFrames(now, file)
        if (beat == Beat.WAIT_WORM) {
            at = 0.0
        }
        if (at > file.frames - 0.001) {
            at = file.frames - 0.001
        }
        // The beak closes on the worm: it is eaten, and the crumbs puff where the beak is.
        if (beat == Beat.POUNCE && bitAt < 0L && at >= CATCH_FRAME) {
            val eatenWorm = worm
            if (eatenWorm != null) {
                eatenWorm.eaten()
            }
            bitAt = now
            biteX = feetX + facing * beakAheadPx
            biteY = perchY + beakDownPx
        }
        // On the way home he crosses to his place while he is in the air.
        if (beat == Beat.HOME) {
            val air = ((at - HOP_AIR_START) / (HOP_AIR_END - HOP_AIR_START)).toFloat()
            val progress = max(0f, min(1f, air))
            feetX = hopFromX + (hopToX - hopFromX) * smooth(progress)
        }
        return MoveFrame(
            raw = clipOf(beat),
            frame = at,
            feetX = feetX,
            feetY = perchY,
            sizePx = sizePx,
            mirrored = facing < 0,
            faceQuiet = true,
            bubbleAway = away(),
        )
    }

    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        if (!running) {
            return
        }
        if (under) {
            val shownWorm = worm
            if (shownWorm != null) {
                drawing.drawWorm(canvas, shownWorm, now)
            }
            return
        }
        if (bitAt >= 0L) {
            drawing.drawCrumbs(canvas, biteX, biteY, now - bitAt, unitPx)
        }
    }

    override fun takesTouch(x: Float, y: Float): Boolean {
        // Only while he stalks it, and only a touch on the worm itself.
        if (!running || tapped || leaving) {
            return false
        }
        if (beat != Beat.STALK && beat != Beat.WAIT_WORM) {
            return false
        }
        val shownWorm = worm
        if (shownWorm == null || !shownWorm.ready) {
            return false
        }
        val dx = x - shownWorm.middleX().toFloat()
        val dy = y - shownWorm.middleY().toFloat()
        val radius = TOUCH_RADIUS_DP * density
        if (dx * dx + dy * dy > radius * radius) {
            return false
        }
        wormTapped(SystemClock.uptimeMillis())
        return true
    }

    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        if (!running || leaving) {
            return
        }
        // The moment ends early: the worm slides back behind the card (unless it is already eaten), and the next
        // beats lead him home.
        leaving = true
        val shownWorm = worm
        if (shownWorm != null && !shownWorm.gone) {
            shownWorm.sink(now)
        }
    }

    override fun cancel() {
        finish()
    }

    // The next beat after the one that ended at [end] (milliseconds): his steps, the chase, the catch, the chew, the
    // gulp and the way home, or standing up and home when the moment ends early.
    private fun nextBeat(end: Long) {
        val ended = beat
        if (ended == Beat.WAIT) {
            if (leaving) {
                finish()
                return
            }
            begin(Beat.NOTICE, end)
            return
        }
        if (ended == Beat.NOTICE) {
            if (leaving) {
                begin(Beat.STAND, end)
                return
            }
            begin(Beat.STALK, end)
            return
        }
        if (ended == Beat.STALK) {
            // The step is done: his place moves by a step.
            feetX = feetX + facing * stepPx
            stepsDone = stepsDone + 1
            if (leaving) {
                begin(Beat.STAND, end)
            } else if (tapped) {
                begin(Beat.CHASE, end)
            } else if (stepsDone < STEPS) {
                begin(Beat.STALK, end)
            } else {
                begin(Beat.WAIT_WORM, end)
            }
            return
        }
        if (ended == Beat.CHASE) {
            feetX = feetX + facing * chasePx
            hopsDone = hopsDone + 1
            if (leaving) {
                begin(Beat.STAND, end)
            } else if (hopsDone < hopsNeeded) {
                begin(Beat.CHASE, end)
            } else {
                begin(Beat.WAIT_WORM, end)
            }
            return
        }
        if (ended == Beat.POUNCE) {
            // Leaving early, he skips the chewing and swallows at once.
            if (leaving) {
                begin(Beat.GULP, end)
            } else {
                begin(Beat.CHEW, end)
            }
            return
        }
        if (ended == Beat.CHEW) {
            begin(Beat.GULP, end)
            return
        }
        if (ended == Beat.GULP || ended == Beat.STAND) {
            // Home in one hop, or two when he is far from his place.
            homeHopsDone = 0
            homeHops = 1
            if (abs(feetX - perchX) > TWO_HOPS * sizePx) {
                homeHops = 2
            }
            beginHomeHop(end)
            return
        }
        if (ended == Beat.HOME) {
            feetX = hopToX
            homeHopsDone = homeHopsDone + 1
            if (homeHopsDone < homeHops) {
                beginHomeHop(end)
            } else {
                finish()
            }
        }
    }

    // In the crouch, waiting for the worm: on to the chase (it was tapped), standing up (the moment ends early) or the
    // pounce (it is in place under his beak).
    private fun afterWaiting(now: Long) {
        if (leaving) {
            begin(Beat.STAND, now)
            return
        }
        if (tapped && hopsDone < hopsNeeded) {
            begin(Beat.CHASE, now)
            return
        }
        val shownWorm = worm
        if (shownWorm == null || shownWorm.arrived) {
            begin(Beat.POUNCE, now)
        }
    }

    // The learner tapped the worm at [now]: it dashes away (at least CHASE_MORE further, never past the card's end) and
    // he will hop after it, enough hops to bring his beak right over where it stops.
    private fun wormTapped(now: Long) {
        val shownWorm = worm
        if (shownWorm == null) {
            return
        }
        tapped = true
        // Where his feet will be when the step he is in ends.
        var feetEnd = feetX
        if (beat == Beat.STALK) {
            feetEnd = feetX + facing * stepPx
        }
        val wormAhead = (shownWorm.x.toFloat() - feetEnd) * facing
        val wanted = wormAhead + (CHASE_MORE * unitPx).toFloat() - beakAheadPx
        var hops = ceil(wanted / chasePx).toInt()
        var cardEnd = cardRight
        if (facing < 0) {
            cardEnd = cardLeft
        }
        val roomAhead = (cardEnd - feetEnd) * facing - (CARD_MARGIN * unitPx).toFloat() - beakAheadPx
        val most = min(MOST_CHASE_HOPS, floor(roomAhead / chasePx).toInt())
        if (hops > most) {
            hops = most
        }
        if (hops < 1) {
            hops = 1
        }
        hopsNeeded = hops
        hopsDone = 0
        wormStopX = feetEnd + facing * (hops * chasePx + beakAheadPx)
        shownWorm.dashTo(wormStopX.toDouble(), now)
    }

    // Starts one hop home at [start]: from where he is to his place, or half way when two hops take him there.
    private fun beginHomeHop(start: Long) {
        hopFromX = feetX
        val hopsLeft = homeHops - homeHopsDone
        hopToX = feetX + (perchX - feetX) / hopsLeft
        begin(Beat.HOME, start)
    }

    // Begins [next] at [start] (milliseconds).
    private fun begin(next: Beat, start: Long) {
        beat = next
        beatStart = start
    }

    // The moment is over: he is back on his perch (the layer plays his idle again), the worm is gone.
    private fun finish() {
        running = false
        worm = null
        bitAt = -1L
    }

    // Today's bubble fades while he is away from his place (from his first step until he lands home).
    private fun away(): Boolean {
        if (beat == Beat.WAIT || beat == Beat.NOTICE) {
            return false
        }
        if (beat == Beat.STAND || beat == Beat.HOME) {
            return abs(feetX - perchX) > 1f || abs(hopToX - perchX) > 1f
        }
        return true
    }

    // The clip each beat plays.
    private fun clipOf(which: Beat): Int {
        if (which == Beat.WAIT) {
            return R.raw.gallito_bug_wait
        }
        if (which == Beat.NOTICE) {
            return R.raw.gallito_bug_notice
        }
        if (which == Beat.STALK || which == Beat.WAIT_WORM) {
            return R.raw.gallito_bug_step
        }
        if (which == Beat.CHASE) {
            return R.raw.gallito_bug_chase_hop
        }
        if (which == Beat.POUNCE) {
            return R.raw.gallito_bug_pounce
        }
        if (which == Beat.CHEW) {
            return R.raw.gallito_bug_chew
        }
        if (which == Beat.GULP) {
            return R.raw.gallito_bug_gulp
        }
        if (which == Beat.STAND) {
            return R.raw.gallito_bug_stand
        }
        // The hops home: only the last one brings his wings back.
        if (homeHopsDone < homeHops - 1) {
            return R.raw.gallito_bug_hop_on
        }
        return R.raw.gallito_bug_hop
    }

    // The clip [raw], read once and kept (as the layer reads it).
    private fun clipFile(raw: Int): RigComp {
        return RigDrawable.fileOnStage(context, raw)
    }

    // How many frames of [file] have played since the beat began, at [now]. The crouch while waiting never ends by
    // itself.
    private fun elapsedFrames(now: Long, file: RigComp): Double {
        if (beat == Beat.WAIT_WORM) {
            return 0.0
        }
        return (now - beatStart) * file.frameRate / 1000.0
    }

    // How long [file] plays, in milliseconds.
    private fun durationMs(file: RigComp): Long {
        return (file.frames * 1000.0 / file.frameRate).toLong()
    }

    // Reads, once, from the clips: how far a tiptoe step and a chase hop take him (his right foot from the clip's
    // first frame to its last) and where his beak is when it closes on the worm.
    private fun measure() {
        if (measured) {
            return
        }
        val step = RigEvaluator(clipFile(R.raw.gallito_bug_step))
        val stepFile = clipFile(R.raw.gallito_bug_step)
        stepCanvas = footTravel(step, stepFile.frames)
        val chase = RigEvaluator(clipFile(R.raw.gallito_bug_chase_hop))
        val chaseFile = clipFile(R.raw.gallito_bug_chase_hop)
        chaseCanvas = footTravel(chase, chaseFile.frames)
        val pounce = RigEvaluator(clipFile(R.raw.gallito_bug_pounce))
        val beak = pounce.attachPoint("beak", CATCH_FRAME)
        if (beak != null) {
            beakCanvasX = beak[0].toFloat()
            beakCanvasY = beak[1].toFloat()
        }
        measured = true
    }

    // How far his right foot moves across the canvas from frame 0 to frame [frames] of the clip [evaluator] plays.
    private fun footTravel(evaluator: RigEvaluator, frames: Double): Float {
        val first = evaluator.attachPoint("foot_R", 0.0)
        val last = evaluator.attachPoint("foot_R", frames)
        if (first == null || last == null) {
            return 0f
        }
        return (last[0] - first[0]).toFloat()
    }

    // A worm unit in layer pixels when his disc is [size] pixels (his full-body canvas is BODY_SIZE disc diameters).
    private fun wormUnitFor(size: Float): Double {
        return BODY_SIZE * size / 1000.0 * CANVAS_PER_WORM_UNIT
    }

    // [canvasDistance] canvas pixels of a full-body clip in layer pixels, at his size [size] (placed as the layer
    // places it).
    private fun distanceFor(canvasDistance: Float, size: Float): Float {
        val start = placedX(0f, 0f, size)
        val end = placedX(canvasDistance, 0f, size)
        return end - start
    }

    // How far ahead of his feet his beak closes on the worm (layer pixels, facing right), at his size [size].
    private fun aheadFor(size: Float): Float {
        return placedX(beakCanvasX, beakCanvasY, size) - 0f
    }

    // How far below his feet his beak closes on the worm (layer pixels; negative is above), at his size [size].
    private fun downFor(size: Float): Float {
        place(beakCanvasX, beakCanvasY, size)
        return point[1] - STAGE_FEET * size
    }

    // Where the canvas point ([x], [y]) of a full-body clip lands across the layer, from his feet, at his size [size].
    private fun placedX(x: Float, y: Float, size: Float): Float {
        place(x, y, size)
        return point[0] - STAGE_WIDTH * size / 2f
    }

    // Places the canvas point ([x], [y]) in the stage view of a Gallito of size [size], as the layer draws him
    // (DiscCrop's placeOnStage), into [point] (pixels from the view's top left corner).
    private fun place(x: Float, y: Float, size: Float) {
        val viewWidth = STAGE_WIDTH * size
        placeOnStage(placing, viewWidth.toInt(), 1000, false)
        point[0] = x
        point[1] = y
        placing.mapPoints(point)
    }

    // Slow at both ends (smoothstep), for 0 to 1.
    private fun smooth(progress: Float): Float {
        return progress * progress * (3f - 2f * progress)
    }
}
