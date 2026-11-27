package com.localingo.view.core

// SystemBars.kt
//
// What this file does: it keeps the window's content clear of the system bars and the keyboard. The app is drawn edge to
// edge (targetSdk 35 and later), so the content would otherwise sit behind the status bar at the top and the gesture or
// navigation bar at the bottom. The window root is padded at the top and the sides, and the screen container at the
// bottom by the system's bottom bar. When the keyboard is open, the root takes its whole height as padding and the
// container adds nothing, so the text box being typed in stays above it.
//
// How it fits: MainActivity makes one for its window (the root and the screen container) and calls attach.

import android.view.View
import android.view.WindowInsets
import kotlin.math.max

/** The paddings of the window's [root] and its screen [container] by the system bars and the keyboard. */
class SystemBars(private val root: View, private val container: View) {

    // The last insets the system gave: the bars (with the display cutout) at the four sides, and the keyboard's height.
    private var left: Int = 0
    private var top: Int = 0
    private var right: Int = 0
    private var barsBottom: Int = 0
    private var keyboard: Int = 0

    /**
     * Starts listening to the system's insets. Call it once, on the window's content, after the two views are in it.
     */
    fun attach() {
        // The listener is given the view and the system's insets, and gives back what is left of the insets.
        root.setOnApplyWindowInsetsListener({ _, insets ->
            // systemBars() is the status bar, the navigation bar and the caption bar; displayCutout() is a camera hole
            // or notch. "or" combines the two kinds.
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            left = bars.left
            top = bars.top
            right = bars.right
            barsBottom = bars.bottom
            keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
            applyPaddings()
            // The insets are used up here, so the children do not pad by them a second time.
            WindowInsets.CONSUMED
        })
    }

    // Sets the paddings from the last insets.
    private fun applyPaddings() {
        // The keyboard's area includes the bottom bar's, so it is open when it is taller than the bar.
        val keyboardOpen = keyboard > barsBottom
        var bottom = barsBottom
        if (keyboardOpen) {
            bottom = 0
        }
        if (keyboardOpen) {
            root.setPadding(left, top, right, max(keyboard, barsBottom))
        } else {
            root.setPadding(left, top, right, 0)
        }
        container.setPadding(0, 0, 0, bottom)
    }
}
