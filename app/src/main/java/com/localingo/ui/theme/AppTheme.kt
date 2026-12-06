package com.localingo.ui.theme

// ui/theme/AppTheme.kt
//
// Theme plumbing: how Compose reads the XML themes; treat as a black box. A page never needs to open ui/theme/: it
// reads its text styles with rememberAppText(), a color with colorResource(R.color.<name>), and draws with the
// parts of ui/ (ClayKey, Card, Chip, ...). Every color, font and shape itself lives in res/values/theme_*.xml.
//
// What this file does: it gives everything drawn inside it the learner's theme. Android keeps a theme's colors, fonts
// and shapes in a "context"; this file wraps the window's context in one that carries the chosen theme and hands that
// to Compose (LocalContext). Every word, color, text style and drawable read inside then comes in that theme, so a new
// choice redraws the pages at once, with no new window. It also reads single values (a yes or no) from the theme.
//
// How it fits: MainActivity wraps the whole window in AppTheme with the learner's choice; the Settings page wraps each
// theme tile in its own theme, so the learner sees a look before choosing it. AppText.kt and ThemeDrawables.kt read
// the theme from LocalContext.

import android.content.Context
import android.content.res.Configuration
import android.content.res.TypedArray
import android.view.ContextThemeWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/** Draws [content] in the theme of the look [choice]. */
@Composable
fun AppTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    // The context around this theme (the window's), and the phone's settings (dark mode, language, text size).
    val outerContext: Context = LocalContext.current
    val configuration: Configuration = LocalConfiguration.current

    // The Android theme of the choice; "Match the phone" follows the phone's dark mode.
    val style: Int = themeStyleOf(choice, isPhoneDark(configuration))

    // A context that carries the theme, made again only when the theme or the phone's settings change.
    val themedContext: Context = remember(outerContext, style, configuration) {
        ContextThemeWrapper(outerContext, style)
    }

    // "provides" hands the themed context to everything drawn inside.
    CompositionLocalProvider(LocalContext provides themedContext) {
        content()
    }
}

/**
 * Reads the yes-or-no theme attribute [attribute] (for example android.R.attr.windowLightStatusBar) from [context]'s
 * theme. Gives back false when the theme does not set it.
 */
fun readThemeBoolean(context: Context, attribute: Int): Boolean {
    val wanted: IntArray = intArrayOf(attribute)
    val values: TypedArray = context.obtainStyledAttributes(wanted)
    val value: Boolean = values.getBoolean(0, false)
    values.recycle()
    return value
}
