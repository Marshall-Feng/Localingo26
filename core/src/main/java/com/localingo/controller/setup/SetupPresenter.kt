package com.localingo.controller.setup

// SetupPresenter.kt
//
// What this file does: it runs the setup, "How should Gallito think?". The learner chooses which model to download
// (the small model that understands, Gemma that writes, or both: at least one, because the app needs a model on the
// phone), answers whether the app may use the internet (on by default in a debug build, off in a release build),
// connects the key of a free online writer when there is no Gemma and the internet is on, and downloads the chosen
// models. The setup can be skipped at any page: leaving changes nothing.
//
// How it fits: the app services (AppServices) make it for Route.Setup; the setup screen draws its state and calls its
// actions. Settings and a step whose key was refused open it on its key page (AppServices.openSetup). It only calls
// what the AI module offers (connect, the catalog and its checked downloads) and tells the app's ModelChoices
// (AppServices.models) what to use; it decides nothing about the steps. The downloads go through the gate in front of
// the downloader and are checked by the module (ModelFileDownloads, from the Settings feature). The setup's own
// download runs even while the internet switch is off, because the learner asked for it on the first page
// (AppServices.setupDownloads, set only here). Connecting a key needs the internet switch on.

import com.localingo.ai.framework.CatalogEntry
import com.localingo.ai.framework.KeyCheck
import com.localingo.ai.framework.KeyProblem
import com.localingo.ai.framework.ModelId
import com.localingo.ai.llm.ProviderId
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Outcome
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.controller.settings.ModelFileDownloads
import com.localingo.controller.settings.ModelFileKind
import com.localingo.controller.settings.ModelFileState

/** The presenter of the setup, with the app [services]. */
class SetupPresenter(private val services: AppServices) : Presenter<SetupState>(firstState(services)), SetupActions {

    // The page the learner is on.
    private var page: SetupPage = SetupPage.MODELS

    // The models the learner chose on the first page.
    private var chosen: Set<SetupModel> = initialChoice(services)

    // The answer on the internet page, applied only when the learner goes on.
    private var internetChoice: Boolean = initialInternet(services)

    // The key of the provider chosen on the key page ("groq").
    private var provider: String = firstProviderKey(services)

    // Why the last key was not accepted, or null; and true while the provider is being asked about a key.
    private var keyProblem: KeyProblem? = null
    private var keyChecking = false

    // True when the key page opened by itself (from Settings, or from a step whose key was refused): it ends there,
    // with no downloads after it. False when it is a page of the first launch.
    private var keyPageAlone = false

    // True once the key page was part of this pass through the setup, so that Back from the downloads returns to it.
    private var keyPageShown = false

    // The downloads of this screen. When a file was installed (or refused), the next file of the setup is started and
    // the state is made again.
    private val modelFiles = ModelFileDownloads(services, {
        continueDownloads()
        refresh()
    })

    // Called by the store after every change (the internet switch, the choices). It is kept in a value so that dispose
    // can take the same function off the store's list again.
    private val refresher: () -> Unit = { refresh() }

    init {
        services.store.addListener(refresher)
    }

    /** The app dropped this presenter: later answers are ignored, the setup's own download stops being allowed. */
    override fun dispose() {
        modelFiles.disposed = true
        services.setupDownloads = false
        services.store.removeListener(refresher)
    }

    // A screen that comes back starts at the models page, or at the key page when the app asked for it (Settings, or a
    // step whose key was refused, set that when it opened the setup).
    override fun onAttached() {
        keyProblem = null
        keyPageShown = false
        chosen = initialChoice(services)
        internetChoice = initialInternet(services)
        if (services.setupOnKeyPage) {
            // The request is read once.
            services.setupOnKeyPage = false
            keyPageAlone = true
            // The key page starts at the provider of the chosen writer, when that is an online model.
            val writer = ModelId.parse(services.store.settings.writer)
            if (writer is ModelId.Online) {
                provider = writer.provider
            }
            go(SetupPage.KEY)
        } else {
            keyPageAlone = false
            go(SetupPage.MODELS)
        }
        // A model file that was copied to the phone by hand is checked now.
        modelFiles.checkCopied()
    }

    override fun toggleModel(model: SetupModel) {
        if (page != SetupPage.MODELS) {
            return
        }
        // A model this phone is too small for cannot be chosen (the screen shows why, and its switch is off).
        if (tooLittleMemory(services, model)) {
            return
        }
        val changed = LinkedHashSet(chosen)
        if (changed.contains(model)) {
            changed.remove(model)
        } else {
            changed.add(model)
        }
        chosen = changed
        refresh()
    }

    override fun modelsDone() {
        if (page != SetupPage.MODELS || chosen.isEmpty()) {
            return
        }
        go(SetupPage.INTERNET)
    }

    override fun chooseInternet(on: Boolean) {
        if (page != SetupPage.INTERNET) {
            return
        }
        internetChoice = on
        refresh()
    }

    override fun internetDone() {
        if (page != SetupPage.INTERNET) {
            return
        }
        // The answer is applied now: from here on, the switch of Settings is the learner's answer.
        services.setInternetAllowed(internetChoice)
        // A free online writer is needed when nothing chosen can write (no Gemma). It needs the internet and a key.
        keyPageShown = internetChoice && !chosen.contains(SetupModel.PHONE)
        if (keyPageShown) {
            go(SetupPage.KEY)
        } else {
            go(SetupPage.DOWNLOADS)
        }
    }

    override fun allowInternet() {
        if (page != SetupPage.KEY) {
            return
        }
        services.setInternetAllowed(true)
        refresh()
    }

    override fun chooseProvider(id: String) {
        if (page != SetupPage.KEY || ProviderId.fromKey(id) == null) {
            return
        }
        provider = id
        keyProblem = null
        refresh()
    }

    override fun connectKey(key: String) {
        // One check at a time: a second press while the provider is asked does nothing. Connecting sends a request, so
        // it needs the switch "Use the internet" (the page offers the button that turns it on).
        if (page != SetupPage.KEY || keyChecking || !services.store.settings.internetAllowed) {
            return
        }
        val id = ProviderId.fromKey(provider)
        if (id == null) {
            return
        }
        keyChecking = true
        keyProblem = null
        refresh()
        // The AI module checks the shape of the key and asks the provider (the network): off the main thread. The key
        // itself is only passed on; it is kept by the module only when the provider accepts it.
        services.runner.onModel({ services.ai.connect(id, key) }, { outcome -> keyChecked(id, outcome) })
    }

    // Back on the main thread with the answer about the key of the provider [id] ([outcome]).
    private fun keyChecked(id: ProviderId, outcome: Outcome<KeyCheck>) {
        keyChecking = false
        // A job that threw is a key that could not be checked now.
        var check: KeyCheck? = null
        if (outcome is Outcome.Ok) {
            check = outcome.value
        }
        if (check == null || !check.ok) {
            var problem: KeyProblem? = null
            if (check != null) {
                problem = check.problem
            }
            if (problem == null) {
                problem = KeyProblem.OTHER
            }
            keyProblem = problem
            refresh()
            return
        }
        keyProblem = null
        // The learner left the page or chose another provider meanwhile: the key is kept, and nothing else changes.
        if (page != SetupPage.KEY || provider != id.key) {
            refresh()
            return
        }
        // The provider's first model writes.
        services.models.setWriter(ModelId.Online(id.key, defaultModelOf(id)))
        if (keyPageAlone) {
            go(SetupPage.DONE)
        } else {
            go(SetupPage.DOWNLOADS)
        }
    }

    // The first (default) model of the provider [id].
    private fun defaultModelOf(id: ProviderId): String {
        for (each in services.ai.providers()) {
            if (each.id == id) {
                return each.defaultModel
            }
        }
        throw IllegalStateException("the AI module has no provider ${id.key}")
    }

    override fun skipKey() {
        if (page != SetupPage.KEY) {
            return
        }
        if (keyPageAlone) {
            leave()
        } else {
            go(SetupPage.DOWNLOADS)
        }
    }

    override fun download() {
        if (page != SetupPage.DOWNLOADS || modelFiles.busy()) {
            return
        }
        startNextDownload()
        refresh()
    }

    override fun cancelDownload() {
        modelFiles.cancel()
    }

    override fun finish() {
        // On the downloads page the setup ends only when what it needs is there.
        if (page == SetupPage.DOWNLOADS && !canContinue()) {
            return
        }
        if (page == SetupPage.DOWNLOADS) {
            concludeSetup()
        }
        leave()
    }

    override fun skip() {
        leave()
    }

    override fun back() {
        when (page) {
            SetupPage.MODELS, SetupPage.DONE -> leave()
            SetupPage.INTERNET -> go(SetupPage.MODELS)
            SetupPage.KEY -> {
                if (keyPageAlone) {
                    leave()
                } else {
                    go(SetupPage.INTERNET)
                }
            }
            SetupPage.DOWNLOADS -> {
                if (keyPageShown) {
                    go(SetupPage.KEY)
                } else {
                    go(SetupPage.INTERNET)
                }
            }
        }
    }

    // The catalog files of the chosen models, small model first.
    private fun chosenFiles(): List<CatalogEntry> {
        val files = ArrayList<CatalogEntry>()
        for (model in SetupModel.entries) {
            if (chosen.contains(model)) {
                files.add(entryOf(services, model))
            }
        }
        return files
    }

    // The chosen files that still need a download: not installed, and with an address to download from.
    private fun filesToDownload(): List<CatalogEntry> {
        val pending = ArrayList<CatalogEntry>()
        for (entry in chosenFiles()) {
            if (!services.ai.isInstalled(entry) && entry.addressIsSet) {
                pending.add(entry)
            }
        }
        return pending
    }

    // Starts the download of the first chosen file that still needs one; with none left, the setup is concluded.
    private fun startNextDownload() {
        val pending = filesToDownload()
        if (pending.isEmpty()) {
            concludeSetup()
            return
        }
        modelFiles.download(pending[0].id)
    }

    // A file was installed or refused: the next one starts, or the setup ends. After a refused file nothing starts by
    // itself: the learner sees the failure and presses the button again.
    private fun continueDownloads() {
        if (page != SetupPage.DOWNLOADS || modelFiles.busy()) {
            return
        }
        if (filesToDownload().isEmpty()) {
            concludeSetup()
            return
        }
        for (file in modelFiles.states()) {
            if (file.kind == ModelFileKind.FAILED) {
                return
            }
        }
        startNextDownload()
    }

    // The setup is complete when what it needs is installed: Gemma, when it was chosen and is there, then writes. The
    // model choices are applied again in every case (a new small model is used from now on).
    private fun concludeSetup() {
        if (chosen.contains(SetupModel.PHONE) && services.ai.isInstalled(entryOf(services, SetupModel.PHONE))) {
            services.models.setWriter(ModelId.Phone(PHONE_MODEL))
        }
        services.models.applyChoices()
        if (canContinue()) {
            go(SetupPage.DONE)
        }
    }

    // True when the setup can end: every chosen model that can be downloaded is installed (a file with no address is
    // never required: it cannot be downloaded).
    private fun canContinue(): Boolean {
        for (entry in chosenFiles()) {
            if (!services.ai.isInstalled(entry) && entry.addressIsSet) {
                return false
            }
        }
        return true
    }

    // Shows the page [next]. The setup's own download is allowed while its page is shown, and only then.
    private fun go(next: SetupPage) {
        page = next
        services.setupDownloads = next == SetupPage.DOWNLOADS
        refresh()
    }

    // Leaves the setup and goes back to the screen under it.
    private fun leave() {
        services.setupDownloads = false
        // A download that is still under way is the setup's own: with the switch off it ends with the setup.
        if (modelFiles.busy() && !services.store.settings.internetAllowed) {
            modelFiles.cancel()
        }
        if (services.navigator.current is Route.Setup) {
            services.navigator.back()
        }
    }

    // Makes the state again. The screen shows only the files of the chosen models.
    private fun refresh() {
        val chosenIds = HashSet<String>()
        for (entry in chosenFiles()) {
            chosenIds.add(entry.id)
        }
        val files = ArrayList<ModelFileState>()
        for (file in modelFiles.states()) {
            if (chosenIds.contains(file.id)) {
                files.add(file)
            }
        }
        state = setupStateOf(
            services,
            page,
            chosen,
            internetChoice,
            provider,
            keyProblem,
            keyChecking,
            files,
            canContinue(),
        )
    }

    // The phone's services changed what the screen shows (a download made progress or ended).
    override fun phoneChanged() {
        modelFiles.phoneChanged()
        refresh()
    }
}
