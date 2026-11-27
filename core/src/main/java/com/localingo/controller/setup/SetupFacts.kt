package com.localingo.controller.setup

// SetupFacts.kt
//
// What this file does: it reads from the AI module and the app what the setup needs to say how things stand: the
// catalog entry of each of its two models, whether this phone is too small for Gemma, what the first page starts with,
// the two models as the first page shows them, and the whole SetupState. These are plain functions with no state of
// their own.
//
// How it fits: SetupPresenter keeps what the learner chose (the page, the models, the internet answer, the provider)
// and calls these functions to build what the screen shows. The reasons and the providers come from the Settings
// feature (reasonKindOf, ProviderLine).

import com.localingo.ai.framework.CatalogEntry
import com.localingo.ai.framework.DownloadKind
import com.localingo.ai.framework.KeyProblem
import com.localingo.controller.core.AppServices
import com.localingo.controller.settings.ModelFileState
import com.localingo.controller.settings.ProviderLine
import com.localingo.controller.settings.ReasonKind
import com.localingo.controller.settings.reasonKindOf

/** The catalog id of the language model the setup offers: Gemma 4 E2B. */
internal const val PHONE_MODEL: String = "gemma-4-e2b"

/**
 * The catalog entry of the setup's [model], from the AI module of [services]: the small model's pack, or Gemma's file.
 * Throws IllegalStateException when the catalog has no such entry (the catalog is fixed in the app, so that is a bug).
 */
internal fun entryOf(services: AppServices, model: SetupModel): CatalogEntry {
    for (entry in services.ai.catalog().entries) {
        if (model == SetupModel.SMALL && entry.kind == DownloadKind.BERT_PACK) {
            return entry
        }
        if (model == SetupModel.PHONE && entry.id == PHONE_MODEL) {
            return entry
        }
    }
    throw IllegalStateException("the catalog has no file for the setup's model $model")
}

/** True when this phone cannot run [model] (only Gemma needs much memory; the AI module says why it cannot run). */
internal fun tooLittleMemory(services: AppServices, model: SetupModel): Boolean {
    if (model != SetupModel.PHONE) {
        return false
    }
    val entry = entryOf(services, model)
    for (info in services.ai.models()) {
        if (info.entry == entry) {
            // The first model of that file decides.
            val reason = info.reason
            if (reason == null) {
                return false
            }
            return reasonKindOf(reason) == ReasonKind.TOO_LITTLE_MEMORY
        }
    }
    return false
}

/**
 * What is chosen when the first page opens: the models that are on the phone already, else the small model (the
 * recommended one). A model this phone is too small for is never chosen.
 */
internal fun initialChoice(services: AppServices): Set<SetupModel> {
    val installed = LinkedHashSet<SetupModel>()
    for (model in SetupModel.entries) {
        if (services.ai.isInstalled(entryOf(services, model)) && !tooLittleMemory(services, model)) {
            installed.add(model)
        }
    }
    if (installed.isEmpty()) {
        installed.add(SetupModel.SMALL)
    }
    return installed
}

/**
 * The answer the internet page starts with: on in a debug build (the testing build uses the internet by default), off
 * in a release build, and on when the learner has already turned the switch on.
 */
internal fun initialInternet(services: AppServices): Boolean {
    return services.debuggable || services.store.settings.internetAllowed
}

/** The online providers for the key page, each with whether the learner connected it. */
internal fun providersOf(services: AppServices): List<ProviderLine> {
    val lines = ArrayList<ProviderLine>()
    for (provider in services.ai.providers()) {
        lines.add(ProviderLine(provider.id.key, provider.name, services.ai.isConnected(provider.id), provider.keyUrl))
    }
    return lines
}

/** The key of the first online provider (the one the key page starts with). */
internal fun firstProviderKey(services: AppServices): String {
    return services.ai.providers().first().id.key
}

/** The two models of the first page, each with what it downloads and whether this phone is too small for it. */
internal fun optionsOf(services: AppServices, chosen: Set<SetupModel>): List<SetupModelOption> {
    val options = ArrayList<SetupModelOption>()
    for (model in SetupModel.entries) {
        val entry = entryOf(services, model)
        // Only Gemma has a memory need worth saying.
        var memoryNeeded = 0L
        if (model == SetupModel.PHONE) {
            memoryNeeded = entry.memoryNeededMb
        }
        options.add(
            SetupModelOption(
                model = model,
                selected = chosen.contains(model),
                recommended = model == SetupModel.SMALL,
                sizeBytes = entry.sizeBytes,
                memoryNeededMb = memoryNeeded,
                installed = services.ai.isInstalled(entry),
                tooLittleMemory = tooLittleMemory(services, model),
            ),
        )
    }
    return options
}

/**
 * The state of the setup screen, from what the presenter keeps ([page], [chosen], [internetChoice], [provider],
 * [keyProblem], [keyChecking]), the model files of the chosen models ([files]) and whether the setup can end now
 * ([canContinue]).
 */
internal fun setupStateOf(
    services: AppServices,
    page: SetupPage,
    chosen: Set<SetupModel>,
    internetChoice: Boolean,
    provider: String,
    keyProblem: KeyProblem?,
    keyChecking: Boolean,
    files: List<ModelFileState>,
    canContinue: Boolean,
): SetupState {
    val settings = services.store.settings

    // What the chosen models still download: the files that are not installed and whose address is set.
    var downloadBytes = 0L
    for (model in SetupModel.entries) {
        if (chosen.contains(model)) {
            val entry = entryOf(services, model)
            if (!services.ai.isInstalled(entry) && entry.addressIsSet) {
                downloadBytes = downloadBytes + entry.sizeBytes
            }
        }
    }

    return SetupState(
        page = page,
        models = optionsOf(services, chosen),
        downloadBytes = downloadBytes,
        internetChoice = internetChoice,
        // With the internet off and no Gemma, nothing on the phone could write.
        writingNeedsInternet = !internetChoice && !chosen.contains(SetupModel.PHONE),
        providers = providersOf(services),
        provider = provider,
        keyProblem = keyProblem,
        keyChecking = keyChecking,
        // Connecting a key sends a request, so it needs the switch.
        keyNeedsInternet = !settings.internetAllowed,
        files = files,
        internetAllowed = settings.internetAllowed,
        canContinue = canContinue,
        writerReady = services.models.isReady(),
    )
}

/** The state the setup starts with, before the screen is shown: the models page. */
internal fun firstState(services: AppServices): SetupState {
    val chosen = initialChoice(services)
    return setupStateOf(
        services,
        SetupPage.MODELS,
        chosen,
        initialInternet(services),
        firstProviderKey(services),
        null,
        false,
        emptyList(),
        true,
    )
}
