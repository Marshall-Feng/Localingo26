package com.localingo.view.ui

// GallitoColorFiles.kt
//
// What this file does: it opens Gallito's clips in the colors chosen in Developer options. "Classic" is his own
// colors, the files of res/raw. "Orange" is an experiment that only a debug build carries: a recolored copy of every
// clip, with the same file name, in the assets folder gallito_orange (app/src/debug/assets/gallito_orange, written by
// gallito3d/tools/recolor_theme.py), and the color of his disc in its app_colors.json. A release build has no such
// folder and always draws him in his own colors. The choice is read once, when the app opens its first clip, so a
// change shows when the app starts again.
//
// How it fits: RigDrawable and GallitoFaceFiles read every clip through clipText; GallitoView paints his disc with
// discTint. The choice is the setting gallitoColors (AppSettings), which Developer options set.

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import com.localingo.BuildConfig
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.getStringOrNull
import com.localingo.model.app.GallitoColors
import com.localingo.view.core.App
import java.io.InputStream

/** Where Gallito's clips come from: res/raw, or the orange copies of a debug build. */
object GallitoColorFiles {

    // The assets folder of the orange copies, and the file in it that holds the orange app colors.
    private const val ORANGE_FOLDER: String = "gallito_orange"
    private const val APP_COLORS_FILE: String = "app_colors.json"

    // True when this run of the app draws him orange; null until the first clip is opened (main thread only).
    private var orange: Boolean? = null

    /**
     * The text of the Gallito file [raw] of res/raw, in the chosen colors. Throws an exception of Android's (the file
     * is missing) or an IOException when it cannot be read.
     */
    fun clipText(context: Context, raw: Int): String {
        if (isOrange(context)) {
            // The orange copy has the same name as the file in res/raw, for example gallito_avatar_wave.
            val name = context.resources.getResourceEntryName(raw)
            return readText(context.assets.open("$ORANGE_FOLDER/$name.json"))
        }
        return readText(context.resources.openRawResource(raw))
    }

    /**
     * The tint of his disc: null in his own colors (the disc keeps the color of bg_disc), otherwise the orange disc's
     * color from app_colors.json.
     */
    fun discTint(context: Context): ColorStateList? {
        if (!isOrange(context)) {
            return null
        }
        val colors = Json.parseObject(readText(context.assets.open("$ORANGE_FOLDER/$APP_COLORS_FILE")))
        val disc = colors.getStringOrNull("gallito_disc")
        if (disc == null) {
            return null
        }
        return ColorStateList.valueOf(Color.parseColor(disc))
    }

    // Reads the choice once: orange only in a debug build whose settings say so. Before the saved data is open (or
    // when it could not be opened) he keeps his own colors.
    private fun isOrange(context: Context): Boolean {
        val known = orange
        if (known != null) {
            return known
        }
        var chosen = false
        if (BuildConfig.DEBUG) {
            val app = context.applicationContext as App
            val services = app.services
            if (services != null && services.store.settings.gallitoColors == GallitoColors.ORANGE) {
                chosen = true
            }
        }
        orange = chosen
        return chosen
    }

    // The whole [stream] as text; the stream is closed at the end, also after a failure.
    private fun readText(stream: InputStream): String {
        val reader = stream.bufferedReader()
        try {
            return reader.readText()
        } finally {
            reader.close()
        }
    }
}
