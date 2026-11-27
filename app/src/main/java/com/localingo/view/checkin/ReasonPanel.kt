package com.localingo.view.checkin

// ReasonPanel.kt
//
// What this file does: it is the sheet the learner sees when they say "Not quite" (Figma: derived from "Interface
// 1.3.5"): "What should change?", quick reasons as chips, a text box for what is different, and the buttons that send
// it, ask the step again without a reason, or cancel. A tapped chip puts its words in the box (after what is there)
// and shows a check mark; the learner may change the text before sending (the chosen design D-9). The
// reason stays free text: what is sent is the box as it is. It draws nothing but those and reports the choices.
// A page may keep only its first quick reasons in view: the others stand in a part of their own that is left out on
// a card too short for the whole sheet. The
// learner then writes in the box what was wrong.
//
// How it fits: the pages of the situation (FocusPage), the talk (ConversationPage) and a place's phrase set
// (PlaceOverviewPage) put one in their layout and show it in place of their own buttons. Its inside is ui_reason.xml;
// CardZoom and FoldingParts hide the part of the later reasons when the card is too short.

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import com.localingo.R
import com.localingo.controller.checkin.Draft
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.whenTextChanges

/**
 * The "Not quite" sheet. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the
 * attributes of a layout).
 */
class ReasonPanel @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private val box: EditText
    private val chips: ChipRow

    // The later quick reasons, in a part of their own that is left out on a card too short for the whole sheet.
    private val laterPart: View
    private val laterChips: ChipRow

    // Purely visual memory: the quick reasons offered now, how many of them stay in view (the first ones), and the
    // positions of the ones already put in the box.
    private var quick: List<String> = emptyList()
    private var keptInView: Int = 0
    private val used: MutableSet<Int> = HashSet()

    /** Called with the words in the box (they may be empty). */
    var onSend: ((String) -> Unit)? = null

    /** Called with "Just try again". */
    var onAgain: (() -> Unit)? = null

    /** Called with "Cancel". */
    var onCancel: (() -> Unit)? = null

    /** Called with the words in the box whenever they change (the presenter keeps them for when the screen is new). */
    var onTyped: ((String) -> Unit)? = null

    // The serial of the last draft put in the box (showDraft), so the same words are put there once.
    private var shownDraftSerial: Int = -1

    init {
        orientation = VERTICAL
        View.inflate(context, R.layout.ui_reason, this)
        box = findViewById(R.id.reason_box)
        chips = findViewById(R.id.reason_chips)
        laterPart = findViewById(R.id.reason_later_part)
        laterChips = findViewById(R.id.reason_later_chips)
        findViewById<View>(R.id.reason_send).setOnClickListener({ tellSend() })
        findViewById<View>(R.id.reason_again).setOnClickListener({ tell(onAgain) })
        findViewById<View>(R.id.reason_cancel).setOnClickListener({ tell(onCancel) })
        whenTextChanges(box, { words -> tellTyped(words) })
    }

    // Hands the box's new words to onTyped, when it is set.
    private fun tellTyped(words: String) {
        val listener = onTyped
        if (listener != null) {
            listener(words)
        }
    }

    /**
     * Puts the words of [draft] in the box, once for each new draft (words that come back to a sheet that is open on a
     * new screen: after Settings or a new window). Called after setOpen.
     */
    fun showDraft(draft: Draft) {
        if (draft.serial == shownDraftSerial) {
            return
        }
        shownDraftSerial = draft.serial
        if (draft.text.isNotEmpty() && visibility == VISIBLE) {
            box.setText(draft.text)
            box.setSelection(box.text.length)
        }
    }

    // Hands the box's text to onSend, when it is set.
    private fun tellSend() {
        val listener = onSend
        if (listener != null) {
            listener(box.text.toString())
        }
    }

    // Calls [listener], when it is set.
    private fun tell(listener: (() -> Unit)?) {
        if (listener != null) {
            listener()
        }
    }

    /**
     * Shows ([open] true) or hides the panel. A panel that opens starts with an empty box and offers [reasons] as
     * chips; when [start] is one of them (a guess the learner tapped on the card), its words are in the box at once.
     * The first [keep] reasons always stay in view; the others are left out on a short card (all stay in view when
     * [keep] is not given).
     */
    fun setOpen(open: Boolean, reasons: List<String> = emptyList(), start: String? = null, keep: Int = reasons.size) {
        if (open && visibility != VISIBLE) {
            box.setText("")
            used.clear()
            quick = reasons
            keptInView = keep
            if (keptInView > quick.size) {
                keptInView = quick.size
            }
            // The part of the later reasons is shown when there are some (on a short card it is hidden again).
            if (keptInView < quick.size) {
                laterPart.visibility = VISIBLE
            } else {
                laterPart.visibility = GONE
            }
            if (start != null) {
                use(reasons.indexOf(start))
            }
            drawChips()
        }
        if (open) {
            visibility = VISIBLE
        } else {
            visibility = GONE
        }
    }

    // Puts the words of the chip at [index] in the box, after what the learner already wrote; a chip is used once. A
    // second tap on a used chip takes its words out of the box again (review: "can only select,
    // but not deselect"). An index that is not a chip (-1: not found) does nothing.
    private fun use(index: Int) {
        if (index < 0 || index >= quick.size) {
            return
        }
        if (used.contains(index)) {
            takeBack(index)
            return
        }
        used.add(index)
        val now = box.text.toString().trim()
        if (now.isEmpty()) {
            box.setText(quick[index])
        } else {
            box.setText(context.getString(R.string.checkin_reason_join, now, quick[index]))
        }
        // The cursor goes to the end of the text.
        box.setSelection(box.text.length)
        drawChips()
    }

    // Takes the words of the used chip at [index] out of the box: where they stand alone, after another reason (with
    // the joining words of checkin_reason_join between), or first with others after them.
    private fun takeBack(index: Int) {
        used.remove(index)
        val words = quick[index]
        // The joining words between two reasons, as the box puts them (". " in English).
        val between = context.getString(R.string.checkin_reason_join, "", "")
        var text = box.text.toString().trim()
        if (text == words) {
            text = ""
        } else if (text.contains(between + words)) {
            text = text.replaceFirst(between + words, "")
        } else if (text.startsWith(words + between)) {
            text = text.substring((words + between).length)
        }
        box.setText(text.trim())
        // The cursor goes to the end of the text.
        box.setSelection(box.text.length)
        drawChips()
    }

    // The chips, with a check mark on the ones already used (never color alone): the first ones, and the later ones in
    // their own part (the position of a later chip is counted after the first ones).
    private fun drawChips() {
        if (quick.isEmpty()) {
            chips.visibility = GONE
        } else {
            chips.visibility = VISIBLE
        }
        val first = ArrayList<String>()
        val firstUsed = HashSet<Int>()
        val later = ArrayList<String>()
        val laterUsed = HashSet<Int>()
        for (index in quick.indices) {
            if (index < keptInView) {
                first.add(quick[index])
                if (used.contains(index)) {
                    firstUsed.add(index)
                }
            } else {
                later.add(quick[index])
                if (used.contains(index)) {
                    laterUsed.add(index - keptInView)
                }
            }
        }
        chips.showChoices(first, firstUsed, { index -> use(index) })
        laterChips.showChoices(later, laterUsed, { index -> use(keptInView + index) })
    }
}
