package com.localingo.view.core

// PerchShows.kt
//
// What this file does: it says what each of Gallito's perch shows plays: the clip of
// his 3D model for each one, the frame of the sneeze where a feather pops loose, and the frames of the humming where a
// music note starts to rise from his beak. A perch show is a short move on his perch that the director picks now and
// then in place of a small idle; every clip starts and ends on his rest pose, like the look, the peck and the preen.
//
// How it fits: StageGallito plays a show when the director (core GallitoDirector) says Next.Show, drops the sneeze's
// feather at SNEEZE_FEATHER_FRAME and has NotePainter draw the humming's notes from HUM_NOTE_FRAMES. The clips and the
// frame numbers come from the pipeline (gallito3d/clips/idle.py: SNEEZE_FRAME and NOTE_FRAMES); change them in both
// places.

import com.localingo.R
import com.localingo.model.app.rig.PerchShow

/** The frame of the sneeze's clip where one feather pops loose from his body (SNEEZE_FRAME in idle.py). */
const val SNEEZE_FEATHER_FRAME: Double = 25.0

/** The frames of the humming's clip where a music note starts to rise from his beak (NOTE_FRAMES in idle.py). */
val HUM_NOTE_FRAMES: List<Double> = listOf(23.0, 45.0, 67.0, 89.0, 111.0, 133.0)

/** The clip (R.raw.gallito_idle_...) that the perch show [show] plays. */
fun clipOfShow(show: PerchShow): Int {
    return when (show) {
        PerchShow.YAWN -> R.raw.gallito_idle_yawn
        PerchShow.SHAKE_OFF -> R.raw.gallito_idle_shake
        PerchShow.ONE_LEG -> R.raw.gallito_idle_balance
        PerchShow.NOD_OFF -> R.raw.gallito_idle_nod
        PerchShow.SNEEZE -> R.raw.gallito_idle_sneeze
        PerchShow.HUM -> R.raw.gallito_idle_hum
    }
}
