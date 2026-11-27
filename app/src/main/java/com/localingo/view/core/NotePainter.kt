package com.localingo.view.core

// NotePainter.kt
//
// What this file does: it draws the little music-note bubbles that rise from Gallito's beak while he hums (a perch
// show). Each note starts at one beat of his sway (HUM_NOTE_FRAMES), beside his beak, on the side he sways to (or
// always on the side away from Today's speech bubble, so no note passes over its words), and rises for one second,
// drifting a little and tilting; it grows in quickly and fades out at the end, or sooner near the top of the sky (it
// never reaches the status bar). A bubble is a white round with a thin ring and a music note in his blue; at most
// three are out at once, and none flashes. The sizes follow his size, so the notes look the same on Today and on the
// smaller perches.
//
// How it fits: StageGallito asks it to draw (drawNotes) while he hums and until the last note has risen away, after
// GallitoLayer has drawn him. The colors are theme tokens (attrs_colors.xml, a value in each theme_*.xml) and the
// note is res/drawable/ic_gallito_note.xml.

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import com.localingo.R
import com.localingo.view.ui.BODY_SIZE

// How long a note rises before it is gone, in frames of the clip (60 a second).
private const val NOTE_LIFE_FRAMES: Double = 60.0

// Where a note starts and how it moves, in canvas pixels of a full-body file (1000 wide): his beak is 30 to the right
// of his feet's middle and 360 above them; a note starts 113 above the beak and 93 to its side, rises 367 and drifts
// 87 further out, swaying 20 to each side; a bubble's radius is 50.
private const val BEAK_RIGHT: Float = 30f
private const val BEAK_ABOVE_FEET: Float = 360f
private const val START_ABOVE_BEAK: Float = 113f
private const val START_BESIDE_BEAK: Float = 93f
private const val RISE: Float = 367f
private const val DRIFT: Float = 87f
private const val SWAY: Float = 20f
private const val RADIUS: Float = 50f

// The ring's width, in dp.
private const val RING_WIDTH_DP: Float = 1.5f

/** Draws the humming's music-note bubbles; [context] gives the colors, the note and the screen's density. */
class NotePainter(private val context: Context) {

    private val fill: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val note: Drawable

    init {
        fill.style = Paint.Style.FILL
        ring.style = Paint.Style.STROKE
        ring.strokeWidth = RING_WIDTH_DP * context.resources.displayMetrics.density
        // The note's own copy, so its fading does not change the drawable elsewhere.
        val drawable = context.getDrawable(R.drawable.ic_gallito_note)
        if (drawable == null) {
            throw IllegalStateException("The music note drawable is missing.")
        }
        note = drawable.mutate()
    }

    /**
     * Draws on [canvas] (the layer's pixels) the notes that are out [framesIntoHum] frames after the humming started,
     * for Gallito with his feet at ([feetX], [feetY]) and the size [sizePx] (the diameter of the disc he would have).
     * A note whose frame comes at or after [endedAtFrame] (where the humming ended) never starts. [onlySide] is 0 for
     * notes on the right and the left in turn, or 1 (right) or -1 (left) for every note on that side. A note fades out
     * before its top reaches [skyTop] (the top of the free sky, under the status bar). Gives back true while a note is
     * out or still to come, false when all are gone.
     */
    fun draw(canvas: Canvas, framesIntoHum: Double, endedAtFrame: Double, onlySide: Float, skyTop: Float, feetX: Float,
             feetY: Float, sizePx: Float): Boolean {
        // Canvas pixels of a full-body file to the layer's pixels.
        val unit = BODY_SIZE * sizePx / 1000f
        val beakX = feetX + BEAK_RIGHT * unit
        val beakY = feetY - BEAK_ABOVE_FEET * unit
        // The notes start on the right and the left in turn, as he sways, unless they keep to one side.
        var side = 1f
        var anyLeft = false
        for (start in HUM_NOTE_FRAMES) {
            if (start < endedAtFrame) {
                val age = framesIntoHum - start
                if (age <= NOTE_LIFE_FRAMES) {
                    anyLeft = true
                }
                if (age >= 0.0 && age <= NOTE_LIFE_FRAMES) {
                    var noteSide = side
                    if (onlySide != 0f) {
                        noteSide = onlySide
                    }
                    drawOne(canvas, age.toFloat(), noteSide, skyTop, beakX, beakY, unit)
                }
            }
            side = -side
        }
        return anyLeft
    }

    // One note [age] frames after it started, on the [side] (1 right, -1 left) of the beak at ([beakX], [beakY]),
    // fading before it reaches [skyTop]; [unit] is the layer's pixels for one canvas pixel.
    private fun drawOne(canvas: Canvas, age: Float, side: Float, skyTop: Float, beakX: Float, beakY: Float,
                        unit: Float) {
        val progress = age / NOTE_LIFE_FRAMES.toFloat()
        // Where it is: rising, drifting out to its side, swaying a little.
        val sway = SWAY * Math.sin(age / 9.0).toFloat()
        val x = beakX + (side * (START_BESIDE_BEAK + DRIFT * progress) + sway) * unit
        val y = beakY - (START_ABOVE_BEAK + RISE * progress) * unit
        // How big: it grows in over its first 12 frames.
        var grown = age / 12f
        if (grown > 1f) {
            grown = 1f
        }
        val radius = RADIUS * unit * (0.55f + 0.45f * grown)
        // How clear: it fades in over its first 8 frames and out over its last third.
        var opacity = 1f
        if (age < 8f) {
            opacity = age / 8f
        }
        if (progress > 0.65f) {
            opacity = (1f - progress) / 0.35f
        }
        // Near the top of the sky it fades out over one radius, so it never reaches the status bar.
        val roomAbove = (y - radius - skyTop) / radius
        if (roomAbove < 1f) {
            var nearTop = roomAbove
            if (nearTop < 0f) {
                nearTop = 0f
            }
            opacity = opacity * nearTop
        }
        if (opacity <= 0f) {
            return
        }
        val alpha = (255f * opacity).toInt()
        // The bubble: a white round with a thin ring.
        fill.color = context.getColor(R.color.gallito_note_fill)
        fill.alpha = alpha
        ring.color = context.getColor(R.color.gallito_note_ring)
        ring.alpha = alpha
        canvas.drawCircle(x, y, radius, fill)
        canvas.drawCircle(x, y, radius, ring)
        // The note inside it, tilting a little toward its side.
        val tilt = side * 8f * Math.sin(age / 14.0).toFloat()
        val half = radius * 0.667f
        canvas.save()
        canvas.rotate(tilt, x, y)
        note.setBounds((x - half).toInt(), (y - half).toInt(), (x + half).toInt(), (y + half).toInt())
        note.alpha = alpha
        note.draw(canvas)
        canvas.restore()
    }
}
