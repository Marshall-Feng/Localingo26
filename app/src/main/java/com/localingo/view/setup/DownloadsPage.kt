package com.localingo.view.setup

// DownloadsPage.kt
//
// What this file does: it draws the downloads page of the setup: one block for each model file of the setup (the same
// block as in Settings: size, progress, Gallito, refusal) and the buttons that start the downloads, go on and go back.
// "Continue" is enabled when the setup can end now.
//
// How it fits: SetupScreen makes it and gives it every state; it shows itself only on the downloads page. The blocks
// are the Settings feature's ModelFileList. Its views are in setup_downloads.xml.

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import com.localingo.R
import com.localingo.controller.settings.ModelFileKind
import com.localingo.controller.setup.SetupActions
import com.localingo.controller.setup.SetupPage
import com.localingo.controller.setup.SetupState
import com.localingo.view.settings.ModelFileList

/** The downloads page of the setup screen [root], in the window [context]. */
class DownloadsPage(root: View, context: Context, private val actions: SetupActions) {

    private val page: View = root.findViewById(R.id.setup_downloads)

    // A block's download button starts the setup's downloads in their order (the file's id is not needed: "_").
    private val files: ModelFileList = ModelFileList(
        root.findViewById<LinearLayout>(R.id.setup_files),
        context,
        { _ -> actions.download() },
        { actions.cancelDownload() },
    )
    private val download: Button = root.findViewById(R.id.setup_download)
    private val goOn: Button = root.findViewById(R.id.setup_continue)

    init {
        download.setOnClickListener({ actions.download() })
        goOn.setOnClickListener({ actions.finish() })
        root.findViewById<Button>(R.id.setup_downloads_back).setOnClickListener({ actions.back() })
    }

    /** Shows the page while the state is on it. */
    fun render(state: SetupState) {
        if (state.page != SetupPage.DOWNLOADS) {
            page.visibility = View.GONE
            return
        }
        page.visibility = View.VISIBLE
        files.render(state.files)

        // A file is under way (downloading, waiting for Wi-Fi, or being checked), or one can still be downloaded.
        var running = false
        var canDownload = false
        for (file in state.files) {
            val kind = file.kind
            if (kind == ModelFileKind.RUNNING || kind == ModelFileKind.WAITING || kind == ModelFileKind.CHECKING) {
                running = true
            }
            if (kind == ModelFileKind.OFFER || kind == ModelFileKind.CABLE || kind == ModelFileKind.FAILED) {
                canDownload = true
            }
        }
        // Downloading is offered while a file of the setup can still be downloaded and none is under way.
        if (canDownload && !running) {
            download.visibility = View.VISIBLE
        } else {
            download.visibility = View.GONE
        }
        goOn.isEnabled = state.canContinue && !running
    }
}
