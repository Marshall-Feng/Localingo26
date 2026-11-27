package com.localingo.controller.settings

// ModelFileDownloads.kt
//
// What this file does: it runs the downloads of model files for one screen. It starts a download through the app's
// gated downloader (AppServices.downloads), has the AI module check the file that arrived (or that was copied to the
// phone by hand) off the main thread, and remembers which file is under way, which is being checked and which were
// refused.
//
// How it fits: SettingsPresenter and SetupPresenter each keep one. It tells its screen when something changed (the
// function given to it), and gives the list of what to show with states() (modelFilesOf, ModelFileStates.kt). The
// check and the install are the AI module's (AiReadWrite.registerDownloaded); after a file is installed the app's model
// choices are applied again.

import com.localingo.ai.framework.CatalogEntry
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.DownloadRequest
import com.localingo.controller.core.DownloadStatus
import com.localingo.controller.core.Outcome

/**
 * The downloads of one screen, with the app [services]. [changed] is called on the main thread when something about a
 * file changed (the screen draws again). The screen calls phoneChanged when the phone's services report (a download
 * made progress or ended) and checkCopied when it is shown (a file copied by hand is checked then).
 */
class ModelFileDownloads(private val services: AppServices, private val changed: () -> Unit) {

    // The catalog id of the file whose download was asked for, or null.
    private var downloading: String? = null

    // The catalog id of the file the AI module is checking now, or null.
    private var checking: String? = null

    // The files that were refused, by catalog id, with the module's sentence.
    private val refused: LinkedHashMap<String, String> = LinkedHashMap()

    /** True once the screen was dropped: an answer that comes later is ignored. */
    var disposed: Boolean = false

    /** What the screen shows about each model file now. */
    fun states(): List<ModelFileState> {
        return modelFilesOf(services, ModelFilesNow(downloading, checking, refused))
    }

    /** True while a file is downloading or being checked. */
    fun busy(): Boolean {
        return downloading != null || checking != null
    }

    /**
     * Starts the download of the catalog file [id], only after the learner pressed the button. Nothing starts for an id
     * that is not in the catalog or whose address is not set yet; the gate refuses while the internet switch is off
     * (except during the setup's own download), for an address that is not allowed and when the phone has too little
     * space (the state then says why).
     */
    fun download(id: String) {
        val entry = services.ai.catalog().entry(id)
        if (entry == null || !entry.addressIsSet) {
            return
        }
        downloading = id
        refused.remove(id)
        val request = DownloadRequest(
            entry.url,
            entry.fileName,
            entry.sizeBytes,
            entry.sha256,
            services.store.settings.mobileDataAllowed,
        )
        services.downloads.start(request)
        changed()
    }

    /** Ends the download that is under way and removes what arrived. */
    fun cancel() {
        services.downloads.cancel()
        downloading = null
        changed()
    }

    /**
     * Called when the phone's services report. A download that ended is checked by the AI module: the file is in the
     * models folder, where the module expects it.
     */
    fun phoneChanged() {
        val id = downloading
        if (id == null) {
            return
        }
        val entry = services.ai.catalog().entry(id)
        if (entry != null && services.downloads.status() == DownloadStatus.Done && checking == null) {
            downloading = null
            check(entry)
        }
    }

    /**
     * Checks the files that are in the models folder but not installed (copied with a cable or "adb push"). A file that
     * was refused before is not checked again.
     */
    fun checkCopied() {
        for (entry in services.ai.catalog().entries) {
            val copied = !services.ai.isInstalled(entry) && services.ai.modelFileFor(entry).isFile
            if (copied && checking == null && !refused.containsKey(entry.id)) {
                check(entry)
            }
        }
    }

    // Checks the file of [entry] (its size, then its SHA-256) off the main thread and installs it. A file that is not
    // the one the catalog names is refused with the module's sentence and stays where it is.
    private fun check(entry: CatalogEntry) {
        checking = entry.id
        refused.remove(entry.id)
        val file = services.ai.modelFileFor(entry)
        services.runner.onModel({ services.ai.registerDownloaded(entry, file) }, { outcome ->
            // Back on the main thread. A screen that was dropped meanwhile changes nothing.
            if (!disposed) {
                checking = null
                if (outcome is Outcome.Ok) {
                    if (outcome.value.ok) {
                        // The file is installed: the choices of models are applied again, so a step can use it.
                        services.models.applyChoices()
                    } else {
                        refused[entry.id] = outcome.value.message
                    }
                } else if (outcome is Outcome.Failed) {
                    var message = outcome.error.message
                    if (message == null) {
                        message = "the file could not be checked"
                    }
                    refused[entry.id] = message
                }
                changed()
            }
        })
    }
}
