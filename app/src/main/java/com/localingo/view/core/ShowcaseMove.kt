package com.localingo.view.core

// ShowcaseMove.kt
//
// What this file does: it is Gallito showing the theme on Settings' Look page. He hops to the middle of his card's top edge,
// opens his wings like a waiter's palms, and two parts of the app rest on them, a pair at a time: the main key and a
// chip, then the second key and an option row, then the finish key and the quiet button, a new pair every 4.5 seconds.
// The parts are the app's own views, made in the window's theme, so what he carries changes with the theme. A tap on
// him is a small happy hop. When the learner leaves the page the parts go, he lowers his wings and hops back to his
// perch. With "Remove animations" he stands still at the middle carrying the first pair (drawStill). He and the parts
// are decoration: they are drawn on Gallito's layer, a screen reader never meets them, and the parts are no buttons.
//
// How it fits: StageGallito starts it when the Look page opens (lookPage) and stops it when it closes; GallitoLayer
// draws its frames and, through drawExtras, the parts on his wings. It plays the clips of gallito3d/clips/look.py
// (look_show, look_hold, look_swap, look_happy, look_hide) and the stage's hop (clips/stage.py); the numbers below that
// say so are copied from there: change them in both places.

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import com.localingo.R

// Where a part rests on his open wing (gallito3d/clips/look.py): from the attach point at the wing's tip, TRAY_BACK
// canvas pixels in toward his shoulder and TRAY_UP pixels up, in the wing's own frame; a wide part moves out until its
// inner edge is BODY_CLEAR canvas pixels from his middle; it tilts with the wing's angle away from HOLD_ANGLE.
private const val TRAY_BACK: Float = 40f
private const val TRAY_UP: Float = 24f
private const val BODY_CLEAR: Float = 170f
private const val HOLD_ANGLE: Float = 82.4f

// The frame of look_swap at which the next pair is put on his wings (look.py's SWAP_FRAME).
private const val SWAP_FRAME: Double = 9.0

// The stage's hop (clips/stage.py, as StageGallito copies them): he leaves the ground at HOP_TAKEOFF and lands at
// HOP_LANDING; this short hop rises HOP_HEIGHT of his size.
private const val HOP_TAKEOFF: Double = 6.0
private const val HOP_LANDING: Double = 20.0
private const val HOP_HEIGHT: Float = 0.15f

// How long he carries one pair before the next comes, in milliseconds.
private const val PAIR_MS: Long = 4_500L

// His size that the parts are drawn at their own size for (a 150 dp perch): they grow and shrink with him, but never
// below MIN_PART_SCALE of their size, so their words stay readable where a short phone makes him smaller.
private const val NORMAL_SIZE_DP: Float = 150f
private const val MIN_PART_SCALE: Float = 0.9f

/** Where the showcase is. */
private enum class ShowcasePhase {
    HOP_IN,
    SHOW,
    HOLD,
    SWAP,
    HAPPY,
    HIDE,
    HOP_OUT,
}

/** Gallito showing the theme on the Look page; [context] is the window's, so the parts come in its theme. */
class ShowcaseMove(private val context: Context) : GallitoMove {

    override val name: String = "showcase"
    override val gapMs: Long = 0L
    override val oncePerDay: Boolean = false

    private val points: StagePoints = StagePoints(context)
    private val clock: MoveClock = MoveClock()
    private val dp: Float = context.resources.displayMetrics.density

    // His perch (where he hops from and back to) and the middle of the card's top edge (where he shows the parts).
    private var perch: StagePlace? = null
    private var middle: StagePlace? = null

    // The phase, when it started (the move's steady clock), when the shown pair came, and which pair it is.
    private var phase: ShowcasePhase = ShowcasePhase.HOLD
    private var phaseAt: Long = 0L
    private var pairAt: Long = 0L
    private var pair: Int = 0

    // True when the next start is at once (the window was made again on this page): no hop, no showing.
    private var atOnce: Boolean = false

    // True while a swap has not yet put the next pair on his wings.
    private var swapPending: Boolean = false

    // True once the learner left the page: the parts go and he hops home at the next chance.
    private var leaving: Boolean = false

    // The clip and frame drawn last, his place then, and how big the parts are drawn (0 gone, 1 their size).
    private var shownRaw: Int = R.raw.gallito_look_hold
    private var shownAt: Double = 0.0
    private var shownPlace: StagePlace? = null
    private var partsAmount: Float = 0f

    // The pairs of parts, made the first time they are drawn: [left wing, right wing] for each pair.
    private var pairs: List<Array<View>>? = null

    // A point reused for every question to StagePoints.
    private val found: FloatArray = FloatArray(3)

    /** True while he shows the parts or goes home after it. */
    val active: Boolean
        get() {
            return middle != null
        }

    /** The next start comes at once ([now] true: the window was made again on the page) or with a hop. */
    fun startAtOnce(now: Boolean) {
        atOnce = now
    }

    /** It needs only his card's top edge. */
    override fun ready(stage: StageSpots): Boolean {
        return true
    }

    /** Starts at [now] on [stage]: a hop from his perch to the middle of the card's edge, or there at once. */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        perch = StagePlace(stage.perchX, stage.perchY, stage.sizePx)
        middle = StagePlace(stage.cardTop.centerX(), stage.perchY, stage.sizePx)
        leaving = false
        pair = 0
        val started = clock.start(points.preload(intArrayOf(R.raw.gallito_stage_hop, R.raw.gallito_look_show,
            R.raw.gallito_look_hold, R.raw.gallito_look_swap, R.raw.gallito_look_happy, R.raw.gallito_look_hide)))
        if (atOnce) {
            atOnce = false
            begin(ShowcasePhase.HOLD, started)
            pairAt = started
            partsAmount = 1f
            return
        }
        begin(ShowcasePhase.HOP_IN, started)
        partsAmount = 0f
    }

    /** The learner left the page at [now]: the parts go, his wings come down, and he hops home. */
    fun stop(now: Long) {
        leaving = true
    }

    /** The frame to draw at [now]; null once he is home. */
    override fun frame(now: Long): MoveFrame? {
        val time = clock.at(now)
        val home = perch
        val shown = middle
        if (home == null || shown == null) {
            return null
        }
        // Leaving: from carrying (or a hop in that has not landed) straight to putting the parts away.
        if (leaving && (phase == ShowcasePhase.HOLD || phase == ShowcasePhase.SHOW || phase == ShowcasePhase.SWAP ||
                phase == ShowcasePhase.HAPPY)) {
            begin(ShowcasePhase.HIDE, time)
        }
        if (leaving && phase == ShowcasePhase.HOP_IN) {
            middle = null
            return null
        }
        // The hop from his perch to the middle of the edge.
        if (phase == ShowcasePhase.HOP_IN) {
            val at = framesSince(R.raw.gallito_stage_hop, time)
            if (at < points.frames(R.raw.gallito_stage_hop)) {
                return hopFrame(at, home, shown)
            }
            begin(ShowcasePhase.SHOW, time)
        }
        // The wings come up and the first pair appears on them as they arrive.
        if (phase == ShowcasePhase.SHOW) {
            val at = framesSince(R.raw.gallito_look_show, time)
            if (at < points.frames(R.raw.gallito_look_show)) {
                partsAmount = clamp(((at - 2.0) / 10.0).toFloat())
                return frameOf(R.raw.gallito_look_show, at, shown)
            }
            begin(ShowcasePhase.HOLD, time)
            pairAt = time
        }
        // The happy hop after a tap: the parts ride along.
        if (phase == ShowcasePhase.HAPPY) {
            val at = framesSince(R.raw.gallito_look_happy, time)
            if (at < points.frames(R.raw.gallito_look_happy)) {
                partsAmount = 1f
                return frameOf(R.raw.gallito_look_happy, at, shown)
            }
            begin(ShowcasePhase.HOLD, time)
        }
        // The next pair: the old one goes as the wings dip, the new one comes as they rise.
        if (phase == ShowcasePhase.SWAP) {
            val at = framesSince(R.raw.gallito_look_swap, time)
            if (at < points.frames(R.raw.gallito_look_swap)) {
                // At the lowest point of the dip the next pair is put on his wings (once per swap).
                if (at >= SWAP_FRAME && swapPending) {
                    swapPending = false
                    pair = (pair + 1) % partsMade().size
                }
                if (at < SWAP_FRAME) {
                    partsAmount = 1f - clamp(((at - 3.0) / 6.0).toFloat())
                } else {
                    partsAmount = clamp(((at - SWAP_FRAME) / 6.0).toFloat())
                }
                return frameOf(R.raw.gallito_look_swap, at, shown)
            }
            begin(ShowcasePhase.HOLD, time)
            pairAt = time
        }
        // Carrying: still, until the next pair is due.
        if (phase == ShowcasePhase.HOLD) {
            if (time - pairAt >= PAIR_MS) {
                begin(ShowcasePhase.SWAP, time)
                return frame(now)
            }
            partsAmount = 1f
            val loop = points.frames(R.raw.gallito_look_hold)
            return frameOf(R.raw.gallito_look_hold, framesSince(R.raw.gallito_look_hold, time) % loop, shown)
        }
        // Putting the parts away: they go first, then his wings come down.
        if (phase == ShowcasePhase.HIDE) {
            val at = framesSince(R.raw.gallito_look_hide, time)
            if (at < points.frames(R.raw.gallito_look_hide)) {
                partsAmount = 1f - clamp((at / 6.0).toFloat())
                return frameOf(R.raw.gallito_look_hide, at, shown)
            }
            begin(ShowcasePhase.HOP_OUT, time)
        }
        // The hop back to his perch.
        partsAmount = 0f
        val at = framesSince(R.raw.gallito_stage_hop, time)
        if (at < points.frames(R.raw.gallito_stage_hop)) {
            return hopFrame(at, shown, home)
        }
        middle = null
        return null
    }

    /** Draws the pair on his wings, over him (nothing under him). */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        val where = shownPlace
        if (under || where == null || partsAmount <= 0.01f) {
            return
        }
        drawPair(canvas, shownRaw, shownAt, where, pair, partsAmount)
    }

    /**
     * While he simply carries the pair (no hop, no swap, no fade, not leaving), what this move draws besides him (the
     * pair on his wings, drawPair) only follows his pose: the layer may draw him less often while he hardly moves
     * (GallitoLayer's still and calm rules), and the pair stays as still as he does.
     */
    override fun drawsOnlyHim(now: Long): Boolean {
        return phase == ShowcasePhase.HOLD && !leaving && partsAmount >= 1f
    }

    /**
     * Draws him still on the page with "Remove animations": the first pair on his wings in the carrying pose (the
     * clip's still frame, which GallitoLayer has drawn at [where]).
     */
    fun drawStill(canvas: Canvas, where: StagePlace) {
        drawPair(canvas, R.raw.gallito_look_hold, 0.0, where, 0, 1f)
    }

    /** A tap on his body at ([x], [y]) while he carries: a small happy hop; the layer keeps that touch. */
    override fun takesTouch(x: Float, y: Float): Boolean {
        val where = middle
        if (where == null || leaving || phase != ShowcasePhase.HOLD) {
            return false
        }
        if (!tapOnBody(x, y, where.feetX, where.feetY, where.sizePx, where.feetY)) {
            return false
        }
        begin(ShowcasePhase.HAPPY, clock.at(SystemClock.uptimeMillis()))
        return true
    }

    /** Any other touch changes nothing: the learner chooses a theme meanwhile. */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
    }

    /** Ends at once (the screen changed, the layer was hidden, animations removed): he is back on his perch. */
    override fun cancel() {
        middle = null
        perch = null
        shownPlace = null
        partsAmount = 0f
        leaving = false
    }

    // Draws the pair [index] on his wings for the frame [at] of the clip [raw] with him at [where], [amount] of their
    // size (0 gone, 1 whole), each one standing on the tray point of its wing.
    private fun drawPair(canvas: Canvas, raw: Int, at: Double, where: StagePlace, index: Int, amount: Float) {
        val all = partsMade()
        val parts = all[index % all.size]
        drawPart(canvas, parts[0], raw, at, where, "wing_L_tip", -1f, amount)
        drawPart(canvas, parts[1], raw, at, where, "wing_R_tip", 1f, amount)
    }

    // Draws the part [view] resting on the wing whose tip is [tip] ([side] -1 on the screen's left, 1 on its right).
    private fun drawPart(canvas: Canvas, view: View, raw: Int, at: Double, where: StagePlace, tip: String,
                         side: Float, amount: Float) {
        if (!points.attach(raw, at, tip, where, found)) {
            return
        }
        // The tray point: from the tip, in toward his shoulder and up from the wing, turned with the wing.
        val pixel = points.canvasScale(where.sizePx)
        val angle = Math.toRadians(found[2].toDouble())
        val cos = Math.cos(angle).toFloat()
        val sin = Math.sin(angle).toFloat()
        val across = side * TRAY_UP * pixel
        val back = TRAY_BACK * pixel
        val trayX = found[0] + cos * across + sin * back
        val trayY = found[1] + sin * across - cos * back
        // The part's size on the layer: its own size, following his, never under MIN_PART_SCALE of it.
        var scale = where.sizePx / (NORMAL_SIZE_DP * dp)
        if (scale < MIN_PART_SCALE) {
            scale = MIN_PART_SCALE
        }
        val halfWidth = view.width * scale / 2f
        // A wide part moves out, away from him, until its inner edge clears his body (never over his face).
        var middleX = trayX
        val clearX = where.feetX + side * BODY_CLEAR * pixel
        val innerEdge = middleX - side * halfWidth
        if (side * (innerEdge - clearX) < 0f) {
            middleX = middleX + (clearX - innerEdge)
        }
        // It tilts with the wing (level while he carries), standing on the tray point by the middle of its bottom.
        val tilt = found[2] + side * HOLD_ANGLE
        canvas.save()
        canvas.translate(middleX, trayY)
        canvas.rotate(tilt)
        canvas.scale(scale * amount, scale * amount)
        canvas.translate(-view.width / 2f, -view.height.toFloat())
        view.draw(canvas)
        canvas.restore()
    }

    // The pairs of parts, made and measured the first time: the app's own views in the window's theme, with the app's
    // own words (the main key "Next" and the goal chip "Travel", the second key "Skip" and the goal "Work" as an
    // option, the finish key "Done" and the quiet button "Not quite").
    private fun partsMade(): List<Array<View>> {
        val made = pairs
        if (made != null) {
            return made
        }
        // The goals of the first launch, in the order of strings_onboarding.xml: Work is the third, Travel the fourth.
        val goals = context.resources.getStringArray(R.array.onboarding_goals)
        val list = listOf(
            arrayOf(
                part(R.style.Button_Main, context.getString(R.string.onboarding_next)),
                part(R.style.Chip, goals[3]),
            ),
            arrayOf(part(R.style.Button_Outline, context.getString(R.string.place_skip)), option(goals[2])),
            arrayOf(part(R.style.Button_Finish, context.getString(R.string.place_done)),
                part(R.style.Button_Quiet, context.getString(R.string.checkin_not_quite))),
        )
        pairs = list
        return list
    }

    // One part: a text view in the style [style] (a button or a chip of widgets.xml) saying [words], measured at its
    // own size and laid out, ready to draw.
    private fun part(style: Int, words: String): View {
        val view = TextView(context, null, 0, style)
        view.text = words
        return measured(view)
    }

    // An option row saying [words]: the Option style of widgets.xml around the body text, as the setup's choices.
    private fun option(words: String): View {
        val view = TextView(context, null, 0, R.style.Option)
        view.setTextAppearance(R.style.Text_Body)
        view.setTextColor(context.getColor(R.color.text))
        view.text = words
        return measured(view)
    }

    // Measures [view] at the size its words want and lays it out there; gives it back.
    private fun measured(view: View): View {
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        view.measure(free, free)
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        return view
    }

    // The frame [at] of the hop from [from] to [to]: he leaves the ground at HOP_TAKEOFF and lands at HOP_LANDING,
    // along a low arc.
    private fun hopFrame(at: Double, from: StagePlace, to: StagePlace): MoveFrame {
        var progress = 0f
        if (at > HOP_TAKEOFF) {
            progress = clamp(((at - HOP_TAKEOFF) / (HOP_LANDING - HOP_TAKEOFF)).toFloat())
        }
        val eased = progress * progress * (3f - 2f * progress)
        val feetX = from.feetX + (to.feetX - from.feetX) * eased
        val lift = HOP_HEIGHT * from.sizePx * 4f * progress * (1f - progress)
        val feetY = from.feetY + (to.feetY - from.feetY) * eased - lift
        shownPlace = null
        return MoveFrame(R.raw.gallito_stage_hop, at, feetX, feetY, from.sizePx, bubbleAway = false)
    }

    // The frame [at] of the clip [raw] with him at [where] (kept for the parts).
    private fun frameOf(raw: Int, at: Double, where: StagePlace): MoveFrame {
        shownRaw = raw
        shownAt = at
        shownPlace = where
        return MoveFrame(raw, at, where.feetX, where.feetY, where.sizePx, bubbleAway = false)
    }

    // The phase [next] starts at [now]; a swap has its next pair still to put on.
    private fun begin(next: ShowcasePhase, now: Long) {
        phase = next
        phaseAt = now
        if (next == ShowcasePhase.SWAP) {
            swapPending = true
        }
    }

    // How many frames of the clip [raw] have played since the phase started, at [now].
    private fun framesSince(raw: Int, now: Long): Double {
        return (now - phaseAt) * points.frameRate(raw) / 1000.0
    }

    // [value] kept between 0 and 1.
    private fun clamp(value: Float): Float {
        if (value < 0f) {
            return 0f
        }
        if (value > 1f) {
            return 1f
        }
        return value
    }
}
