package com.localingo.controller.core

// Presenter.kt
//
// What this file does: it is the base of every presenter. A presenter holds the state of one screen (plain data that
// is never changed in place) and, while a screen is showing it, hands every new state to that screen.
//
// How it fits: every feature's presenter (TodayPresenter, CheckInPresenter, ...) is built on this class. It knows
// nothing about Android: the screen gives it a function to call (attach), and the presenter calls it on the main
// thread, because every presenter function runs on the main thread. The app services (AppServices) keep one presenter
// for each route and tell them when the phone's services changed (phoneChanged) or the data was replaced (dispose).

/**
 * Holds the state of a screen, of the type [S]. A subclass changes it only by giving [state] a new value (a state
 * object is never changed in place), and that draws it. The presenter lives as long as the app's process, so turning
 * the phone, switching between light and dark mode or going to another tab never loses the state or stops a step that
 * is running. "S : Any" means a state is never null.
 */
abstract class Presenter<S : Any>(initial: S) {

    // The function of the screen that is showing now, or null when none is (before attach, after detach).
    private var render: ((S) -> Unit)? = null

    /** What the screen shows now. Giving it a new value hands that value to the screen, if one is attached. */
    var state: S = initial
        // Only the presenter itself may set it ("protected"). "field" is the stored value behind the property.
        protected set(value) {
            field = value
            val screen = render
            if (screen != null) {
                screen(value)
            }
        }

    /** A screen starts showing: it is given the state at once, and every new state after that, until detach. */
    fun attach(render: (S) -> Unit) {
        this.render = render
        // A presenter whose state depends on the time (Today) brings it up to date here, before the first draw.
        onAttached()
        render(state)
    }

    /**
     * Called when a screen attaches, before it is given the state. A presenter may compute its state again here.
     * Nothing by default.
     */
    protected open fun onAttached() {
    }

    /**
     * Called when the app drops this presenter for good (everything the learner saved was deleted or replaced). A
     * presenter that listens to something outside itself (the store, the model's call log) stops listening here.
     * Nothing by default.
     */
    open fun dispose() {
    }

    /**
     * The screen is hidden. The presenter keeps its state and goes on working; nothing is drawn until the next attach.
     */
    fun detach() {
        render = null
    }

    /**
     * The phone's services changed something a screen shows (the speech engine became ready, a "say this" sentence was
     * set). A presenter whose state depends on them builds its state again here. Nothing by default.
     */
    open fun phoneChanged() {
    }

    /**
     * The learner went to another screen on purpose: this screen left the back stack (Back, a tab, the terminate key).
     * It is not called when another screen is pushed over this one (Settings, the next step), whose Back shows this one
     * again as it was, nor when the window is only made again (turning the phone, the switch between light and dark
     * mode): that is only a detach and an attach. A presenter that shows an ending (a summary) uses it to know that the next attach
     * is a new visit. Nothing by default.
     */
    open fun left() {
    }
}
