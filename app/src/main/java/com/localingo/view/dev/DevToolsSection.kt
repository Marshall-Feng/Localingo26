package com.localingo.view.dev

// DevToolsSection.kt
//
// What this file does: it draws the tools of Developer options: load a sample learner (a chip for each; the screen
// asks first), how many new phrases a check-in offers (one, two or all) and the colors Gallito is drawn in (Classic or
// the Orange experiment, from the next start of the app).
//
// How it fits: DeveloperScreen makes it with the screen's view (its part is dev_tools.xml) and calls render with every
// state.

import android.content.Context
import android.view.View
import com.localingo.R
import com.localingo.controller.dev.DevActions
import com.localingo.controller.dev.DevState
import com.localingo.model.app.GallitoColors
import com.localingo.model.app.PhrasesPerCheckIn
import com.localingo.view.ui.ChipRow

/** The tools section, inside the screen's view [root]. */
class DevToolsSection(root: View, context: Context, actions: DevActions) : DevSection(root, context, actions) {

    private val samples: ChipRow = root.findViewById(R.id.dev_samples)
    private val phrasesCount: ChipRow = root.findViewById(R.id.dev_phrases_count)
    private val gallitoColors: ChipRow = root.findViewById(R.id.dev_gallito_colors)

    /** Draws the sample learners, the number of phrases and Gallito's colors of [state]. */
    override fun render(state: DevState) {
        // A chip for each sample learner; a build without samples shows one chip that says so and does nothing.
        if (state.samples.isEmpty()) {
            samples.showChips(listOf(context.getString(R.string.dev_samples_none)), null, { })
        } else {
            val names = ArrayList<String>()
            for (learner in state.samples) {
                names.add(learner.name)
            }
            samples.showChips(names, null, { index -> actions.askLoadSample(state.samples[index].id) })
        }

        // One, two or every phrase of a check-in, in the order of PhrasesPerCheckIn; the chosen one is drawn as chosen.
        val counts = PhrasesPerCheckIn.entries
        val labels = listOf(
            context.getString(R.string.dev_phrases_one),
            context.getString(R.string.dev_phrases_two),
            context.getString(R.string.dev_phrases_all),
        )
        phrasesCount.showChips(labels, counts.indexOf(state.phrasesPerCheckIn), { index ->
            actions.setPhrasesPerCheckIn(counts[index])
        })

        // Classic or Orange, in the order of GallitoColors; the chosen one is drawn as chosen.
        val colors = GallitoColors.entries
        val colorLabels = listOf(
            context.getString(R.string.dev_gallito_classic),
            context.getString(R.string.dev_gallito_orange),
        )
        gallitoColors.showChips(colorLabels, colors.indexOf(state.gallitoColors), { index ->
            actions.setGallitoColors(colors[index])
        })
    }
}
