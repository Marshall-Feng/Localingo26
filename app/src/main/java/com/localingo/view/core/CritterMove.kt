package com.localingo.view.core

// CritterMove.kt
//
// What this file does: it plays one of Gallito's five distractions, the short idle moves where something small
// catches his eye on his perch:
// - the butterfly: it flutters round his head, he follows it with his whole head, a hopeful snap misses, and he looks
// a little sheepish;
// - the falling leaf: he watches it swing down, catches it in his beak, looks at it cross-eyed, and flicks it away;
// - the ladybug: it lands on his comb, he goes cross-eyed looking up at it, and it flies off (never while he wears his
// nightcap late at night: it covers his comb);
// - the soap bubble: it floats past, he pecks it, it pops, and he blinks;
// - his own tail: he turns to check it, spins a full circle and gets dizzy (three little stars), then shakes it off.
// Each plays its clips one after another on his perch and draws its critter over him, where the critter paths say it
// is at each frame (his eyes in the clips follow those very places). He stays on his perch, so Today's question stays
// in view: the critter comes from his side away from the question bubble (or, with no bubble, from the side with more
// room). Any touch ends it early: the critter fades away and the rest of his clips play quickly, so he is back at rest
// in a moment.
//
// How it fits: GallitoLayer adds one CritterMove for each Distraction to its StageGallito's moves; the director (core
// GallitoDirector) starts one when the app is calm, with the rules of every idle move. The layer draws the frames it
// gives (MoveFrame) and calls drawExtras, after Gallito, for the critter. The clips are gallito3d/clips/critters.py's
// (res/raw/gallito_critter_*.json and gallito_dizzy*.json); the critters' places are core's CritterPaths (read from
// res/raw/critter_paths.json), drawn by CritterDrawing and DizzyStars.

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import com.localingo.R
import com.localingo.model.app.rig.CritterPaths
import com.localingo.model.app.rig.CritterPlace
import com.localingo.model.app.rig.RigComp
import com.localingo.model.app.rig.readCritterPaths
import com.localingo.view.ui.RigDrawable
import com.localingo.view.ui.STAGE_FEET
import com.localingo.view.ui.STAGE_WIDTH
import com.localingo.view.ui.placeOnStage
import kotlin.math.max
import kotlin.math.min

// When a touch ends a distraction early, the rest of his clips play at least this many times faster, and fast enough
// to be over within LEAVING_MOST_MS; the critter fades away in CRITTER_FADE_MS.
private const val LEAVING_SPEED: Double = 4.0
private const val LEAVING_MOST_MS: Double = 600.0
private const val CRITTER_FADE_MS: Double = 250.0

/**
 * Gallito's five distractions: each one's [moveName] (as the director and the plans call it), its [clips] (played one
 * after another) and the names of those clips in the critter paths ([pathNames], the same order).
 */
enum class Distraction(val moveName: String, val clips: List<Int>, val pathNames: List<String>) {
    BUTTERFLY("butterfly", listOf(R.raw.gallito_critter_butterfly), listOf("critter_butterfly")),
    LEAF("leaf", listOf(R.raw.gallito_critter_leaf), listOf("critter_leaf")),
    LADYBUG("ladybug", listOf(R.raw.gallito_critter_ladybug), listOf("critter_ladybug")),
    BUBBLE("bubble", listOf(R.raw.gallito_critter_bubble), listOf("critter_bubble")),
    TAIL(
        "tail",
        listOf(R.raw.gallito_critter_tail, R.raw.gallito_dizzy, R.raw.gallito_dizzy_shake_off),
        listOf("critter_tail", "dizzy", "dizzy_shake_off"),
    ),
}

// The critter paths, read once for every distraction (null until the first one is ready).
private var pathsRead: CritterPaths? = null

// The critter paths of res/raw/critter_paths.json, read once from [context] (the tap reactions' dizzy stars use them
// too).
internal fun critterPaths(context: Context): CritterPaths {
    val read = pathsRead
    if (read != null) {
        return read
    }
    val reader = context.resources.openRawResource(R.raw.critter_paths).bufferedReader()
    val text: String
    try {
        text = reader.readText()
    } finally {
        reader.close()
    }
    val paths = readCritterPaths(text)
    pathsRead = paths
    return paths
}

/** One of Gallito's distractions, [distraction]. [context] gives the clips, the critter paths and the colors. */
class CritterMove(private val context: Context, private val distraction: Distraction) : GallitoMove {

    override val name: String = distraction.moveName

    // The director's own rules (2 minutes after any idle move) are enough: no extra gap of its own.
    override val gapMs: Long = 0L

    override val oncePerDay: Boolean = false

    private val drawing: CritterDrawing = CritterDrawing(context)
    private val stars: DizzyStars = DizzyStars(context)
    private val placing: Matrix = Matrix()

    // Whether it runs, when it began, and when a touch ended it early (-1 when none did) and how far it had played by
    // then (milliseconds of its clips).
    private var running: Boolean = false
    private var startedAt: Long = 0L
    private var leavingAt: Long = -1L
    private var playedAtLeaving: Double = 0.0
    private var leavingSpeed: Double = LEAVING_SPEED

    // His place (feet on the perch), his size, and whether it plays mirrored (the critter on his other side).
    private var perchX: Float = 0f
    private var perchY: Float = 0f
    private var sizePx: Float = 0f
    private var mirrored: Boolean = false

    // The clip shown at the last frame (its place in the list) and its frame, for drawing the critter.
    private var shownClip: Int = 0
    private var shownFrame: Double = 0.0

    override fun ready(stage: StageSpots): Boolean {
        if (stage.sizePx <= 0f) {
            return false
        }
        // The ladybug lands on his comb, which his nightcap covers late at night: it waits for the day.
        if (distraction == Distraction.LADYBUG && stage.nightcap) {
            return false
        }
        return true
    }

    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        perchX = stage.perchX
        perchY = stage.perchY
        sizePx = stage.sizePx
        // Which side of him the critter is on, on the whole, in its clips (above 0 his right on the screen).
        val paths = critterPaths(context)
        var side = 0.0
        for (pathName in distraction.pathNames) {
            if (side == 0.0) {
                side = paths.side(pathName)
            }
        }
        // The side it should be on: away from Today's question bubble when there is one (so it never passes over the
        // question), else the side of him with more room. He plays his clips mirrored when that is the other side.
        val wanted: Float
        val bubble = stage.bubble
        if (bubble != null) {
            wanted = perchX - bubble.centerX()
        } else {
            wanted = (stage.sky.right - perchX) - (perchX - stage.sky.left)
        }
        mirrored = false
        if (side > 0.0 && wanted < 0f) {
            mirrored = true
        }
        if (side < 0.0 && wanted > 0f) {
            mirrored = true
        }
        running = true
        startedAt = now
        leavingAt = -1L
        playedAtLeaving = 0.0
        shownClip = 0
        shownFrame = 0.0
    }

    override fun frame(now: Long): MoveFrame? {
        if (!running) {
            return null
        }
        // Which clip plays now, and its frame: the clips play one after another.
        val played = playedMs(now)
        var clipStart = 0.0
        for (index in distraction.clips.indices) {
            val raw = distraction.clips[index]
            val file = clipFile(raw)
            val length = file.frames * 1000.0 / file.frameRate
            if (played < clipStart + length) {
                var at = (played - clipStart) * file.frameRate / 1000.0
                if (at > file.frames - 0.001) {
                    at = file.frames - 0.001
                }
                shownClip = index
                shownFrame = at
                return MoveFrame(
                    raw = raw,
                    frame = at,
                    feetX = perchX,
                    feetY = perchY,
                    sizePx = sizePx,
                    mirrored = mirrored,
                    faceQuiet = true,
                    bubbleAway = false,
                )
            }
            clipStart = clipStart + length
        }
        // All its clips have played: he is back at rest on his perch.
        running = false
        return null
    }

    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
        // The critter is drawn over him only.
        if (!running || under) {
            return
        }
        val pathName = distraction.pathNames[shownClip]
        val place: CritterPlace? = critterPaths(context).placeAt(pathName, shownFrame)
        if (place == null) {
            return
        }
        val fade = critterFade(now)
        if (fade <= 0f) {
            return
        }
        canvas.save()
        placeAsHisClip(canvas, distraction.clips[shownClip])
        if (distraction == Distraction.BUTTERFLY) {
            drawing.drawButterfly(canvas, place, shownFrame, fade * place.shown.toFloat())
        } else if (distraction == Distraction.LEAF) {
            drawing.drawLeaf(canvas, place, fade * place.shown.toFloat())
        } else if (distraction == Distraction.LADYBUG) {
            drawing.drawLadybug(canvas, place, shownFrame, fade * place.shown.toFloat())
        } else if (distraction == Distraction.BUBBLE) {
            drawing.drawBubble(canvas, place, shownFrame, fade)
        } else {
            stars.draw(canvas, place.x, place.y, shownFrame, fade * place.shown.toFloat())
        }
        canvas.restore()
    }

    override fun takesTouch(x: Float, y: Float): Boolean {
        // Gallito and his critters take no touch.
        return false
    }

    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        if (!running || leavingAt >= 0L) {
            return
        }
        // The critter fades away, and the rest of his clips play fast enough to be over within LEAVING_MOST_MS.
        playedAtLeaving = playedMs(now)
        leavingAt = now
        val left = totalMs() - playedAtLeaving
        leavingSpeed = max(LEAVING_SPEED, left / LEAVING_MOST_MS)
    }

    override fun cancel() {
        running = false
    }

    // How far its clips have played at [now], in milliseconds: faster once a touch has ended it early.
    private fun playedMs(now: Long): Double {
        if (leavingAt < 0L) {
            return (now - startedAt).toDouble()
        }
        return playedAtLeaving + (now - leavingAt) * leavingSpeed
    }

    // How long all its clips play, in milliseconds.
    private fun totalMs(): Double {
        var total = 0.0
        for (raw in distraction.clips) {
            val file = clipFile(raw)
            total = total + file.frames * 1000.0 / file.frameRate
        }
        return total
    }

    // How much the critter shows at [now]: fully, or fading away once a touch has ended the distraction early.
    private fun critterFade(now: Long): Float {
        if (leavingAt < 0L) {
            return 1f
        }
        val gone = (now - leavingAt) / CRITTER_FADE_MS
        return max(0f, min(1f, (1.0 - gone).toFloat()))
    }

    // Places [canvas] as the layer places his clip [raw] (GallitoLayer.drawClip): his feet on the perch, his size,
    // mirrored when it plays mirrored. Its units are then his clip's canvas pixels.
    private fun placeAsHisClip(canvas: Canvas, raw: Int) {
        val file = clipFile(raw)
        val viewWidth = STAGE_WIDTH * sizePx
        val left = perchX - viewWidth / 2f
        val top = perchY - STAGE_FEET * sizePx
        placeOnStage(placing, viewWidth.toInt(), file.width.toInt(), file.width > file.height)
        if (mirrored) {
            canvas.scale(-1f, 1f, perchX, perchY)
        }
        canvas.translate(left, top)
        canvas.concat(placing)
    }

    // The clip [raw], read once and kept (as the layer reads it).
    private fun clipFile(raw: Int): RigComp {
        return RigDrawable.fileOnStage(context, raw)
    }
}
