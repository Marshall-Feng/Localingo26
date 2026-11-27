package com.localingo.controller.core

// Navigator.kt
//
// What this file does: it knows where the learner is in the app: one back stack of routes, with Today (the app's one
// root, TABS) at the bottom and the screens the learner opened from it on top.
//
// How it fits: the app services (AppServices) hold the one Navigator, so turning the phone, dark mode and leaving the
// app do not lose the place. Presenters call go, back, open and resetTo; the view's screen host shows the route on
// top and is told when it changes (onChange).

/**
 * The back stack. It starts at Route.Onboarding until onboarding is done ([onboarded] false), else at the first tab's
 * root. Used from the main thread only.
 */
class Navigator(onboarded: Boolean) {

    // The stack, the bottom first. It is never empty.
    private val routes: MutableList<Route> = ArrayList()

    init {
        if (onboarded) {
            routes.add(TABS[0].root)
        } else {
            routes.add(Route.Onboarding)
        }
    }

    /** Called after every change of the stack, so the view can show the route that is on top now. */
    var onChange: (() -> Unit)? = null

    /** The screen that shows now: the top of the stack. */
    val current: Route
        get() {
            return routes[routes.size - 1]
        }

    /** A copy of the whole stack, the bottom first. */
    val stack: List<Route>
        get() {
            return ArrayList(routes)
        }

    /** Opens [route] on top of the current screen. */
    fun go(route: Route) {
        routes.add(route)
        changed()
    }

    /**
     * Goes back one screen. Gives back false, and changes nothing, when the current screen is the root of the stack
     * (Today or onboarding): the caller then closes the app.
     */
    fun back(): Boolean {
        if (routes.size == 1) {
            return false
        }
        routes.removeAt(routes.size - 1)
        changed()
        return true
    }

    /**
     * Shows [route] as a link from outside the app does (a notification, the debug link): the root (Today) is shown
     * alone; any other screen is put on top of it, so that back leads to Today.
     */
    fun open(route: Route) {
        for (tab in TABS) {
            if (tab.root == route) {
                resetTo(tab.root)
                return
            }
        }
        routes.clear()
        routes.add(TABS[0].root)
        routes.add(route)
        changed()
    }

    /** Makes [route] the only screen of the stack (first launch done: Today; delete everything: Onboarding). */
    fun resetTo(route: Route) {
        routes.clear()
        routes.add(route)
        changed()
    }

    // Tells the view, when it listens, that the stack changed.
    private fun changed() {
        val listener = onChange
        if (listener != null) {
            listener()
        }
    }
}
