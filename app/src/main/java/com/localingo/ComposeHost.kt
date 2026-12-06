package com.localingo

// ComposeHost.kt
//
// What this file does: it puts Jetpack Compose into the app's window. Compose needs two things from the window: a
// lifecycle (is the window created, shown, in front, gone?) so it draws only while the window is shown, and a
// saved-state registry (a place where Compose may keep values). AndroidX's ComponentActivity would give both, but the
// app uses Compose's foundation library alone, so this small class keeps them itself, with the two helper classes
// that Compose brings (LifecycleRegistry and SavedStateRegistryController).
//
// How it fits: MainActivity holds one ComposeHost, calls start once from onCreate with the app's content, and reports
// each later step of its life (moved) and its saved state (save).

import android.app.Activity
import android.os.Bundle
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** The lifecycle and the saved state of the app's window, for Compose. Used from the main thread only. */
class ComposeHost : LifecycleOwner, SavedStateRegistryOwner {

    // The window's lifecycle state, moved by the window's own steps (see moved).
    private val registry: LifecycleRegistry = LifecycleRegistry(this)

    // Keeps the saved-state registry and writes it into, and reads it from, the window's saved state.
    private val savedStateController: SavedStateRegistryController = SavedStateRegistryController.create(this)

    /** The window's lifecycle, as Compose reads it. */
    override val lifecycle: Lifecycle
        get() = registry

    /** The registry where Compose may keep values. */
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    /**
     * Makes [activity]'s whole window a Compose view that draws [content]. [savedState] is what an earlier window
     * saved, or null on a first start. Call it once, from the activity's onCreate, after super.onCreate.
     */
    fun start(activity: Activity, savedState: Bundle?, content: @Composable () -> Unit) {
        // AndroidX asks for these two steps, in this order, before the lifecycle leaves its first state.
        savedStateController.performAttach()
        savedStateController.performRestore(savedState)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        // Compose looks for the lifecycle and the saved state on the window's top view (or a view inside it).
        val topView: View = activity.window.decorView
        topView.setViewTreeLifecycleOwner(this)
        topView.setViewTreeSavedStateRegistryOwner(this)

        // One Compose view fills the window and draws the content.
        val composeView: ComposeView = ComposeView(activity)
        composeView.setContent(content)
        activity.setContentView(composeView)
    }

    /** The window took one more step of its life ([event]: started, resumed, paused, stopped or destroyed). */
    fun moved(event: Lifecycle.Event) {
        registry.handleLifecycleEvent(event)
    }

    /** The window is saving its state into [outState]: the registry's values go with it. */
    fun save(outState: Bundle) {
        savedStateController.performSave(outState)
    }
}
