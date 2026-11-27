package com.localingo.view.core

// GallitoMove.kt
//
// What this file does: it says what an idle move is to Gallito's layer. An idle move is something he does by himself
// while the app is calm (a flight in the sky, a play on a card, the worm snack); each one is its own file that follows
// this interface, and the layer plays one at a time when the director (core GallitoDirector) picks it. A hint (the
// guide) is not an idle move: it always comes first.
//
// How it fits: StageGallito keeps the list of moves (each registers with one line there), asks each one whether it is
// ready, starts the one the director picks, draws what its frames say and sends it home on a touch. The files of the
// moves are gallito-flight's, gallito-ui-depth's and gallito-bug's.

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF

/** One idle move: a flight, a play, the worm snack. */
interface GallitoMove {
    /** The move's name, as the director and the plans call it: "flight", "play", "worm". */
    val name: String

    /** The least time between two of this move, in milliseconds. */
    val gapMs: Long

    /** True when it runs at most once a day (the worm snack). */
    val oncePerDay: Boolean

    /** Whether it can start now, with the stage as [stage] says (a free sky, a card to play on ...). */
    fun ready(stage: StageSpots): Boolean

    /** Starts at [now] (the uptime clock, milliseconds) from his perch; [celebrate] when the screen asked for one. */
    fun start(now: Long, stage: StageSpots, celebrate: Boolean)

    /** What to draw at [now]; null when he is back on his perch and the move is over. */
    fun frame(now: Long): MoveFrame?

    /**
     * Draws the move's own things at [now] (feathers, dust, the worm), in the layer's pixels: when [under], before
     * Gallito and cut off at his card's top edge (the worm rises from behind the card); else after him.
     */
    fun drawExtras(canvas: Canvas, now: Long, under: Boolean)

    /** True when a touch at ([x], [y]) is the move's own (the worm while he stalks it): the layer keeps that touch. */
    fun takesTouch(x: Float, y: Float): Boolean

    /**
     * Any other touch, at ([x], [y]), ends the move: he goes home now. [onHim] is true when it touched Gallito himself.
     * The next frames lead him home; then frame gives back null.
     */
    fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean)

    /**
     * Ends the move at once, with no way home: the screen changed, the layer was hidden, or "Remove animations" was
     * switched on. He is simply back on his perch.
     */
    fun cancel()

    /**
     * True while the move, already over for him (frame gave back null), still has things of its own to draw at [now]:
     * the confetti of a toss falling after he is back on his perch. The layer then goes on calling drawExtras (with
     * under false) until this is false. Most moves have nothing left: false.
     */
    fun drawsAfter(now: Long): Boolean {
        return false
    }

    /**
     * True when at [now] the move draws nothing that moves apart from him: drawExtras draws nothing, or only things
     * placed on his pose (what he carries on his wings). Then the layer may draw him less often while he hardly moves
     * (a calm wait, a calm carry; GallitoLayer's still and calm rules). Most moves draw things of their own, or move
     * him fast: false.
     */
    fun drawsOnlyHim(now: Long): Boolean {
        return false
    }
}

/**
 * What the layer draws for an idle move at one moment, in the layer's pixels:
 * - [raw]: the clip (R.raw.gallito_...) and [frame], its frame;
 * - [feetX], [feetY]: where his feet are (he may move during the move) and [sizePx], the diameter of the disc he would
 *   have (his size: the perch's on Today and elsewhere);
 * - [mirrored]: drawn facing the other way; [rotation]: turned by this many degrees clockwise about his middle (0.445
 *   of his size above his feet: a flight banks and loops);
 * - [behind]: an outline his body is cut out of (when he is behind a card), or null; [front]: the parts drawn over it
 *   anyway (his feet on an edge, his wings over a card);
 * - [expression]: a face clip by name for the face player (gallito-face), or null; [faceQuiet]: no random blinks or
 *   looks from the face player now;
 * - [bubbleAway]: Today's bubble fades while this is true (a flight or a play through the sky; false for a move that
 *   stays by his perch, so the day's question stays readable);
 * - [featherDrops]: how many feathers fall from his body at this frame (usually 0). The layer owns the feathers: they
 *   fall with his speed, land on his card's top edge and fade, at most three at a time and none with "Remove
 *   animations", whichever move dropped them.
 */
class MoveFrame(
    val raw: Int,
    val frame: Double,
    val feetX: Float,
    val feetY: Float,
    val sizePx: Float,
    val mirrored: Boolean = false,
    val rotation: Float = 0f,
    val behind: Path? = null,
    val front: Set<String> = emptySet(),
    val expression: String? = null,
    val faceQuiet: Boolean = false,
    val bubbleAway: Boolean = true,
    val featherDrops: Int = 0,
)

/**
 * Where things are on the stage now, in the layer's pixels: his perch ([perchX], [perchY]: his feet; [sizePx]: his
 * size), the top edge of his card and its sides ([cardTop]: a rectangle from the card's left to its right, its top at
 * the edge), the free sky above the card ([sky]) and Today's bubble ([bubble]), or null where there is none; the
 * parts he may play on ([elements]: his card's top edge first, then the screen's own, PlayElement); and [nightcap],
 * true while he wears his nightcap (late at night: a move that needs his comb may say it is not ready).
 */
class StageSpots(
    val perchX: Float,
    val perchY: Float,
    val sizePx: Float,
    val cardTop: RectF,
    val sky: RectF,
    val bubble: RectF?,
    val elements: List<PlayElement> = emptyList(),
    val nightcap: Boolean = false,
)
