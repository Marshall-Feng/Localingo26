package com.localingo.controller.core

// ModelChoices.kt
//
// What this file does: it decides which model each step of the AI module runs on, from what the learner chose in
// Settings. The AI module only runs what it is told (AiReadWrite.setModel); this class is where the app decides. The
// choice is saved in the settings as plain text: AppSettings.writer (the language model of every writing step),
// AppSettings.stepModels (a step that has another) and AppSettings.smallModel (the switch "small model first"). The
// rules:
// - every writing step runs on the writer; the phrase set follows the translation step (the module's own fallback)
// unless it has a model of its own;
// - with an online writer that is the first (default) model of its provider, the translation and the profile update
// (and so the phrase set) go on the provider's second model: they write the most, and on a free tier a second model
// has an allowance of its own (decided, after a live run met the rate limit at the translation);
// - the understanding step runs on the small model when it is installed and the switch is on, else on the writer;
// - no writer chosen: a debug build writes on the phone, never online: with Gemma when its file is installed and the phone can run it, and otherwise with the Demo (scripted
// replies). An online model writes only when the learner or the developer chose it in Settings. A release build has
// no default, and a step then says NOT_READY so the learner is sent to the setup;
// - while "Use the internet" is off, a model that is online is not used (the step has no model, so it says NOT_READY):
// "offline only" means the small model and the model on the phone;
// - a change applies from the next step (the module reads a step's model when the step starts).
//
// How it fits: the app services (AppServices) make one ModelChoices and apply it at start and after the internet
// switch; the setup, Settings and Developer options change the choices through it; the check-in asks isReady and
// usesDemo.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.ModelInfo
import com.localingo.ai.framework.ModelKind
import com.localingo.ai.framework.ModelPlace
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.stepDefinition
import com.localingo.ai.llm.Provider
import com.localingo.model.app.AppSettings
import com.localingo.model.app.AppStore

/**
 * The sentence the Demo has real replies for (its "squat rack" replies match it). Any other text gets the Demo's
 * default reply, so the check-in offers this one while the Demo is in use, and Developer options use it for the test
 * call.
 */
const val DEMO_SAMPLE_INPUT: String =
    "At the gym I wanted to ask if anyone was using the squat rack, but I couldn't find the words."

/**
 * The app's choice of models for the AI module [ai], read from the settings of [store]. [debuggable] is true in a debug
 * build.
 */
class ModelChoices(private val ai: AiReadWrite, private val store: AppStore, private val debuggable: Boolean) {

    /**
     * Tells the module the model of every step, from [settings] (the saved ones by default) and the rules above. It is
     * cheap and safe to call again (at start, after the internet switch, after a model was downloaded or removed, after
     * a choice).
     */
    fun applyChoices(settings: AppSettings = store.settings) {
        // The writer. None chosen (or a saved one this version cannot read, or the small model, which cannot write)
        // means the default; a writer that was chosen but is not allowed now (it is online and the internet switch is
        // off) means no model, never the Demo.
        var chosen: ModelId? = ModelId.parse(settings.writer)
        if (chosen is ModelId.Bert) {
            chosen = null
        }
        val writer: ModelId?
        if (chosen == null) {
            writer = defaultWriter()
        } else {
            writer = allowed(chosen, settings)
        }

        for (step in StepId.entries) {
            // The step's own model, when one was chosen and can be read. The small model for a step that writes text
            // is refused by the module, so such a choice is ignored.
            var own: ModelId? = null
            val ownText = settings.stepModels[step.key]
            if (ownText != null) {
                own = ModelId.parse(ownText)
            }
            if (own is ModelId.Bert && !stepDefinition(step).understands) {
                own = null
            }

            val model: ModelId?
            if (own != null) {
                model = allowed(own, settings)
            } else if (step == StepId.UNDERSTAND) {
                // The small model when it is on and installed, else the writer.
                val small = smallModel(settings.smallModel)
                if (small != null) {
                    model = small
                } else {
                    model = writer
                }
            } else if (step == StepId.PHRASE_SET) {
                // No model of its own: the phrase set takes the translation step's model (the module's fallback).
                model = null
            } else if (step == StepId.TRANSLATE || step == StepId.PROFILE_UPDATE) {
                model = secondModelOf(writer)
            } else {
                model = writer
            }
            ai.setModel(step, model)
        }
    }

    /** The model [step] runs on now, or null when it has none. */
    fun modelOf(step: StepId): ModelId? {
        return ai.modelOf(step)
    }

    /**
     * True when every step of a check-in has a model that can run now. When it is false, the learner is sent to the
     * setup: nothing is chosen, a file is not downloaded, a key is missing or the internet switch is off for an online
     * model.
     */
    fun isReady(): Boolean {
        val models = ai.models()
        val checkInSteps = listOf(StepId.UNDERSTAND, StepId.CONVERSATION, StepId.TRANSLATE, StepId.PROFILE_UPDATE)
        for (step in checkInSteps) {
            val model = ai.modelOf(step)
            if (model == null || !canRunIn(models, model)) {
                return false
            }
        }
        return true
    }

    /** True when [step] has a model that can run now (the phrases of a place need only their own step). */
    fun canRun(step: StepId): Boolean {
        val model = ai.modelOf(step)
        if (model == null) {
            return false
        }
        return canRunIn(ai.models(), model)
    }

    /** True when the Demo (scripted replies) answers [step]: the check-in then offers the one sentence it knows. */
    fun usesDemo(step: StepId): Boolean {
        return ai.modelOf(step) == ModelId.Demo
    }

    /**
     * Chooses the language model of every writing step ([writer]; null: none, the default applies) and applies it.
     * Throws IllegalArgumentException for the small model, which understands but does not write.
     */
    fun setWriter(writer: ModelId?) {
        if (writer is ModelId.Bert) {
            throw IllegalArgumentException("the small model understands, it does not write: choose a language model")
        }
        var text = ""
        if (writer != null) {
            text = writer.text
        }
        change { settings -> settings.copy(writer = text) }
    }

    /**
     * Gives [step] a [model] of its own, or with null makes it follow the writer again. Throws IllegalArgumentException
     * when the small model is given to a step that writes text.
     */
    fun setStepModel(step: StepId, model: ModelId?) {
        if (model is ModelId.Bert && !stepDefinition(step).understands) {
            throw IllegalArgumentException(step.key + " writes text: the small model cannot run it")
        }
        val changed = LinkedHashMap(store.settings.stepModels)
        if (model == null) {
            changed.remove(step.key)
        } else {
            changed[step.key] = model.text
        }
        // Kept in the order of the steps, so the saved file is the same whatever was chosen first. A saved key that
        // names no step is dropped.
        val ordered = LinkedHashMap<String, String>()
        for (eachStep in StepId.entries) {
            val text = changed[eachStep.key]
            if (text != null) {
                ordered[eachStep.key] = text
            }
        }
        change { settings -> settings.copy(stepModels = ordered) }
    }

    /** Turns "small model first" for the understanding step on or off ([on]), and applies it. */
    fun setSmallModel(on: Boolean) {
        change { settings -> settings.copy(smallModel = on) }
    }

    // Applies the new settings to the module first and saves them after: the store tells the screens when it saves,
    // and they then find the models already changed.
    private fun change(update: (AppSettings) -> AppSettings) {
        applyChoices(update(store.settings))
        store.updateSettings(update)
    }

    // True when [model] is in the list [models] and can run now.
    private fun canRunIn(models: List<ModelInfo>, model: ModelId): Boolean {
        for (info in models) {
            if (info.id == model) {
                return info.canRun
            }
        }
        return false
    }

    // [model], or null when it is online and the switch "Use the internet" is off in [settings].
    private fun allowed(model: ModelId, settings: AppSettings): ModelId? {
        if (model is ModelId.Online && !settings.internetAllowed) {
            return null
        }
        return model
    }

    // The writer when none was chosen. A release build has none. A debug build never writes online by default (a saved
    // key, even the build's test key, is not enough: an online model writes only when it is chosen). It writes with
    // Gemma on the phone when its file is installed and the phone can run it, and otherwise with the Demo (the module
    // lists the Demo only when its replies are there). A writer the learner chose always wins: this is only the default.
    private fun defaultWriter(): ModelId? {
        if (!debuggable) {
            return null
        }
        return writerOnPhone()
    }

    /**
     * The model on this phone that can write now, or null when there is none: Gemma when its file is installed and the
     * phone can run it, and in a debug build otherwise the Demo, the debug build's stand-in for it. It is a debug
     * build's default writer, and the check-in offers it after a busy free model ("Use the model on the phone").
     */
    fun writerOnPhone(): ModelId? {
        val models = ai.models()
        // Gemma on the phone: the first language model of the catalog that can run now (the catalog lists Gemma 4 E2B,
        // the default writer of DEFAULT_MODELS, before E4B). A model that is not installed, or that needs more memory
        // than the phone has, cannot run, so it is passed over.
        for (info in models) {
            if (info.place == ModelPlace.PHONE && info.kind == ModelKind.WRITER && info.canRun) {
                return info.id
            }
        }
        // No Gemma that can run: in a debug build, the Demo (the module lists it only when its replies are there).
        if (!debuggable) {
            return null
        }
        for (info in models) {
            if (info.place == ModelPlace.DEMO) {
                return info.id
            }
        }
        return null
    }

    // The model for the steps that write the most: when [writer] is the first (default) model of an online provider
    // that has a second one, the second; otherwise the writer itself.
    private fun secondModelOf(writer: ModelId?): ModelId? {
        if (writer !is ModelId.Online) {
            return writer
        }
        val provider = providerWith(writer.provider)
        if (provider == null || provider.models.size < 2) {
            return writer
        }
        if (writer.model == provider.defaultModel) {
            return ModelId.Online(writer.provider, provider.models[1])
        }
        return writer
    }

    // The provider of the module whose key is [key] ("groq"), or null.
    private fun providerWith(key: String): Provider? {
        for (provider in ai.providers()) {
            if (provider.id.key == key) {
                return provider
            }
        }
        return null
    }

    // The small model, when the switch is [on] and it is installed (it can run); null otherwise.
    private fun smallModel(on: Boolean): ModelId? {
        if (!on) {
            return null
        }
        for (info in ai.models()) {
            if (info.kind == ModelKind.UNDERSTANDING && info.canRun) {
                return info.id
            }
        }
        return null
    }
}
