package com.localingo.view.ui

// StepBar.kt
//
// What this file does: it is the bar of steps under a page header (Figma: the three parts of the check-in, the four of
// a practice set). It draws a number of rounded parts side by side with a small gap. A part that is done is a little
// terracotta key: lighter at the top, on a darker line. A part still to come is pressed into the page: the pale track
// color with a darker band along its top. It decides nothing: a screen calls show. A layout can set app:steps and
// app:done to show it in the Layout Editor.
//
// How it fits: AppHeader holds one under its title; screens may use one alone.

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.localingo.R

/**
 * The bar of steps. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the attributes
 * of a layout).
 */
class StepBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    // How many parts, and how many of them are done.
    private var steps: Int = 0
    private var done: Int = 0

    // The paints. A part that is done: its darker line (doneLedge) and its face (doneFace, a gradient from top to
    // bottom, made in onSizeChanged when the height is known). A part still to come: its darker band (trackBand) and
    // its face (trackFace). The colors are the design's names.
    private val doneLedge: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val doneFace: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackBand: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackFace: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // The space between two parts, and how deep the darker line or band is.
    private val gap: Float = resources.getDimension(R.dimen.gap_s) * 0.75f
    private val band: Float = resources.getDimension(R.dimen.sunk_band)

    init {
        doneLedge.color = context.getColor(R.color.key_main_ledge)
        doneFace.color = context.getColor(R.color.accent)
        trackBand.color = context.getColor(R.color.track_sunk)
        trackFace.color = context.getColor(R.color.track)
        // The layout may give the numbers (app:steps, app:done) so that the Layout Editor shows a bar. The attributes
        // are given back to Android (recycle) however the reading ends.
        val given = context.obtainStyledAttributes(attrs, R.styleable.StepBar)
        try {
            steps = given.getInt(R.styleable.StepBar_steps, 0)
            done = given.getInt(R.styleable.StepBar_done, 0)
        } finally {
            given.recycle()
        }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Shows a bar of [steps] parts with the first [done] filled. No parts (steps 0) hides the bar. */
    fun show(steps: Int, done: Int) {
        this.steps = steps
        this.done = done
        if (steps > 0) {
            visibility = VISIBLE
        } else {
            visibility = GONE
        }
        invalidate()
    }

    // When the bar gets its size, the face of a done part gets its gradient: the light terracotta at the top, the
    // terracotta just above the darker line.
    override fun onSizeChanged(newWidth: Int, newHeight: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(newWidth, newHeight, oldWidth, oldHeight)
        val light = context.getColor(R.color.accent)
        val dark = context.getColor(R.color.key_main_top)
        val gradient = LinearGradient(0f, 0f, 0f, newHeight - band, light, dark, Shader.TileMode.CLAMP)
        doneFace.shader = gradient
    }

    override fun onDraw(canvas: Canvas) {
        if (steps <= 0) {
            return
        }
        // Each part has the same width: the free width minus the gaps, shared.
        val part = (width - gap * (steps - 1)) / steps
        val radius = height / 2f
        val bottom = height.toFloat()
        for (index in 0 until steps) {
            val left = index * (part + gap)
            val right = left + part
            if (index < done) {
                // Done: the darker line fills the part, and the face covers all of it but the line at the bottom.
                canvas.drawRoundRect(RectF(left, 0f, right, bottom), radius, radius, doneLedge)
                canvas.drawRoundRect(RectF(left, 0f, right, bottom - band), radius, radius, doneFace)
            } else {
                // Still to come: the darker band fills the part, and the face covers all of it but the band at the top.
                canvas.drawRoundRect(RectF(left, 0f, right, bottom), radius, radius, trackBand)
                canvas.drawRoundRect(RectF(left, band, right, bottom), radius, radius, trackFace)
            }
        }
    }
}
