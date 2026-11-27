package com.localingo.view.settings

// ModelFileBlock.kt
//
// What this file does: it draws the block of one model file: its name and size, whether the file is on the phone, or
// how to get it (a download when "Use the internet" is on, a cable when it is off), Gallito while it arrives, the
// progress bar and a button that downloads, tries again or cancels. A file that cannot be offered says why. It also
// holds reasonWords, the words for why a model cannot run now, which the choice of models uses too.
//
// How it fits: ModelFileList makes one block for each model file, in Settings and in the setup. Its views are in
// settings_file.xml.

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.DownloadProblem
import com.localingo.controller.settings.ModelFileKind
import com.localingo.controller.settings.ModelFileState
import com.localingo.controller.settings.ReasonKind
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import java.util.Locale

/**
 * The block [root] of one model file, in the window [context]. Its button calls [onDownload] with the file's id or
 * [onCancel].
 */
class ModelFileBlock(
    private val root: View,
    private val context: Context,
    private val onDownload: (String) -> Unit,
    private val onCancel: () -> Unit,
) {
    private val name: TextView = root.findViewById(R.id.settings_file_name)
    private val text: TextView = root.findViewById(R.id.settings_file_text)
    private val credit: TextView = root.findViewById(R.id.settings_file_credit)
    private val gallito: GallitoView = root.findViewById(R.id.settings_file_gallito)
    private val progress: ProgressBar = root.findViewById(R.id.settings_file_progress)
    private val action: Button = root.findViewById(R.id.settings_file_action)

    /** Draws the block from [state]. */
    fun render(state: ModelFileState) {
        val size = fileSizeText(state.sizeBytes)
        name.text = context.getString(R.string.settings_file_name, state.name, size)

        // The credit the license asks for, shown as it is (a name and a license), and gone when there is none.
        credit.text = state.credit
        if (state.credit.isEmpty()) {
            credit.visibility = View.GONE
        } else {
            credit.visibility = View.VISIBLE
        }

        text.text = mainText(state, size)
        showGallito(state.kind)

        // The bar shows how much arrived while the file downloads, and keeps moving (no amount) while it is checked.
        if (state.kind == ModelFileKind.RUNNING || state.kind == ModelFileKind.CHECKING) {
            progress.visibility = View.VISIBLE
        } else {
            progress.visibility = View.GONE
        }
        progress.isIndeterminate = state.kind == ModelFileKind.CHECKING
        if (state.kind == ModelFileKind.RUNNING && state.sizeBytes > 0) {
            // The share that arrived, in steps of the bar's maximum.
            progress.progress = (state.doneBytes * progress.max / state.sizeBytes).toInt()
        }

        showButton(state)
    }

    // The main line of the block: what is true about the file now. [size] is its size in words.
    private fun mainText(state: ModelFileState, size: String): String {
        // The "when" names every kind and has no "else", so a new kind does not compile until it has words.
        when (state.kind) {
            ModelFileKind.NONE -> {
                var reason = ""
                val kind = state.reasonKind
                if (kind != null) {
                    reason = reasonWords(context, kind, state.reason)
                }
                return context.getString(R.string.settings_file_reason, state.name, reason)
            }
            ModelFileKind.PRESENT -> return words(R.string.settings_file_present, state, size)
            ModelFileKind.OFFER -> {
                // The offer says "Wi-Fi only" unless the learner allowed mobile data.
                if (state.mobileData) {
                    return words(R.string.settings_file_offer_mobile, state, size)
                }
                return words(R.string.settings_file_offer_wifi, state, size)
            }
            ModelFileKind.CABLE -> return words(R.string.settings_file_cable, state, size)
            ModelFileKind.RUNNING -> {
                return context.getString(R.string.settings_file_running, fileSizeText(state.doneBytes), size)
            }
            ModelFileKind.WAITING -> return words(R.string.settings_file_waiting, state, size)
            ModelFileKind.CHECKING -> return words(R.string.settings_file_checking, state, size)
            ModelFileKind.FAILED -> {
                if (state.problem == DownloadProblem.NOT_ENOUGH_SPACE) {
                    return words(R.string.settings_file_failed_space, state, size)
                }
                if (state.problem == DownloadProblem.NO_CONNECTION) {
                    return words(R.string.settings_file_failed_connection, state, size)
                }
                if (state.problem == DownloadProblem.BAD_FILE) {
                    return words(R.string.settings_file_failed_bad, state, size)
                }
                return words(R.string.settings_file_failed, state, size)
            }
        }
    }

    // Gallito works while the file arrives or is checked, is happy when it is on the phone and sad when the download
    // failed (his own trouble); he is not shown for the offers.
    private fun showGallito(kind: ModelFileKind) {
        var mood: GallitoMood? = null
        if (kind == ModelFileKind.RUNNING || kind == ModelFileKind.WAITING || kind == ModelFileKind.CHECKING) {
            mood = GallitoMood.WORKING
        } else if (kind == ModelFileKind.PRESENT) {
            mood = GallitoMood.HAPPY
        } else if (kind == ModelFileKind.FAILED) {
            mood = GallitoMood.SAD
        }
        if (mood == null) {
            gallito.visibility = View.GONE
        } else {
            gallito.visibility = View.VISIBLE
            gallito.show(mood)
        }
    }

    // The button does what its label says: download (or try again) for an offer or a failure, cancel while the file
    // downloads or waits for Wi-Fi. Any other kind has no button (a file that cannot be offered has no address).
    private fun showButton(state: ModelFileState) {
        val onClick: (() -> Unit)?
        if (state.kind == ModelFileKind.OFFER || state.kind == ModelFileKind.FAILED) {
            onClick = { onDownload(state.id) }
        } else if (state.kind == ModelFileKind.RUNNING || state.kind == ModelFileKind.WAITING) {
            onClick = { onCancel() }
        } else {
            onClick = null
        }
        if (onClick == null) {
            action.visibility = View.GONE
        } else {
            action.visibility = View.VISIBLE
        }
        action.setOnClickListener({
            if (onClick != null) {
                onClick()
            }
        })
        val size = fileSizeText(state.sizeBytes)
        if (state.kind == ModelFileKind.OFFER) {
            action.text = words(R.string.settings_file_download, state, size)
        } else if (state.kind == ModelFileKind.FAILED) {
            action.text = words(R.string.settings_file_retry, state, size)
        } else {
            action.text = words(R.string.settings_file_cancel, state, size)
        }
    }

    // A text of the model file (the string resource [resource]). Every one takes the same five values: the name, the
    // file name, the size, the host and the megabytes on the phone; a text uses the ones it needs.
    private fun words(resource: Int, state: ModelFileState, size: String): String {
        return context.getString(resource, state.name, state.fileName, size, state.host, state.megabytes)
    }
}

/**
 * A size of [bytes]: in megabytes below a gigabyte ("123 MB", rounded up) and in gigabytes of 10^9 bytes above
 * ("2.6 GB"), in the phone's number format. The blocks use it, and so does the Model files tile (ModelPages).
 */
internal fun fileSizeText(bytes: Long): String {
    if (bytes < 1_000_000_000L) {
        // Adding 999,999 before the division rounds up to the next whole megabyte.
        return String.format(Locale.getDefault(), "%d MB", (bytes + 999_999) / 1_000_000)
    }
    return String.format(Locale.getDefault(), "%.1f GB", bytes / 1_000_000_000.0)
}

/**
 * The words for why a model cannot run now ([kind]), in the learner's language, in the window [context]. [detail] is
 * the AI module's own sentence, used only for a reason the app has no words for (ReasonKind.OTHER).
 */
internal fun reasonWords(context: Context, kind: ReasonKind, detail: String?): String {
    when (kind) {
        ReasonKind.NEEDS_KEY -> return context.getString(R.string.settings_reason_needs_key)
        ReasonKind.NOT_DOWNLOADED -> return context.getString(R.string.settings_reason_not_downloaded)
        ReasonKind.TOO_LITTLE_MEMORY -> return context.getString(R.string.settings_reason_memory)
        ReasonKind.NO_ADDRESS -> return context.getString(R.string.settings_reason_no_address)
        ReasonKind.NOT_CHECKED -> return context.getString(R.string.settings_reason_not_checked)
        ReasonKind.NO_PHONE_RUNTIME -> return context.getString(R.string.settings_reason_no_runtime)
        ReasonKind.OTHER -> {
            if (detail == null) {
                return ""
            }
            return detail
        }
    }
}
