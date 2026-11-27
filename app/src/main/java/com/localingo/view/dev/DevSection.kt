package com.localingo.view.dev

// DevSection.kt
//
// What this file does: it is the base of the parts of the Developer options screen. DeveloperScreen is made of
// sections (the tools, the prompts, the simulations, the logs); each one owns the views of its layout, draws its part
// of the DevState and sends the developer's choices to the DevActions. A section decides nothing.
//
// How it fits: DevToolsSection, DevPromptsSection, DevSimulateSection and DevLogsSection are built on it;
// DeveloperScreen makes one of each and calls render on all of them with every state.

import android.content.Context
import android.view.View
import com.localingo.controller.dev.DevActions
import com.localingo.controller.dev.DevState

/**
 * One section of Developer options: its views are found in the screen's view [root]; [context] is the window's and
 * [actions] are the presenter's. "abstract" means only the sections built on it are made, each with its own render.
 */
abstract class DevSection(protected val root: View, protected val context: Context, protected val actions: DevActions) {

    /** Draws the part of [state] that belongs to this section. */
    abstract fun render(state: DevState)
}
