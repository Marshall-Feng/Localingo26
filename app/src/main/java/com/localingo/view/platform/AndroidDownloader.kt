package com.localingo.view.platform

// AndroidDownloader.kt
//
// What this file does: it fetches a model file with the phone's own download service (android.app.DownloadManager).
// The service does the work that must survive the app: it resumes after a lost connection, waits for Wi-Fi when the
// learner did not allow mobile data, shows one notification with fixed words, and goes on while the app is closed.
// This class asks for the download, reads its progress once a second while the app runs, and then does what only the
// app can: it checks the finished file (its size and its SHA-256, read in pieces on a background thread), moves it into
// the models folder, and deletes a file that is not the one asked for. What it is fetching is kept in the app's
// preferences (a file name, a size and a checksum, never anything about the learner), so a download that finished
// while the app was closed is checked and moved the next time the app starts. The app has no network code of its own:
// the only thing that reaches the internet is the phone's service, given an address that the gate in front of this
// class (GatedDownloader) already checked.
//
// How it fits: this fills in the controller's Downloader port; the app services put GatedDownloader in front of it.
// Every function runs on the main thread.

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import com.localingo.R
import com.localingo.controller.core.DownloadProblem
import com.localingo.controller.core.DownloadRequest
import com.localingo.controller.core.DownloadStatus
import com.localingo.controller.core.Downloader
import com.localingo.view.core.AppLanguage
import java.io.File
import java.security.MessageDigest

// How often the progress is read while a download is under way, in milliseconds.
private const val POLL_MS: Long = 1000L

// The folder (under the app's external files folder) where the service writes the file while it arrives. It is not the
// models folder, so a half-written file is never taken for the model.
private const val PARTIAL_FOLDER: String = "downloads"

// The preference file and keys that remember the download across a restart of the app.
private const val PREFS: String = "download"
private const val KEY_ID: String = "id"
private const val KEY_FILE: String = "file"
private const val KEY_SIZE: String = "size"
private const val KEY_SHA: String = "sha256"

/**
 * The phone's Downloader. [context] is the application's context; [language] gives the app language now, for the
 * words of the download's notification.
 */
class AndroidDownloader(private val context: Context, private val language: () -> String) : Downloader {

    // What is being fetched: the name the file will have, and the size and checksum it must have.
    private class Job(val fileName: String, val sizeBytes: Long, val sha256: String)

    // The phone's download service; it exists on every phone this app runs on, so a missing one stops the app loudly.
    private val manager: DownloadManager = downloadService(context)
    // The app's preference file for the download. Its type (SharedPreferences) is left to the compiler: Android always
    // gives one, so the code does not test it.
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // The main thread's queue, for the progress reading and for the result of a check.
    private val handler: Handler = Handler(Looper.getMainLooper())

    private var listener: (() -> Unit)? = null
    private var current: DownloadStatus = DownloadStatus.Idle
    private var job: Job? = null

    // The service's number for the download, or -1 when there is none.
    private var id: Long = -1L

    // Counts the downloads and cancels: a check of the finished file that ends after a cancel sees that its number is
    // old and puts nothing in the models folder. Written on the main thread, read on the checking thread ("Volatile":
    // a change is seen at once).
    @Volatile
    private var generation: Int = 0

    // Reads the progress and asks to be run again while the download is under way.
    private val poll: Runnable = object : Runnable {
        override fun run() {
            refresh()
            if (current is DownloadStatus.Running || current == DownloadStatus.Waiting) {
                handler.postDelayed(this, POLL_MS)
            }
        }
    }

    init {
        resume()
    }

    // The download service of [context]. Throws IllegalStateException when the phone has none.
    private fun downloadService(context: Context): DownloadManager {
        val service = context.getSystemService(DownloadManager::class.java)
        if (service == null) {
            throw IllegalStateException("this phone has no download service")
        }
        return service
    }

    override fun status(): DownloadStatus {
        return current
    }

    override fun freeBytes(): Long {
        val folder = context.getExternalFilesDir(null)
        if (folder == null) {
            return 0
        }
        return StatFs(folder.path).availableBytes
    }

    override fun start(request: DownloadRequest) {
        if (current.isActive()) {
            return
        }
        val folder = context.getExternalFilesDir(PARTIAL_FOLDER)
        if (folder == null) {
            fail(DownloadProblem.FAILED)
            return
        }
        // An old file of the same name would make the service pick another name for the new one.
        File(folder, request.fileName).delete()
        // Wi-Fi only unless the learner allowed mobile data ("or" joins the two kinds of network).
        var types = DownloadManager.Request.NETWORK_WIFI
        if (request.mobileData) {
            types = DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE
        }
        // The request. Its title is the same words every time, in the app language, and says nothing about the learner.
        val ask = DownloadManager.Request(Uri.parse(request.url))
        ask.setTitle(AppLanguage.wrap(context, language()).getString(R.string.download_title))
        ask.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
        ask.setAllowedNetworkTypes(types)
        ask.setDestinationInExternalFilesDir(context, PARTIAL_FOLDER, request.fileName)
        try {
            id = manager.enqueue(ask)
        } catch (error: RuntimeException) {
            // The service refused (for example the shared storage is not there): the learner is told it did not work.
            fail(DownloadProblem.FAILED)
            return
        }
        job = Job(request.fileName, request.sizeBytes, request.sha256)
        remember()
        change(DownloadStatus.Running(0))
        handler.removeCallbacks(poll)
        handler.postDelayed(poll, POLL_MS)
    }

    override fun cancel() {
        generation = generation + 1
        handler.removeCallbacks(poll)
        // Removing the download also deletes what arrived of it.
        if (id >= 0) {
            manager.remove(id)
        }
        val working = job
        if (working != null) {
            partialFile(working).delete()
        }
        forget()
        change(DownloadStatus.Idle)
    }

    override fun setOnChange(listener: (() -> Unit)?) {
        this.listener = listener
    }

    // ----- Reading the service -----

    // Picks up a download that was started before the app was closed: it is read at once, and checked if it finished
    // meanwhile.
    private fun resume() {
        val savedId = prefs.getLong(KEY_ID, -1)
        val name = prefs.getString(KEY_FILE, null)
        if (savedId < 0 || name == null) {
            return
        }
        id = savedId
        var sha = prefs.getString(KEY_SHA, "")
        if (sha == null) {
            sha = ""
        }
        job = Job(name, prefs.getLong(KEY_SIZE, 0), sha)
        current = DownloadStatus.Running(0)
        poll.run()
    }

    // Asks the service where the download is and turns its answer into a status. A download the service no longer
    // knows (the learner removed it in the phone's Downloads) is ended quietly.
    private fun refresh() {
        val working = job
        if (working == null) {
            return
        }
        // A "cursor" walks the rows of the service's answer; it is closed at the end, also after a failure.
        val query = DownloadManager.Query()
        query.setFilterById(id)
        val cursor = manager.query(query)
        try {
            if (!cursor.moveToFirst()) {
                forget()
                change(DownloadStatus.Idle)
                return
            }
            val state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val soFar = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            if (state == DownloadManager.STATUS_PENDING) {
                change(DownloadStatus.Running(0))
            } else if (state == DownloadManager.STATUS_RUNNING) {
                change(DownloadStatus.Running(soFar))
            } else if (state == DownloadManager.STATUS_PAUSED) {
                // Paused: queued for Wi-Fi, waiting for the network, or waiting to retry. The service goes on by
                // itself.
                change(DownloadStatus.Waiting)
            } else if (state == DownloadManager.STATUS_SUCCESSFUL) {
                verify(working)
            } else if (state == DownloadManager.STATUS_FAILED) {
                fail(problemOf(reason))
            }
        } finally {
            cursor.close()
        }
    }

    // The problem for a failed download, from the service's [reason] code: no space, a broken connection, or any other
    // failure.
    private fun problemOf(reason: Int): DownloadProblem {
        if (reason == DownloadManager.ERROR_INSUFFICIENT_SPACE || reason == DownloadManager.ERROR_DEVICE_NOT_FOUND) {
            return DownloadProblem.NOT_ENOUGH_SPACE
        }
        if (reason == DownloadManager.ERROR_HTTP_DATA_ERROR || reason == DownloadManager.ERROR_CANNOT_RESUME) {
            return DownloadProblem.NO_CONNECTION
        }
        return DownloadProblem.FAILED
    }

    // ----- Checking and moving the finished file -----

    // The file of [working] as the service wrote it, before it is checked.
    private fun partialFile(working: Job): File {
        return File(context.getExternalFilesDir(PARTIAL_FOLDER), working.fileName)
    }

    // Checks the finished file on a background thread (it is gigabytes: reading it takes a while) and moves it into the
    // models folder. The result comes back on the main thread. A check that a cancel overtook puts nothing in the
    // models folder.
    private fun verify(working: Job) {
        if (current == DownloadStatus.Checking) {
            return
        }
        change(DownloadStatus.Checking)
        generation = generation + 1
        val mine = generation
        val source = partialFile(working)
        var target: File? = null
        val models = modelsFolder(context)
        if (models != null) {
            target = File(models, working.fileName)
        }
        val destination = target
        val checker = Thread {
            val result = verifyAndMove(working, source, destination, { mine == generation })
            handler.post {
                if (mine == generation) {
                    finish(result)
                }
            }
        }
        // A "daemon" thread never keeps the app's process alive by itself.
        checker.isDaemon = true
        checker.start()
    }

    // The checking itself, on the background thread: the size, then the SHA-256 read in pieces, then the move.
    // [stillWanted] says whether the download was not cancelled meanwhile. A file that is not the one asked for is
    // deleted.
    private fun verifyAndMove(working: Job, source: File, target: File?, stillWanted: () -> Boolean): DownloadStatus {
        if (target == null) {
            return DownloadStatus.Failed(DownloadProblem.FAILED)
        }
        if (!source.isFile || source.length() != working.sizeBytes) {
            source.delete()
            return DownloadStatus.Failed(DownloadProblem.BAD_FILE)
        }
        val sum = sha256Of(source)
        if (sum != working.sha256) {
            source.delete()
            return DownloadStatus.Failed(DownloadProblem.BAD_FILE)
        }
        if (!stillWanted()) {
            return DownloadStatus.Idle
        }
        val parent = target.parentFile
        if (parent != null) {
            parent.mkdirs()
        }
        target.delete()
        // Both folders are on the same storage, so the move is a rename that costs nothing; a copy is the fallback.
        if (!source.renameTo(target)) {
            // "overwrite = true" replaces a file of that name.
            source.copyTo(target, overwrite = true)
            source.delete()
        }
        return DownloadStatus.Done
    }

    // The SHA-256 of [file] as 64 lower-case hexadecimal digits, read 1 MB at a time so memory stays small whatever the
    // size of the file.
    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = file.inputStream()
        try {
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) {
                    break
                }
                digest.update(buffer, 0, read)
            }
        } finally {
            input.close()
        }
        // Each byte as two lower-case hexadecimal digits ("%02x"), the form the checksum is written in.
        val text = StringBuilder()
        for (byte in digest.digest()) {
            text.append(String.format("%02x", byte))
        }
        return text.toString()
    }

    // The check ended with [result]: the download is forgotten (the service's entry is removed; the file is already
    // moved or deleted) and the result is shown.
    private fun finish(result: DownloadStatus) {
        if (id >= 0) {
            manager.remove(id)
        }
        forget()
        change(result)
    }

    // ----- Bookkeeping -----

    // The download did not work, for [problem]: what arrived is removed, and the problem is shown until the next start
    // or cancel.
    private fun fail(problem: DownloadProblem) {
        handler.removeCallbacks(poll)
        if (id >= 0) {
            manager.remove(id)
        }
        val working = job
        if (working != null) {
            partialFile(working).delete()
        }
        forget()
        change(DownloadStatus.Failed(problem))
    }

    // Keeps what is needed to pick the download up after a restart of the app. An editor collects the changes; its
    // "apply" (the framework's own function, not Kotlin's) saves them in the background.
    private fun remember() {
        val working = job
        if (working == null) {
            return
        }
        val editor = prefs.edit()
        editor.putLong(KEY_ID, id)
        editor.putString(KEY_FILE, working.fileName)
        editor.putLong(KEY_SIZE, working.sizeBytes)
        editor.putString(KEY_SHA, working.sha256)
        editor.apply()
    }

    // Forgets the download, in memory and in the preferences.
    private fun forget() {
        id = -1
        job = null
        val editor = prefs.edit()
        editor.clear()
        editor.apply()
    }

    // Shows a new [status] to the listener, when it is a different one.
    private fun change(status: DownloadStatus) {
        if (status == current) {
            return
        }
        current = status
        val heard = listener
        if (heard != null) {
            heard()
        }
    }
}
