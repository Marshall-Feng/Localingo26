package com.localingo.view.quick

// QuickSheetView.kt
//
// What this file does: it draws the quick sheet, fixed to the bottom of the window over the screen the learner is on:
// the title and the close key, the five looks as round swatches (each drawn in its own look's colors, the chosen one
// with a check), the row that opens the phone's own settings for text size, animations and the voice of Hear it, the
// switch "Hear it slower" and the white key "All settings". The screen under it stays as it was. It draws what it is
// given; its taps go to the presenter. The one exception is the row "Text, motion and voice": it only opens the phone's
// own settings page, which the app neither reads nor keeps.
//
// How it fits: MainActivity makes one for its window and attaches it to the app services' QuickSheetPresenter, which
// lives as long as the app's process. So a new look chosen here makes the window again, and the new window's sheet
// draws the sheet open, in the new look. The sheet is a dialog, like Review's phrase sheet: Back and a tap outside it
// close it, and a screen reader stays inside it while it is open. Its layout is ui_quick_sheet.xml.

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.quick.QuickSheetActions
import com.localingo.controller.quick.QuickSheetState
import com.localingo.model.app.AppTheme
import com.localingo.view.core.AppThemes
import com.localingo.view.core.MainActivity
import com.localingo.view.ui.ItemRow
import com.localingo.view.ui.SwitchRow

// How far a swatch's round face is drawn inside its 48 dp touch area, and the width of the ring in the look's accent.
private const val SWATCH_INSET_DP: Int = 4
private const val SWATCH_RING_DP: Int = 5

/** The quick sheet of the [window]; its taps call [actions]. */
class QuickSheetView(private val window: MainActivity, private val actions: QuickSheetActions) {

    // The sheet while it is shown, or null.
    private var dialog: Dialog? = null

    /** Draws [state]: the sheet open with its rows, or no sheet. */
    fun render(state: QuickSheetState) {
        if (!state.open) {
            dismiss()
            return
        }
        var sheet = dialog
        if (sheet == null) {
            sheet = makeSheet()
            dialog = sheet
            sheet.show()
        }
        fill(sheet, state)
        // The window was made in one look: when the chosen one means another now, the window is made again. The
        // presenter keeps the sheet open, so the new window draws it open, in the new look.
        val wanted = AppThemes.styleOf(state.theme, AppThemes.phoneIsDark(window))
        if (window.themeStyle != wanted) {
            window.recreate()
        }
    }

    /** The window goes away (for good or to be made again): the sheet closes with it, and stays open in the presenter. */
    fun detach() {
        dismiss()
    }

    // Closes the sheet's dialog when one is shown, without telling the presenter: the presenter closed it already, or
    // the window is going away. Android tells a dialog's dismiss listener later, so the listener is taken off first.
    private fun dismiss() {
        val sheet = dialog
        if (sheet != null) {
            dialog = null
            sheet.setOnDismissListener(null)
            sheet.dismiss()
        }
    }

    // Makes the sheet's dialog: fixed to the bottom, as wide as the window, its keys connected to the presenter.
    private fun makeSheet(): Dialog {
        val sheet = Dialog(window, R.style.Theme_Localingo_Sheet)
        sheet.setContentView(R.layout.ui_quick_sheet)
        // The title a screen reader says when the sheet opens.
        sheet.setTitle(R.string.quick_title)
        val sheetWindow = sheet.window
        if (sheetWindow != null) {
            sheetWindow.setGravity(Gravity.BOTTOM)
            sheetWindow.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        sheet.findViewById<View>(R.id.quick_close).setOnClickListener({ actions.close() })
        sheet.findViewById<View>(R.id.quick_all).setOnClickListener({ actions.openAllSettings() })
        sheet.findViewById<ItemRow>(R.id.quick_phone).setOnTap(true, { openPhoneSettings() })
        // Back or a tap outside the sheet closes it: the presenter hears it. (When the app closes it, the listener is
        // taken off first, see dismiss.)
        sheet.setOnDismissListener({
            if (dialog === sheet) {
                dialog = null
            }
            actions.close()
        })
        return sheet
    }

    // Puts [state] into the rows of [sheet].
    private fun fill(sheet: Dialog, state: QuickSheetState) {
        // The look: the name of the chosen one (Match the phone has a name too), then the five swatches.
        sheet.findViewById<TextView>(R.id.quick_look_name).text = window.getString(AppThemes.nameOf(state.theme))
        fillSwatches(sheet.findViewById(R.id.quick_swatches), state.theme)
        // The phone's own settings for text size, animations and the voice of Hear it.
        sheet.findViewById<ItemRow>(R.id.quick_phone).show(
            window.getString(R.string.quick_phone_title),
            null,
            null,
            window.getString(R.string.quick_phone_line),
            null,
        )
        sheet.findViewById<SwitchRow>(R.id.quick_hear_slower).show(
            window.getString(R.string.settings_hear_slower_title),
            window.getString(R.string.settings_hear_slower_description),
            state.hearItSlower,
            { on -> actions.setHearItSlower(on) },
        )
    }

    // Makes the five swatches in [row], the [chosen] look with a check. Each is drawn in its own look's colors (the look's
    // page and its accent as a ring), read through that look's theme, so no color is written here.
    private fun fillSwatches(row: LinearLayout, chosen: AppTheme) {
        row.removeAllViews()
        val density = window.resources.displayMetrics.density
        val touch = window.resources.getDimensionPixelSize(R.dimen.size_touch)
        val gap = window.resources.getDimensionPixelSize(R.dimen.gap_s)
        val themes = AppThemes.THEMES
        for (index in themes.indices) {
            val theme = themes[index]
            val inTheme = ContextThemeWrapper(window, AppThemes.styleOf(theme, false))
            val accent = inTheme.getColor(R.color.accent)
            // The round face: the look's page color with a ring of its accent, inside the 48 dp touch area.
            val face = GradientDrawable()
            face.shape = GradientDrawable.OVAL
            face.setColor(inTheme.getColor(R.color.screen))
            face.setStroke((SWATCH_RING_DP * density).toInt(), accent)
            val inset = (SWATCH_INSET_DP * density).toInt()
            val swatch = ImageButton(window)
            swatch.background = InsetDrawable(face, inset)
            // The chosen look has a check in its accent, so the choice is not told by color alone.
            val name = window.getString(AppThemes.nameOf(theme))
            if (theme == chosen) {
                swatch.setImageResource(R.drawable.ic_check)
                swatch.imageTintList = ColorStateList.valueOf(accent)
                swatch.contentDescription = window.getString(R.string.quick_look_chosen, name)
            } else {
                swatch.setImageDrawable(null)
                swatch.contentDescription = name
            }
            swatch.isSelected = theme == chosen
            swatch.setOnClickListener({ actions.setTheme(theme) })
            val params = LinearLayout.LayoutParams(touch, touch)
            if (index < themes.size - 1) {
                params.marginEnd = gap
            }
            row.addView(swatch, params)
        }
    }

    // Opens the phone's own Accessibility settings, where text size, Remove animations and the speech voice are; a phone
    // without that page gets its main settings page. The app comes back as it was when the learner returns.
    private fun openPhoneSettings() {
        try {
            window.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (problem: ActivityNotFoundException) {
            try {
                window.startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (again: ActivityNotFoundException) {
                // Nothing to open on this phone: the sheet stays as it is.
            }
        }
    }
}
