package com.localingo.ui

// SpanishText.kt
//
// What this file does: it draws a Spanish line with "syntax highlight", the way a code editor colors code: each verb
// in the accent color and underlined, each question word (qué, cuándo, cómo, ...) in green, so a learner sees the
// shape of the sentence at a glance. The demo has no language model, so the words of each kind are listed here: the
// verbs of the stories' Spanish and the common question words. Any other word is drawn as it is.
//
// How it fits: every page that shows a phrase in Spanish draws it with SpanishText in place of BasicText, and the
// cards where a phrase is studied put a HighlightLegend under it (the kinds the line holds, each in its own style).

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.localingo.R
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/** The kinds of word the highlight marks. */
enum class WordKind { VERB, QUESTION }

// The words of each kind, in lower case.
private val VERBS: Set<String> = setOf(
    "es", "ve", "van", "saber", "vienen", "creo", "aviso", "esperamos", "verlos",
    "faltan", "vamos", "entrenamos", "está", "ajusta", "enseñas", "usarla", "veo", "vienes", "toca", "estoy",
    "vale", "vemos", "falta", "puedo", "hacer", "descansas", "turnamos", "pongo", "funciona", "terminé",
    "ayudar", "puede", "venir", "confirma", "confirmo", "estará",
)
private val QUESTION_WORDS: Set<String> = setOf(
    "qué", "cuándo", "cómo", "cuánto", "cuánta", "cuántos", "cuántas", "dónde", "quién",
)

// A word is a run of letters, accented ones too; ¿ ¡ , . ! ? are left out.
private val WORD: Regex = Regex("\\p{L}+")

/** The kind of [word] ("Está"), or null for a word the highlight does not know. */
fun wordKindOf(word: String): WordKind? {
    val lower: String = word.lowercase()
    if (lower in VERBS) return WordKind.VERB
    if (lower in QUESTION_WORDS) return WordKind.QUESTION
    return null
}

/** The Spanish line [words] in [style], its verbs and question words highlighted, placed by [modifier]. */
@Composable
fun SpanishText(words: String, style: TextStyle, modifier: Modifier = Modifier) {
    val styles: Map<WordKind, SpanStyle> = highlightStyles()
    val highlighted: AnnotatedString = buildAnnotatedString {
        append(words)
        for (match: MatchResult in WORD.findAll(words)) {
            val kind: WordKind = wordKindOf(match.value) ?: continue
            addStyle(styles.getValue(kind), match.range.first, match.range.last + 1)
        }
    }
    BasicText(text = highlighted, style = style, modifier = modifier)
}

/** The legend of the kinds of word in [words] ("verb", "question word"), each in its own style. */
@Composable
fun HighlightLegend(words: String, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    val styles: Map<WordKind, SpanStyle> = highlightStyles()
    val kinds: Set<WordKind> = WORD.findAll(words).mapNotNull { wordKindOf(it.value) }.toSet()
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.gap_m))) {
        for (kind: WordKind in kinds) {
            BasicText(text = stringResource(legendWords(kind)), style = text.caption.merge(styles.getValue(kind)))
        }
    }
}

// The style of each kind, in the theme's colors: verbs in the accent color and underlined, question words in green.
@Composable
private fun highlightStyles(): Map<WordKind, SpanStyle> {
    return mapOf(
        WordKind.VERB to SpanStyle(color = colorResource(R.color.accent_strong), textDecoration = TextDecoration.Underline),
        WordKind.QUESTION to SpanStyle(color = colorResource(R.color.success_text)),
    )
}

// The legend's word for [kind], as a string id.
private fun legendWords(kind: WordKind): Int {
    return when (kind) {
        WordKind.VERB -> R.string.ui_legend_verb
        WordKind.QUESTION -> R.string.ui_legend_question
    }
}
