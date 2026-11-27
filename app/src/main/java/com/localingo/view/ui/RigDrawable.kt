package com.localingo.view.ui

// RigDrawable.kt
//
// What this file does: it is a Drawable that shows one frame of a Gallito file through the rig engine (model/app/rig),
// and the small cache of files read from res/raw (or their orange copies in a debug build, see GallitoColorFiles.kt).
// Its size is the file's canvas (2000 x 1500 for a file in his disc, 1000 x 1000 for his full body), so DiscCrop.kt and
// the ImageView's scale types place it; when the file changes size, the ImageView updates its bounds on invalidateSelf
// (ImageView compares the intrinsic size).
//
// How it fits: GallitoPlayer sets its file and its frame, and GallitoView (an ImageView) shows it. GallitoLayer reads
// the full-body file through the same cache. On the living stage Gallito stands on a card without his disc, so
// fileOnStage gives an avatar file without its disc layer.

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import com.localingo.model.app.rig.Pose
import com.localingo.model.app.rig.RigComp
import com.localingo.model.app.rig.RigEvaluator
import com.localingo.model.app.rig.RigLayer
import com.localingo.model.app.rig.readRig

// How many files the cache keeps (a mood uses up to three).
private const val CACHE_SIZE: Int = 12

/**
 * The files read so far, the most recently used last; when it holds more than CACHE_SIZE, the least recently used one
 * goes. A LinkedHashMap made with "true" as its third argument keeps its entries in the order they were last used, and
 * removeEldestEntry says when to drop the oldest.
 */
private class RecentFiles : LinkedHashMap<Int, RigComp>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, RigComp>?): Boolean {
        return size > CACHE_SIZE
    }
}

// The one cache of the app (used from the main thread only), and the same for the files without his disc.
private val files: RecentFiles = RecentFiles()
private val filesOnStage: RecentFiles = RecentFiles()

// The name of the layer that draws his disc in an avatar file.
private const val DISC_LAYER: String = "av_disc"

// The name of the layer that holds him in an avatar file, clipped to his disc.
private const val CLIP_LAYER: String = "av_clip"

/** One frame of a Gallito file, as a Drawable. */
class RigDrawable : Drawable() {

    private val painter: RigCanvas = RigCanvas()
    private var evaluator: RigEvaluator? = null

    /** The file shown, or null before the first one. */
    var comp: RigComp? = null
        private set

    /** The frame shown (counted from the file's first frame); setting it redraws. */
    var frame: Double = 0.0
        set(value) {
            field = value
            invalidateSelf()
        }

    /** Computed channels drawn over the file's own (a reach, a flight); empty for a plain clip. */
    var pose: Pose = Pose()

    /** The color of his disc, painted in place of the file's own disc color (RigCanvas.discColor); null keeps it. */
    var discColor: Int?
        get() {
            return painter.discColor
        }
        set(value) {
            painter.discColor = value
            invalidateSelf()
        }

    // The opacity the view gives (0 to 255): GallitoView's imageAlpha, 0 while he is out guiding and his disc is empty.
    private var opacity: Int = 255

    /** Shows [file] from now on. */
    fun show(file: RigComp) {
        comp = file
        evaluator = RigEvaluator(file)
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val shown = comp
        val rig = evaluator
        if (shown == null || rig == null || opacity == 0) {
            return
        }
        // The last frame of a part is its out point, where the file's layers end: the frame just before it is shown.
        val at = frame.coerceIn(0.0, shown.frames - 0.001)
        // Partly transparent: drawn on a layer that is then laid down at that opacity (one fade for all his parts).
        if (opacity < 255) {
            canvas.saveLayerAlpha(
                bounds.left.toFloat(),
                bounds.top.toFloat(),
                bounds.right.toFloat(),
                bounds.bottom.toFloat(),
                opacity,
            )
        } else {
            canvas.save()
        }
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / shown.width.toFloat(), bounds.height() / shown.height.toFloat())
        painter.draw(canvas, rig.frame(at, pose))
        canvas.restore()
    }

    // The file's canvas size, or -1 (no size) before the first file.
    override fun getIntrinsicWidth(): Int {
        val shown = comp
        if (shown == null) {
            return -1
        }
        return shown.width.toInt()
    }

    override fun getIntrinsicHeight(): Int {
        val shown = comp
        if (shown == null) {
            return -1
        }
        return shown.height.toInt()
    }

    override fun setAlpha(alpha: Int) {
        opacity = alpha
        invalidateSelf()
    }

    override fun getAlpha(): Int {
        return opacity
    }

    // The view never tints him through the drawable.
    override fun setColorFilter(colorFilter: ColorFilter?) {
    }

    // Android asks every Drawable this; it is deprecated, and the answer is "partly transparent".
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int {
        return PixelFormat.TRANSLUCENT
    }

    // A "companion object" holds functions of the class itself; a caller writes RigDrawable.file(...).
    companion object {

        /**
         * The Gallito file [raw] of res/raw, read once and kept (main thread only). Throws IllegalStateException with
         * the file's name when it cannot be read.
         */
        fun file(context: Context, raw: Int): RigComp {
            val kept = files[raw]
            if (kept != null) {
                return kept
            }
            // The whole file as text, in the colors chosen in Developer options (GallitoColorFiles.kt).
            val text = GallitoColorFiles.clipText(context, raw)
            val read: RigComp
            try {
                read = readRig(text)
            } catch (error: Throwable) {
                val name = context.resources.getResourceName(raw)
                throw IllegalStateException("the Gallito file $name cannot be read", error)
            }
            files[raw] = read
            return read
        }

        /**
         * The Gallito file [raw] without the layer that draws his disc and without the disc's clip, for the living
         * stage, where he stands on a card (main thread only). A file with no disc (his full body) comes back as it is.
         */
        fun fileOnStage(context: Context, raw: Int): RigComp {
            val kept = filesOnStage[raw]
            if (kept != null) {
                return kept
            }
            val whole = file(context, raw)
            // Every root layer but the disc (no other layer hangs on it, so nothing else moves), and the disc's clip
            // taken off the layer that holds him, so his legs show under him on the card.
            val layers = ArrayList<RigLayer>()
            for (layer in whole.layers) {
                if (layer.name == DISC_LAYER) {
                    continue
                }
                if (layer.name == CLIP_LAYER) {
                    layers.add(
                        RigLayer(
                            layer.index, layer.name, layer.type, layer.parent, layer.inPoint, layer.outPoint,
                            layer.transform, layer.shapes, emptyList(), layer.ref, layer.width, layer.height,
                        ),
                    )
                    continue
                }
                layers.add(layer)
            }
            val made = RigComp(
                layers, whole.assets, whole.width, whole.height, whole.frameRate, whole.inPoint, whole.outPoint,
            )
            filesOnStage[raw] = made
            return made
        }
    }
}
