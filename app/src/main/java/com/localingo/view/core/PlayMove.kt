package com.localingo.view.core

// PlayMove.kt
//
// What this file does: it is Gallito's plays with the screen's cards, one idle move of the
// stage. In a calm moment he plays one of three, in turn:
// - landing: he jumps up, flies to another stretch of his card's top edge and lands there with a "plop" (a big
// squash, the card pushed down, a puff of dust), stands a moment and flies back to his perch;
// - leaning: he flies over and drops behind his card, rises behind its top edge with his wings hanging over its front,
// then sinks and flies back;
// - digging: on his perch he scratches the edge like a rooster, then digs his head into it in a headstand, his feet
// kicking in the air, springs out and shakes the dust off.
// His parts under the card's edge are hidden by the card (its outline, extended down); his feet on the edge and his
// wings over it are drawn in front of it. He plays only where the room he needs is free of text (and of Today's
// bubble), and never touches a tap: the card is pushed down through its animation matrix, which fires nothing.
//
// How it fits: GallitoLayer registers it in StageGallito's idle moves; GallitoDirector says when it may start;
// StageGallito asks frame at every tick, and GallitoLayer draws the MoveFrame and drawExtras. The clips are the
// pipeline's (gallito3d/clips/play.py: gallito_play_*), and the frame numbers below are copied from there. The parts
// he may play on come in StageSpots.elements (his card's top edge first, then the screen's own, PlayElement).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import com.localingo.R
import com.localingo.model.app.rig.Box
import com.localingo.view.ui.RigDrawable
import com.localingo.view.ui.boundsInWindow
import com.localingo.view.ui.readTexts
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// The clips are written at 60 frames a second.
private const val FRAMES_PER_SECOND: Double = 60.0

// The least time between two plays (the director keeps 2 minutes between any two idle moves).
private const val PLAY_GAP_MS: Long = 5L * 60L * 1000L

// Frames of the clips (gallito3d/clips/play.py): the jump pushes the edge at 14 and leaves it at 16; the leaning
// wings are drawn in front from frame 37 of the rise and until frame 12 of the leave.
private const val JUMP_PUSH: Double = 14.0
private const val JUMP_TAKEOFF: Double = 16.0
private const val LEAN_FRONT_FROM: Double = 37.0
private const val LEAN_FRONT_UNTIL: Double = 12.0

// Frames of the dig: the three scratches kick dust back, the head goes under the edge, he springs out, and specks of
// dust fall off him as he shakes.
private val DIG_KICKS: DoubleArray = doubleArrayOf(36.0, 58.0, 80.0)
private const val DIG_MOUND: Double = 122.0
private const val DIG_HEAD_IN: Double = 126.0
private const val DIG_SPRING: Double = 234.0
private const val DIG_SPECKS: Double = 278.0

// Where a touch cuts the dig short: before the dive he simply stops; in the headstand he springs out at once.
private const val DIG_DIVE: Double = 94.0
private const val DIG_POP_OUT: Double = 220.0

// The plop's second, smaller landing after its bounce.
private const val PLOP_SECOND: Double = 30.0

// How long he stays: standing (one standing loop) and leaning (one leaning loop).
private const val STAND_FRAMES: Double = 240.0
private const val LEAN_FRAMES: Double = 360.0

// His measures in disc diameters (his size, StageSpots.sizePx), from the stage placement of the full-body files
// (DiscCrop): his height with his comb, half his width, the leaning line over his feet, how much of him shows over
// the edge while he leans and how far his wings hang under it, and how far his feet's middle is left of the feet point.
private const val HEIGHT: Float = 1.07f
private const val HALF_WIDTH: Float = 0.45f
private const val LEAN_LINE_ABOVE_FEET: Float = 0.448f
private const val LEAN_ABOVE_EDGE: Float = 0.62f
private const val LEAN_DRAPE: Float = 0.24f
private const val LEAN_WINGS_HALF: Float = 0.34f
private const val FEET_MIDDLE: Float = 0.027f

// The paths of his trips, in disc diameters: how high the jump lifts him, how high over the edge the fall starts, how
// deep he is hidden behind a card, how high the plop bounces, how far the place he plays is from his perch at least,
// and how high a flight's arc rises.
private const val JUMP_RISE: Float = 0.45f
private const val FALL_HEIGHT: Float = 0.45f
private const val HIDDEN_DEPTH: Float = 1.12f
private const val PLOP_BOUNCE: Float = 0.08f
private const val LEAST_DISTANCE: Float = 1.1f
private const val ARC_LIFT: Float = 0.35f

// The sky over a card is often just his height, so his comb may pass a little over its top in the air (this part of
// his size), and the room he stands in may reach that far too.
private const val OVER_SKY: Float = 0.22f

// Where along an edge he looks for room, as parts of its width, in this order.
private val SPOT_PLACES: FloatArray = floatArrayOf(0.72f, 0.28f, 0.5f, 0.85f, 0.15f)

// A hop where he stands goes this far out to one side and back, in disc diameters.
private const val HOP_OUT: Float = 0.6f

// How far the element is pushed down, in dp: by the plop (and its second landing), by the jump's push, by the dig.
private const val PLOP_PUSH_DP: Float = 5f
private const val PLOP_SECOND_PUSH_DP: Float = 2f
private const val JUMP_PUSH_DP: Float = 2.5f
private const val DIG_PUSH_DP: Float = 2f

// How far his feet sink into an edge he stands on, in dp (StageGallito's perch does the same).
private const val FEET_SINK_DP: Float = 2.5f

// The parts drawn in front of the element: his feet while he stands on its edge, his wings while they hang over it.
private val FEET: Set<String> = setOf("shin_L", "shin_R", "foot_L", "foot_R")
private val WINGS: Set<String> = setOf("wing_L", "wing_R")

// How long the readiness found is kept before the screen is read again (reading every text is not free).
private const val READY_KEPT_MS: Long = 1000L

/** The kinds of step a play is made of. */
private enum class StepKind {
    // A crouch and a jump into the air from an edge (or, RISE, from behind a card, hidden at first).
    JUMP,
    RISE,

    // Flying along an arc.
    FLY,

    // Falling onto an edge (or, DROP_BEHIND, past it and behind the card).
    FALL,
    DROP_BEHIND,

    // Landing with a squash and a bounce, then standing.
    PLOP,
    STAND,

    // Rising behind the edge into the lean, leaning, sinking out of it.
    LEAN_RISE,
    LEAN,
    LEAN_LEAVE,

    // The scratch, the headstand and the spring out.
    DIG,
}

// One step of a play: [kind], the clip [raw] from its frame [startFrame], how long the step lasts ([frames], 60 a
// second), his feet's middle at its start ([fromX], [fromY]) and its end ([toX], [toY]) in the layer's pixels, and
// whether the trip it belongs to goes to the right ([towardRight]: he is drawn mirrored in the air, since the flight
// faces left).
private class Step(
    val kind: StepKind,
    val raw: Int,
    val frames: Double,
    val fromX: Float,
    val fromY: Float,
    val toX: Float,
    val toY: Float,
    val towardRight: Boolean,
    val startFrame: Double = 0.0,
)

// The element he plays on, as it is on the screen: its view (pushed down when he lands), its top edge (its left,
// right and y, and its corner radius) in the layer's pixels, and its face color.
private class Surface(
    val view: View,
    val left: Float,
    val right: Float,
    val top: Float,
    val radius: Float,
    val color: Int,
)

// A play that fits now: its kind, the element and the place on its edge (the middle of his feet), and whether that
// place is his perch (the play happens where he stands, with no trip).
private class Choice(val play: Play, val surface: Surface, val x: Float, val atPerch: Boolean)

// A speck of dust or a crumb: where it starts (x, and y above the edge), how it flies (pixels a frame, and how fast
// it falls), its size, when it was made and how long it lasts (frames).
private class Speck(
    val crumb: Boolean,
    val x: Float,
    val y: Float,
    val speedX: Float,
    val speedY: Float,
    val gravity: Float,
    val radius: Float,
    val bornMs: Long,
    val lifeFrames: Double,
)

// The little mound where his head goes in: its middle, when it rose and when it went down (0 while it stays).
private class Mound(val x: Float, val bornMs: Long, var goneMs: Long)

/** Gallito's plays with the cards, on the stage's layer [layer]; [context] gives the clips and the colors. */
class PlayMove(private val context: Context, private val layer: View) : GallitoMove {

    override val name: String = "play"
    override val gapMs: Long = PLAY_GAP_MS
    override val oncePerDay: Boolean = false

    // A dp is this many pixels.
    private val dp: Float = context.resources.displayMetrics.density

    // The play that comes next (they take turns: landing, leaning, digging).
    private var nextPlay: Play = Play.STAND

    // The play that runs: its steps, the step that plays now and when it started, the first step of the trip home, and
    // the element it is on. Empty when no play runs.
    private val steps: MutableList<Step> = ArrayList()
    private var index: Int = 0
    private var stepStartMs: Long = 0L
    private var homeFrom: Int = 0
    private var surface: Surface? = null

    // His size and his perch (the middle of his feet) for the play that runs, and the highest his feet may go (so his
    // comb stays under the top of the sky).
    private var size: Float = 0f
    private var perchX: Float = 0f
    private var perchY: Float = 0f
    private var highestFeet: Float = 0f

    // The step's events already done (dust, mound, feather), counted from the step's start.
    private var eventsDone: Int = 0

    // True for the one frame the plop drops his feather.
    private var featherNow: Boolean = false

    // How far the element is pushed down now, in pixels.
    private var pushed: Float = 0f
    private val pushMatrix: Matrix = Matrix()

    // The dust, the crumbs and the mounds being drawn.
    private val specks: MutableList<Speck> = ArrayList()
    private val mounds: MutableList<Mound> = ArrayList()

    // The readiness last found, and when.
    private var readyChoice: Choice? = null
    private var readyAtMs: Long = -READY_KEPT_MS

    // The length of each clip, in frames, read once.
    private val lengths: MutableMap<Int, Double> = HashMap()

    // Drawing tools, made once.
    private val outline: Path = Path()
    private val moundPath: Path = Path()
    private val fill: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box: RectF = RectF()
    private val origin: IntArray = IntArray(2)

    init {
        stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = dp
        stroke.color = context.getColor(R.color.card_edge)
    }

    /** True when a play fits on the screen now (one of the three, with the room it needs). */
    override fun ready(stage: StageSpots): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - readyAtMs >= READY_KEPT_MS) {
            readyChoice = choose(stage)
            readyAtMs = now
        }
        return readyChoice != null
    }

    /** Starts the next play that fits at [now] on [stage] ([celebrate] is not used: a play is never a celebration). */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        clear()
        val choice = choose(stage)
        if (choice == null) {
            return
        }
        size = stage.sizePx
        perchX = stage.perchX - FEET_MIDDLE * size
        perchY = stage.perchY
        // His comb may pass a little over the sky's top, but never off the screen's top.
        highestFeet = max(stage.sky.top + (HEIGHT - OVER_SKY) * size, (HEIGHT + 0.05f) * size)
        surface = choice.surface
        // The next play takes its turn after this one.
        if (choice.play == Play.STAND) {
            nextPlay = Play.LEAN
        } else if (choice.play == Play.LEAN) {
            nextPlay = Play.DIG
        } else {
            nextPlay = Play.STAND
        }
        if (choice.play == Play.STAND) {
            planLanding(choice, stage)
        } else if (choice.play == Play.LEAN) {
            planLeaning(choice)
        } else {
            planDigging(choice)
        }
        index = 0
        stepStartMs = now
        eventsDone = 0
    }

    /** What to draw at [now]; null when he is back on his perch and the play is over. */
    override fun frame(now: Long): MoveFrame? {
        if (steps.isEmpty()) {
            return null
        }
        // The step that plays at [now] (the ones that are over are passed).
        var step = steps[index]
        var t = framesBetween(stepStartMs, now)
        while (t >= step.frames) {
            stepStartMs = stepStartMs + (step.frames * 1000.0 / FRAMES_PER_SECOND).toLong()
            index = index + 1
            eventsDone = 0
            if (index >= steps.size) {
                clear()
                return null
            }
            step = steps[index]
            t = framesBetween(stepStartMs, now)
        }
        val shown = surface
        if (shown == null) {
            clear()
            return null
        }
        // The step's events (dust, the mound, the feather) and the push of the element, then where his feet are.
        fireEvents(step, step.startFrame + t, now)
        val push = pushAt(step, step.startFrame + t)
        pushElement(shown, push)
        val feet = feetAt(step, t)
        // His parts under the element's top edge are cut out of its outline, carried down past the screen's bottom so
        // only its top corners are round.
        outline.reset()
        val top = shown.top + push
        outline.addRoundRect(shown.left, top, shown.right, layer.height + 4f * shown.radius + top, shown.radius,
            shown.radius, Path.Direction.CW)
        val feather = featherNow
        featherNow = false
        var drops = 0
        if (feather) {
            drops = 1
        }
        return MoveFrame(
            step.raw,
            clipFrame(step, t),
            feet.x + FEET_MIDDLE * size,
            feet.y + push,
            size,
            mirroredAt(step, t),
            0f,
            outline,
            frontAt(step, t),
            null,
            faceQuietAt(step),
            step.kind != StepKind.DIG,
            drops,
        )
    }

    /** Draws the dust, the crumbs and the mounds over him ([under] false); nothing under him. */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        val shown = surface
        if (under || shown == null) {
            return
        }
        val edge = shown.top + pushed
        val unit = size / 120f
        drawMounds(canvas, now, shown, edge, unit)
        drawSpecks(canvas, now, shown, edge)
    }

    /** He takes no touch: every tap goes to the screen under him. */
    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    /** A touch: he goes home now, the quickest way from where he is (the touch itself goes to the screen). */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        if (steps.isEmpty() || index >= homeFrom) {
            return
        }
        val step = steps[index]
        val t = framesBetween(stepStartMs, now)
        val feet = feetAt(step, t)
        val home = ArrayList<Step>()
        // How many steps from the current one stay (1: the current step ends first).
        var keep = 0
        if (step.kind == StepKind.DIG) {
            // On his perch: before the dive he simply stops; in the headstand he springs out at once.
            val at = step.startFrame + t
            if (at < DIG_DIVE) {
                clear()
                return
            }
            if (at < DIG_POP_OUT) {
                home.add(Step(StepKind.DIG, step.raw, length(step.raw) - DIG_POP_OUT, perchX, perchY, perchX, perchY,
                    step.towardRight, DIG_POP_OUT))
            } else {
                return
            }
        } else if (step.kind == StepKind.LEAN_RISE || step.kind == StepKind.LEAN) {
            // Leaning: he sinks behind the card first, then rises and flies home.
            val hidden = feet.y + (HIDDEN_DEPTH - LEAN_LINE_ABOVE_FEET) * size
            home.add(Step(StepKind.LEAN_LEAVE, R.raw.gallito_play_lean_leave, length(R.raw.gallito_play_lean_leave),
                feet.x, feet.y, feet.x, hidden, false))
            addRiseHome(home, feet.x, hidden)
        } else if (step.kind == StepKind.LEAN_LEAVE || step.kind == StepKind.DROP_BEHIND) {
            // Sinking or falling behind the card: that step ends first, then he rises from there and flies home.
            addRiseHome(home, step.toX, step.toY)
            keep = 1
        } else if (step.kind == StepKind.STAND || step.kind == StepKind.PLOP ||
            (step.kind == StepKind.JUMP && t < JUMP_TAKEOFF)) {
            // On the edge: he jumps and flies home.
            addTripHome(home, feet.x, feet.y, true)
        } else {
            // In the air: he flies home from where he is.
            addTripHome(home, feet.x, feet.y, false)
        }
        // The rest of the play is dropped; the way home starts now (or after the current step, when it stays).
        while (steps.size > index + keep) {
            steps.removeAt(steps.size - 1)
        }
        homeFrom = steps.size
        steps.addAll(home)
        if (keep == 0) {
            stepStartMs = now
            eventsDone = 0
        }
    }

    /** Ends the play at once with no way home (a screen change, the layer hidden, "Remove animations"). */
    override fun cancel() {
        clear()
    }

    // ---- Choosing a play ----

    // The next play that fits now, trying them in turn from [nextPlay]; null when none fits.
    private fun choose(stage: StageSpots): Choice? {
        if (stage.elements.isEmpty() || stage.sizePx <= 0f) {
            return null
        }
        val texts = readTexts(layer)
        var play = nextPlay
        for (tried in 0 until 3) {
            val choice = fitting(play, stage, texts)
            if (choice != null) {
                return choice
            }
            if (play == Play.STAND) {
                play = Play.LEAN
            } else if (play == Play.LEAN) {
                play = Play.DIG
            } else {
                play = Play.STAND
            }
        }
        return null
    }

    // Where [play] fits on the screen now (avoiding [texts] and Today's bubble), or null.
    private fun fitting(play: Play, stage: StageSpots, texts: List<Box>): Choice? {
        val d = stage.sizePx
        val perch = stage.perchX - FEET_MIDDLE * d
        for (position in stage.elements.indices) {
            val element = stage.elements[position]
            if (!element.plays.contains(play)) {
                continue
            }
            val shown = surfaceOf(element)
            if (shown == null) {
                continue
            }
            if (play == Play.DIG) {
                // He digs where he stands: on his own card's edge, at his perch (his room is his already).
                if (position == 0 && perch >= shown.left && perch <= shown.right) {
                    return Choice(play, shown, perch, true)
                }
                continue
            }
            for (part in SPOT_PLACES) {
                val x = shown.left + (shown.right - shown.left) * part
                if (spotFree(play, shown, x, d, perch, stage, texts)) {
                    return Choice(play, shown, x, false)
                }
            }
        }
        // No room for a trip (on the stage he is large): he plays where he stands, on his own card's edge.
        val card = surfaceOf(stage.elements[0])
        if (card != null && stage.elements[0].plays.contains(play) && perch >= card.left && perch <= card.right &&
            perchFree(play, card, d, perch, texts)) {
            return Choice(play, card, perch, true)
        }
        return null
    }

    // True when he can [play] where he stands ([perch] on the edge of [card]): landing (a hop) always can; leaning
    // needs the band of the card's face under him free of text, where his wings hang.
    private fun perchFree(play: Play, card: Surface, d: Float, perch: Float, texts: List<Box>): Boolean {
        if (play == Play.STAND) {
            // A hop fits anywhere: out to one side when there is room, else straight up.
            return true
        }
        val wings = LEAN_WINGS_HALF * d
        val band = Box((perch - wings).toDouble(), card.top.toDouble(), (perch + wings).toDouble(),
            (card.top + LEAN_DRAPE * d).toDouble())
        for (text in texts) {
            if (band.overlap(text) > 0.0) {
                return false
            }
        }
        return true
    }

    // Where a hop from [perch] goes out: to the side away from Today's bubble (else toward the middle of the screen)
    // when that side has room on the screen, else straight up (his perch's x).
    private fun hopOutX(perch: Float, stage: StageSpots): Float {
        var side = 1f
        val bubble = stage.bubble
        if (bubble != null) {
            if (bubble.centerX() > perch) {
                side = -1f
            }
        } else if (perch > layer.width / 2f) {
            side = -1f
        }
        val out = perch + side * HOP_OUT * size
        if (out - HALF_WIDTH * size >= 0f && out + HALF_WIDTH * size <= layer.width.toFloat()) {
            return out
        }
        return perch
    }

    // True when he can [play] at [x] on the edge of [shown]: within its straight part, far enough from his perch, and
    // the room he needs free of text and of Today's bubble and inside the screen.
    private fun spotFree(play: Play, shown: Surface, x: Float, d: Float, perch: Float, stage: StageSpots,
                         texts: List<Box>): Boolean {
        val half = HALF_WIDTH * d
        if (x - half < shown.left + shown.radius || x + half > shown.right - shown.radius) {
            return false
        }
        if (abs(x - perch) < LEAST_DISTANCE * d) {
            return false
        }
        val room = ArrayList<Box>()
        if (play == Play.STAND) {
            // Standing: his height above the edge (his comb may reach a little over the sky's top as he bounces).
            val top = shown.top - HEIGHT * d
            if (top < stage.sky.top - OVER_SKY * d || top < 0f) {
                return false
            }
            room.add(Box((x - half).toDouble(), top.toDouble(), (x + half).toDouble(), shown.top.toDouble()))
        } else {
            // Leaning: his head over the edge, and the band of the element's face his wings hang over.
            val top = shown.top - LEAN_ABOVE_EDGE * d
            if (top < stage.sky.top - OVER_SKY * d || top < 0f) {
                return false
            }
            room.add(Box((x - half).toDouble(), top.toDouble(), (x + half).toDouble(), shown.top.toDouble()))
            val wings = LEAN_WINGS_HALF * d
            room.add(Box((x - wings).toDouble(), shown.top.toDouble(), (x + wings).toDouble(),
                (shown.top + LEAN_DRAPE * d).toDouble()))
        }
        val bubble = stage.bubble
        for (needed in room) {
            for (text in texts) {
                if (needed.overlap(text) > 0.0) {
                    return false
                }
            }
            if (bubble != null) {
                val bubbleBox = Box(bubble.left.toDouble(), bubble.top.toDouble(), bubble.right.toDouble(),
                    bubble.bottom.toDouble())
                if (needed.overlap(bubbleBox) > 0.0) {
                    return false
                }
            }
        }
        return true
    }

    // The element [element] as it is on the screen now (layer pixels), or null when it is not shown.
    private fun surfaceOf(element: PlayElement): Surface? {
        if (!boundsInWindow(element.view, box)) {
            return null
        }
        layer.getLocationInWindow(origin)
        box.offset(-origin[0].toFloat(), -origin[1].toFloat())
        // The corner radius of its face (the outline of its background), 0 when it has none.
        val shape = Outline()
        val background = element.view.background
        if (background != null) {
            background.getOutline(shape)
        }
        val radius = max(0f, shape.radius)
        return Surface(element.view, box.left, box.right, box.top, radius, context.getColor(element.surface))
    }

    // ---- Planning a play ----

    // Landing: a trip to [choice]'s place, the plop, a moment standing, and a trip home. Where he stands, it is a hop:
    // up and out to one side, back over his perch, and the plop on it.
    private fun planLanding(choice: Choice, stage: StageSpots) {
        if (choice.atPerch) {
            val outX = hopOutX(perchX, stage)
            val outward = outX > perchX
            val upX = perchX + (outX - perchX) * 0.4f
            val upY = inSky(perchY - JUMP_RISE * size)
            val outY = inSky(perchY - (JUMP_RISE + 0.15f) * size)
            val overY = inSky(perchY - FALL_HEIGHT * size)
            steps.add(Step(StepKind.JUMP, R.raw.gallito_play_jump, length(R.raw.gallito_play_jump), perchX, perchY,
                upX, upY, outward))
            steps.add(Step(StepKind.FLY, R.raw.gallito_flight_flap, flightFrames(upX, outX), upX, upY, outX, outY,
                outward))
            steps.add(Step(StepKind.FLY, R.raw.gallito_flight_flap, flightFrames(outX, perchX), outX, outY, perchX,
                overY, !outward))
            steps.add(Step(StepKind.FALL, R.raw.gallito_play_fall, length(R.raw.gallito_play_fall), perchX, overY,
                perchX, perchY, !outward))
            steps.add(Step(StepKind.PLOP, R.raw.gallito_play_plop, length(R.raw.gallito_play_plop), perchX, perchY,
                perchX, perchY, false))
            // The hop is short: a touch lets it end where it is going (his perch).
            homeFrom = 0
            return
        }
        val spotY = choice.surface.top + FEET_SINK_DP * dp
        addTrip(steps, perchX, perchY, choice.x, spotY, true)
        steps.add(Step(StepKind.STAND, R.raw.gallito_play_stand, STAND_FRAMES, choice.x, spotY, choice.x, spotY,
            false))
        homeFrom = steps.size
        addTrip(steps, choice.x, spotY, perchX, perchY, true)
    }

    // Leaning: a trip over [choice]'s place, a drop behind the card, the lean, the sink, and a rise and trip home.
    // Where he stands, he hops up and drops behind his card right there, and comes back up onto his perch.
    private fun planLeaning(choice: Choice) {
        val top = choice.surface.top
        val leanY = top + LEAN_LINE_ABOVE_FEET * size
        val hidden = top + HIDDEN_DEPTH * size
        if (choice.atPerch) {
            val upY = inSky(perchY - 0.35f * size)
            steps.add(Step(StepKind.JUMP, R.raw.gallito_play_jump, length(R.raw.gallito_play_jump), perchX, perchY,
                perchX, upY, false))
            steps.add(Step(StepKind.DROP_BEHIND, R.raw.gallito_play_fall, length(R.raw.gallito_play_fall), perchX,
                upY, perchX, hidden, false))
            addLean(perchX, hidden, leanY)
            homeFrom = steps.size
            addRiseHome(steps, perchX, hidden)
            return
        }
        val towardRight = choice.x > perchX
        val upX = perchX + sideways(towardRight)
        val upY = inSky(perchY - JUMP_RISE * size)
        val overX = choice.x
        val overY = inSky(top - FALL_HEIGHT * size)
        steps.add(Step(StepKind.JUMP, R.raw.gallito_play_jump, length(R.raw.gallito_play_jump), perchX, perchY, upX,
            upY, towardRight))
        steps.add(Step(StepKind.FLY, R.raw.gallito_flight_flap, flightFrames(upX, overX), upX, upY, overX, overY,
            towardRight))
        steps.add(Step(StepKind.DROP_BEHIND, R.raw.gallito_play_fall, length(R.raw.gallito_play_fall), overX, overY,
            overX, hidden, towardRight))
        addLean(overX, hidden, leanY)
        homeFrom = steps.size
        addRiseHome(steps, overX, hidden)
    }

    // Adds the lean at [x]: he rises from [hidden] behind the card to the lean ([leanY]), leans, and sinks back.
    private fun addLean(x: Float, hidden: Float, leanY: Float) {
        steps.add(Step(StepKind.LEAN_RISE, R.raw.gallito_play_lean_rise, length(R.raw.gallito_play_lean_rise), x,
            hidden, x, leanY, false))
        steps.add(Step(StepKind.LEAN, R.raw.gallito_play_lean_loop, LEAN_FRAMES, x, leanY, x, leanY, false))
        steps.add(Step(StepKind.LEAN_LEAVE, R.raw.gallito_play_lean_leave, length(R.raw.gallito_play_lean_leave), x,
            leanY, x, hidden, false))
    }

    // Digging: on his perch. He turns toward the middle of his card, so his head goes into the card and not past its
    // end: on its left half he digs turning right (the right-turning clip).
    private fun planDigging(choice: Choice) {
        var raw = R.raw.gallito_play_dig
        var turnsRight = false
        if (perchX < (choice.surface.left + choice.surface.right) / 2f) {
            raw = R.raw.gallito_play_dig_right
            turnsRight = true
        }
        steps.add(Step(StepKind.DIG, raw, length(raw), perchX, perchY, perchX, perchY, turnsRight))
        homeFrom = steps.size
    }

    // Adds to [into] a trip from an edge at ([fromX], [fromY]) to an edge at ([toX], [toY]): a jump (when
    // [fromEdge]; else he is in the air already), a flight, a fall and the plop.
    private fun addTrip(
        into: MutableList<Step>,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        fromEdge: Boolean,
    ) {
        val towardRight = toX > fromX
        var flyFromX = fromX
        var flyFromY = fromY
        if (fromEdge) {
            flyFromX = fromX + sideways(towardRight)
            flyFromY = inSky(fromY - JUMP_RISE * size)
            into.add(Step(StepKind.JUMP, R.raw.gallito_play_jump, length(R.raw.gallito_play_jump), fromX, fromY,
                flyFromX, flyFromY, towardRight))
        }
        val overX = toX - sideways(towardRight) * 0.4f
        val overY = inSky(toY - FALL_HEIGHT * size)
        into.add(Step(StepKind.FLY, R.raw.gallito_flight_flap, flightFrames(flyFromX, overX), flyFromX, flyFromY, overX,
            overY, towardRight))
        into.add(Step(StepKind.FALL, R.raw.gallito_play_fall, length(R.raw.gallito_play_fall), overX, overY, toX, toY,
            towardRight))
        into.add(Step(StepKind.PLOP, R.raw.gallito_play_plop, length(R.raw.gallito_play_plop), toX, toY, toX, toY,
            false))
    }

    // Adds to [into] the way home from behind a card at ([x], [hiddenY]): he springs up from behind it and flies home.
    private fun addRiseHome(into: MutableList<Step>, x: Float, hiddenY: Float) {
        val towardRight = perchX > x
        val upX = x + sideways(towardRight)
        var edge = perchY
        val shown = surface
        if (shown != null) {
            edge = shown.top
        }
        val upY = inSky(edge - JUMP_RISE * size)
        if (abs(x - perchX) < 0.1f * size) {
            // Behind his own perch: he springs straight up and drops back onto it.
            into.add(Step(StepKind.RISE, R.raw.gallito_play_jump, length(R.raw.gallito_play_jump), x, hiddenY, x, upY,
                false))
            into.add(Step(StepKind.FALL, R.raw.gallito_play_fall, length(R.raw.gallito_play_fall), x, upY, perchX,
                perchY, false))
            into.add(Step(StepKind.PLOP, R.raw.gallito_play_plop, length(R.raw.gallito_play_plop), perchX, perchY,
                perchX, perchY, false))
            return
        }
        into.add(Step(StepKind.RISE, R.raw.gallito_play_jump, length(R.raw.gallito_play_jump), x, hiddenY, upX, upY,
            towardRight))
        addTrip(into, upX, upY, perchX, perchY, false)
    }

    // Adds to [into] the way home from ([x], [y]): from the edge (a jump first, when [onEdge]) or from the air.
    private fun addTripHome(into: MutableList<Step>, x: Float, y: Float, onEdge: Boolean) {
        addTrip(into, x, y, perchX, perchY, onEdge)
    }

    // [y] (where his feet go in the air), moved down when his comb would rise above the top of the sky.
    private fun inSky(y: Float): Float {
        return max(y, highestFeet)
    }

    // How far sideways a jump carries him toward where he goes ([towardRight]).
    private fun sideways(towardRight: Boolean): Float {
        if (towardRight) {
            return 0.25f * size
        }
        return -0.25f * size
    }

    // How many frames a flight from [fromX] to [toX] takes: half a second at least, longer the farther he goes.
    private fun flightFrames(fromX: Float, toX: Float): Double {
        val across = abs(toX - fromX) / size
        return min(70.0, 28.0 + 20.0 * across)
    }

    // ---- One frame of a step ----

    // His feet's middle at [t] frames into [step] (before the element's push).
    private fun feetAt(step: Step, t: Double): PointF {
        val progress = (t / step.frames).toFloat().coerceIn(0f, 1f)
        if (step.kind == StepKind.JUMP || step.kind == StepKind.RISE) {
            // He stays put until he leaves the edge, then rises toward the flight's start.
            if (t < JUMP_TAKEOFF) {
                return PointF(step.fromX, step.fromY)
            }
            val rising = ((t - JUMP_TAKEOFF) / (step.frames - JUMP_TAKEOFF)).toFloat().coerceIn(0f, 1f)
            return PointF(between(step.fromX, step.toX, rising), between(step.fromY, step.toY, easeOut(rising)))
        }
        if (step.kind == StepKind.FLY) {
            // A soft arc whose middle rises over the higher end (never so high that his comb leaves the sky).
            val eased = easeInOut(progress)
            val bendX = (step.fromX + step.toX) / 2f
            val bendY = inSky(min(step.fromY, step.toY) - ARC_LIFT * size)
            val a = (1f - eased) * (1f - eased)
            val b = 2f * (1f - eased) * eased
            val c = eased * eased
            return PointF(a * step.fromX + b * bendX + c * step.toX, a * step.fromY + b * bendY + c * step.toY)
        }
        if (step.kind == StepKind.FALL || step.kind == StepKind.DROP_BEHIND) {
            // He falls faster and faster.
            return PointF(between(step.fromX, step.toX, progress), between(step.fromY, step.toY, easeIn(progress)))
        }
        if (step.kind == StepKind.PLOP) {
            // One bounce: up after the first squash, down again for the second landing.
            val bounce = PLOP_BOUNCE * size
            var lift = 0f
            if (t >= 6.0 && t < 18.0) {
                lift = bounce * easeOut(((t - 6.0) / 12.0).toFloat())
            } else if (t >= 18.0 && t < PLOP_SECOND) {
                lift = bounce * (1f - easeIn(((t - 18.0) / 12.0).toFloat()))
            }
            return PointF(step.toX, step.toY - lift)
        }
        if (step.kind == StepKind.LEAN_RISE) {
            // He rises from behind the card, overshoots a little and settles.
            val y: Float
            if (t < 30.0) {
                y = between(step.fromY, step.toY - 0.02f * size, easeOut((t / 30.0).toFloat()))
            } else if (t < 42.0) {
                y = between(step.toY - 0.02f * size, step.toY, easeInOut(((t - 30.0) / 12.0).toFloat()))
            } else {
                y = step.toY
            }
            return PointF(step.fromX, y)
        }
        if (step.kind == StepKind.LEAN_LEAVE) {
            // His wings come up first, then he sinks behind the card.
            if (t < 8.0) {
                return PointF(step.fromX, step.fromY)
            }
            val sinking = ((t - 8.0) / 32.0).toFloat().coerceIn(0f, 1f)
            return PointF(step.fromX, between(step.fromY, step.toY, easeIn(sinking)))
        }
        return PointF(step.fromX, step.fromY)
    }

    // The clip's frame at [t] frames into [step]: again and again for a loop, else held on its last frame.
    private fun clipFrame(step: Step, t: Double): Double {
        val clipLength = length(step.raw)
        val at = step.startFrame + t
        if (step.kind == StepKind.FLY || step.kind == StepKind.STAND || step.kind == StepKind.LEAN) {
            return at % clipLength
        }
        return min(at, clipLength - 0.001)
    }

    // True when he is drawn facing right: in the air on a trip to the right (the flight's clips face left).
    private fun mirroredAt(step: Step, t: Double): Boolean {
        if (!step.towardRight) {
            return false
        }
        if (step.kind == StepKind.FLY || step.kind == StepKind.FALL || step.kind == StepKind.DROP_BEHIND) {
            return true
        }
        if (step.kind == StepKind.JUMP || step.kind == StepKind.RISE) {
            return t >= JUMP_TAKEOFF
        }
        return false
    }

    // The parts drawn over the element at [t] frames into [step]: his feet on its edge, his wings over it.
    private fun frontAt(step: Step, t: Double): Set<String> {
        if (step.kind == StepKind.LEAN_RISE) {
            if (t >= LEAN_FRONT_FROM) {
                return WINGS
            }
            return emptySet()
        }
        if (step.kind == StepKind.LEAN) {
            return WINGS
        }
        if (step.kind == StepKind.LEAN_LEAVE) {
            if (t < LEAN_FRONT_UNTIL) {
                return WINGS
            }
            return emptySet()
        }
        if (step.kind == StepKind.RISE || step.kind == StepKind.DROP_BEHIND) {
            // Behind the card his feet are hidden with the rest of him.
            return emptySet()
        }
        return FEET
    }

    // True while the face player stays quiet: the clip moves his eyes itself (wide eyes as he falls and lands) or his
    // face is under the edge (the dig).
    private fun faceQuietAt(step: Step): Boolean {
        return step.kind == StepKind.FALL || step.kind == StepKind.DROP_BEHIND || step.kind == StepKind.PLOP ||
            step.kind == StepKind.DIG
    }

    // ---- The element's push and the effects ----

    // How far the element is pushed down at clip frame [at] of [step], in pixels.
    private fun pushAt(step: Step, at: Double): Float {
        if (step.kind == StepKind.PLOP) {
            return (dip(at, PLOP_PUSH_DP) + dip(at - PLOP_SECOND, PLOP_SECOND_PUSH_DP)) * dp
        }
        if (step.kind == StepKind.JUMP) {
            return dip(at - JUMP_PUSH, JUMP_PUSH_DP) * dp
        }
        if (step.kind == StepKind.DIG) {
            return dip(at - DIG_HEAD_IN, DIG_PUSH_DP) * dp
        }
        return 0f
    }

    // A press that springs back, [frames] after it starts: down by [amountDp] over 3 frames, then back up with one
    // small overshoot that fades.
    private fun dip(frames: Double, amountDp: Float): Float {
        if (frames < 0.0) {
            return 0f
        }
        if (frames < 3.0) {
            return amountDp * (frames / 3.0).toFloat()
        }
        val after = frames - 3.0
        return amountDp * (exp(-after / 7.0) * cos(after / 20.0 * 2.0 * Math.PI)).toFloat()
    }

    // Pushes [shown]'s view down by [amount] pixels through its animation matrix (its own moves and a key's press keep
    // working); 0 gives it back as it was.
    private fun pushElement(shown: Surface, amount: Float) {
        if (amount == pushed) {
            return
        }
        pushed = amount
        if (abs(amount) < 0.05f) {
            pushed = 0f
            shown.view.setAnimationMatrix(null)
            return
        }
        pushMatrix.setTranslate(0f, amount)
        shown.view.setAnimationMatrix(pushMatrix)
    }

    // Starts the effects of [step] whose frame has come (clip frame [at]), each once.
    private fun fireEvents(step: Step, at: Double, now: Long) {
        val events = eventsOf(step)
        while (eventsDone < events.size && at >= events[eventsDone]) {
            happen(step, eventsDone, now)
            eventsDone = eventsDone + 1
        }
    }

    // The clip frames of [step]'s effects, in order.
    private fun eventsOf(step: Step): DoubleArray {
        if (step.kind == StepKind.PLOP) {
            return doubleArrayOf(0.0, PLOP_SECOND)
        }
        if (step.kind == StepKind.JUMP) {
            return doubleArrayOf(JUMP_TAKEOFF)
        }
        if (step.kind == StepKind.DIG) {
            return doubleArrayOf(DIG_KICKS[0], DIG_KICKS[1], DIG_KICKS[2], DIG_MOUND, DIG_HEAD_IN, DIG_SPRING,
                DIG_SPECKS)
        }
        return DoubleArray(0)
    }

    // The effect number [which] of [step] happens at [now].
    private fun happen(step: Step, which: Int, now: Long) {
        val unit = size / 120f
        val x = step.toX
        if (step.kind == StepKind.PLOP) {
            if (which == 0) {
                // The first landing: a big puff of dust and his feather.
                dust(x, 1.5f, unit, now)
                featherNow = true
            } else {
                dust(x, 0.6f, unit, now)
            }
            return
        }
        if (step.kind == StepKind.JUMP) {
            dust(x, 0.8f, unit, now)
            return
        }
        // The dig: his head goes in a little to the side he turns to, and the scratches kick dust the other way.
        var facing = 1f
        if (step.towardRight) {
            facing = -1f
        }
        val head = x - facing * 0.05f * size
        if (which <= 2) {
            kick(x, facing, unit, now)
        } else if (which == 3) {
            mounds.add(Mound(head, now, 0L))
        } else if (which == 4) {
            dust(head, 1f, unit, now)
        } else if (which == 5) {
            crumbs(head, unit, now)
            for (mound in mounds) {
                if (mound.goneMs == 0L) {
                    mound.goneMs = now
                }
            }
        } else {
            for (number in 0 until 4) {
                specks.add(Speck(false, head - 14f * unit + 9f * unit * number, -76f * unit + 6f * unit * (number % 2),
                    (number - 1.5f) * 0.35f * unit, -0.4f * unit, 0.06f * unit, 1.6f * unit,
                    now + 66L * number, 34.0))
            }
        }
    }

    // A puff of dust at [x] on the edge, [strength] times the usual, its pieces measured in [unit].
    private fun dust(x: Float, strength: Float, unit: Float, now: Long) {
        for (number in 0 until 6) {
            var side = 1f
            if (number < 3) {
                side = -1f
            }
            val spread = (number % 3) / 3f
            specks.add(Speck(false, x + side * (13f + 5f * spread) * unit, -1f * unit,
                side * (0.45f + 0.8f * spread) * strength * unit, -(0.2f + 0.3f * (1f - spread)) * strength * unit, 0f,
                (2f + 1.5f * (1f - spread)) * sqrt(strength) * unit, now, 30.0))
        }
    }

    // Dust kicked back by a scratch at [x], away from where he faces ([facing]: 1 the screen's left, so the dust flies
    // right; -1 its right).
    private fun kick(x: Float, facing: Float, unit: Float, now: Long) {
        for (number in 0 until 4) {
            specks.add(Speck(false, x + facing * 6f * unit, 0f, facing * (1.0f + 0.5f * number) * unit,
                -(0.8f - 0.15f * number) * unit, 0.05f * unit, (2f + number % 2) * unit, now, 26.0))
        }
    }

    // Crumbs of the element flying out where his head comes out at [x].
    private fun crumbs(x: Float, unit: Float, now: Long) {
        for (number in 0 until 5) {
            var side = 1f
            if (number % 2 == 0) {
                side = -1f
            }
            specks.add(Speck(true, x + side * 4f * unit, -2f * unit, side * (0.6f + 0.35f * number) * unit,
                -(2.0f + 0.3f * (number % 3)) * unit, 0.13f * unit, (2.6f + number % 2) * unit, now, 40.0))
        }
    }

    // Draws the mounds on the edge [edge] of [shown], in its own color, rising, wobbling while his head is in, and
    // going down when he comes out.
    private fun drawMounds(canvas: Canvas, now: Long, shown: Surface, edge: Float, unit: Float) {
        val iterator = mounds.iterator()
        while (iterator.hasNext()) {
            val mound = iterator.next()
            val age = framesBetween(mound.bornMs, now)
            var scale = min(1.0, age / 8.0).toFloat()
            if (mound.goneMs != 0L) {
                val out = framesBetween(mound.goneMs, now) / 10.0
                if (out >= 1.0) {
                    iterator.remove()
                    continue
                }
                scale = scale * (1f - out.toFloat())
            }
            var wobble = 1f
            if (mound.goneMs == 0L) {
                wobble = 1f + 0.05f * sin(age / 3.2).toFloat()
            }
            val half = 25f * unit * wobble
            val height = 9f * unit * scale
            moundPath.reset()
            moundPath.moveTo(mound.x - half, edge)
            moundPath.cubicTo(mound.x - 0.62f * half, edge - 0.15f * height, mound.x - 0.5f * half, edge - height,
                mound.x, edge - height)
            moundPath.cubicTo(mound.x + 0.5f * half, edge - height, mound.x + 0.62f * half, edge - 0.15f * height,
                mound.x + half, edge)
            moundPath.close()
            fill.color = shown.color
            canvas.drawPath(moundPath, fill)
            canvas.drawPath(moundPath, stroke)
        }
    }

    // Draws the dust and the crumbs: each flies, falls, grows (dust) and fades over its life.
    private fun drawSpecks(canvas: Canvas, now: Long, shown: Surface, edge: Float) {
        val dustColor = context.getColor(R.color.gallito_dust)
        val iterator = specks.iterator()
        while (iterator.hasNext()) {
            val speck = iterator.next()
            val age = framesBetween(speck.bornMs, now)
            if (age > speck.lifeFrames) {
                iterator.remove()
                continue
            }
            if (age < 0.0) {
                continue
            }
            val ageFloat = age.toFloat()
            val x = speck.x + speck.speedX * ageFloat
            val y = edge + speck.y + speck.speedY * ageFloat + 0.5f * speck.gravity * ageFloat * ageFloat
            val fade = 1f - ageFloat / speck.lifeFrames.toFloat()
            if (speck.crumb) {
                fill.color = shown.color
                fill.alpha = (255f * fade).toInt()
                canvas.drawRoundRect(x - speck.radius, y - speck.radius, x + speck.radius, y + speck.radius,
                    0.35f * speck.radius, 0.35f * speck.radius, fill)
                fill.alpha = 255
            } else {
                fill.color = dustColor
                fill.alpha = (fill.alpha * fade).toInt()
                val grown = speck.radius * (1f + ageFloat / speck.lifeFrames.toFloat())
                canvas.drawCircle(x, y, grown, fill)
            }
        }
    }

    // ---- Small tools ----

    // Ends the play: the element is given back as it was and the effects go.
    private fun clear() {
        val shown = surface
        if (shown != null && pushed != 0f) {
            shown.view.setAnimationMatrix(null)
        }
        pushed = 0f
        steps.clear()
        index = 0
        homeFrom = 0
        eventsDone = 0
        featherNow = false
        specks.clear()
        mounds.clear()
        surface = null
        readyAtMs = -READY_KEPT_MS
    }

    // The length of the clip [raw] in frames (read once).
    private fun length(raw: Int): Double {
        val known = lengths[raw]
        if (known != null) {
            return known
        }
        val frames = RigDrawable.fileOnStage(context, raw).frames
        lengths[raw] = frames
        return frames
    }

    // The frames (60 a second) from [fromMs] to [toMs].
    private fun framesBetween(fromMs: Long, toMs: Long): Double {
        return (toMs - fromMs) * FRAMES_PER_SECOND / 1000.0
    }

    // The value [part] of the way from [start] to [end].
    private fun between(start: Float, end: Float, part: Float): Float {
        return start + (end - start) * part
    }

    // Easings from 0..1 to 0..1: slow at the end, slow at the start, slow at both ends.
    private fun easeOut(part: Float): Float {
        val left = 1f - part.coerceIn(0f, 1f)
        return 1f - left * left * left
    }

    private fun easeIn(part: Float): Float {
        val done = part.coerceIn(0f, 1f)
        return done * done * done
    }

    private fun easeInOut(part: Float): Float {
        return (0.5 - 0.5 * cos(Math.PI * part.coerceIn(0f, 1f))).toFloat()
    }
}
