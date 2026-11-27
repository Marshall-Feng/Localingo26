package com.localingo.controller.settings

// ModelFileStates.kt
//
// What this file does: it says, for each model file of the AI module's catalog (the small model and the language
// models), what Settings and the setup show about it: installed, can be offered, downloading, waiting for Wi-Fi, being
// checked, refused, or nothing to offer (and why).
//
// How it fits: ModelFileDownloads (ModelFileDownloads.kt) remembers which file is being downloaded or checked and
// which were refused, and calls modelFilesOf to build the list; Settings shows it in its model section and the setup
// on its downloads page. It reads the AI module (the catalog, what is installed, why a model cannot run), the
// download service (its status) and the switch "Use the internet".

import com.localingo.ai.framework.CatalogEntry
import com.localingo.ai.framework.ModelInfo
import com.localingo.ai.framework.downloadHostOf
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.DownloadProblem
import com.localingo.controller.core.DownloadStatus

/**
 * What the screen says about one model file:
 * - NONE: nothing but the reason (the file cannot be offered: this phone has too little memory, or its address is not
 *   set yet);
 * - PRESENT: the file is on the phone and was checked;
 * - OFFER: it is missing and the internet switch is on (the screen offers the download);
 * - CABLE: it is missing and the switch is off (the screen says how to copy it with a cable);
 * - RUNNING: it is being downloaded; WAITING: the phone holds the download until it has Wi-Fi;
 * - CHECKING: it arrived (or was copied) and is being checked;
 * - FAILED: the download or the check did not work (see the problem and the reason of ModelFileState).
 */
enum class ModelFileKind { NONE, PRESENT, OFFER, CABLE, RUNNING, WAITING, CHECKING, FAILED }

/**
 * One model file for the screen:
 * - [kind]: what the screen says (see ModelFileKind);
 * - [id], [name] ("Gemma 4 E2B"), [fileName]: the catalog entry; [host]: where the download comes from ("" while its
 *   address is not set); [sizeBytes]: the size of the file asked for;
 * - [megabytes]: the size of the file on the phone (PRESENT); [doneBytes]: how much of the download arrived (RUNNING);
 * - [problem]: why a download failed; [reason]: the AI module's sentence for a file that cannot be offered or was
 *   refused, and [reasonKind] the kind of that sentence (the screen words it in the learner's language);
 * - [mobileData]: whether the learner allowed mobile data (the offer then does not say "Wi-Fi only");
 * - [credit]: the credit the file's license asks for ("" when it asks for none): a name and a license, shown as it is.
 */
data class ModelFileState(
    val kind: ModelFileKind,
    val id: String,
    val name: String,
    val fileName: String,
    val host: String,
    val sizeBytes: Long,
    val megabytes: Int = 0,
    val doneBytes: Long = 0,
    val problem: DownloadProblem? = null,
    val reason: String? = null,
    val mobileData: Boolean = false,
    val reasonKind: ReasonKind? = null,
    val credit: String = "",
)

/**
 * What a screen remembers about the model files: which one a download was asked for ([downloading]), which one the AI
 * module is checking ([checking]) and why a file was refused, by file id ([refused]).
 */
internal class ModelFilesNow(
    val downloading: String? = null,
    val checking: String? = null,
    val refused: Map<String, String> = emptyMap(),
)

/**
 * What the screen says about each model file of the AI module's catalog, from the module (is it installed, can it run,
 * why not), the download (its status), the switch "Use the internet" and what the screen remembers ([now]). A download
 * refused because the switch was off is not shown as a failure: the screen then explains the cable (or offers the
 * download again).
 */
internal fun modelFilesOf(services: AppServices, now: ModelFilesNow): List<ModelFileState> {
    val settings = services.store.settings
    val infos = services.ai.models()
    val result = ArrayList<ModelFileState>()
    for (entry in services.ai.catalog().entries) {
        // Where the download comes from, shown before it starts; nothing while the address is not set.
        var host = ""
        if (entry.addressIsSet) {
            val entryHost = downloadHostOf(entry.url)
            if (entryHost != null) {
                host = entryHost
            }
        }

        // What the AI module says about the model of this file: why it cannot run (null when it can, or when the
        // module lists no model for it).
        val info = modelOfEntry(infos, entry)
        var moduleReason: String? = null
        if (info != null) {
            moduleReason = info.reason
        }

        // The offer when the file is missing: a download while the internet switch is on (or while the setup runs its
        // own download, which the learner asked for on its first page), else how to copy it with a cable.
        val offer: ModelFileKind
        if (settings.internetAllowed || services.setupDownloads) {
            offer = ModelFileKind.OFFER
        } else {
            offer = ModelFileKind.CABLE
        }

        // What the screen says, in this order: a check under way, the file installed, the file refused, the download
        // that was asked for, a file that cannot be offered, and otherwise the offer.
        var kind: ModelFileKind
        var megabytes = 0
        var doneBytes = 0L
        var problem: DownloadProblem? = null
        var reason: String? = null
        val refusedReason = now.refused[entry.id]
        if (now.checking == entry.id) {
            kind = ModelFileKind.CHECKING
        } else if (services.ai.isInstalled(entry)) {
            kind = ModelFileKind.PRESENT
            megabytes = entry.megabytes
            reason = moduleReason
        } else if (refusedReason != null) {
            kind = ModelFileKind.FAILED
            problem = DownloadProblem.BAD_FILE
            reason = refusedReason
        } else if (now.downloading == entry.id) {
            val download = services.downloads.status()
            if (download is DownloadStatus.Running) {
                kind = ModelFileKind.RUNNING
                doneBytes = download.doneBytes
            } else if (download == DownloadStatus.Waiting) {
                kind = ModelFileKind.WAITING
            } else if (download == DownloadStatus.Checking) {
                kind = ModelFileKind.CHECKING
            } else if (download is DownloadStatus.Failed && download.problem != DownloadProblem.INTERNET_OFF) {
                kind = ModelFileKind.FAILED
                problem = download.problem
            } else {
                // Idle, Done, or refused because the switch was off: the offer again.
                kind = offer
            }
        } else if (!entry.addressIsSet || isMemoryReason(moduleReason)) {
            // A file that cannot be offered: its address is not set yet, or the phone has too little memory for it.
            kind = ModelFileKind.NONE
            reason = moduleReason
        } else {
            kind = offer
        }

        result.add(fileState(entry, host, settings.mobileDataAllowed, kind, megabytes, doneBytes, problem, reason))
    }
    return result
}

// The model of the AI module that the catalog [entry] is the file of, or null.
private fun modelOfEntry(infos: List<ModelInfo>, entry: CatalogEntry): ModelInfo? {
    for (info in infos) {
        if (info.entry == entry) {
            return info
        }
    }
    return null
}

// True when [reason] says the phone has too little memory for the model (the module's sentence starts so).
private fun isMemoryReason(reason: String?): Boolean {
    if (reason == null) {
        return false
    }
    return reason.startsWith("needs about")
}

// The state of the file of [entry] with the facts found above; the kind of the reason is read from its sentence.
private fun fileState(
    entry: CatalogEntry,
    host: String,
    mobileData: Boolean,
    kind: ModelFileKind,
    megabytes: Int,
    doneBytes: Long,
    problem: DownloadProblem?,
    reason: String?,
): ModelFileState {
    var reasonKind: ReasonKind? = null
    if (reason != null) {
        reasonKind = reasonKindOf(reason)
    }
    return ModelFileState(
        kind = kind,
        id = entry.id,
        name = entry.name,
        fileName = entry.fileName,
        host = host,
        sizeBytes = entry.sizeBytes,
        megabytes = megabytes,
        doneBytes = doneBytes,
        problem = problem,
        reason = reason,
        mobileData = mobileData,
        reasonKind = reasonKind,
        credit = entry.attribution,
    )
}
