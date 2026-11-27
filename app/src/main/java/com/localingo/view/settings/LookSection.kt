package com.localingo.view.settings

// LookSection.kt
//
// What this file does: it draws Settings' page "Look" (the chosen design "Tiles and a switch"): the five
// themes as one-line tiles, two side by side, and "Match the phone" as a switch under them, all on one screen. Each
// tile is drawn in its own theme (its option shape and colors, its name in its title font), so the learner sees a look
// before choosing it, and Gallito carries the shown theme's parts above the card (ShowcaseMove); the chosen tile has a
// check and the pale fill of an option. A tap on a tile chooses that theme (and turns Match the phone off); the switch
// turns Match the phone on, or off again with the look the phone shows now, so nothing jumps. When the saved choice is
// not the theme the window shows, the window is made again in the new look (the presenters live on in the app services,
// so nothing is lost), as for the app language. The new window stays on this page (SettingsScreen keeps it open), and
// the tile or the switch the learner used keeps the focus: a screen reader's focus and, for a learner who moves with
// keys, the input focus. A second switch under Match the phone, "Highlight key words", turns the keyword colors on or
// off.
//
// How it fits: SettingsScreen makes it with the screen's SettingsActions. Its page is settings_look.xml, inside
// settings_screen.xml; each tile is a row_theme_tile.xml and the switch a SwitchRow. AppThemes (the app shell) says
// which Android theme each choice is and names it.

import android.content.Context
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsState
import com.localingo.model.app.AppTheme
import com.localingo.view.core.AppThemes
import com.localingo.view.core.mainActivityOf
import com.localingo.view.ui.SwitchRow

// The name under which the window's saved state keeps the control the learner used last on this page, and the value
// that means the switch (a tile is kept by the name of its theme).
private const val SAVED_USED: String = "look_used"
private const val USED_MATCH: String = "match_phone"

/** Settings' Look page. */
class LookSection(root: View, context: Context, actions: SettingsActions) : SettingsSection(root, context, actions) {

    private val tiles: LinearLayout = root.findViewById(R.id.settings_look_tiles)
    private val match: SwitchRow = root.findViewById(R.id.settings_look_match)
    private val highlight: SwitchRow = root.findViewById(R.id.settings_look_highlight)

    // One tile for each theme, in the order of AppThemes.THEMES.
    private val tileViews: Map<AppTheme, View> = makeTiles()

    // Purely visual memory: the control the learner used last on this page (a theme's name, or USED_MATCH for the
    // switch), or null. It keeps the focus when the new look makes the window again.
    private var used: String? = null

    // Makes the tiles, two to a row. Each is inflated in its own theme (a ContextThemeWrapper lays that theme over the
    // window's), so its colors, shapes and fonts are that theme's.
    private fun makeTiles(): Map<AppTheme, View> {
        val made = LinkedHashMap<AppTheme, View>()
        // An 8 dp gap between the tiles and their rows, so the page fits a small phone.
        val gap = context.resources.getDimensionPixelSize(R.dimen.gap_s)
        var row: LinearLayout? = null
        for (index in AppThemes.THEMES.indices) {
            val theme = AppThemes.THEMES[index]
            // A new row for every second tile; rows after the first sit a gap below the one before.
            if (index % 2 == 0) {
                val newRow = LinearLayout(context)
                newRow.orientation = LinearLayout.HORIZONTAL
                val rowPlace = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
                rowPlace.topMargin = gap
                tiles.addView(newRow, rowPlace)
                row = newRow
            }
            val currentRow = row
            if (currentRow == null) {
                continue
            }
            val themed = ContextThemeWrapper(context, AppThemes.styleOf(theme, false))
            val tile = LayoutInflater.from(themed).inflate(R.layout.row_theme_tile, currentRow, false)
            tile.findViewById<TextView>(R.id.theme_name).setText(AppThemes.nameOf(theme))
            tile.setOnClickListener({ chooseTile(theme) })
            // The tile on the left of a row keeps a gap to the one on its right.
            val tilePlace = tile.layoutParams as LinearLayout.LayoutParams
            if (index % 2 == 0) {
                tilePlace.marginEnd = gap
            }
            currentRow.addView(tile, tilePlace)
            made[theme] = tile
        }
        // An odd number of themes leaves the last row with one tile: an empty half keeps it the width of the others.
        val lastRow = row
        if (AppThemes.THEMES.size % 2 == 1 && lastRow != null) {
            val emptyHalf = View(context)
            lastRow.addView(emptyHalf, LinearLayout.LayoutParams(0, 0, 1f))
        }
        return made
    }

    override fun render(state: SettingsState) {
        // The chosen tile: selected (the pale fill, and a screen reader says "selected") with its check. With Match the
        // phone on, no tile is chosen: the switch says what is set.
        for (entry in tileViews.entries) {
            val chosen = entry.key == state.theme
            entry.value.isSelected = chosen
            val check = entry.value.findViewById<View>(R.id.theme_check)
            if (chosen) {
                check.visibility = View.VISIBLE
            } else {
                check.visibility = View.INVISIBLE
            }
        }
        match.show(
            context.getString(R.string.theme_match_phone),
            context.getString(R.string.theme_match_phone_line),
            state.theme == AppTheme.MATCH_PHONE,
            { on -> matchChanged(on) },
        )
        // The keyword colors: title only (approved these words and no line under them).
        highlight.show(context.getString(R.string.look_highlights), null, state.highlights,
            { on -> actions.setHighlights(on) })
        // The window was made in one theme: when the saved choice means another one now, the window is made again.
        val window = mainActivityOf(context)
        if (window == null) {
            return
        }
        val wanted = AppThemes.styleOf(state.theme, AppThemes.phoneIsDark(context))
        if (window.themeStyle != wanted) {
            window.recreate()
        }
    }

    // A tap on the tile of [theme]: it is chosen, and the tile is remembered for the focus in the new window.
    private fun chooseTile(theme: AppTheme) {
        used = theme.name
        actions.setTheme(theme)
    }

    // The switch was flipped to [on]: on is Match the phone; off keeps the look the phone shows now (Night while it is
    // dark, Clay otherwise), so the screen does not change.
    private fun matchChanged(on: Boolean) {
        used = USED_MATCH
        if (on) {
            actions.setTheme(AppTheme.MATCH_PHONE)
        } else if (AppThemes.phoneIsDark(context)) {
            actions.setTheme(AppTheme.NIGHT)
        } else {
            actions.setTheme(AppTheme.CLAY)
        }
    }

    // The window is about to be made in the new look: the control the learner used is kept, while this page is shown
    // (on another page of Settings the focus belongs there).
    override fun saveVisual(saved: Bundle) {
        val usedNow = used
        if (usedNow != null && tiles.isShown) {
            saved.putString(SAVED_USED, usedNow)
        }
    }

    // The new window: the control the learner used gets the focus back, so a screen reader stays on the tile that was
    // chosen (or on the switch) instead of starting again at the top.
    override fun restoreVisual(saved: Bundle) {
        val name = saved.getString(SAVED_USED)
        if (name == null) {
            return
        }
        used = name
        var target: View? = null
        if (name == USED_MATCH) {
            target = match
        }
        for (entry in tileViews.entries) {
            if (entry.key.name == name) {
                target = entry.value
            }
        }
        if (target != null) {
            focusAfterLayout(target)
        }
    }

    // Gives [view] the focus once the new window has laid it out (a posted step runs after the first layout): the
    // input focus when the learner moves with keys (not touch), and a screen reader's focus (the phone does nothing
    // with it while no screen reader is on).
    private fun focusAfterLayout(view: View) {
        view.post({
            if (!view.isInTouchMode) {
                view.requestFocus()
            }
            view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        })
    }
}
