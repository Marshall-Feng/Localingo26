package com.localingo.view.setup

// ModelsPage.kt
//
// What this file does: it draws the first page of the setup: one card to tick for each of the two models (a check box
// and the pale fill while it is chosen, what it can and cannot do, "Recommended" on the recommended one, what it downloads, the memory it needs
// or why this phone cannot run it), what the chosen ones download now, the hint while none is chosen (one is
// required), and the buttons Continue and Skip. The cards are made again from each state (there are two).
//
// How it fits: SetupScreen makes it and gives it every state; it shows itself only on the models page. Its views are
// in setup_models.xml, one card is setup_model.xml.

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.setup.SetupActions
import com.localingo.controller.setup.SetupModel
import com.localingo.controller.setup.SetupModelOption
import com.localingo.controller.setup.SetupPage
import com.localingo.controller.setup.SetupState
import java.util.Locale

/** The models page of the setup screen [root], in the window [context]. */
class ModelsPage(root: View, private val context: Context, private val actions: SetupActions) {

    private val page: View = root.findViewById(R.id.setup_models)
    private val cards: LinearLayout = root.findViewById(R.id.setup_model_cards)
    private val total: TextView = root.findViewById(R.id.setup_models_total)
    private val hint: View = root.findViewById(R.id.setup_models_hint)
    private val goOn: Button = root.findViewById(R.id.setup_models_continue)

    init {
        root.findViewById<Button>(R.id.setup_skip).setOnClickListener({ actions.skip() })
        goOn.setOnClickListener({ actions.modelsDone() })
    }

    /** Shows the page while the state is on it, with a card for each model. */
    fun render(state: SetupState) {
        if (state.page != SetupPage.MODELS) {
            page.visibility = View.GONE
            return
        }
        page.visibility = View.VISIBLE

        cards.removeAllViews()
        for (option in state.models) {
            val card = LayoutInflater.from(context).inflate(R.layout.setup_model, cards, false)
            cards.addView(card)
            val tag: View = card.findViewById(R.id.setup_model_tag)
            if (option.recommended) {
                tag.visibility = View.VISIBLE
            } else {
                tag.visibility = View.GONE
            }
            card.findViewById<TextView>(R.id.setup_model_title).setText(titleOf(option.model))
            card.findViewById<TextView>(R.id.setup_model_text).setText(textOf(option.model))
            // A card to tick: the tap only reports it, and the presenter decides (a model this phone is too small for
            // stays off). The chosen card has the check and the pale fill, so it does not rest on color alone; a screen
            // reader hears it as a check box, ticked or not.
            val check: ImageView = card.findViewById(R.id.setup_model_check)
            card.isSelected = option.selected
            if (option.selected) {
                check.setImageResource(R.drawable.ic_check_box)
                check.imageTintList = context.getColorStateList(R.color.accent_strong)
            } else {
                check.setImageResource(R.drawable.ic_check_box_outline_blank)
                check.imageTintList = context.getColorStateList(R.color.text_soft)
            }
            card.setOnClickListener({ actions.toggleModel(option.model) })
            card.accessibilityDelegate = checkBoxRole(option.selected)
            // A model this phone is too small for cannot be chosen: its card has the disabled look.
            card.isEnabled = !option.tooLittleMemory
            if (option.tooLittleMemory) {
                card.alpha = DISABLED_ALPHA
            } else {
                card.alpha = 1f
            }
            val note: TextView = card.findViewById(R.id.setup_model_note)
            note.text = noteOf(option)
        }

        // What the chosen models download now (nothing to say when none is chosen or they are all on the phone).
        if (state.downloadBytes > 0L) {
            total.visibility = View.VISIBLE
        } else {
            total.visibility = View.GONE
        }
        total.text = context.getString(R.string.setup_models_total, sizeText(state.downloadBytes))

        // One model is required: until one is chosen, the hint shows and Continue waits.
        var anyChosen = false
        for (option in state.models) {
            if (option.selected) {
                anyChosen = true
            }
        }
        if (anyChosen) {
            hint.visibility = View.GONE
        } else {
            hint.visibility = View.VISIBLE
        }
        goOn.isEnabled = anyChosen
    }

    // The title of the card of [model] (a string resource).
    private fun titleOf(model: SetupModel): Int {
        when (model) {
            SetupModel.SMALL -> return R.string.setup_small_title
            SetupModel.PHONE -> return R.string.setup_phone_title
        }
    }

    // What [model] can and cannot do (a string resource).
    private fun textOf(model: SetupModel): Int {
        when (model) {
            SetupModel.SMALL -> return R.string.setup_small_text
            SetupModel.PHONE -> return R.string.setup_phone_text
        }
    }

    // What the model costs: its download (or that it is on the phone already) and the memory it needs, or why this
    // phone cannot run it.
    private fun noteOf(option: SetupModelOption): String {
        if (option.tooLittleMemory) {
            return context.getString(R.string.setup_too_little_memory)
        }
        val size: String
        if (option.installed) {
            size = context.getString(R.string.setup_installed)
        } else {
            size = context.getString(R.string.setup_downloads_size, sizeText(option.sizeBytes))
        }
        if (option.memoryNeededMb <= 0L) {
            return size
        }
        // The memory is given in megabytes of 1,048,576 bytes.
        val memory = sizeText(option.memoryNeededMb * 1_048_576L)
        return context.getString(R.string.join_sentences, size, context.getString(R.string.setup_memory_needed, memory))
    }

    // A size in bytes: in megabytes below a gigabyte ("123 MB", rounded up) and in gigabytes of 10^9 bytes above
    // ("2.6 GB"), in the phone's number format.
    private fun sizeText(bytes: Long): String {
        if (bytes < 1_000_000_000L) {
            // Adding 999,999 before the division rounds up to the next whole megabyte.
            return String.format(Locale.getDefault(), "%d MB", (bytes + 999_999) / 1_000_000)
        }
        return String.format(Locale.getDefault(), "%.1f GB", bytes / 1_000_000_000.0)
    }
}

// How see-through a card is drawn when it cannot be chosen (the disabled look of the other parts of the app).
private const val DISABLED_ALPHA: Float = 0.5f

// Tells a screen reader that a model card is a check box, ticked when [checked] is true.
private fun checkBoxRole(checked: Boolean): View.AccessibilityDelegate {
    return object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = CheckBox::class.java.name
            info.isCheckable = true
            info.isChecked = checked
        }
    }
}
