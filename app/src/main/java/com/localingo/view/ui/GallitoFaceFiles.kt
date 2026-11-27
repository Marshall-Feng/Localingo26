package com.localingo.view.ui

// GallitoFaceFiles.kt
//
// What this file does: it names Gallito's face clips (res/raw/gallito_face_<name>.json: his expressions and blinks,
// written by the pipeline's gallito3d/clips/face.py) and reads each one once, in the colors chosen in Developer options
// (GallitoColorFiles.kt). The names are the ones every session uses: "squint", "surprise", "surprise_quick", "happy",
// "happy_quick", "happy_blush", "wink", "sleepy", "listen", "curious", "puff", "chew", "mouthful", and the blinks
// "blink", "blink_double", "blink_slow".
//
// How it fits: StageGallito asks it for a face clip by name (its own expressions, a screen's, an idle move's) and for
// the blinks of its face layer (core GallitoFace). The files are kept here, apart from RigDrawable's small cache of
// body clips, so a face does not push a body clip out of it.

import android.content.Context
import com.localingo.R
import com.localingo.model.app.rig.FaceBlinks
import com.localingo.model.app.rig.FaceClip
import com.localingo.model.app.rig.readRig

/** Gallito's face clips, by name. */
object GallitoFaceFiles {

    // The face clips read so far, by name (used from the main thread only).
    private val clips: MutableMap<String, FaceClip> = HashMap()

    /** The res/raw file of the face clip [name], or 0 when there is none. */
    fun rawOf(name: String): Int {
        return when (name) {
            "blink" -> R.raw.gallito_face_blink
            "blink_double" -> R.raw.gallito_face_blink_double
            "blink_slow" -> R.raw.gallito_face_blink_slow
            "squint" -> R.raw.gallito_face_squint
            "surprise" -> R.raw.gallito_face_surprise
            "surprise_quick" -> R.raw.gallito_face_surprise_quick
            "happy" -> R.raw.gallito_face_happy
            "happy_quick" -> R.raw.gallito_face_happy_quick
            "happy_blush" -> R.raw.gallito_face_happy_blush
            "wink" -> R.raw.gallito_face_wink
            "sleepy" -> R.raw.gallito_face_sleepy
            "listen" -> R.raw.gallito_face_listen
            "curious" -> R.raw.gallito_face_curious
            "puff" -> R.raw.gallito_face_puff
            "chew" -> R.raw.gallito_face_chew
            "mouthful" -> R.raw.gallito_face_mouthful
            else -> 0
        }
    }

    /** The face clip [name], read the first time it is asked for; null when there is no such clip. */
    fun clip(context: Context, name: String): FaceClip? {
        val kept = clips[name]
        if (kept != null) {
            return kept
        }
        val raw = rawOf(name)
        if (raw == 0) {
            return null
        }
        // The whole file as text, in the colors chosen in Developer options (GallitoColorFiles.kt).
        val text = GallitoColorFiles.clipText(context, raw)
        val read = FaceClip(name, readRig(text))
        clips[name] = read
        return read
    }

    /** The three blinks of the face layer: the quick one, the double one and the slow one. */
    fun blinks(context: Context): FaceBlinks {
        val quick = clip(context, "blink")
        val double = clip(context, "blink_double")
        val slow = clip(context, "blink_slow")
        if (quick == null || double == null || slow == null) {
            throw IllegalStateException("a blink face clip is missing from res/raw")
        }
        return FaceBlinks(quick, double, slow)
    }
}
