package com.localingo.gallito.engine

// ClipPainter.kt
//
// What this file does: it is the one door between Gallito's player and the rig engine. The player says "draw this
// clip at this frame, with his feet here and this size"; the painter takes the clip (ClipFiles), works out its shapes
// at that frame (RigEvaluator), lays his face layer over them (GallitoFace: random blinks, and the expression the
// player asks for), and draws them on an Android Canvas (RigCanvas), placed around his feet (StagePlacement). Behind
// an outline (a key, the thing he stands on) his parts inside it are not drawn, except the parts the player names as
// in front of it (his wings leaning on a key). When a clip is cut short (a new mood stops a small idle halfway), or a
// new clip starts from its middle (a hop or a loop played from a later frame), it draws for a moment a mix from the
// picture where the cut came to the new clip (ClipBlend), so he never jumps from one pose to another. With the
// phone's animations removed there is no blend and no blink. The player asks it to read clips ahead (readAhead) and
// whether they are read (isReady), so it never waits for a clip. It also says where one of his attach points (a wing's
// tip) is at a frame, so the player can put a thing he holds there, and how high the top of all he draws reaches at a
// frame (topOf), so a jump can keep his comb inside the window.
//
// How it fits: GallitoActor owns one painter per Gallito, asks it how long each clip is, starts and stops expressions
// of his face, and draws through it. Everything that knows how a clip is made is in this folder (engine/).

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Path

// A clip counts as cut short when it is left more than this many frames before its end: a clip that ends normally
// joins the next one without a seam, so only a cut needs a blend. The last frame drawn before a normal end is at most a
// few frames early (a slow phone draws less often).
private const val CUT_END_FRAMES: Double = 4.0

// Within one clip, a frame this far back is a restart, not the next frame.
private const val CUT_BACK_FRAMES: Double = 2.0

// A new clip first drawn at a later frame than this was played from its middle (a hop or a loop started later on), so
// it does not join the clip before it either.
private const val CUT_START_FRAMES: Double = 4.0

// Two drawings this far apart (milliseconds) are not one motion (he was hidden): no blend between them.
private const val CUT_GAP_MS: Long = 100L

// The width of the stage view used to carry a picture from one clip's canvas to another's (any width gives the same).
private const val CARRY_VIEW_WIDTH: Float = 2000f

/**
 * Draws Gallito's clips for one Gallito; [context] gives the clips of res/raw. Main thread only (ClipFiles reads clips
 * ahead in the background).
 */
internal class ClipPainter(private val context: Context) {

    // The shapes painter and the matrix that places a clip; the matrix that places an attach point, and its point.
    private val shapes: RigCanvas = RigCanvas()
    private val placing: Matrix = Matrix()
    private val measuring: Matrix = Matrix()
    private val measuredPoint: FloatArray = FloatArray(2)

    // His face layer: random blinks and one expression at a time, over every clip he plays.
    private val face: GallitoFace = GallitoFace(ClipFiles.blinks(context))

    // What was drawn last, for a clip cut short: the clip, its frame and length, when it was drawn (0: nothing yet) and
    // its shapes (in its canvas pixels).
    private var lastClip: Int = 0
    private var lastFrame: Double = 0.0
    private var lastFrames: Double = 0.0
    private var lastDrawnAt: Long = 0L
    private var lastShapes: List<RigOp> = emptyList()

    // The blend from a cut: the picture where the cut came (in the canvas pixels of [blendClip]) and when it started;
    // null when no blend runs.
    private var blendFrom: List<RigOp>? = null
    private var blendClip: Int = 0
    private var blendStartedAt: Long = 0L

    /** Takes a clip (R.raw.gallito_...); gives back how many frames it has. */
    fun frames(clip: Int): Double {
        return ClipFiles.bodyClip(context, clip).frames
    }

    /** Takes a clip; gives back how many frames a second it plays. */
    fun frameRate(clip: Int): Double {
        return ClipFiles.bodyClip(context, clip).frameRate
    }

    /** Takes a clip; gives back how long it plays once, in milliseconds. */
    fun lengthMs(clip: Int): Long {
        val file = ClipFiles.bodyClip(context, clip)
        return (file.frames * 1000.0 / file.frameRate).toLong()
    }

    /**
     * Asks for the clips [clips] to be read in the background, in this order (each one is read once and kept; [steady]
     * true keeps them for as long as the app runs). Gives back nothing at once; isReady says when each one is read.
     */
    fun readAhead(clips: IntArray, steady: Boolean) {
        ClipFiles.readAhead(context, clips, steady)
    }

    /** Takes clips; gives back true when every one of them is read, so playing them never waits for a file. */
    fun isReady(clips: IntArray): Boolean {
        for (clip in clips) {
            if (!ClipFiles.isReady(clip)) {
                return false
            }
        }
        return true
    }

    /**
     * Draws frame [frame] of [clip] on [canvas] with his feet at ([feetX], [feetY]) and his size [sizePx] (his disc
     * diameter), in the canvas's pixels, at [now] (the uptime clock, milliseconds). [behind], when not null, is an
     * outline he is hidden behind: his parts inside it are not drawn, except the parts (layers) named in [front], which
     * are drawn over it. [animated] is false when the phone's animations are removed: then no blink and no blend.
     * Gives back nothing.
     */
    fun draw(
        canvas: Canvas,
        clip: Int,
        frame: Double,
        feetX: Float,
        feetY: Float,
        sizePx: Float,
        behind: Path?,
        front: Set<String>,
        now: Long,
        animated: Boolean,
    ) {
        if (sizePx <= 0f) {
            return
        }
        val evaluator = evaluatorOf(clip)
        val file = evaluator.comp
        // The frame shown: a clip's very last frame is its out point, where its layers end and nothing is drawn, so
        // the frame just before it is shown.
        var shownAt = frame
        if (shownAt > file.frames - 0.001) {
            shownAt = file.frames - 0.001
        }
        if (shownAt < 0.0) {
            shownAt = 0.0
        }
        // His face layer over the clip, then the blend after a cut.
        val facePose = face.poseFor(file, shownAt, now, animated)
        val ownShapes = evaluator.frame(shownAt, facePose)
        val drawnShapes = blendedAfterCut(clip, shownAt, file.frames, ownShapes, now, animated)
        // The stage view he stands in: two disc diameters wide, his feet at its middle, STAGE_FEET under its top.
        val viewWidth = STAGE_WIDTH * sizePx
        val left = feetX - viewWidth / 2f
        val top = feetY - STAGE_FEET * sizePx
        placeOnStage(placing, viewWidth, file.width.toFloat(), file.width > file.height)
        // In the open, all of him at once.
        if (behind == null) {
            drawPlaced(canvas, drawnShapes, left, top)
            return
        }
        // Behind an outline: the parts behind are cut out by it, then the parts in front are drawn over it. The shapes
        // stay in their order within each of the two.
        val behindShapes = ArrayList<RigOp>()
        val frontShapes = ArrayList<RigOp>()
        for (shape in drawnShapes) {
            if (front.contains(shape.layer)) {
                frontShapes.add(shape)
            } else {
                behindShapes.add(shape)
            }
        }
        canvas.save()
        canvas.clipOutPath(behind)
        drawPlaced(canvas, behindShapes, left, top)
        canvas.restore()
        drawPlaced(canvas, frontShapes, left, top)
    }

    /**
     * Puts into [out] where the attach point [name] ("wing_L_tip", "wing_R_tip", "beak", ...) of [clip] is at [frame],
     * with his feet at ([feetX], [feetY]) and his size [sizePx], placed as draw places him: x and y in the canvas's
     * pixels, then the angle in degrees of the bone that carries it (clockwise). Gives back false when the clip has no
     * such point (then [out] is left as it was).
     */
    fun attachPoint(
        clip: Int,
        frame: Double,
        name: String,
        feetX: Float,
        feetY: Float,
        sizePx: Float,
        out: FloatArray,
    ): Boolean {
        val evaluator = evaluatorOf(clip)
        val file = evaluator.comp
        // The frame, as draw shows it: never past the frame just before the clip's end.
        var shownAt = frame
        if (shownAt > file.frames - 0.001) {
            shownAt = file.frames - 0.001
        }
        if (shownAt < 0.0) {
            shownAt = 0.0
        }
        val found = evaluator.attachPoint(name, shownAt)
        if (found == null) {
            return false
        }
        // From the clip's canvas into the stage view around his feet, as draw places the clip.
        val viewWidth = STAGE_WIDTH * sizePx
        val left = feetX - viewWidth / 2f
        val top = feetY - STAGE_FEET * sizePx
        placeOnStage(measuring, viewWidth, file.width.toFloat(), file.width > file.height)
        measuredPoint[0] = found[0].toFloat()
        measuredPoint[1] = found[1].toFloat()
        measuring.mapPoints(measuredPoint)
        out[0] = left + measuredPoint[0]
        out[1] = top + measuredPoint[1]
        out[2] = found[2].toFloat()
        return true
    }

    /**
     * Takes [clip] at [frame], with his feet's line at [feetY] and his size [sizePx], placed as draw places him; gives
     * back the y of the top of all he draws there (his comb, or a wing raised higher), in the canvas's pixels. The
     * curves' control points count too, so the top given is never lower than the drawn one. A clip with nothing to
     * draw at that frame gives back [feetY].
     */
    fun topOf(clip: Int, frame: Double, feetY: Float, sizePx: Float): Float {
        val evaluator = evaluatorOf(clip)
        val file = evaluator.comp
        // The frame, as draw shows it: never past the frame just before the clip's end.
        var shownAt = frame
        if (shownAt > file.frames - 0.001) {
            shownAt = file.frames - 0.001
        }
        if (shownAt < 0.0) {
            shownAt = 0.0
        }
        // The highest point of every path of the frame, in the clip's canvas pixels (each path's numbers are x, y
        // pairs, so every second number is a y).
        var highest = Double.MAX_VALUE
        for (shape in evaluator.frame(shownAt)) {
            for (path in shape.paths) {
                var index = 1
                while (index < path.coords.size) {
                    if (path.coords[index] < highest) {
                        highest = path.coords[index]
                    }
                    index = index + 2
                }
            }
        }
        if (highest == Double.MAX_VALUE) {
            return feetY
        }
        // From the clip's canvas into the stage view around his feet, as draw places the clip (only the height is
        // needed, so the point is taken at the canvas's left edge).
        val viewWidth = STAGE_WIDTH * sizePx
        val top = feetY - STAGE_FEET * sizePx
        placeOnStage(measuring, viewWidth, file.width.toFloat(), file.width > file.height)
        measuredPoint[0] = 0f
        measuredPoint[1] = highest.toFloat()
        measuring.mapPoints(measuredPoint)
        return top + measuredPoint[1]
    }

    // Draws [drawnShapes] (in a clip's canvas pixels) on [canvas], the clip's stage view put at ([left], [top]) by the
    // placing matrix.
    private fun drawPlaced(canvas: Canvas, drawnShapes: List<RigOp>, left: Float, top: Float) {
        if (drawnShapes.isEmpty()) {
            return
        }
        canvas.save()
        canvas.translate(left, top)
        canvas.concat(placing)
        shapes.draw(canvas, drawnShapes)
        canvas.restore()
    }

    /**
     * His face plays the expression [name] ("sleepy", "curious") from [now]; a [held] one repeats until released.
     * The sleepy lids blink slowly meanwhile. Gives back nothing; an unknown name plays nothing.
     */
    fun playExpression(name: String, now: Long, held: Boolean) {
        val clip = ClipFiles.faceClip(context, name)
        if (clip == null) {
            return
        }
        val slow = name == "sleepy"
        face.play(clip, now, held, slow)
    }

    /** The name of the expression his face plays now, or null. */
    val expression: String?
        get() {
            return face.playing
        }

    /** A held expression stops repeating at [now] and ends by itself. Gives back nothing. */
    fun releaseExpression(now: Long) {
        face.release(now)
    }

    /** The expression lets go of his face at once, softly, from [now]. Gives back nothing. */
    fun stopExpression(now: Long) {
        face.stop(now)
    }

    /** No random blink comes for [milliseconds] from [now] (his clip moves his eyes itself). Gives back nothing. */
    fun quietFace(now: Long, milliseconds: Long) {
        face.quiet(now, milliseconds)
    }

    // An evaluator of [clip] (a small object around the clip ClipFiles keeps; made for each drawing, so the painter
    // keeps no clip of its own and a passing clip can leave the memory).
    private fun evaluatorOf(clip: Int): RigEvaluator {
        return RigEvaluator(ClipFiles.bodyClip(context, clip))
    }

    // The shapes to draw for frame [frame] of [clip] ([frames] long), whose own shapes are [ownShapes], at [now]:
    // [ownShapes] themselves, or, just after a clip was cut short, a mix that goes from the picture where the cut came
    // to [ownShapes] in CUT_BLEND_MS. It remembers what it gives back, for the next cut.
    private fun blendedAfterCut(
        clip: Int,
        frame: Double,
        frames: Double,
        ownShapes: List<RigOp>,
        now: Long,
        animated: Boolean,
    ): List<RigOp> {
        // With the animations removed he is still: no blend, and nothing kept for one.
        if (!animated) {
            lastDrawnAt = 0L
            blendFrom = null
            return ownShapes
        }
        // A cut: the clip drawn just before was left well before its end, for another clip or an earlier frame; or a
        // new clip starts well after its own beginning (played from a later frame), so it does not join the last one.
        if (lastDrawnAt != 0L && now - lastDrawnAt <= CUT_GAP_MS) {
            val endedNormally = lastFrame >= lastFrames - CUT_END_FRAMES
            val jumped = clip != lastClip || frame < lastFrame - CUT_BACK_FRAMES
            val enteredMidway = clip != lastClip && frame > CUT_START_FRAMES
            if (jumped && (!endedNormally || enteredMidway)) {
                blendFrom = movedPicture(lastShapes, carryMatrix(lastClip, clip))
                blendClip = clip
                blendStartedAt = now
            }
        }
        // The blend that runs, carried into this clip's canvas when the clip changed during it.
        var shown = ownShapes
        val from = blendFrom
        if (from != null) {
            var carried = from
            if (blendClip != clip) {
                carried = movedPicture(from, carryMatrix(blendClip, clip))
                blendFrom = carried
                blendClip = clip
            }
            val elapsed = now - blendStartedAt
            if (elapsed >= CUT_BLEND_MS) {
                blendFrom = null
            } else {
                shown = mixPictures(carried, ownShapes, cutBlendAmount(elapsed))
            }
        }
        // Kept for the next drawing.
        lastClip = clip
        lastFrame = frame
        lastFrames = frames
        lastDrawnAt = now
        lastShapes = shown
        return shown
    }

    // The matrix that carries a picture of [fromClip] into the canvas pixels of [toClip], so that it lands where the
    // stage view would draw it (an avatar clip and a full-body clip have other canvases).
    private fun carryMatrix(fromClip: Int, toClip: Int): Affine {
        val fromFile = evaluatorOf(fromClip).comp
        val toFile = evaluatorOf(toClip).comp
        // From the first canvas into the stage view, then back out of the stage view into the second canvas.
        val carry = Matrix()
        placeOnStage(carry, CARRY_VIEW_WIDTH, fromFile.width.toFloat(), fromFile.width > fromFile.height)
        val toPlacing = Matrix()
        placeOnStage(toPlacing, CARRY_VIEW_WIDTH, toFile.width.toFloat(), toFile.width > toFile.height)
        val back = Matrix()
        toPlacing.invert(back)
        carry.postConcat(back)
        // The engine's own matrix type, from the nine values of Android's.
        val values = FloatArray(9)
        carry.getValues(values)
        return Affine(
            values[Matrix.MSCALE_X].toDouble(),
            values[Matrix.MSKEW_Y].toDouble(),
            values[Matrix.MSKEW_X].toDouble(),
            values[Matrix.MSCALE_Y].toDouble(),
            values[Matrix.MTRANS_X].toDouble(),
            values[Matrix.MTRANS_Y].toDouble(),
        )
    }
}
