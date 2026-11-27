package com.localingo.view.core

// FlightMove.kt
//
// What this file does: it is Gallito's playful flight as an idle move of the living stage. When the director picks it on a calm moment, Gallito takes off from his perch, swoops low across the
// open sky above his card, loops the loop and lands back, in about 3 seconds; Today's bubble fades while he is in the
// air. He never goes in front of the card. A touch sends him straight home; a tap on him startles him first. Feathers
// fall as he takes off, at the top of the loop and when he is startled.
//
// How it fits: StageGallito registers it in its list of moves. Core's FlightPlan and FlightMotion plan and play the
// flight; this file turns the stage's spots into a FlightPlace and a flight's moments into the layer's MoveFrames (the
// clips of res/raw, made by gallito3d/clips/flight.py). The layer draws him and the feathers.

import android.content.Context
import android.graphics.Canvas
import com.localingo.R
import com.localingo.model.app.rig.FlightClip
import com.localingo.model.app.rig.FlightMotion
import com.localingo.model.app.rig.FlightPlace
import com.localingo.model.app.rig.flightFits

// The least time between two flights, in milliseconds.
private const val FLIGHT_GAP_MS: Long = 120_000L

/** Gallito's playful flight; [context] gives the screen's density. */
class FlightMove(context: Context) : GallitoMove {

    override val name: String = "flight"
    override val gapMs: Long = FLIGHT_GAP_MS
    override val oncePerDay: Boolean = false

    // How many of the layer's pixels a dp is.
    private val dp: Double = context.resources.displayMetrics.density.toDouble()

    // The flight that plays, or null.
    private var motion: FlightMotion? = null

    /** True when the swoop and loop fits the sky above his card. */
    override fun ready(stage: StageSpots): Boolean {
        return flightFits(placeOf(stage))
    }

    /** Starts a flight at [now] from his perch on [stage]; [celebrate] when a screen's work is done. */
    override fun start(now: Long, stage: StageSpots, celebrate: Boolean) {
        val flight = FlightMotion(placeOf(stage))
        flight.start(now, celebrate)
        motion = flight
    }

    /** The flight's moment at [now] as the layer draws it; null when he is back on his perch. */
    override fun frame(now: Long): MoveFrame? {
        val flight = motion
        if (flight == null) {
            return null
        }
        val moment = flight.frameAt(now)
        if (moment == null) {
            motion = null
            return null
        }
        return MoveFrame(
            raw = rawOf(moment.clip),
            frame = moment.clipFrame,
            feetX = moment.feetX.toFloat(),
            feetY = moment.feetY.toFloat(),
            sizePx = moment.size.toFloat(),
            mirrored = moment.mirrored,
            rotation = moment.rotation.toFloat(),
            expression = moment.expression,
            faceQuiet = moment.faceQuiet,
            bubbleAway = moment.bubbleAway,
            featherDrops = moment.featherDrops,
        )
    }

    /** A flight draws nothing of its own: its feathers are the layer's. */
    override fun drawExtras(canvas: Canvas, now: Long, under: Boolean) {
    }

    /** A flight keeps no touch: every touch goes to the app and sends him home. */
    override fun takesTouch(x: Float, y: Float): Boolean {
        return false
    }

    /** A touch at [now] sends him home; [onHim] when it hit him (a startled flip first). */
    override fun interrupt(now: Long, x: Float, y: Float, onHim: Boolean) {
        val flight = motion
        if (flight != null) {
            flight.interrupt(now, onHim)
        }
    }

    /** Ends the flight at once (a screen change, the layer hidden, animations removed). */
    override fun cancel() {
        val flight = motion
        if (flight != null) {
            flight.cancel()
        }
        motion = null
    }

    // The stage as the flight plans it: his perch (his feet and size) and the sky above his card, in the layer's pixels.
    private fun placeOf(stage: StageSpots): FlightPlace {
        return FlightPlace(
            stage.perchX.toDouble(), stage.perchY.toDouble(), stage.sizePx.toDouble(),
            stage.sky.left.toDouble(), stage.sky.top.toDouble(), stage.sky.right.toDouble(), stage.sky.bottom.toDouble(),
            dp,
        )
    }

    // The file of res/raw that plays [clip].
    private fun rawOf(clip: FlightClip): Int {
        return when (clip) {
            FlightClip.TAKEOFF -> R.raw.gallito_flight_takeoff
            FlightClip.FLAP -> R.raw.gallito_flight_flap
            FlightClip.GLIDE -> R.raw.gallito_flight_glide
            FlightClip.LAND -> R.raw.gallito_flight_land
        }
    }
}
