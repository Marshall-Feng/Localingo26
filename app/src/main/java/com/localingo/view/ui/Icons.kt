package com.localingo.view.ui

// Icons.kt
//
// What this file does: it gives one small helper for the icons that code puts beside a text (the check of a chosen
// chip, the icon of a tag). The icon files are Material Icons vector drawables (res/drawable/ic_*.xml); a layout uses
// them with android:src, and code uses this.
//
// How it fits: ChipRow and LabelChip call iconDrawable; screens may too.

import android.content.Context
import android.graphics.drawable.Drawable

/**
 * A fresh copy of the icon [icon] (a drawable resource) of the size [size] (a dimension resource: 16, 18 or 24 dp),
 * tinted with the color or color state list [tint] (a color resource), made with [context]. A copy ("mutate"), so
 * tinting or resizing it does not change the icon where it is used elsewhere. Throws IllegalStateException when the
 * drawable does not exist (a missing icon should show at once, not as a blank space).
 */
fun iconDrawable(context: Context, icon: Int, size: Int, tint: Int): Drawable {
    val pixels = context.resources.getDimensionPixelSize(size)
    val found = context.getDrawable(icon)
    if (found == null) {
        throw IllegalStateException("the icon drawable is missing")
    }
    val drawable = found.mutate()
    // Bounds in pixels: a compound drawable of a text view is drawn at the bounds it has.
    drawable.setBounds(0, 0, pixels, pixels)
    drawable.setTintList(context.getColorStateList(tint))
    return drawable
}
