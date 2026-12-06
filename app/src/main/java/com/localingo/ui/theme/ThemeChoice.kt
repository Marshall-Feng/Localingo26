package com.localingo.ui.theme

// ui/theme/ThemeChoice.kt
//
// Theme plumbing: how Compose reads the XML themes; treat as a black box. A page never needs to open ui/theme/: it
// reads its text styles with rememberAppText(), a color with colorResource(R.color.<name>), and draws with the
// parts of ui/ (ClayKey, Card, Chip, ...). Every color, font and shape itself lives in res/values/theme_*.xml.
//
// What this file does: it lists the learner's six choices of look (the five themes and "Match the phone") and turns a
// choice into the Android theme that holds its colors, fonts and shapes (res/values/theme_*.xml), and into its name
// in the app's words. "Match the phone" is Night while the phone is in dark mode and Clay otherwise.
//
// How it fits: AppTheme.kt applies the theme of the chosen look to every page; the Settings page shows the choices
// with their names. Every color, font and shape lives in the theme files; this file only picks one.

import android.content.res.Configuration
import com.localingo.R

/** The learner's looks. Clay is the default. */
enum class ThemeChoice {
    CLAY,
    NIGHT,
    GALAXY,
    COMIC,
    NOTEBOOK,
    MATCH_PHONE,
}

/** The five themes, in the order the Settings page shows them ("Match the phone" comes after them). */
val FIVE_THEMES: List<ThemeChoice> = listOf(
    ThemeChoice.CLAY,
    ThemeChoice.NIGHT,
    ThemeChoice.GALAXY,
    ThemeChoice.COMIC,
    ThemeChoice.NOTEBOOK,
)

/**
 * The Android theme (a style resource id) for the look [choice]. [phoneIsDark] says whether the phone is in dark
 * mode; only "Match the phone" reads it.
 */
fun themeStyleOf(choice: ThemeChoice, phoneIsDark: Boolean): Int {
    return when (choice) {
        ThemeChoice.CLAY -> R.style.Theme_Localingo
        ThemeChoice.NIGHT -> R.style.Theme_Localingo_Night
        ThemeChoice.GALAXY -> R.style.Theme_Localingo_Galaxy
        ThemeChoice.COMIC -> R.style.Theme_Localingo_Comic
        ThemeChoice.NOTEBOOK -> R.style.Theme_Localingo_Notebook
        ThemeChoice.MATCH_PHONE -> {
            if (phoneIsDark) {
                R.style.Theme_Localingo_Night
            } else {
                R.style.Theme_Localingo
            }
        }
    }
}

/** The name of the look [choice] in the app's words (a string resource id). */
fun themeNameOf(choice: ThemeChoice): Int {
    return when (choice) {
        ThemeChoice.CLAY -> R.string.theme_clay
        ThemeChoice.NIGHT -> R.string.theme_night
        ThemeChoice.GALAXY -> R.string.theme_galaxy
        ThemeChoice.COMIC -> R.string.theme_comic
        ThemeChoice.NOTEBOOK -> R.string.theme_notebook
        ThemeChoice.MATCH_PHONE -> R.string.theme_match_phone
    }
}

/** True when the phone is in dark mode, read from the phone's [configuration]. */
fun isPhoneDark(configuration: Configuration): Boolean {
    // uiMode holds several settings as bits; "and" with the night mask keeps only the dark-mode bits.
    val nightBits: Int = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return nightBits == Configuration.UI_MODE_NIGHT_YES
}
