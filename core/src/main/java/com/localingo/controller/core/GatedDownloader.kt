package com.localingo.controller.core

// GatedDownloader.kt
//
// What this file does: it puts three rules in front of the phone's download service, so they are kept in one place: a
// download starts only while the Settings switch "Use the internet" is on (or the setup asked for it), only from an
// https address on a host the app names, and only when the phone has room for the file and a margin.
//
// How it fits: the app services (AppServices) make one GatedDownloader around the phone's Downloader, and every
// presenter starts its downloads through it (services.downloads) and nowhere else.

import com.localingo.ai.framework.downloadHostOf

/**
 * The free space a download leaves on the phone beyond the file itself, so the phone does not fill up completely: 256
 * MB.
 */
const val DOWNLOAD_SPACE_MARGIN_BYTES: Long = 256L * 1024 * 1024

/**
 * The downloader every presenter uses: [inner] behind three rules. start starts nothing, and status says why, when
 * [internetAllowed] says the switch is off (INTERNET_OFF), when the address is not allowed (ADDRESS_NOT_ALLOWED) or
 * when the free space is less than the file plus DOWNLOAD_SPACE_MARGIN_BYTES (NOT_ENOUGH_SPACE). A refusal is shown
 * until the next start or cancel (a refusal for the switch also goes when the switch is turned on). cancel always
 * reaches [inner]. A start while a download is under way changes nothing.
 */
class GatedDownloader(private val internetAllowed: () -> Boolean, private val inner: Downloader) : Downloader {

    // Why the last start was refused, or null when it was not.
    private var refused: DownloadProblem? = null

    // The function to call after a change, or null.
    private var listener: (() -> Unit)? = null

    override fun status(): DownloadStatus {
        val problem = refused
        if (problem != null) {
            // A refusal because the switch was off is out of date once the switch is on: it is not shown any more.
            val outOfDate = problem == DownloadProblem.INTERNET_OFF && internetAllowed()
            if (!outOfDate) {
                return DownloadStatus.Failed(problem)
            }
        }
        return inner.status()
    }

    override fun freeBytes(): Long {
        return inner.freeBytes()
    }

    override fun start(request: DownloadRequest) {
        // A second tap while a download runs is harmless: nothing changes, and an earlier refusal stays out of the way.
        if (inner.status().isActive()) {
            return
        }
        // The rules, in this order: the switch, the address, the space.
        var problem: DownloadProblem? = null
        if (!internetAllowed()) {
            problem = DownloadProblem.INTERNET_OFF
        } else if (downloadHostOf(request.url) == null) {
            problem = DownloadProblem.ADDRESS_NOT_ALLOWED
        } else if (inner.freeBytes() < request.sizeBytes + DOWNLOAD_SPACE_MARGIN_BYTES) {
            problem = DownloadProblem.NOT_ENOUGH_SPACE
        }
        refused = problem
        if (problem == null) {
            inner.start(request)
        } else {
            // The inner downloader changed nothing, so this class tells the listener itself.
            changed()
        }
    }

    override fun cancel() {
        refused = null
        inner.cancel()
        changed()
    }

    override fun setOnChange(listener: (() -> Unit)?) {
        this.listener = listener
        // The inner downloader's changes reach the same listener; taking the listener back takes this one off too.
        if (listener == null) {
            inner.setOnChange(null)
        } else {
            inner.setOnChange({ listener() })
        }
    }

    // Calls the listener, when there is one.
    private fun changed() {
        val current = listener
        if (current != null) {
            current()
        }
    }
}
