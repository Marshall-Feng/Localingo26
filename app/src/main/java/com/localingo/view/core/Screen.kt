package com.localingo.view.core

// Screen.kt
//
// What this file does: it holds the contract of a screen, and the bridge to its presenter. A Screen is a view that
// draws one state and calls the actions of its presenter; it decides nothing. ShownScreen is what the host keeps for
// the screen it is showing: the view to put in the window, and how to connect it to its presenter and disconnect it
// again.
//
// How it fits: every feature's screen (TodayScreen, CheckInScreen, ...) is built on Screen; ScreenFactory pairs each
// screen with its presenter through shown; ScreenHost shows the ShownScreen.

import android.content.Context
import android.os.Bundle
import android.view.View
import com.localingo.controller.core.Presenter

/**
 * One screen of the app: its view tree (root) and how a state of the type [S] is drawn on it (render). [context] is
 * the window's. A screen is made when it is shown and dropped when it is hidden, so it holds no data of its own except
 * what is purely visual (the scroll position, text being typed until it is sent).
 */
abstract class Screen<S : Any>(protected val context: Context) {

    /** The screen's view tree. */
    abstract val root: View

    /** Draws [state]. Called at once when the screen is connected, and again for every new state. */
    abstract fun render(state: S)

    /**
     * The back gesture. Gives back true when the screen used it itself (it closed a page of its own by calling an
     * action); false lets the app go back one screen. False by default.
     */
    open fun onBack(): Boolean {
        return false
    }

    /**
     * True when the back gesture would be used by the screen itself (it has a page of its own open, which onBack
     * closes). The window asks before the gesture, so Android can show its own "back to home" preview when nothing in
     * the app would go back (a tab's own page with nothing open). False by default.
     */
    open fun canGoBack(): Boolean {
        return false
    }

    /**
     * Tells the window that a state was drawn, because it may have opened or closed a page of the screen (see
     * canGoBack), or shown a page with its own Gallito (the living stage). "internal": only the code of this app module
     * calls it.
     */
    internal fun drawn() {
        val window = mainActivityOf(context)
        if (window != null) {
            window.screenDrawn()
        }
    }

    /** The screen is being hidden for good: close anything that is open on top of it (a dialog). Nothing by default. */
    open fun onHidden() {
    }

    /**
     * The window is about to be made again (a new theme or app language, a rotation), or another screen is pushed over
     * this one: the screen writes into [saved] what is purely visual and would be lost with its views, such as a page
     * of its own that is open, so the new window, or Back, can show it as it was (restoreVisual). Android itself keeps a scroll position of a view with an id.
     * Nothing by default.
     */
    open fun saveVisual(saved: Bundle) {
    }

    /**
     * The window was made again, or Back came to this screen: the screen, which has drawn its first state, shows itself
     * as [saved] says (what saveVisual wrote before). Called before the new window is drawn, so nothing jumps. Nothing by
     * default.
     */
    open fun restoreVisual(saved: Bundle) {
    }

    /**
     * The parts of this screen Gallito may play on (PlayElement: a view, the plays it allows, its face color), besides
     * its card's top edge, which the stage offers itself. Asked again each time he looks for a place to play, so the
     * list may follow the state. None by default.
     */
    open fun playElements(): List<PlayElement> {
        return emptyList()
    }
}

/**
 * A screen with its presenter, ready for the host:
 * - [root]: the screen's view;
 * - [attachScreen] connects them (the presenter draws its state on the screen), [detachScreen] disconnects them and
 *   hides the screen;
 * - [handleBack] passes the back gesture to the screen, [canGoBackScreen] asks whether it would use it;
 * - [leaveScreen] tells the presenter that the learner went to another screen on purpose;
 * - [playElementsOf] gives the screen's play elements (Screen.playElements);
 * - [saveVisualOf] and [restoreVisualOf] keep what is purely visual when the window is made again
 *   (Screen.saveVisual and Screen.restoreVisual).
 */
class ShownScreen(
    val root: View,
    private val attachScreen: () -> Unit,
    private val detachScreen: () -> Unit,
    private val handleBack: () -> Boolean,
    private val leaveScreen: () -> Unit = {},
    private val canGoBackScreen: () -> Boolean = { false },
    private val playElementsOf: () -> List<PlayElement> = { emptyList() },
    private val saveVisualOf: (Bundle) -> Unit = {},
    private val restoreVisualOf: (Bundle) -> Unit = {},
) {
    /** Connects the screen to its presenter. */
    fun attach() {
        attachScreen()
    }

    /** Disconnects the screen from its presenter and hides it. */
    fun detach() {
        detachScreen()
    }

    /** The back gesture: true when the screen used it. */
    fun onBack(): Boolean {
        return handleBack()
    }

    /** True when the screen has a page of its own open that the back gesture would close. */
    fun canGoBack(): Boolean {
        return canGoBackScreen()
    }

    /** The learner went to another screen on purpose (not a rotation): tells the presenter. */
    fun left() {
        leaveScreen()
    }

    /** The parts of the screen Gallito may play on now. */
    fun playElements(): List<PlayElement> {
        return playElementsOf()
    }

    /** Writes what is purely visual on the screen into [saved], before the window is made again. */
    fun saveVisual(saved: Bundle) {
        saveVisualOf(saved)
    }

    /** Shows the screen as [saved] says, in the window that was made again. */
    fun restoreVisual(saved: Bundle) {
        restoreVisualOf(saved)
    }
}

/**
 * Connects [screen] to [presenter]: the presenter's state is drawn on the screen while it is shown. After each state
 * the window is told, because a state can open or close a page of the screen, which changes whether the back gesture
 * is the app's (MainActivity.updateBackCallback).
 */
fun <S : Any> shown(screen: Screen<S>, presenter: Presenter<S>): ShownScreen {
    return ShownScreen(
        screen.root,
        {
            presenter.attach({ state ->
                screen.render(state)
                screen.drawn()
            })
        },
        {
            presenter.detach()
            screen.onHidden()
        },
        { screen.onBack() },
        { presenter.left() },
        { screen.canGoBack() },
        { screen.playElements() },
        { saved -> screen.saveVisual(saved) },
        { saved -> screen.restoreVisual(saved) },
    )
}
