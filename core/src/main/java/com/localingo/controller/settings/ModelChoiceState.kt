package com.localingo.controller.settings

// ModelChoiceState.kt
//
// What this file does: it says what Settings shows of the choice of models: the writer, one row for each step (the
// model it runs on and the models it may be given) and the online providers with the learner's keys. It builds that
// from what the AI module says about every model (AiReadWrite.models): whether it can run now and, when not, why. The
// reason is a kind (ReasonKind) that the screen words in the learner's language; the module's own English sentence is
// kept only for a reason this file does not know. A model that cannot run now is listed with its reason, never hidden.
// Nothing here holds a key: a provider is only "connected" or not.
//
// How it fits: settingsStateOf (SettingsStateBuilder.kt) calls modelsStateOf; the setup uses ProviderLine, ReasonKind
// and reasonKindOf too. The choices themselves are made by the app's ModelChoices (controller/core).

import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.ModelInfo
import com.localingo.ai.framework.ModelKind
import com.localingo.ai.framework.StepId
import com.localingo.controller.core.AppServices

/** Why a model cannot run now, as a kind the screen has words for. */
enum class ReasonKind { NEEDS_KEY, NOT_DOWNLOADED, TOO_LITTLE_MEMORY, NO_ADDRESS, NOT_CHECKED, NO_PHONE_RUNTIME, OTHER }

/**
 * One model the learner may choose:
 * - [modelText]: the model as the settings keep it ("online:groq:...", "phone:...");
 * - [name]: its name (a proper name such as "Gemma 4 E2B", shown as it is);
 * - [canRun]: whether it can run now; [reason]: why not;
 * - [detail]: the module's sentence, only for a ReasonKind.OTHER reason;
 * - [sizeBytes]: the size of its file when it is downloaded.
 */
data class ModelChoiceLine(
    val modelText: String,
    val name: String,
    val canRun: Boolean,
    val reason: ReasonKind?,
    val detail: String? = null,
    val sizeBytes: Long? = null,
)

/**
 * One step: its [step], the model it runs on now ([current], null when it has none), whether the learner gave it a
 * model of its own ([own]; false: it follows the writer) and the models it may be given ([choices]).
 */
data class StepModelRow(
    val step: StepId,
    val current: ModelChoiceLine?,
    val own: Boolean,
    val choices: List<ModelChoiceLine>,
)

/**
 * An online provider: its [id] ("groq"), its [name], whether the learner connected it ([connected]) and the page where
 * a free key is made ([keyUrl]). [fromBuild] is true when the saved key is the test key a debug build carries (see
 * TestKeys): Settings says so.
 */
data class ProviderLine(
    val id: String,
    val name: String,
    val connected: Boolean,
    val keyUrl: String,
    val fromBuild: Boolean = false,
)

/**
 * The choice of models for the screen: the [writer] (null: none chosen) and the [writerChoices], one row for each step
 * ([steps]), whether the small model is installed ([smallInstalled]) and its switch ([smallModel]), and the
 * [providers].
 */
data class ModelsState(
    val writer: ModelChoiceLine?,
    val writerChoices: List<ModelChoiceLine>,
    val steps: List<StepModelRow>,
    val smallInstalled: Boolean,
    val smallModel: Boolean,
    val providers: List<ProviderLine>,
)

/**
 * The kind of a reason, read from the start of the AI module's sentence ([reason]). A sentence this file does not know
 * is OTHER (the screen then shows the sentence itself).
 */
internal fun reasonKindOf(reason: String): ReasonKind {
    if (reason.startsWith("needs your own free")) {
        return ReasonKind.NEEDS_KEY
    }
    if (reason.startsWith("not downloaded yet")) {
        return ReasonKind.NOT_DOWNLOADED
    }
    if (reason.startsWith("needs about")) {
        return ReasonKind.TOO_LITTLE_MEMORY
    }
    if (reason.startsWith("its download address")) {
        return ReasonKind.NO_ADDRESS
    }
    if (reason.startsWith("downloaded, but not checked")) {
        return ReasonKind.NOT_CHECKED
    }
    if (reason.startsWith("this build cannot run")) {
        return ReasonKind.NO_PHONE_RUNTIME
    }
    return ReasonKind.OTHER
}

/** The line of one model of the AI module ([info]). */
internal fun choiceLineOf(info: ModelInfo): ModelChoiceLine {
    val reason = info.reason
    var kind: ReasonKind? = null
    var detail: String? = null
    if (reason != null) {
        kind = reasonKindOf(reason)
        // The module's own sentence is kept only for a reason the screen has no words for.
        if (kind == ReasonKind.OTHER) {
            detail = reason
        }
    }
    return ModelChoiceLine(info.id.text, info.name, info.canRun, kind, detail, info.sizeBytes)
}

/** The state of the choice of models now, from the AI module and the settings of the app [services]. */
internal fun modelsStateOf(services: AppServices): ModelsState {
    val infos = services.ai.models()
    val settings = services.store.settings

    // The writer that was chosen, as a line (null when none was chosen or it is not in the module's list).
    val writer = lineFor(infos, ModelId.parse(settings.writer))

    // Every model that writes may be the writer.
    val writerChoices = ArrayList<ModelChoiceLine>()
    for (info in infos) {
        if (info.kind == ModelKind.WRITER) {
            writerChoices.add(choiceLineOf(info))
        }
    }

    // One row for each step: the model it runs on now, whether it has a model of its own, and the models that can run
    // it.
    val steps = ArrayList<StepModelRow>()
    for (step in StepId.entries) {
        val current = lineFor(infos, services.models.modelOf(step))
        val own = settings.stepModels.containsKey(step.key)
        val choices = ArrayList<ModelChoiceLine>()
        for (info in infos) {
            if (info.steps.contains(step)) {
                choices.add(choiceLineOf(info))
            }
        }
        steps.add(StepModelRow(step, current, own, choices))
    }

    // The small model counts as installed when the module says it can run.
    var smallInstalled = false
    for (info in infos) {
        if (info.kind == ModelKind.UNDERSTANDING && info.canRun) {
            smallInstalled = true
        }
    }

    val providers = ArrayList<ProviderLine>()
    for (provider in services.ai.providers()) {
        providers.add(
            ProviderLine(
                provider.id.key,
                provider.name,
                services.ai.isConnected(provider.id),
                provider.keyUrl,
                services.testKeys.isTestKey(provider.id.key),
            ),
        )
    }

    return ModelsState(
        writer = writer,
        writerChoices = writerChoices,
        steps = steps,
        smallInstalled = smallInstalled,
        smallModel = settings.smallModel,
        providers = providers,
    )
}

// The line of [model] among [infos], or null when [model] is null or the module does not list it.
private fun lineFor(infos: List<ModelInfo>, model: ModelId?): ModelChoiceLine? {
    if (model == null) {
        return null
    }
    for (info in infos) {
        if (info.id == model) {
            return choiceLineOf(info)
        }
    }
    return null
}
