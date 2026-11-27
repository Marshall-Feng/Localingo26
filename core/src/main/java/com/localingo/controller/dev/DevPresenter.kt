package com.localingo.controller.dev

// DevPresenter.kt
//
// What this file does: it decides what Developer options do (debug builds only). A developer loads a sample learner,
// makes the Demo fail or slow down, sets the sentence the microphone gives, reads the model attempts and the repairs of
// the last runs, reads a step's prompt and chooses one of its variants, tries the "Arrive at" entry point, and deletes
// everything. Nothing here writes what a release build would not also have. There is no provider key here: the keys
// are in their own encrypted store and never reach this screen.
//
// How it fits: the app services (AppServices) make one DevPresenter for the Developer route; DeveloperScreen draws its
// DevState and calls its DevActions. It listens to the store and to the model's call log (services.onAttempts). It
// uses the Developer flags (services.dev), the AI module's prompts, the sample learners (DevSamples.kt) and the Places
// feature's arrival entry point (arrived).

import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.stepDefinition
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.place.Arrival
import com.localingo.controller.place.arrived
import com.localingo.controller.place.placeTypes
import com.localingo.model.app.GallitoColors
import com.localingo.model.app.PhrasesPerCheckIn

/** The presenter of Developer options, with the app's [services]. */
class DevPresenter(private val services: AppServices) :
    Presenter<DevState>(devStateOf(services, null, null)),
    DevActions {

    // The function given to the store and to the call log, kept so that dispose can take the same one off again.
    private val refresher: () -> Unit = { refresh() }

    // What "Arrive at" did last.
    private var arrival: Arrival? = null

    init {
        services.store.addListener(refresher)
        services.onAttempts = refresher
    }

    /** The app dropped this presenter: it stops listening (the call log only if it still calls this one). */
    override fun dispose() {
        services.store.removeListener(refresher)
        // "===" asks whether it is the very same function, not only an equal one.
        if (services.onAttempts === refresher) {
            services.onAttempts = null
        }
    }

    // The phone's permissions may have been changed in its settings while the screen was away.
    override fun onAttached() {
        refresh()
    }

    // Builds the state again from the services, keeping what only this presenter knows.
    private fun refresh() {
        state = devStateOf(services, state, arrival)
    }

    override fun askLoadSample(id: String) {
        for (learner in state.samples) {
            if (learner.id == id) {
                state = state.copy(pending = Pending.LoadSample(learner))
                return
            }
        }
    }

    override fun setSayThis(text: String?) {
        // A blank sentence turns "Say this" off.
        var sentence: String? = null
        if (text != null && text.trim().isNotEmpty()) {
            sentence = text.trim()
        }
        services.dev.sayThis = sentence
        // Every screen that offers the microphone asks the phone again (the microphone appears when a sentence is set).
        services.phoneChanged()
        refresh()
    }

    override fun failNextCall() {
        services.dev.failNextCall()
        refresh()
    }

    override fun setSlow(seconds: Int) {
        // A wait is never negative.
        services.dev.slowSeconds = seconds.coerceAtLeast(0)
        refresh()
    }

    override fun setPhrasesPerCheckIn(count: PhrasesPerCheckIn) {
        // The store's change draws the state again.
        services.store.updateSettings({ settings -> settings.copy(phrasesPerCheckIn = count) })
    }

    override fun setGallitoColors(colors: GallitoColors) {
        // The store's change draws the state again; the app reads the choice when it starts.
        services.store.updateSettings({ settings -> settings.copy(gallitoColors = colors) })
    }

    override fun showAttempt(index: Int) {
        val calls = services.attempts.calls()
        if (index < 0 || index >= calls.size) {
            return
        }
        val call = calls[index]
        val detail = AttemptDetail(
            call.step,
            call.workflow,
            call.model,
            call.temperature,
            call.promptFile,
            call.attempt,
            call.millis,
            call.system,
            call.user,
            call.reply,
            call.error,
        )
        state = state.copy(detail = detail)
    }

    override fun closeAttempt() {
        state = state.copy(detail = null)
    }

    override fun choosePromptVariant(step: StepId, variant: String?) {
        try {
            services.ai.setPromptVariant(step, variant)
        } catch (error: IllegalArgumentException) {
            // A variant that is not a file of the step changes nothing.
        }
        // The prompt page that is open shows the prompt in use, so it is read again.
        val open = state.promptPage
        if (open != null) {
            state = state.copy(promptPage = promptPageOf(services, open.step))
        }
        refresh()
    }

    override fun showPrompt(step: StepId) {
        state = state.copy(promptPage = promptPageOf(services, step))
    }

    override fun closePrompt() {
        state = state.copy(promptPage = null)
    }

    override fun arriveAt(type: String) {
        arrival = arrived(services, type)
        refresh()
    }

    override fun askReset() {
        state = state.copy(pending = Pending.Reset)
    }

    override fun confirm() {
        val pending = state.pending
        if (pending == null) {
            return
        }
        state = state.copy(pending = null)
        when (pending) {
            is Pending.LoadSample -> loadSample(services, pending.learner)
            Pending.Reset -> services.deleteEverything()
        }
    }

    override fun cancel() {
        state = state.copy(pending = null)
    }
}

// The state from what the services hold now. [old] is the state before (null for the first one); it gives what the
// services do not know: the open attempt page, the open prompt page and the question that waits. [arrival] is what
// "Arrive at" did last.
private fun devStateOf(services: AppServices, old: DevState?, arrival: Arrival?): DevState {
    val settings = services.store.settings

    var demo = false
    for (step in StepId.entries) {
        if (services.models.usesDemo(step)) {
            demo = true
        }
    }

    // The newest first, so the attempt that just ran is at the top. Each row keeps its place in the log (oldest
    // first), which showAttempt is given back.
    val calls = services.attempts.calls()
    val attempts = ArrayList<AttemptRow>()
    for (index in calls.indices.reversed()) {
        val call = calls[index]
        attempts.add(AttemptRow(index, call.step, call.model, call.millis, call.error))
    }
    val repairList = services.attempts.repairs()
    val repairs = ArrayList<RepairRow>()
    for (index in repairList.indices.reversed()) {
        val repair = repairList[index]
        repairs.add(RepairRow(repair.step, repair.text, repair.fatal))
    }

    var places: List<String> = emptyList()
    val profile = services.store.profile
    if (profile != null) {
        places = placeTypes(profile)
    }

    val prompts = ArrayList<PromptLine>()
    for (step in StepId.entries) {
        prompts.add(promptLineOf(services, step))
    }

    var detail: AttemptDetail? = null
    var pending: Pending? = null
    var promptPage: PromptPage? = null
    if (old != null) {
        detail = old.detail
        pending = old.pending
        promptPage = old.promptPage
    }

    return DevState(
        services.dev.sayThis,
        demo,
        services.dev.failPending,
        services.dev.slowSeconds,
        sampleLearners(services),
        settings.phrasesPerCheckIn,
        settings.gallitoColors,
        attempts,
        repairs,
        detail,
        pending,
        services.writeProblem,
        places,
        arrival,
        prompts,
        promptPage,
    )
}

// The prompt of [step] in use, and the variants that exist. A variant's file is "<the step's own file without
// .md>.<name>.md"; a variant is named by <name>.
private fun promptLineOf(services: AppServices, step: StepId): PromptLine {
    val info = services.ai.promptOf(step)
    val own = stepDefinition(step).promptFile
    val start = own.removeSuffix(".md") + "."
    var variant: String? = null
    if (info.file != own) {
        variant = variantName(info.file, start)
    }
    val variants = ArrayList<String>()
    for (file in info.variants) {
        variants.add(variantName(file, start))
    }
    return PromptLine(step, info.file, variants, variant)
}

// The name of the variant in [file]: the file name without [start] (the step's own file name and a dot) and ".md".
private fun variantName(file: String, start: String): String {
    val withoutStart = file.removePrefix(start)
    return withoutStart.removeSuffix(".md")
}

// The page of the system prompt of [step].
private fun promptPageOf(services: AppServices, step: StepId): PromptPage {
    val info = services.ai.promptOf(step)
    return PromptPage(step, info.file, info.system)
}
