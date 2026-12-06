package com.localingo.ui.theme

// ui/theme/WindowBackground.kt
//
// Theme plumbing: how Compose reads the XML themes; treat as a black box. A page never needs to open ui/theme/: it
// reads its text styles with rememberAppText(), a color with colorResource(R.color.<name>), and draws with the
// parts of ui/ (ClayKey, Card, Chip, ...). Every color, font and shape itself lives in res/values/theme_*.xml.
//
// What this file does: it paints the page behind every screen in the theme's colors (bg_window.xml: Clay's cream page
// with a warm wash at its top), over the whole window, also behind the status bar and the navigation bar.
//
// How it fits: MainActivity puts the pages inside it, inside AppTheme, so a new theme repaints it at once.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.localingo.R

/** Paints the theme's page over the whole window and draws [content] on it. */
@Composable
fun WindowBackground(content: @Composable () -> Unit) {
    val page: Drawable = rememberDrawable(R.drawable.bg_window)
    Box(modifier = Modifier.fillMaxSize().drawableBehind(page)) {
        content()
    }
}
