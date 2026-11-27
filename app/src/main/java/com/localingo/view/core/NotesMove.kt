package com.localingo.view.core

// NotesMove.kt
//
// What this file does: it is Gallito taking notes while the learner types an answer. On his perch he brings out a tiny
// notepad in his left wing and a pencil in his right, and looks down at the pad, never at the learner. The pencil makes
// small strokes only while keys come in, and stops 0.6 s after the last one (at the start of a stroke, so nothing
// jumps); then he just holds the pad. A line of squiggles grows on the pad while he writes, up to four lines, with no
// words. When the learner stops typing (sends, or leaves the box) the pad goes away in 0.3 s. It is how he attends to
// the learner's task, like listening while the learner speaks: not an idle move.
//
// How it fits: StageGallito starts it when a typing screen says the learner types (typingOnStage, GallitoLayer), tells
// it of every key (keyCameIn) and stops it (stop). It draws the pad and the pencil at his wing tips (StagePoints) in the
// theme colors gallito_pad_* and gallito_pencil*, and plays the clips react_notes_* (gallito3d/clips/react.py).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.localingo.R

// How long after the last key he goes on writing, in milliseconds; after how long without a key he puts the pad away
// (the learner may have moved on without leaving the box; the next key brings it back).
private const val WRITES_AFTER_KEY_MS: Long = 600L
private const val PAD_AWAY_AFTER_MS: Long = 8_000L

// The pad comes out over this many frames of react_notes_start, and goes away over this many of react_notes_end.
private const val PAD_OUT_FRAMES: Double = 14.0
private const val PAD_AWAY_FRAMES: Double = 12.0

// The pad and the pencil, in dp at his size on a 150 dp perch (they grow with him on Today's bigger perch).
private const val PAD_LEFT_DP: Float = -5f
private const val PAD_TOP_DP: Float = -14f
private const val PAD_WIDTH_DP: Float = 28f
private const val PAD_HEIGHT_DP: Float = 30f
private const val PAD_STRIP_DP: Float = 5f
private const val PAD_TILT: Float = -6f
private const val PENCIL_TILT: Float = 35f
private const val NORMAL_SIZE_DP: Float = 150f

// The lines of squiggles: how many, how long each one is (dp), how far apart (dp), and how long one takes to write
// (milliseconds of writing).
private val LINE_LENGTHS_DP: FloatArray = floatArrayOf(19f, 15f, 20f, 12f)
private const val LINE_GAP_DP: Float = 5f
private const val LINE_FIRST_DP: Float = -4f
private const val LINE_MS: Float = 1_000f

/** Where the notes are. */
private enum class NotesPhase {
    OUT,
    HOLDING,
    WRITING,
    AWAY,
}

/** Gallito taking notes; [context] gives the clips, the colors and the screen's density. */
class NotesMove(private val context: Context) : GallitoMove {

    override val name: String = "notes"
    override val gapMs: Long = 0L
    override val oncePerDay: Boolean = false

    private val points: StagePoints = StagePoints(context)
    private val clock: MoveClock = MoveClock()
    private val dp: Float = context.resources.displayMetrics.density

    // Where he stands, the phase, when it started, when the last key came in, whether the learner still types, and how
    // much of each line is written (0 to 1).
    private var place: StagePlace? = null
    private var phase: NotesPhase = NotesPhase.OUT
    private var phaseAt: Long = 0L
    private var lastKeyAt: Long = 0L
    private var typing: Boolean = false
    private val lines: FloatArray = FloatArray(LINE_LENGTHS_DP.size)
    private var grownAt: Long = 0L

    // The frame drawn last (the clip and its frame): the pad and the pencil are placed on it.
    private var shownRaw: Int = R.raw.gallito_react_notes_start
    private var shownAt: Double = 0.0
    private var padAmount: Float = 0f

    // The colors, the paints, a path and a box reused for every drawing, and a point for every question.
    private val paper: Int = context.getColor(R.color.gallito_pad_paper)
    private val edge: Int = context.getColor(R.color.gallito_pad_edge)
    private val strip: Int = context.getColor(R.color.gallito_pad_strip)
    private val ink: Int = context.getColor(R.color.gallito_pad_ink)
    private val pencil: Int = context.getColor(R.color.gallito_pencil)
    private val eraser: Int = context.getColor(R.color.gallito_pencil_eraser)
    private val wood: Int = context.getColor(R.color.gallito_pencil_wood)
    private val lead: Int = context.getColor(R.color.gallito_pencil_lead)
    private val fill: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path: Path = Path()
    private val box: RectF = RectF()
    private val found: FloatArray = FloatArray(3)

    init {
        stroke.style = Paint.Style.STROKE
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
    }

    /** True while the pad is out (the learner types, or it is going away). */
    val active: Boolean
        get() {
            return place != null
        }

    /** It needs only his perch. */
    override fun ready(stage: StageSpots): Boolean {
        return true
    }

    /** The pad comes out at [now], on his perch on [stage]. */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        place = StagePlace(stage.perchX, stage.perchY, stage.sizePx)
        phase = NotesPhase.OUT
        phaseAt = clock.start(points.preload(intArrayOf(R.raw.gallito_react_notes_start, R.raw.gallito_react_notes_hold,
            R.raw.gallito_react_notes_write, R.raw.gallito_react_notes_end)))
        typing = true
        for (index in lines.indices) {
            lines[index] = 0f
        }
    }

    /** A key came in at [now] (the text in the box changed): the pencil writes for a while. */
    fun keyCameIn(now: Long) {
        lastKeyAt = clock.at(now)
        typing = true
    }

    /** The learner stopped typing at [now] (sent, or left the box): the pad goes away. */
    fun stop(now: Long) {
        typing = false
    }

    /** The frame to draw at [now]; null once the pad is away. */
    override fun frame(now: Long): MoveFrame? {
        // The reaction's steady clock (MoveClock): a busy moment slows it, never skips a part.
        val time = clock.at(now)
        val where = place
        if (where == null) {
            return null
        }
        // Coming out: the pad grows out of his wing.
        if (phase == NotesPhase.OUT) {
            val at = framesSince(R.raw.gallito_react_notes_start, time)
            if (at < points.frames(R.raw.gallito_react_notes_start)) {
                padAmount = minOf(1f, (at / PAD_OUT_FRAMES).toFloat())
                return frameOf(R.raw.gallito_react_notes_start, at, where)
            }
            begin(NotesPhase.HOLDING, time)
        }
        // No key for a long while: as if the learner stopped.
        if (typing && time - lastKeyAt > PAD_AWAY_AFTER_MS) {
            typing = false
        }
        // The learner stopped: from holding at once, from writing at the start of a stroke.
        val writing = typing && time - lastKeyAt < WRITES_AFTER_KEY_MS
        if (phase == NotesPhase.HOLDING) {
            if (!typing) {
                begin(NotesPhase.AWAY, time)
            } else if (writing) {
                begin(NotesPhase.WRITING, time)
            }
        }
        if (phase == NotesPhase.WRITING) {
            val loop = points.frames(R.raw.gallito_react_notes_write)
            val at = framesSince(R.raw.gallito_react_notes_write, time)
            val strokeStart = at % loop < 3.0 && at > 3.0
            if (!writing && strokeStart) {
                if (typing) {
                    begin(NotesPhase.HOLDING, time)
                } else {
                    begin(NotesPhase.AWAY, time)
                }
            } else {
                growLine(time)
                padAmount = 1f
                return frameOf(R.raw.gallito_react_notes_write, at % loop, where)
            }
        }
        if (phase == NotesPhase.HOLDING) {
            val loop = points.frames(R.raw.gallito_react_notes_hold)
            padAmount = 1f
            return frameOf(R.raw.gallito_react_notes_hold, framesSince(R.raw.gallito_react_notes_hold, time) % loop,
                where)
        }
        // Going away: the pad shrinks back into his wing, and he looks up again.
        val at = framesSince(R.raw.gallito_react_notes_end, time)
        if (at >= points.frames(R.raw.gallito_react_notes_end)) {
            place = null
            return null
        }
        padAmount = maxOf(0f, 1f - (at / PAD_AWAY_FRAMES).toFloat())
        return frameOf(R.raw.gallito_react_notes_end, at, where)
    }

    /** Draws the pad at his left wing's tip and the pencil at his right wing's tip, over him. */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        val where = place
        if (under || where == null || padAmount <= 0.01f) {
            return
        }
        val size = where.sizePx / (NORMAL_SIZE_DP * dp) * padAmount
        // The pad: held by its left edge at the tip, across his belly, tilted a little.
        points.attach(shownRaw, shownAt, "wing_L_tip", where, found)
        canvas.save()
        canvas.translate(found[0], found[1])
        canvas.rotate(PAD_TILT)
        canvas.scale(size * dp, size * dp)
        box.set(PAD_LEFT_DP, PAD_TOP_DP, PAD_LEFT_DP + PAD_WIDTH_DP, PAD_TOP_DP + PAD_HEIGHT_DP)
        fill.color = paper
        canvas.drawRoundRect(box, 3f, 3f, fill)
        stroke.color = edge
        stroke.strokeWidth = 1f
        canvas.drawRoundRect(box, 3f, 3f, stroke)
        box.set(PAD_LEFT_DP, PAD_TOP_DP, PAD_LEFT_DP + PAD_WIDTH_DP, PAD_TOP_DP + PAD_STRIP_DP)
        fill.color = strip
        canvas.drawRoundRect(box, 2f, 2f, fill)
        // The squiggles written so far: small waves, no words.
        stroke.color = ink
        stroke.strokeWidth = 1.1f
        for (index in lines.indices) {
            val length = LINE_LENGTHS_DP[index] * lines[index]
            if (length < 0.5f) {
                continue
            }
            val lineY = LINE_FIRST_DP + index * LINE_GAP_DP
            path.reset()
            path.moveTo(-1f, lineY)
            var x = 2f
            while (x <= length) {
                var wiggle = 0.6f
                if (x.toInt() % 4 == 0) {
                    wiggle = -1f
                }
                path.lineTo(x, lineY + wiggle)
                x = x + 2f
            }
            canvas.drawPath(path, stroke)
        }
        canvas.restore()
        // The pencil: held at the right wing's tip, its point down to the left, onto the pad.
        points.attach(shownRaw, shownAt, "wing_R_tip", where, found)
        canvas.save()
        canvas.translate(found[0], found[1])
        canvas.rotate(PENCIL_TILT)
        canvas.scale(size * dp, size * dp)
        fill.color = pencil
        box.set(-2.2f, -16f, 2.2f, 2f)
        canvas.drawRoundRect(box, 1f, 1f, fill)
        fill.color = eraser
        box.set(-2.2f, -19f, 2.2f, -15.6f)
        canvas.drawRoundRect(box, 1f, 1f, fill)
        fill.color = wood
        path.reset()
        path.moveTo(-2.2f, 2f)
        path.lineTo(2.2f, 2f)
        path.lineTo(0f, 7f)
        path.close()
        canvas.drawPath(path, fill)
        fill.color = lead
        path.reset()
        path.moveTo(-0.8f, 4.8f)
        path.lineTo(0.8f, 4.8f)
        path.lineTo(0f, 7f)
        path.close()
        canvas.drawPath(path, fill)
        canvas.restore()
    }

    /** The notes keep no touch: the learner's taps in the box and on Send go to the app. */
    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    /** A touch changes nothing: the typing screen says when the learner stops. */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
    }

    /** Ends at once (a screen change, the layer hidden, animations removed). */
    override fun cancel() {
        place = null
        typing = false
        padAmount = 0f
    }

    // The line being written grows by the time written since the last growth, at [now]; when it is full the next one
    // starts (four at most). A pause in the writing does not count.
    private fun growLine(now: Long) {
        var written = now - grownAt
        if (grownAt == 0L || written > 100L) {
            written = 0L
        }
        grownAt = now
        for (index in lines.indices) {
            if (lines[index] < 1f) {
                lines[index] = minOf(1f, lines[index] + written / LINE_MS)
                return
            }
        }
    }

    // The phase [next] starts at [now].
    private fun begin(next: NotesPhase, now: Long) {
        phase = next
        phaseAt = now
    }

    // How many frames of the clip [raw] have played since the phase started, at [now].
    private fun framesSince(raw: Int, now: Long): Double {
        return (now - phaseAt) * points.frameRate(raw) / 1000.0
    }

    // The frame [at] of the clip [raw] with him at [where] (kept for the pad), on his perch (Today's bubble stays).
    private fun frameOf(raw: Int, at: Double, where: StagePlace): MoveFrame {
        shownRaw = raw
        shownAt = at
        return MoveFrame(raw, at, where.feetX, where.feetY, where.sizePx, bubbleAway = false)
    }
}
