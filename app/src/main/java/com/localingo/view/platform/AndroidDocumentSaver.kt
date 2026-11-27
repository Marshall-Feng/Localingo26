package com.localingo.view.platform

// AndroidDocumentSaver.kt
//
// What this file does: it saves a file where the learner chooses ("Export my data"), with Android's own file picker
// (the Storage Access Framework). The learner is shown the system's "save as" screen (an Intent with
// ACTION_CREATE_DOCUMENT), chooses a place and may change the name; the app then writes the bytes to the place the
// picker gave back, through the ContentResolver, on the io thread. No permission is needed (the picker gives the app
// access to that one file only), and no network class is used. The picker is asked to offer places on this phone only
// (EXTRA_LOCAL_ONLY), which fits "nothing goes online": a cloud storage app that the phone also offers is left out.
//
// How it fits: this fills in the controller's DocumentSaver port; the My data presenter calls save. The main window
// (MainActivity) sets activity and passes the picker's answer to activityResult. Every public function runs on the main
// thread, and the answer (done) is given on it.

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.localingo.controller.core.DocumentSaver
import com.localingo.controller.core.SaveProblem
import com.localingo.controller.core.SaveResult
import java.io.IOException
import java.util.concurrent.Executor

// The number that names our request to the picker, so its answer can be told from another one.
private const val PICK_REQUEST: Int = 4714

/**
 * The "save as" screen for a file named [name] of the type [mime]: a document that can be opened (CATEGORY_OPENABLE),
 * offered on this phone only (EXTRA_LOCAL_ONLY).
 */
internal fun exportPickerIntent(name: String, mime: String): Intent {
    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
    intent.addCategory(Intent.CATEGORY_OPENABLE)
    intent.setType(mime)
    intent.putExtra(Intent.EXTRA_TITLE, name)
    intent.putExtra(Intent.EXTRA_LOCAL_ONLY, true)
    return intent
}

/** The phone's DocumentSaver. [io] is the io thread the file is written on, and [main] the main thread. */
class AndroidDocumentSaver(
    private val context: Context,
    private val io: Executor,
    private val main: Executor,
) : DocumentSaver {

    /** The window that is in front, set by MainActivity: the picker is started through it. Null when no window is. */
    var activity: Activity? = null

    // What waits for the learner's choice: the bytes to write and the function to tell.
    private class Pending(val bytes: ByteArray, val done: (SaveResult) -> Unit)

    // The save that waits for the picker, or null.
    private var pending: Pending? = null

    override fun save(suggestedName: String, mime: String, bytes: ByteArray, done: (SaveResult) -> Unit) {
        val window = activity
        // One picker at a time; and without a window in front there is nothing to show it through.
        if (window == null || pending != null) {
            done(SaveResult.Failed(SaveProblem.NO_PLACE))
            return
        }
        pending = Pending(bytes, done)
        try {
            // startActivityForResult is the framework's way (AndroidX's result API is not used); it is deprecated for
            // new code but works on every version. "Suppress" keeps the compiler from warning about it.
            @Suppress("DEPRECATION")
            window.startActivityForResult(exportPickerIntent(suggestedName, mime), PICK_REQUEST)
        } catch (error: ActivityNotFoundException) {
            // No app on the phone offers the picker.
            pending = null
            done(SaveResult.Failed(SaveProblem.NO_PLACE))
        }
    }

    /**
     * MainActivity passes the picker's answer here: [requestCode] names the request, [resultCode] says whether the
     * learner chose, and [data] holds the place they chose (none when they closed the picker).
     */
    fun activityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != PICK_REQUEST) {
            return
        }
        val job = pending
        if (job == null) {
            return
        }
        pending = null
        var place: android.net.Uri? = null
        if (data != null) {
            place = data.data
        }
        if (resultCode != Activity.RESULT_OK || place == null) {
            job.done(SaveResult.Cancelled)
            return
        }
        val chosen: android.net.Uri = place
        // Written on the io thread; the answer goes back to the main thread.
        io.execute {
            val result = writeBytes(chosen, job.bytes)
            main.execute {
                job.done(result)
            }
        }
    }

    // Writes [bytes] to the [place] the picker gave. "wt" starts the file empty, so a file that was there is replaced,
    // not mixed with. A place that is full, gone or refuses gives COULD_NOT_WRITE, and no word of the exception.
    private fun writeBytes(place: android.net.Uri, bytes: ByteArray): SaveResult {
        try {
            val stream = context.contentResolver.openOutputStream(place, "wt")
            if (stream == null) {
                throw IOException("the place gave no stream")
            }
            try {
                stream.write(bytes)
                stream.flush()
            } finally {
                stream.close()
            }
            return SaveResult.Saved
        } catch (error: Exception) {
            return SaveResult.Failed(SaveProblem.COULD_NOT_WRITE)
        }
    }
}
