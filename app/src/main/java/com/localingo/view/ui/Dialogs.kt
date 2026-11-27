package com.localingo.view.ui

// Dialogs.kt
//
// What this file does: it asks the app's questions in a dialog: a yes or no question ("Delete this?"), a choice from a
// list, a short text box ("Name this") and two text boxes (a role and where). They use the framework's own
// AlertDialog with the look of Theme.Localingo.Dialog (a white tile on a sand ledge, keys at the end: the yes is the
// main key, the no a white key). The text boxes are the app's text fields (the style Field).
//
// How it fits: screens call Dialogs.confirm, choose, askText and askTwoTexts; a delete is always asked here first,
// with its yes in red.

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.localingo.R

/** The app's dialogs. An "object" has one instance; a caller writes Dialogs.confirm(...). */
object Dialogs {

    /**
     * Asks [message] with a [yes] and a [no] button, under the [title] when there is one. [onYes] is called for yes;
     * [onNo] for no, and also when the learner closes the dialog some other way (the back gesture, a tap outside). With
     * [destructive] (the question is about deleting something) the yes button is the red key. Gives back the dialog,
     * so the screen can dismiss it.
     */
    fun confirm(
        context: Context,
        message: String,
        yes: String,
        no: String,
        onYes: () -> Unit,
        onNo: () -> Unit,
        destructive: Boolean = false,
        title: String? = null,
    ): Dialog {
        // A "builder" collects the parts of the dialog one call at a time; show makes the dialog and shows it. A
        // button's listener is given the dialog and the button's number; neither is needed here.
        val builder = AlertDialog.Builder(context)
        if (title != null) {
            builder.setTitle(title)
        }
        builder.setMessage(message)
        builder.setPositiveButton(yes, { _, _ -> onYes() })
        builder.setNegativeButton(no, { _, _ -> onNo() })
        builder.setOnCancelListener({ onNo() })
        val dialog = builder.show()
        // The red key is set after show, when the button exists: its face, its words, its trash can and its red
        // shadow. The red says what the button does; its word and its trash can say it too (color is never alone).
        if (destructive) {
            val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            if (button != null) {
                // The theme names its red key's drawable (Comic's leans); the theme is asked for it by name.
                val keyDrawable = TypedValue()
                context.theme.resolveAttribute(R.attr.keyDangerBackground, keyDrawable, true)
                button.setBackgroundResource(keyDrawable.resourceId)
                button.setTextColor(context.getColorStateList(R.color.button_danger_text))
                button.outlineSpotShadowColor = context.getColor(R.color.shadow_danger)
                button.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_delete, 0, 0, 0)
                button.compoundDrawableTintList = context.getColorStateList(R.color.button_danger_text)
                button.compoundDrawablePadding = context.resources.getDimensionPixelSize(R.dimen.gap_s)
            }
        }
        return dialog
    }

    /**
     * Asks to choose one of [items] under the [title], with the one at [checked] marked. [onPicked] is called with the
     * position of the item the learner taps (the dialog then closes); the [cancel] button and closing the dialog call
     * nothing.
     */
    fun choose(
        context: Context,
        title: String,
        items: List<String>,
        checked: Int,
        cancel: String,
        onPicked: (Int) -> Unit,
    ): Dialog {
        val builder = AlertDialog.Builder(context)
        builder.setTitle(title)
        // The listener is given the dialog and the position that was tapped.
        builder.setSingleChoiceItems(items.toTypedArray(), checked, { dialog, which ->
            dialog.dismiss()
            onPicked(which)
        })
        builder.setNegativeButton(cancel, null)
        return builder.show()
    }

    /**
     * Asks for one line of text, started with [initial], under the [title] and, when there is one, the line [message].
     * [hint], when there is one, is the grey example in the empty box. [choices] are common answers as chips over the
     * box: a tap on one closes the dialog and gives that answer at once. [onDone]
     * is called with the text when the learner presses [ok] or taps a choice; the [cancel] button and closing the
     * dialog call nothing.
     */
    fun askText(
        context: Context,
        title: String,
        initial: String,
        ok: String,
        cancel: String,
        onDone: (String) -> Unit,
        message: String? = null,
        hint: String? = null,
        choices: List<String> = emptyList(),
    ): Dialog {
        val box = textField(context)
        if (hint != null) {
            box.hint = hint
        }
        box.setText(initial)
        // The text is all selected, so typing replaces it.
        box.selectAll()
        val builder = AlertDialog.Builder(context)
        builder.setTitle(title)
        if (message != null) {
            builder.setMessage(message)
        }
        // The choices, when there are some, stand over the box.
        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        val chips = choiceChips(context, choices)
        if (chips != null) {
            column.addView(chips)
            column.addView(box, belowGap(context))
        } else {
            column.addView(box)
        }
        builder.setView(inMargins(context, column))
        builder.setPositiveButton(ok, { _, _ -> onDone(box.text.toString()) })
        builder.setNegativeButton(cancel, null)
        val dialog = showTyping(builder, box)
        if (chips != null) {
            chips.showChips(choices, null, { index ->
                dialog.dismiss()
                onDone(choices[index])
            })
        }
        return dialog
    }

    /**
     * Asks for two lines of text under the [title]. [firstHint] and [secondHint] are the grey text of the two empty
     * boxes. [onDone] is called with both texts when the learner presses [ok]; the [cancel] button and closing the
     * dialog call nothing.
     */
    fun askTwoTexts(
        context: Context,
        title: String,
        firstHint: String,
        secondHint: String,
        ok: String,
        cancel: String,
        onDone: (String, String) -> Unit,
        firstChoices: List<String> = emptyList(),
    ): Dialog {
        val first = textField(context)
        val second = textField(context)
        first.hint = firstHint
        second.hint = secondHint
        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        // Common answers for the first box, when there are some, stand over it: a tap gives that answer at once, with
        // what the second box holds so far.
        val chips = choiceChips(context, firstChoices)
        if (chips != null) {
            column.addView(chips)
            column.addView(first, belowGap(context))
        } else {
            column.addView(first)
        }
        // A gap between the two boxes.
        column.addView(second, belowGap(context))
        val builder = AlertDialog.Builder(context)
        builder.setTitle(title)
        builder.setView(inMargins(context, column))
        builder.setPositiveButton(ok, { _, _ -> onDone(first.text.toString(), second.text.toString()) })
        builder.setNegativeButton(cancel, null)
        val dialog = showTyping(builder, first)
        if (chips != null) {
            chips.showChips(firstChoices, null, { index ->
                dialog.dismiss()
                onDone(firstChoices[index], second.text.toString())
            })
        }
        return dialog
    }

    // A row of chips for [choices], or null when there are none. Its taps are set once the dialog exists.
    private fun choiceChips(context: Context, choices: List<String>): ChipRow? {
        if (choices.isEmpty()) {
            return null
        }
        return ChipRow(context)
    }

    // The layout of a view under another in a dialog's column: as wide as the column, with a small gap above it.
    private fun belowGap(context: Context): LinearLayout.LayoutParams {
        val below = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        below.topMargin = context.resources.getDimensionPixelSize(R.dimen.gap_s)
        return below
    }

    // An outlined text field for one line of text (the style Field). Made in code with only the style Field, it does
    // not get what Android's own text box style gives a field from a layout: it must take the focus from a tap (in
    // touch mode) and be tappable and long-pressable, or the keyboard never opens and nothing can be typed.
    private fun textField(context: Context): EditText {
        val field = EditText(context, null, 0, R.style.Field)
        field.inputType = InputType.TYPE_CLASS_TEXT
        field.isFocusable = true
        field.isFocusableInTouchMode = true
        field.isClickable = true
        field.isLongClickable = true
        return field
    }

    // Shows [dialog] with the keyboard open on [field], so the learner can type at once.
    private fun showTyping(builder: AlertDialog.Builder, field: EditText): Dialog {
        val dialog = builder.create()
        val window = dialog.window
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        dialog.show()
        field.requestFocus()
        return dialog
    }

    // The [view] inside the dialog's own margins: 24 dp at the sides (Material), so the field lines up with the title
    // and the message.
    private fun inMargins(context: Context, view: View): View {
        val frame = FrameLayout(context)
        val side = context.resources.getDimensionPixelSize(R.dimen.gap_l)
        frame.setPadding(side, 0, side, 0)
        frame.addView(view)
        return frame
    }
}
