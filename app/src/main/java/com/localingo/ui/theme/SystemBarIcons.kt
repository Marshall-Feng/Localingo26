package com.localingo.ui.theme

// ui/theme/SystemBarIcons.kt
//
// Theme plumbing: how Compose reads the XML themes; treat as a black box. A page never needs to open ui/theme/: it
// reads its text styles with rememberAppText(), a color with colorResource(R.color.<name>), and draws with the
// parts of ui/ (ClayKey, Card, Chip, ...). Every color, font and shape itself lives in res/values/theme_*.xml.
//
// What this file does: it sets the color of the icons in the status bar (the clock, the battery) and the navigation
// bar: dark icons over a light theme, light icons over a dark one. The app draws behind both bars, so the icons must
// match the theme's page color. Each theme file says which it wants (android:windowLightStatusBar and
// android:windowLightNavigationBar).
//
// How it fits: MainActivity calls it inside AppTheme, so a new theme sets the icons again at once.

import android.content.Context
import android.view.Window
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext

/** Gives the status bar and the navigation bar of [window] the icon color of the theme it is drawn in. */
@Composable
fun SystemBarIcons(window: Window) {
    // What the theme asks for: true means dark icons (for a light page).
    val context: Context = LocalContext.current
    val darkStatusIcons: Boolean = readThemeBoolean(context, android.R.attr.windowLightStatusBar)
    val darkNavigationIcons: Boolean = readThemeBoolean(context, android.R.attr.windowLightNavigationBar)

    // SideEffect runs after each drawing, outside Compose, where the window may be changed.
    SideEffect {
        setBarIcons(window, darkStatusIcons, darkNavigationIcons)
    }
}

// Tells [window]'s bars to show dark icons ([darkStatusIcons], [darkNavigationIcons]) or light ones.
private fun setBarIcons(window: Window, darkStatusIcons: Boolean, darkNavigationIcons: Boolean) {
    val controller: WindowInsetsController? = window.insetsController
    if (controller == null) {
        return
    }
    // The two settings are bits of one number: "or" turns a bit on. The mask says which bits this call changes.
    var appearance: Int = 0
    if (darkStatusIcons) {
        appearance = appearance or WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
    }
    if (darkNavigationIcons) {
        appearance = appearance or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
    }
    val mask: Int =
        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
    controller.setSystemBarsAppearance(appearance, mask)
}
