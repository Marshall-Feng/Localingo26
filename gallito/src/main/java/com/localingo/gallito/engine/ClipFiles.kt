package com.localingo.gallito.engine

// ClipFiles.kt
//
// What this file does: it reads Gallito's clips (res/raw/gallito_*.json, written by the 3D pipeline) and keeps them, so
// a clip is read once and not again at every frame. A Gallito v2 clip is large (up to a few megabytes of JSON), and
// reading one takes a moment, up to about a second for the longest on a phone. So the clips are read ahead, on a
// thread of their own in the background (readAhead), and the player asks whether a clip is ready (isReady) before it
// plays it: a mood change then finds its clips already read and never stutters.
//
// It keeps two kinds of clips. The steady ones are every mood's and the hint's: they are kept for as long as the app
// runs, so a mood change never waits. The passing ones are those of his idle life (a peck, a stroll, a nap): only the
// PASSING_SIZE used last are kept, so his life does not fill the phone's memory. Only the keys the files carry are
// kept: a frame is worked out from them when it is drawn, never stored.
//
// Gallito is always drawn without his disc here (he stands on the page or in his box, never in a round disc), so an
// avatar clip, which draws its own disc, comes back without the disc's layer and without the disc's clip on his body.
// It also reads his face clips by name (the blinks and the expressions of his face layer, GallitoFace.kt; they are
// small and read at once). The clips come from res/raw only: nothing is read from anywhere else.
//
// How it fits: ClipPainter asks for every clip it draws or measures, and passes on the player's requests to read
// clips ahead. The reading thread is the module's only other thread; every function of this object may be called
// from either thread (each is @Synchronized: one thread at a time runs inside the object).

import android.content.Context
import com.localingo.gallito.R
import java.io.InputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

// How many passing clips (those of his idle life) are kept: a stroll needs up to eight at once (the turns and walks of
// both ways, and the looks he does where there is no room to stroll).
private const val PASSING_SIZE: Int = 10

// The name of the layer that draws his disc in an avatar clip.
private const val DISC_LAYER: String = "av_disc"

// The name of the layer that holds him in an avatar clip, clipped to his disc.
private const val CLIP_LAYER: String = "av_clip"

/**
 * The passing clips read so far, the most recently used last; when it holds more than PASSING_SIZE, the least recently
 * used one goes. A LinkedHashMap made with "true" as its third argument keeps its entries in the order they were last
 * used, and removeEldestEntry says when to drop the oldest.
 */
private class RecentClips : LinkedHashMap<Int, RigComp>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, RigComp>?): Boolean {
        return size > PASSING_SIZE
    }
}

/**
 * Makes the thread that reads the clips: a daemon thread (it never keeps the app's process alive) at a background
 * priority (the screen's drawing comes first).
 */
private class ReadingThreads : ThreadFactory {
    override fun newThread(task: Runnable): Thread {
        val thread = Thread(task, "Gallito clips")
        thread.isDaemon = true
        // Java's priority 4 is Android's background priority.
        thread.priority = Thread.NORM_PRIORITY - 1
        return thread
    }
}

/** Reads Gallito's clips from res/raw, ahead of time and once each, and keeps them. */
internal object ClipFiles {

    // The body clips, without his disc, by their res/raw id: the steady ones and the passing ones.
    private val steadyClips: MutableMap<Int, RigComp> = HashMap()
    private val passingClips: RecentClips = RecentClips()

    // The clips asked to be kept steady (read already or not), and the clips waiting to be read in the background.
    private val steadyWanted: MutableSet<Int> = HashSet()
    private val waiting: MutableSet<Int> = HashSet()

    // The clips whose reading failed, with the error, so it can be told on the main thread (bodyClip).
    private val broken: MutableMap<Int, Throwable> = HashMap()

    // The face clips read so far, by name (they are small and few, so all are kept).
    private val faceClips: MutableMap<String, FaceClip> = HashMap()

    // The background thread that reads clips ahead, one after the other, in the order they were asked for.
    private val reader: ExecutorService = Executors.newSingleThreadExecutor(ReadingThreads())

    /**
     * Asks for the body clips [clips] (R.raw.gallito_...) to be read in the background, in this order, after the ones
     * asked for before; [steady] true keeps them for as long as the app runs (a mood's or the hint's clips), false
     * keeps them as passing clips. A clip read already or waiting already is not read again. Takes the context that
     * gives res/raw. Gives back nothing at once; isReady says when each clip is read.
     */
    @Synchronized
    fun readAhead(context: Context, clips: IntArray, steady: Boolean) {
        // The application's context: the reading may outlast the page that asked for it.
        val appContext = context.applicationContext
        for (raw in clips) {
            if (steady) {
                steadyWanted.add(raw)
                // A passing clip read already becomes steady.
                val passing = passingClips.remove(raw)
                if (passing != null) {
                    steadyClips[raw] = passing
                }
            }
            if (isReady(raw) || waiting.contains(raw)) {
                continue
            }
            waiting.add(raw)
            reader.execute(ClipReading(appContext, raw))
        }
    }

    /** Takes a body clip; gives back true when it is read (or its reading failed: bodyClip then tells why). */
    @Synchronized
    fun isReady(raw: Int): Boolean {
        return steadyClips.containsKey(raw) || passingClips.containsKey(raw) || broken.containsKey(raw)
    }

    /**
     * The body clip [raw] (R.raw.gallito_...) without his disc. Takes the context that gives res/raw; gives back the
     * clip. A clip not read yet is read now, on the calling thread (the player reads its clips ahead, so this happens
     * only when it could not wait). Throws IllegalStateException with the clip's name when it cannot be read.
     */
    fun bodyClip(context: Context, raw: Int): RigComp {
        // The clip read already (the most common case, at every frame), or the error of a broken one.
        val kept = keptClip(context, raw)
        if (kept != null) {
            return kept
        }
        // Read now, outside the lock, so the reading thread can go on meanwhile.
        val read = readBodyClip(context, raw)
        keep(raw, read)
        return read
    }

    /**
     * The face clip [name] ("blink", "sleepy", "curious", ...): takes the context that gives res/raw; gives back the
     * clip, read the first time and kept, or null when there is no face clip of that name.
     */
    @Synchronized
    fun faceClip(context: Context, name: String): FaceClip? {
        val kept = faceClips[name]
        if (kept != null) {
            return kept
        }
        val raw = faceRawOf(name)
        if (raw == 0) {
            return null
        }
        val read = FaceClip(name, readClip(context, raw))
        faceClips[name] = read
        return read
    }

    /**
     * The three blinks of the face layer (the quick one, the double one, the slow one): takes the context that gives
     * res/raw. Throws IllegalStateException when one is missing.
     */
    fun blinks(context: Context): FaceBlinks {
        val quick = faceClip(context, "blink")
        val double = faceClip(context, "blink_double")
        val slow = faceClip(context, "blink_slow")
        if (quick == null || double == null || slow == null) {
            throw IllegalStateException("a blink face clip is missing from res/raw")
        }
        return FaceBlinks(quick, double, slow)
    }

    /** One clip read on the reading thread: [raw], with the application's [context]. */
    private class ClipReading(private val context: Context, private val raw: Int) : Runnable {
        override fun run() {
            // Read meanwhile on the main thread (it could not wait): nothing to do.
            if (ClipFiles.isReady(raw)) {
                ClipFiles.doneWaiting(raw)
                return
            }
            try {
                ClipFiles.keep(raw, ClipFiles.readBodyClip(context, raw))
            } catch (error: Throwable) {
                // A broken file (or no memory left): kept to be told on the main thread, which then stops with it.
                ClipFiles.keepBroken(raw, error)
            }
        }
    }

    // The clip [raw] when it is read, or null; throws IllegalStateException with the clip's name when its reading
    // failed.
    @Synchronized
    private fun keptClip(context: Context, raw: Int): RigComp? {
        val steady = steadyClips[raw]
        if (steady != null) {
            return steady
        }
        val passing = passingClips[raw]
        if (passing != null) {
            return passing
        }
        val error = broken[raw]
        if (error != null) {
            val name = context.resources.getResourceName(raw)
            throw IllegalStateException("the Gallito clip $name cannot be read", error)
        }
        return null
    }

    // Keeps the clip [raw], read as [clip]: steady when it was asked to be, else passing.
    @Synchronized
    private fun keep(raw: Int, clip: RigComp) {
        if (steadyWanted.contains(raw)) {
            steadyClips[raw] = clip
        } else {
            passingClips[raw] = clip
        }
        waiting.remove(raw)
    }

    // Keeps the [error] of the clip [raw], whose reading failed on the reading thread.
    @Synchronized
    private fun keepBroken(raw: Int, error: Throwable) {
        broken[raw] = error
        waiting.remove(raw)
    }

    // The clip [raw] no longer waits to be read.
    @Synchronized
    private fun doneWaiting(raw: Int) {
        waiting.remove(raw)
    }

    // Reads the body clip [raw] from res/raw, without his disc. Throws IllegalStateException with the clip's name when
    // it cannot be read.
    private fun readBodyClip(context: Context, raw: Int): RigComp {
        val whole = readClip(context, raw)
        return withoutDisc(whole)
    }

    // The res/raw id of the face clip [name], or 0 when there is none. Only the face clips this module plays are here.
    private fun faceRawOf(name: String): Int {
        when (name) {
            "blink" -> return R.raw.gallito_face_blink
            "blink_double" -> return R.raw.gallito_face_blink_double
            "blink_slow" -> return R.raw.gallito_face_blink_slow
            "sleepy" -> return R.raw.gallito_face_sleepy
            "curious" -> return R.raw.gallito_face_curious
        }
        return 0
    }

    // Reads the clip [raw] as it is in its file. Throws IllegalStateException with the clip's name when it cannot be
    // read (a broken file fails at once and says which one).
    private fun readClip(context: Context, raw: Int): RigComp {
        val text = readText(context.resources.openRawResource(raw))
        try {
            return readRig(text)
        } catch (error: Throwable) {
            val name = context.resources.getResourceName(raw)
            throw IllegalStateException("the Gallito clip $name cannot be read", error)
        }
    }

    // The clip [whole] without the layer that draws his disc and without the disc's clip on the layer that holds him,
    // so his legs show under him. A clip with no disc (his full body) comes back with the same layers.
    private fun withoutDisc(whole: RigComp): RigComp {
        val layers = ArrayList<RigLayer>()
        for (layer in whole.layers) {
            // The disc goes (no other layer hangs on it, so nothing else moves).
            if (layer.name == DISC_LAYER) {
                continue
            }
            // The layer that holds him loses its masks (the disc's outline).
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
        return RigComp(layers, whole.assets, whole.width, whole.height, whole.frameRate, whole.inPoint, whole.outPoint)
    }

    // The whole [stream] as text; the stream is closed at the end, also after a failure.
    private fun readText(stream: InputStream): String {
        val reader = stream.bufferedReader()
        try {
            return reader.readText()
        } finally {
            reader.close()
        }
    }
}
