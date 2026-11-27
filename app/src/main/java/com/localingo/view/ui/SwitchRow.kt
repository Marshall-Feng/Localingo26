package com.localingo.view.ui

// SwitchRow.kt
//
// What this file does: it is a setting that is on or off, as a row of a white card: a title, a supporting line under
// it, and a switch at the end. Tapping anywhere on the row flips the switch.
//
// How it fits: Settings, the place profile and My data use it ("Check-ins", "Place profile", "Voice notes", quiet
// mode); its inside is ui_switch_row.xml.

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.localingo.R

/**
 * One on or off setting. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the
 * attributes of a layout).
 */
class SwitchRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private val title: TextView
    private val description: TextView

    // android.widget.Switch is the framework's own switch (no AndroidX); the lint warning about it does not apply.
    @Suppress("UseSwitchCompatOrMaterialXml")
    private val toggle: Switch

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = resources.getDimensionPixelSize(R.dimen.size_touch)
        View.inflate(context, R.layout.ui_switch_row, this)
        title = findViewById(R.id.switch_title)
        description = findViewById(R.id.switch_description)
        toggle = findViewById(R.id.switch_toggle)
        // Every row has a switch with the same id, so Android would restore one saved value into all of them when the
        // window is made again (a rotation, the switch between light and dark mode), and each restore calls the
        // listener: a data source would be turned off by a rotation. The state is drawn from the presenter every time,
        // so the switch saves nothing.
        toggle.isSaveEnabled = false
        setOnClickListener({ toggle.toggle() })
    }

    /**
     * Shows the row: [title], the line [description] under it (none when null or empty) and the switch at [checked].
     * [onChange] is called with the new value when the learner flips the switch, not when show sets it.
     */
    fun show(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
        this.title.text = title
        this.description.text = description
        if (description == null || description.isEmpty()) {
            this.description.visibility = View.GONE
        } else {
            this.description.visibility = View.VISIBLE
        }
        // The listener is taken off while the value is set, so setting it is not reported as a tap.
        toggle.setOnCheckedChangeListener(null)
        toggle.isChecked = checked
        // The listener is given the switch and its new value; only the value is passed on.
        toggle.setOnCheckedChangeListener({ _, value -> onChange(value) })
    }

    // A row that cannot be used: the switch, the title and the line under it all take the disabled look (Material: on
    // surface at 38 percent), which are colors and not an alpha.
    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        toggle.isEnabled = enabled
        if (enabled) {
            title.setTextColor(context.getColor(R.color.text))
            description.setTextColor(context.getColor(R.color.text_soft))
        } else {
            title.setTextColor(context.getColor(R.color.off_text))
            description.setTextColor(context.getColor(R.color.off_text))
        }
    }
}
