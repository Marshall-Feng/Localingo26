package com.localingo.view.settings

// ModelFileList.kt
//
// What this file does: it draws the list of the model file blocks: one settings_file block for each model file. The
// blocks are made once (the files are the AI module's catalog, which does not change while a screen is shown) and
// drawn again with every state. They are added after whatever the container already holds (Settings keeps its note
// first, so the note and the blocks are parts of one page-turning column), and only the blocks are ever taken out.
//
// How it fits: Settings (ModelSection) and the setup's downloads page (DownloadsPage) each keep one, inside a
// LinearLayout of their own layout. Each block is a ModelFileBlock.

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import com.localingo.R
import com.localingo.controller.settings.ModelFileState

/**
 * The model file blocks inside [container], in the window [context]. A block's button calls [onDownload] with the
 * file's id (download, or try again) or [onCancel] (cancel the download under way).
 */
class ModelFileList(
    private val container: LinearLayout,
    private val context: Context,
    private val onDownload: (String) -> Unit,
    private val onCancel: () -> Unit,
) {
    private val blocks: ArrayList<ModelFileBlock> = ArrayList()

    // The views of the blocks, so they alone are taken out when the number of files changes (not the container's other
    // children, such as Settings' note).
    private val blockViews: ArrayList<View> = ArrayList()

    /** Draws one block for each of [files]. */
    fun render(files: List<ModelFileState>) {
        // The blocks are made again only when the number of files changed (the setup shows only the chosen ones).
        if (blocks.size != files.size) {
            for (view in blockViews) {
                container.removeView(view)
            }
            blockViews.clear()
            blocks.clear()
            for (index in files.indices) {
                val view = LayoutInflater.from(context).inflate(R.layout.settings_file, container, false)
                container.addView(view)
                blockViews.add(view)
                blocks.add(ModelFileBlock(view, context, onDownload, onCancel))
            }
        }
        for (index in files.indices) {
            blocks[index].render(files[index])
        }
    }
}
