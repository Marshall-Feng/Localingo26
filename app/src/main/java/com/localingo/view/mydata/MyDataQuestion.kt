package com.localingo.view.mydata

// MyDataQuestion.kt
//
// What this file does: it shows the question that waits in My data as a dialog: delete an item, also remove the real
// uses of a check-in's phrases, also delete the saved places, and the two questions before everything is deleted. A
// dialog is made once for each question and taken away when the question is answered or the screen is left. The yes
// of a delete is red.
//
// How it fits: MyDataScreen makes one and calls render with the state's question (MyDataState.ask). The answers go to
// the presenter (MyDataActions.confirm and cancel). A language's question is worded by the app shell
// (removeLanguageQuestion).

import android.app.Dialog
import android.content.Context
import com.localingo.R
import com.localingo.controller.languages.LanguageCounts
import com.localingo.controller.mydata.Ask
import com.localingo.controller.mydata.DataKind
import com.localingo.controller.mydata.MyDataActions
import com.localingo.controller.mydata.UsedFor
import com.localingo.view.core.removeLanguageQuestion
import com.localingo.view.ui.Dialogs

/** The questions of My data, in the window [context], answered to [actions]. */
class MyDataQuestion(private val context: Context, private val actions: MyDataActions) {

    // The question being asked (a dialog), and the question it was made for.
    private var dialog: Dialog? = null
    private var dialogFor: Ask? = null

    /**
     * Shows the dialog for [asking], or takes it away when it is null. A redraw with the same question keeps the dialog
     * it has.
     */
    fun render(asking: Ask?) {
        if (asking == null) {
            closeDialog()
            dialogFor = null
            return
        }
        // The same question is already on the screen.
        if (dialog != null && dialogFor == asking) {
            return
        }
        closeDialog()
        dialogFor = asking

        // The words of the question and of its two buttons.
        val message: String
        val yes: Int
        val no: Int
        when (asking) {
            is Ask.DeleteItem -> {
                message = deleteMessage(asking)
                if (asking.item.kind == DataKind.LANGUAGE) {
                    yes = R.string.language_remove_yes
                } else {
                    yes = R.string.mydata_delete
                }
                no = R.string.action_cancel
            }
            is Ask.AlsoRemoveUses -> {
                // "You used its phrases 2 times" is a plural, so it reads right for any count in every language.
                message = context.resources.getQuantityString(R.plurals.mydata_ask_uses, asking.uses, asking.uses)
                yes = R.string.mydata_ask_uses_yes
                no = R.string.mydata_ask_uses_no
            }
            Ask.TurnOffPlaces -> {
                message = context.getString(R.string.mydata_ask_places)
                yes = R.string.mydata_ask_places_yes
                no = R.string.mydata_ask_places_no
            }
            Ask.EverythingFirst -> {
                message = context.getString(R.string.mydata_ask_everything_first)
                yes = R.string.action_yes
                no = R.string.action_no
            }
            Ask.EverythingSure -> {
                message = context.getString(R.string.mydata_ask_everything_sure)
                yes = R.string.mydata_ask_everything_yes
                no = R.string.action_cancel
            }
        }

        // Deleting an item and the last question before everything goes: the yes button is in the error color.
        val destructive = asking is Ask.DeleteItem || asking is Ask.EverythingSure
        dialog = Dialogs.confirm(
            context,
            message,
            context.getString(yes),
            context.getString(no),
            {
                dialog = null
                dialogFor = null
                actions.confirm()
            },
            {
                dialog = null
                dialogFor = null
                actions.cancel()
            },
            destructive,
        )
    }

    // The question for deleting one item: a language says how much goes with it; a check-in, a note and a model file
    // have their own words; every other item the same.
    private fun deleteMessage(asking: Ask.DeleteItem): String {
        val item = asking.item
        var counts: LanguageCounts? = null
        val usedFor = item.usedFor
        if (usedFor is UsedFor.Holds) {
            counts = usedFor.counts
        }
        if (item.kind == DataKind.LANGUAGE && counts != null) {
            return removeLanguageQuestion(context, item.text, counts)
        }
        if (item.kind == DataKind.CHECK_IN || item.kind == DataKind.NOTE) {
            return context.getString(R.string.mydata_ask_delete_checkin)
        }
        if (item.kind == DataKind.MODEL_FILE) {
            return context.getString(R.string.mydata_ask_delete_model)
        }
        return context.getString(R.string.mydata_ask_delete_item)
    }

    /** Closes the dialog without answering (the screen is hidden). */
    fun hide() {
        closeDialog()
    }

    // Takes the dialog away, if one is open.
    private fun closeDialog() {
        val open = dialog
        if (open != null) {
            open.dismiss()
        }
        dialog = null
    }
}
