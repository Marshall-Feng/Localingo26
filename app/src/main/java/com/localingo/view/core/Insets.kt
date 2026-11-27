package com.localingo.view.core

// Insets.kt
//
// What this file does: it keeps a view's content out from under the system bars and the keyboard. With targetSdk 35
// and later Android draws the app edge to edge, which means behind the status bar at the top and the navigation bar at
// the bottom (and behind a camera cutout). A view that should stay clear of them pads itself by the size of those
// areas. When the keyboard is open the bottom padding is the keyboard's height, so the text box being typed in stays
// above it.
//
// How it fits: MainActivity pads the start problem screen with it; the main window uses SystemBars (SystemBars.kt),
// which also gives the bottom area to the tab bar.

import android.view.View
import android.view.WindowInsets
import kotlin.math.max

/**
 * Pads [view] by the system bars, the display cutout and the keyboard, and keeps the padding right when they change
 * (rotation, hiding the bars, a different navigation mode, the keyboard opening). Call it once on the root view of the
 * window.
 */
fun padBySystemBars(view: View) {
    // The listener is given the view and the system's insets, and gives back what is left of the insets.
    view.setOnApplyWindowInsetsListener({ padded, insets ->
        // systemBars() is the status bar, the navigation bar and the caption bar; displayCutout() is the area of a
        // camera hole or notch. The two are combined with "or" because the call takes the sum of both kinds.
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        // The keyboard's area includes the navigation bar's, so the larger of the two is the room to keep free at the
        // bottom.
        val keyboard = insets.getInsets(WindowInsets.Type.ime())
        padded.setPadding(bars.left, bars.top, bars.right, max(bars.bottom, keyboard.bottom))
        // CONSUMED says the insets are used up here, so the children of this view do not pad by them a second time.
        WindowInsets.CONSUMED
    })
}
