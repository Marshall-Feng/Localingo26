package com.localingo

// PageBack.kt
//
// What this file does: it lets a page with several steps handle Back itself. Back (the phone's back gesture, and the
// back key of a page's header) normally goes to Today. On a later step of a page (the second card of a check-in, for
// example) Back should first go one step back inside the page. While the page wants that, it names its own back action
// here with PageBackHandler; when it is on its first step again, or leaves the screen, the action is taken away and
// Back goes to Today again.
//
// How it fits: MainActivity keeps one PageBack and gives it to the task pages. On every Back, MainActivity runs the
// page's own action when there is one, else it goes to Today; it also clears the action when it opens another page.
// A page calls PageBackHandler(pageBack, enabled, onBack) once, near its top.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState

/** The shown page's own back action, when it has one. Used from the main thread only. */
class PageBack {

    // The page's own back action, or null while Back goes to Today.
    private var action: (() -> Unit)? = null

    /** Makes [newAction] the page's own back action: the next Back runs it instead of going to Today. */
    fun set(newAction: () -> Unit) {
        action = newAction
    }

    /**
     * Takes away [oldAction] when it is still the page's back action. Another page may have named its own action
     * already (the new page appears before the old one has finished leaving); that one stays.
     */
    fun clearIfStill(oldAction: () -> Unit) {
        // "===" asks whether it is this very action (the same object), not just one that looks the same.
        if (action === oldAction) {
            action = null
        }
    }

    /** Takes away any back action, so Back goes to Today. MainActivity calls it when it opens another page. */
    fun clear() {
        action = null
    }

    /** Runs the page's own back action and gives back true; gives back false when the page has none. */
    fun runPageAction(): Boolean {
        val pageAction: (() -> Unit)? = action
        if (pageAction == null) {
            return false
        }
        pageAction()
        return true
    }
}

/**
 * While [enabled] is true, Back runs [onBack] (one step back inside the page) instead of going to Today. Takes the
 * [pageBack] that MainActivity gave the page. Draws nothing and gives back nothing.
 */
@Composable
fun PageBackHandler(pageBack: PageBack, enabled: Boolean, onBack: () -> Unit) {
    // The newest onBack: the action named below always runs the step back of the page's current step.
    val latestOnBack: State<() -> Unit> = rememberUpdatedState(onBack)

    // Each time enabled changes: while it is true, name the page's back action; when it turns false, or the page
    // leaves the screen, onDispose takes that action away again.
    DisposableEffect(pageBack, enabled) {
        val action: () -> Unit = {
            val stepBack: () -> Unit = latestOnBack.value
            stepBack()
        }
        if (enabled) {
            pageBack.set(action)
        }
        onDispose {
            pageBack.clearIfStill(action)
        }
    }
}
