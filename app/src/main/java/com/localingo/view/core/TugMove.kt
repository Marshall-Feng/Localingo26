package com.localingo.view.core

// TugMove.kt
//
// What this file does: it is "tug a card", an idle move of the living stage. Gallito hops to a spot on his card's top edge from where his dive keeps him on the screen, turns to the
// card's top corner nearer to him, dives to it like a chicken pecking, takes its edge in his beak, pulls it up with
// two little tugs and lets go; the corner springs back with one wobble and he rocks back, surprised, then hops home.
// Only the corner lifts: it follows his beak, at most 12 dp, through the card's animation matrix
// (PartNudge), so the card stays where it is for touches and keeps every word readable. Nothing is ever tapped. A
// touch puts the corner back at once (the touch still reaches the card) and the rest of his move plays three times
// faster. The tug itself takes 1.5 seconds, plus a 0.43 s hop each way.
//
// How it fits: GallitoLayer registers it with one line in its StageGallito's moves; the director (core
// GallitoDirector) starts it when the app is calm. The card is the first play element of the stage (StageFrame's card,
// StageSpots.elements). The clips are gallito3d/clips/playful.py's tug (it faces left; drawn mirrored for a corner on
// his right) and clips/stage.py's hop; their frame numbers are copied here, and his beak's place is read from the
// tug's beak attach point.

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.view.View
import com.localingo.R
import com.localingo.model.app.rig.RigComp
import com.localingo.model.app.rig.RigEvaluator
import com.localingo.view.ui.BODY_SIZE
import com.localingo.view.ui.RigDrawable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// The tug's frames (gallito3d/clips/playful.py): his beak takes the card's edge at GRAB_FRAME and lets go at
// RELEASE_FRAME. The hop's frames (clips/stage.py): in the air from HOP_TAKEOFF to HOP_LANDING.
private const val GRAB_FRAME: Int = 30
private const val RELEASE_FRAME: Int = 56
private const val HOP_TAKEOFF: Double = 6.0
private const val HOP_LANDING: Double = 20.0

// How far behind his feet he reaches as he dives (the nightcap's crown, frame 52 of the tug), in canvas pixels of his
// full-body clip, and the margin he keeps from the screen's edge, in dp: he stands so that all of him stays on the
// screen (found on the emulator: closer, his comb and cap left the screen).
private const val DIVE_REACH_CANVAS: Float = 580f
private const val SCREEN_MARGIN_DP: Float = 8f

// How far the corner sits under the tip of his beak while he holds it, in canvas pixels.
private const val HOLD_BELOW_CANVAS: Float = 12f

// The most the corner moves, in dp (the moving-parts contract: a card he plays with moves only a little).
private const val MOST_LIFT_DP: Float = 12f

// The farthest he hops to his spot, in his disc diameters; farther, he does not tug.
private const val FARTHEST_HOP: Float = 1.2f

// How high the hop rises, in disc diameters.
private const val HOP_HEIGHT: Float = 0.12f

// The corner's spring back: how fast its wobble fades and how long one wobble takes (seconds), and when it is over.
private const val SPRING_FADE_S: Double = 0.09
private const val SPRING_PERIOD_S: Double = 0.22
private const val SPRING_MS: Long = 360L

// How much faster the rest of the tug plays after a touch.
private const val HURRY: Double = 3.0

/** The parts of the tug, in order. */
private enum class TugBeat {
    /** The hop to his spot (stage_hop). */
    HOP_THERE,

    /** The dive, the tugs and the rock back (playful_tug). */
    TUG,

    /** The hop home (stage_hop). */
    HOP_HOME,
}

/** Tug a card. [context] gives the clips. */
class TugMove(private val context: Context) : GallitoMove {

    override val name: String = "tug"

    // The director's own rules are enough: no extra gap of its own.
    override val gapMs: Long = 0L

    override val oncePerDay: Boolean = false

    private val density: Float = context.resources.displayMetrics.density
    private val points: StagePoint = StagePoint()
    private val point: FloatArray = FloatArray(2)
    private val bend: Matrix = Matrix()
    private val from: FloatArray = FloatArray(8)
    private val to: FloatArray = FloatArray(8)

    // Where his beak is in the tug clip from GRAB_FRAME - 2 to RELEASE_FRAME, in canvas pixels (read once).
    private var measured: Boolean = false
    private val beakX: FloatArray = FloatArray(RELEASE_FRAME - GRAB_FRAME + 3)
    private val beakY: FloatArray = FloatArray(RELEASE_FRAME - GRAB_FRAME + 3)

    // The move: whether it runs, the beat and when it began, after a touch when the hurry began and the tug's frame then
    // (0: no touch), his perch, his spot, his size, which corner (1: the right one, his clip mirrored; -1: the left).
    private var running: Boolean = false
    private var beat: TugBeat = TugBeat.HOP_THERE
    private var beatStart: Long = 0L
    private var hurriedAt: Long = 0L
    private var hurriedFrom: Double = 0.0
    private var perchX: Float = 0f
    private var perchY: Float = 0f
    private var standX: Float = 0f
    private var sizePx: Float = 0f
    private var corner: Int = -1

    // True once a touch ended the tug early: he goes home after the beat he is in.
    private var leaving: Boolean = false

    // The card: its view, its edges on the layer, the point of its top edge his beak takes (layer pixels), how much of
    // the corner's move that point gets, where the corner is now (view pixels from its place), and when it let go.
    private var card: View? = null
    private var cardLeft: Float = 0f
    private var cardRight: Float = 0f
    private var cardTop: Float = 0f
    private var heldX: Float = 0f
    private var share: Float = 1f
    private var cornerX: Float = 0f
    private var cornerY: Float = 0f
    private var bent: Boolean = false
    private var letGoAt: Long = 0L
    private var letGoX: Float = 0f
    private var letGoY: Float = 0f

    override fun ready(stage: StageSpots): Boolean {
        if (stage.sizePx <= 0f || stage.elements.isEmpty()) {
            return false
        }
        val view = stage.elements[0].view
        if (view.width <= 0 || view.height <= 0) {
            return false
        }
        val side = cornerSide(stage)
        val spot = spotFor(stage, side)
        // A spot within a short hop, and on his card.
        if (abs(spot - stage.perchX) > FARTHEST_HOP * stage.sizePx) {
            return false
        }
        return spot > stage.cardTop.left && spot < stage.cardTop.right
    }

    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        measure()
        perchX = stage.perchX
        perchY = stage.perchY
        sizePx = stage.sizePx
        corner = cornerSide(stage)
        standX = spotFor(stage, corner)
        card = stage.elements[0].view
        cardLeft = stage.cardTop.left
        cardRight = stage.cardTop.right
        cardTop = stage.cardTop.top
        // The point his beak takes: where his beak is at the grab, on the card's top edge; the corner moves so that this
        // point follows his beak.
        points.toLayer(beakX[2], beakY[2], standX, perchY, sizePx, corner > 0, point)
        heldX = point[0]
        var fromCorner = heldX - cardLeft
        if (corner > 0) {
            fromCorner = cardRight - heldX
        }
        share = max(0.2f, 1f - fromCorner / (cardRight - cardLeft))
        cornerX = 0f
        cornerY = 0f
        bent = false
        letGoAt = 0L
        hurriedAt = 0L
        leaving = false
        running = true
        if (abs(standX - perchX) < 2f) {
            begin(TugBeat.TUG, now)
        } else {
            begin(TugBeat.HOP_THERE, now)
        }
    }

    override fun frame(now: Long): MoveFrame? {
        if (!running) {
            return null
        }
        // The beats that are over give way to the next.
        var file = clipFile(beat)
        var guard = 0
        while (beatFrame(now, file) >= file.frames && guard < 4) {
            val end = beatEnd(file)
            if (beat == TugBeat.HOP_THERE && !leaving) {
                begin(TugBeat.TUG, end)
            } else if (beat != TugBeat.HOP_HOME && abs(standX - perchX) >= 2f) {
                begin(TugBeat.HOP_HOME, end)
            } else {
                finish()
                return null
            }
            file = clipFile(beat)
            guard = guard + 1
        }
        val at = min(beatFrame(now, file), file.frames - 0.001)
        var feetX = standX
        var feetY = perchY
        var raw = R.raw.gallito_playful_tug
        var mirrored = corner > 0
        if (beat != TugBeat.TUG) {
            // The hop: he crosses while in the air, on a low arc.
            raw = R.raw.gallito_stage_hop
            mirrored = false
            val air = max(0.0, min(1.0, (at - HOP_TAKEOFF) / (HOP_LANDING - HOP_TAKEOFF))).toFloat()
            val eased = air * air * (3f - 2f * air)
            var fromX = perchX
            var toX = standX
            if (beat == TugBeat.HOP_HOME) {
                fromX = standX
                toX = perchX
            }
            feetX = fromX + (toX - fromX) * eased
            feetY = perchY - HOP_HEIGHT * sizePx * 4f * air * (1f - air)
        } else {
            followBeak(now, at)
        }
        springBack(now)
        return MoveFrame(
            raw = raw,
            frame = at,
            feetX = feetX,
            feetY = feetY,
            sizePx = sizePx,
            mirrored = mirrored,
            faceQuiet = true,
            bubbleAway = true,
        )
    }

    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        // The card itself is what moves: nothing else is drawn.
    }

    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        if (!running || leaving) {
            return
        }
        // The corner goes back at once (the touch reaches the card where it always is), the beat he is in plays faster,
        // and then he goes home.
        leaving = true
        putBack()
        letGoAt = 0L
        hurriedFrom = beatFrame(now, clipFile(beat))
        hurriedAt = now
    }

    override fun cancel() {
        finish()
    }

    // While his beak holds the edge (from GRAB_FRAME to RELEASE_FRAME of the tug, [at]), the corner follows it; at the
    // release it springs back from where it is.
    private fun followBeak(now: Long, at: Double) {
        if (leaving || letGoAt != 0L) {
            return
        }
        val frame = at.toInt()
        if (frame >= RELEASE_FRAME) {
            if (bent) {
                letGoAt = now
                letGoX = cornerX
                letGoY = cornerY
            }
            return
        }
        if (frame < GRAB_FRAME - 2) {
            return
        }
        val index = frame - (GRAB_FRAME - 2)
        points.toLayer(beakX[index], beakY[index], standX, perchY, sizePx, corner > 0, point)
        val hold = HOLD_BELOW_CANVAS * BODY_SIZE * sizePx / 1000f
        var moveX = (point[0] - heldX) / share
        var moveY = min(0f, point[1] + hold - cardTop) / share
        // Taken in over the two frames before the grab, then held.
        if (frame < GRAB_FRAME) {
            val take = (at - (GRAB_FRAME - 2)).toFloat() / 2f
            moveX = moveX * take
            moveY = moveY * take
        }
        // At most MOST_LIFT_DP.
        val length = sqrt(moveX * moveX + moveY * moveY)
        val most = MOST_LIFT_DP * density
        if (length > most) {
            moveX = moveX * most / length
            moveY = moveY * most / length
        }
        bendCard(moveX, moveY)
    }

    // After the release, the corner wobbles back once and the card is put back as it was.
    private fun springBack(now: Long) {
        if (letGoAt == 0L) {
            return
        }
        val since = now - letGoAt
        if (since >= SPRING_MS) {
            putBack()
            letGoAt = 0L
            return
        }
        val seconds = since / 1000.0
        val wobble = (exp(-seconds / SPRING_FADE_S) * cos(2.0 * Math.PI * seconds / SPRING_PERIOD_S)).toFloat()
        bendCard(letGoX * wobble, letGoY * wobble)
    }

    // Moves the card's corner by ([moveX], [moveY]) view pixels, the other three corners staying where they are.
    private fun bendCard(moveX: Float, moveY: Float) {
        val view = card
        if (view == null) {
            return
        }
        val width = view.width.toFloat()
        val height = view.height.toFloat()
        from[0] = 0f
        from[1] = 0f
        from[2] = width
        from[3] = 0f
        from[4] = width
        from[5] = height
        from[6] = 0f
        from[7] = height
        for (index in from.indices) {
            to[index] = from[index]
        }
        if (corner > 0) {
            to[2] = width + moveX
            to[3] = moveY
        } else {
            to[0] = moveX
            to[1] = moveY
        }
        bend.setPolyToPoly(from, 0, to, 0, 4)
        PartNudge.nudge(view, bend)
        cornerX = moveX
        cornerY = moveY
        bent = true
    }

    // The card back as it was.
    private fun putBack() {
        val view = card
        if (view != null && bent) {
            PartNudge.release(view)
        }
        bent = false
        cornerX = 0f
        cornerY = 0f
    }

    // The move is over: the card is back, he is on his perch.
    private fun finish() {
        putBack()
        letGoAt = 0L
        running = false
        card = null
    }

    // Which corner he tugs: the one on the side of his card where his perch is (1: right, -1: left).
    private fun cornerSide(stage: StageSpots): Int {
        if (stage.perchX > stage.cardTop.centerX()) {
            return 1
        }
        return -1
    }

    // Where his feet stand for the tug of the corner on [side], in layer pixels: as near the corner as lets all of him
    // stay on the screen while he dives (the screen is the window the card is in).
    private fun spotFor(stage: StageSpots, side: Int): Float {
        val inward = DIVE_REACH_CANVAS * BODY_SIZE * stage.sizePx / 1000f + SCREEN_MARGIN_DP * density
        if (side > 0) {
            val screenRight = stage.elements[0].view.rootView.width.toFloat()
            return screenRight - inward
        }
        return inward
    }

    private fun begin(next: TugBeat, start: Long) {
        beat = next
        beatStart = start
        hurriedAt = 0L
    }

    // When the beat that plays [file] ends (it ends sooner after a touch).
    private fun beatEnd(file: RigComp): Long {
        if (hurriedAt != 0L) {
            return hurriedAt + ((file.frames - hurriedFrom) * 1000.0 / (file.frameRate * HURRY)).toLong()
        }
        return beatStart + durationMs(file)
    }

    // The frame of the beat's clip [file] at [now]: its own pace, or after a touch three times faster from where it was.
    private fun beatFrame(now: Long, file: RigComp): Double {
        if (hurriedAt != 0L) {
            return hurriedFrom + (now - hurriedAt) * file.frameRate * HURRY / 1000.0
        }
        return (now - beatStart) * file.frameRate / 1000.0
    }

    private fun durationMs(file: RigComp): Long {
        return (file.frames * 1000.0 / file.frameRate).toLong()
    }

    // The clip each beat plays, read once and kept (as the layer reads it).
    private fun clipFile(which: TugBeat): RigComp {
        if (which == TugBeat.TUG) {
            return RigDrawable.fileOnStage(context, R.raw.gallito_playful_tug)
        }
        return RigDrawable.fileOnStage(context, R.raw.gallito_stage_hop)
    }

    // Reads, once, where his beak is in the tug from two frames before the grab to the release.
    private fun measure() {
        if (measured) {
            return
        }
        val evaluator = RigEvaluator(clipFile(TugBeat.TUG))
        for (index in beakX.indices) {
            val beak = evaluator.attachPoint("beak", (GRAB_FRAME - 2 + index).toDouble())
            if (beak != null) {
                beakX[index] = beak[0].toFloat()
                beakY[index] = beak[1].toFloat()
            }
        }
        measured = true
    }
}
