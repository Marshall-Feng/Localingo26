package com.localingo.view.checkin

// StepHeader.kt
//
// What this file does: it draws the header of a page of the check-in flow, which has four named steps: Tell (the question and its follow-ups), Focus (what Gallito understood), Your talk (the
// practice conversation and the phrases made from it) and Practice. The header shows the caption, the page's title,
// "Step n of 4", the bar with the steps before this one filled, and the four names with this one marked. Since the
// redesign the words "Step n of 4" are not shown: the four names under the bar say where the learner is (the current one terracotta and bold), and
// a screen reader hears "Step n of 4" with the current name on the row of names. The place at the end of the header's
// title row is left free for "Start over" (CheckInScreen puts it there with showHeaderAction).
//
// How it fits: the check-in pages call showStep, so the four steps read the same everywhere. The header itself is the
// shared AppHeader (view/ui).

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.view.ui.AppHeader

/** The four steps of the check-in flow, in order; [text] is the string resource of its "Step n of 4". */
enum class FlowStep(val text: Int) {
    TELL(R.string.checkin_step_1),
    FOCUS(R.string.checkin_step_2),
    TALK(R.string.checkin_step_3),
    PRACTICE(R.string.checkin_step_4),
}

/**
 * Shows on [header] the step [step] with [title] under [caption] (the check-in's caption when null), with the words of
 * [context]. The bar has the steps before [step] filled: the step in progress is not done yet.
 */
fun showStep(
    header: AppHeader,
    context: Context,
    title: CharSequence,
    step: FlowStep,
    caption: CharSequence?,
) {
    val names = ArrayList<CharSequence>()
    names.add(context.getString(R.string.checkin_name_tell))
    names.add(context.getString(R.string.checkin_name_focus))
    names.add(context.getString(R.string.checkin_name_talk))
    names.add(context.getString(R.string.checkin_name_practice))
    var shownCaption: CharSequence? = caption
    if (shownCaption == null) {
        shownCaption = context.getString(R.string.checkin_caption)
    }
    // ordinal is the step's place from 0, which is also the number of steps already done. No step text: the end of the
    // title row is free for "Start over".
    header.show(shownCaption, title, null, step.ordinal, FlowStep.entries.size, names, step.ordinal)

    // A screen reader hears the step in words on the row of names ("Step 2 of 4, Focus"), as one item.
    val nameRow = header.findViewById<View>(R.id.header_labels)
    nameRow.contentDescription = context.getString(step.text) + ", " + names[step.ordinal]
    nameRow.isScreenReaderFocusable = true
}

/**
 * Puts the action [words] at the end of [header]'s title row (where "Step n of 4" was), with the words of [context]; a
 * tap calls [onTap]. Null [words] takes it away. It is a button of 48 dp or more. With [discard] true it wears the
 * Discard role, red words with a cross, for an
 * action that throws away the learner's work after a question; else it is a quiet action in the soft text color.
 * CheckInScreen uses it for "Start over" (a discard), PracticeScreen for "Skip practice" (quiet).
 */
fun showHeaderAction(header: AppHeader, context: Context, words: CharSequence?, discard: Boolean, onTap: () -> Unit) {
    val action = header.findViewById<TextView>(R.id.header_step)
    if (words == null) {
        action.text = null
        action.visibility = View.GONE
        action.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
        action.setOnClickListener(null)
        action.isClickable = false
        return
    }
    action.text = words
    action.visibility = View.VISIBLE
    if (discard) {
        // The Discard role, as the style Button.Discard draws it: its red words and the cross before them, both in
        // the color list button_discard_text (which also dims them while pressed).
        val red = context.getColorStateList(R.color.button_discard_text)
        action.setTextColor(red)
        action.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_close, 0, 0, 0)
        action.compoundDrawableTintList = red
        action.compoundDrawablePadding = context.resources.getDimensionPixelSize(R.dimen.gap_s)
    } else {
        action.setTextColor(context.getColor(R.color.text_soft))
        action.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
    }
    action.minHeight = context.resources.getDimensionPixelSize(R.dimen.size_touch)
    action.minWidth = context.resources.getDimensionPixelSize(R.dimen.size_touch)
    action.gravity = Gravity.CENTER
    action.setOnClickListener({ onTap() })
}
