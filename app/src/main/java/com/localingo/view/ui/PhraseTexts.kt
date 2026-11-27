package com.localingo.view.ui

// PhraseTexts.kt
//
// What this file does: it gives the words the screens of the new phrases and Review share for one phrase: the name of
// a tone ("polite") and the labels of a phrase's card (tone, function), so every screen says them the same way. The
// model's region is kept in the data and never shown: this version has no dialects.
//
// How it fits: the new phrases, the practice and Review call these and show the labels with ChipRow.showTags.

import android.content.Context
import com.localingo.R
import com.localingo.model.app.PhraseItem

/** One label of a phrase's card: its [kind] (which icon is drawn before it) and its [text]. */
data class PhraseLabel(val kind: LabelKind, val text: String)

/**
 * The name of the tone [tone] in the words of [context]. The model's tone is one of the four of TONES; any other word
 * is shown as the model wrote it.
 */
fun toneName(context: Context, tone: String): String {
    return when (tone) {
        "casual" -> context.getString(R.string.phrases_tone_casual)
        "neutral" -> context.getString(R.string.phrases_tone_neutral)
        "polite" -> context.getString(R.string.phrases_tone_polite)
        "formal" -> context.getString(R.string.phrases_tone_formal)
        else -> tone
    }
}

/**
 * The labels of the card of [item]: the tone of the way of saying it that is shown and the phrase's function (each only
 * when it has one), in the words of [context]. With neither, the list is empty and the row hides (ChipRow.showTags).
 */
fun phraseLabels(context: Context, item: PhraseItem): List<PhraseLabel> {
    val version = item.current
    val labels = ArrayList<PhraseLabel>()
    if (version.tone.isNotEmpty()) {
        labels.add(PhraseLabel(LabelKind.TONE, toneName(context, version.tone)))
    }
    if (item.function.isNotEmpty()) {
        labels.add(PhraseLabel(LabelKind.FUNCTION, item.function))
    }
    return labels
}
