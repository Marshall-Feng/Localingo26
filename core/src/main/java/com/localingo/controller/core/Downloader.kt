package com.localingo.controller.core

// Downloader.kt
//
// What this file does: it declares the one way the app fetches a file from the internet (a model file), as the
// plain-Kotlin code sees it: a request (an address, a name, a size and a checksum), where the download is (its status),
// why it did not work, and the port of the phone's download service (Downloader). The controller never sees a
// connection. A download sends nothing about the learner: only the request for the file.
//
// How it fits: the view (view/platform) fills in the port with the phone's own download service. The app services
// (AppServices) put a GatedDownloader (GatedDownloader.kt) in front of it, which keeps the three promises ("only when
// the learner turned the internet on", "only from a host the app names", "never a file that cannot fit"). The setup
// and Settings start the downloads.

/**
 * A file to fetch:
 * - [url]: the https address (on an allowed host, see the AI module's Catalog.kt);
 * - [fileName]: the name the file is kept under in the models folder;
 * - [sizeBytes] and [sha256] (64 lower-case hexadecimal digits): what the finished file must be;
 * - [mobileData]: whether the phone's mobile data may be used (the learner allowed it); when false, the download waits
 *   for Wi-Fi.
 */
data class DownloadRequest(
    val url: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val mobileData: Boolean,
)

/** Why a download did not start or did not finish. The screens say each in plain words. */
enum class DownloadProblem {
    // The Settings switch "Use the internet" is off: nothing is started.
    INTERNET_OFF,

    // The address is not an https address on a host the app names. Only a bug or a changed table can cause it.
    ADDRESS_NOT_ALLOWED,

    // The phone has less free space than the file needs.
    NOT_ENOUGH_SPACE,

    // The phone could not reach the host, or the connection broke and the download service gave up.
    NO_CONNECTION,

    // The file arrived but is not the file that was asked for (another size or another checksum): it was deleted.
    BAD_FILE,

    // Any other failure of the download service.
    FAILED,
}

/**
 * Where a download is:
 * - Idle: none started (or the last one was cancelled);
 * - Running: [Running.doneBytes] arrived so far;
 * - Waiting: the phone holds the download until it has Wi-Fi (or a connection), then goes on by itself;
 * - Checking: all arrived and the checksum is being checked;
 * - Done: the file is in the models folder;
 * - Failed: it did not work, for the [Failed.problem].
 */
sealed interface DownloadStatus {
    data object Idle : DownloadStatus
    data class Running(val doneBytes: Long) : DownloadStatus
    data object Waiting : DownloadStatus
    data object Checking : DownloadStatus
    data object Done : DownloadStatus
    data class Failed(val problem: DownloadProblem) : DownloadStatus

    /** True while a download is under way: it runs, waits for a connection, or is being checked. */
    fun isActive(): Boolean {
        return this is Running || this is Waiting || this is Checking
    }
}

/**
 * The phone's download service. One download at a time. Every function is called on the main thread, and the change
 * listener is called on it too.
 */
interface Downloader {

    /** Where the download is now. */
    fun status(): DownloadStatus

    /** The free space, in bytes, where the file will be kept. */
    fun freeBytes(): Long

    /**
     * Starts fetching [request]: fetch it, check its size and checksum, and move it into the models folder under its
     * file name; a file that is not what was asked for is deleted. Does nothing while a download is under way. The
     * progress is read with status.
     */
    fun start(request: DownloadRequest)

    /** Ends the download that is under way and removes what arrived. Does nothing when none is. */
    fun cancel()

    /**
     * Gives the function to call, on the main thread, when the status may have changed (progress, a state change);
     * null takes it back.
     */
    fun setOnChange(listener: (() -> Unit)?)
}

/**
 * The downloader of a build that has none: it starts nothing and says the download failed. The default of
 * AppServices.
 */
object NoDownloader : Downloader {

    // True after a start, until a cancel.
    private var failed: Boolean = false

    override fun status(): DownloadStatus {
        if (failed) {
            return DownloadStatus.Failed(DownloadProblem.FAILED)
        }
        return DownloadStatus.Idle
    }

    override fun freeBytes(): Long {
        return Long.MAX_VALUE
    }

    override fun start(request: DownloadRequest) {
        failed = true
    }

    override fun cancel() {
        failed = false
    }

    override fun setOnChange(listener: (() -> Unit)?) {
    }
}
