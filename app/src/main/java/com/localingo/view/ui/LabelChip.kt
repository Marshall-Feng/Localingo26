package com.localingo.view.ui

// LabelChip.kt
//
// What this file does: it draws a small label on a phrase (a tag): its tone ("polite"), its function ("asking") or
// "new". A tag is not a button: it has the pale terracotta, no ripple and no touch target. Its
// kind is told by a small icon, and every label carries its word, so nothing rests on the icon or on color.
//
// How it fits: ChipRow.showTags fills a row with LabelChips; the labels come from phraseLabels (PhraseTexts.kt).

import android.content.Context
import android.util.AttributeSet
import android.widget.TextView
import com.localingo.R

/** The kinds of label, each with the Material icon (a drawable resource) that is drawn before its word. */
enum class LabelKind(val icon: Int) {
    TONE(R.drawable.ic_record_voice_over),
    FUNCTION(R.drawable.ic_lightbulb),
    NEW(R.drawable.ic_auto_awesome),
}

/**
 * One tag, in the style Tag. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the
 * attributes of a layout).
 */
class LabelChip @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : TextView(context, attrs, 0, R.style.Tag) {

    /** Shows [text] as a tag of the given [kind]: a 16 dp icon of the kind, then the word. */
    fun show(kind: LabelKind, text: String) {
        this.text = text
        val icon = iconDrawable(context, kind.icon, R.dimen.size_icon_small, R.color.accent_strong)
        setCompoundDrawablesRelative(icon, null, null, null)
        compoundDrawablePadding = resources.getDimensionPixelSize(R.dimen.gap_xs)
    }
}
