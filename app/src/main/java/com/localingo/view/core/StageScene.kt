package com.localingo.view.core

// StageScene.kt
//
// What this file does: it shows the one scene that every screen floats over (the chosen design "C. Living stage",
// and its scene "Clay shelf"): a sky with clay clouds and a clay sun, and a sand shelf with a pot and books
// on it. The style work paints it (StageSceneDrawable); this view says where its parts are and moves them. The shelf's
// top edge is always the shown card's top edge, where Gallito stands, so it rises and falls with the card (300 dp on
// Today, 185 dp elsewhere). On a tab change the scene slides with the cards: the pot and books one step per tab, the
// clouds and the sun half as far. Both moves take as long as the cards'
// and happen at once with the phone's "Remove animations". The sky runs up behind the status bar. Its colors follow
// the phone's clock, looked at again whenever the scene is shown. The scene is decoration: a screen reader skips it,
// and it takes no touch.
//
// How it fits: main_activity.xml puts it behind the screen container (and lets it draw into the status bar's
// padding); ScreenHost calls moveTo on every change of screen. The painting and its colors are the style work's
// (StageSceneDrawable, StageColors), the sizes are in dimens.xml.

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import com.localingo.R
import com.localingo.view.ui.Motion
import com.localingo.view.ui.StageSceneDrawable

/**
 * The scene. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the attributes of a
 * layout).
 */
class StageScene @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    // The painting. It has no callback, so it never asks for a redraw itself: this view redraws after each change.
    private val scene: StageSceneDrawable = StageSceneDrawable(context)

    // Where the shelf's top edge is, in this view's pixels (the shown card's top edge), and how far the scene has slid
    // (the things on the shelf; the sky moves half of it).
    private var line: Float = resources.getDimension(R.dimen.stage_tile_top)
    private var slide: Float = 0f

    // The move that runs now, or null.
    private var moving: ValueAnimator? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * Moves the shelf's top edge to [cardTop] (the shown card's top edge, in this view's pixels) and the scene to the
     * tab with the index [tabIndex]; over the time of a change when [animate] is true and animations are on, else at
     * once. A move that runs is replaced, from where it is.
     */
    fun moveTo(cardTop: Float, tabIndex: Int, animate: Boolean) {
        val running = moving
        if (running != null) {
            running.cancel()
            moving = null
        }
        val targetLine = cardTop
        val targetSlide = tabIndex * resources.getDimension(R.dimen.stage_pan_shelf)
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            line = targetLine
            slide = targetSlide
            applyToScene()
            return
        }
        // One clock for both moves, from where they are now to where they go.
        val fromLine = line
        val fromSlide = slide
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = StageGeometry.CHANGE_MS
        animator.interpolator = Motion.STANDARD
        animator.addUpdateListener({ update ->
            val fraction = update.animatedValue as Float
            line = fromLine + (targetLine - fromLine) * fraction
            slide = fromSlide + (targetSlide - fromSlide) * fraction
            applyToScene()
        })
        moving = animator
        animator.start()
    }

    // Gives the painting its size and its two places, then redraws. The painting starts at the top of the window: this
    // view starts under the status bar (its top in the window's padded root), so the painting reaches that far above
    // it, and the shelf's line is measured from the painting's top.
    private fun applyToScene() {
        val above = top
        scene.setBounds(0, -above, width, height)
        scene.setStageLine(above + line)
        scene.setSlide(slide)
        invalidate()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        applyToScene()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        scene.draw(canvas)
    }

    // Shown again (the app came back to the front): the colors follow the phone's clock.
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) {
            scene.refreshTimeOfDay()
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        val running = moving
        if (running != null) {
            running.cancel()
            moving = null
        }
        super.onDetachedFromWindow()
    }
}
