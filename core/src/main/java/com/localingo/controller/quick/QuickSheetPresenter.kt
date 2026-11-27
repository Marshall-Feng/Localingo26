package com.localingo.controller.quick

// QuickSheetPresenter.kt
//
// What this file does: it decides what a tap on the settings key and on the quick sheet does. The key opens Settings on
// Today and the quick sheet everywhere else; the sheet changes the look and "Hear it slower" in the saved settings, and
// "All settings" opens Settings over the screen the learner is on, so Back returns to it as it was.
//
// How it fits: there is one for the life of the app's process (AppServices.quickSheet), not one per route, because the
// sheet lies over every screen. So it is still open when the window is made again in a new look, and the new window
// draws it open. QuickSheetView (the window's) draws its state and calls its actions.

import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.model.app.AppTheme

/** The presenter of the settings key and the quick sheet, for the app's [services]. */
class QuickSheetPresenter(private val services: AppServices) :
    Presenter<QuickSheetState>(QuickSheetState()), QuickSheetActions {

    // The sheet's state made again from the saved settings, open or closed as [open] says.
    private fun stateWith(open: Boolean): QuickSheetState {
        val settings = services.store.settings
        return QuickSheetState(open = open, theme = settings.theme, hearItSlower = settings.hearItSlower)
    }

    override fun onAttached() {
        // A window that attaches draws the saved settings as they are now (they may have changed in Settings).
        state = stateWith(state.open)
    }

    override fun keyTapped() {
        if (settingsKeyOpensSettings(services.navigator.current)) {
            services.navigator.go(Route.Settings)
            return
        }
        state = stateWith(true)
    }

    override fun close() {
        if (state.open) {
            state = stateWith(false)
        }
    }

    override fun setTheme(theme: AppTheme) {
        services.store.updateSettings({ settings -> settings.copy(theme = theme) })
        state = stateWith(state.open)
    }

    override fun setHearItSlower(on: Boolean) {
        services.store.updateSettings({ settings -> settings.copy(hearItSlower = on) })
        state = stateWith(state.open)
    }

    override fun openAllSettings() {
        // The sheet closes first, so Back from Settings shows the screen without it.
        state = stateWith(false)
        services.navigator.go(Route.Settings)
    }

    /**
     * The screen under the sheet changed (another route): the sheet belongs to the screen it was opened on, so it
     * closes.
     */
    fun screenChanged() {
        close()
    }
}
