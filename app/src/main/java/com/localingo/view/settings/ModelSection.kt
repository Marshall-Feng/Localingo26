package com.localingo.view.settings

// ModelSection.kt
//
// What this file does: it draws the model files and the internet switches of the group "How Gallito thinks" of
// Settings: on the page Model files, one block for each model file that can be on this phone (the small model and the
// language models: download, progress, check, or how to copy it with a cable), and on the page Use the internet, the
// switches "Use the internet" and "Allow mobile data".
//
// How it fits: SettingsScreen makes it with the screen's SettingsActions. The blocks are drawn by ModelFileList, which
// the setup's downloads page uses too. The choice of models is ModelChoiceSection; ModelPages shows the group's tiles
// and pages. Its views are in settings_models.xml, inside settings_screen.xml.

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.localingo.R
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsState
import com.localingo.view.ui.SwitchRow

/** The model files and the internet switches. */
class ModelSection(root: View, context: Context, actions: SettingsActions) : SettingsSection(root, context, actions) {

    private val internet: SwitchRow = root.findViewById(R.id.settings_internet)
    private val mobile: SwitchRow = root.findViewById(R.id.settings_mobile)
    private val mobileGroup: View = root.findViewById(R.id.settings_mobile_group)

    // The blocks of the model files: a block's button downloads that file, or cancels the download under way.
    private val files: ModelFileList = ModelFileList(
        root.findViewById<LinearLayout>(R.id.settings_files),
        context,
        { id -> actions.downloadModel(id) },
        { actions.cancelDownload() },
    )

    override fun render(state: SettingsState) {
        files.render(state.modelFiles)
        internet.show(
            context.getString(R.string.settings_internet_title),
            context.getString(R.string.settings_internet_description),
            state.internetAllowed,
            { on -> actions.setInternetAllowed(on) },
        )
        // Mobile data matters only for a download, so the switch is there only while downloads are allowed.
        if (state.internetAllowed) {
            mobileGroup.visibility = View.VISIBLE
        } else {
            mobileGroup.visibility = View.GONE
        }
        mobile.show(
            context.getString(R.string.settings_mobile_title),
            context.getString(R.string.settings_mobile_description),
            state.mobileDataAllowed,
            { on -> actions.setMobileDataAllowed(on) },
        )
    }
}
