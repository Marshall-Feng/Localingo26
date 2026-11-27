package com.localingo.view.core

// AppThemes.kt
//
// What this file does: it is the one place that turns the learner's look (AppSettings.theme: one of the five themes,
// or Match the phone) into the Android theme the window is made with, and names each choice in the app's words. Every
// color, font and system bar icon of a theme is in its theme file (res/values/theme_*.xml); this file only picks one.
//
// How it fits: MainActivity sets the theme before its window is made; Settings' Look page (LookSection) shows the
// themes with their names and asks for a new window when the chosen theme is not the one shown. The phone's own dark
// mode is read here, for Match the phone.

import android.content.Context
import android.content.res.Configuration
import com.localingo.R
import com.localingo.model.app.AppTheme

/** The learner's themes. An "object" has one instance; a caller writes AppThemes.styleOf(...). */
object AppThemes {

    /** The five themes, in the order of Settings' Look page (Match the phone is its switch, not a tile). */
    val THEMES: List<AppTheme> = listOf(
        AppTheme.CLAY,
        AppTheme.NIGHT,
        AppTheme.GALAXY,
        AppTheme.COMIC,
        AppTheme.NOTEBOOK,
    )

    /**
     * The Android theme (a style resource) for the choice [theme]: Match the phone is Night while the phone is in dark
     * mode ([phoneIsDark]) and Clay otherwise.
     */
    fun styleOf(theme: AppTheme, phoneIsDark: Boolean): Int {
        return when (theme) {
            AppTheme.CLAY -> R.style.Theme_Localingo
            AppTheme.NIGHT -> R.style.Theme_Localingo_Night
            AppTheme.GALAXY -> R.style.Theme_Localingo_Galaxy
            AppTheme.COMIC -> R.style.Theme_Localingo_Comic
            AppTheme.NOTEBOOK -> R.style.Theme_Localingo_Notebook
            AppTheme.MATCH_PHONE -> {
                if (phoneIsDark) {
                    R.style.Theme_Localingo_Night
                } else {
                    R.style.Theme_Localingo
                }
            }
        }
    }

    /** True when the phone is in dark mode, read from the configuration of [context]. */
    fun phoneIsDark(context: Context): Boolean {
        // The night bits of uiMode ("and" keeps only those bits) say whether dark mode is on.
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return night == Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * The saved choice, read from the app's services through [context] (Clay when the data could not be opened, or
     * before the services exist).
     */
    fun chosen(context: Context): AppTheme {
        val app = context.applicationContext
        if (app !is App) {
            return AppTheme.CLAY
        }
        val services = app.services
        if (services == null) {
            return AppTheme.CLAY
        }
        return services.store.settings.theme
    }

    /** The style resource the window [context] should be made with now: the saved choice and the phone's mode. */
    fun styleFor(context: Context): Int {
        return styleOf(chosen(context), phoneIsDark(context))
    }

    /** The name of the choice [theme] in the app's words (a string resource). */
    fun nameOf(theme: AppTheme): Int {
        return when (theme) {
            AppTheme.CLAY -> R.string.theme_clay
            AppTheme.NIGHT -> R.string.theme_night
            AppTheme.GALAXY -> R.string.theme_galaxy
            AppTheme.COMIC -> R.string.theme_comic
            AppTheme.NOTEBOOK -> R.string.theme_notebook
            AppTheme.MATCH_PHONE -> R.string.theme_match_phone
        }
    }
}
