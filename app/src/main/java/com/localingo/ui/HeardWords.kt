package com.localingo.ui

// HeardWords.kt
//
// What this file does: it draws the speech box of the words Gallito hears while the learner speaks (the old app's
// heard words): a white rounded box in small words that fills word by word with the sentence, one more word every
// Motion.HEARD_WORD_MS, so he is seen to hear it. The sentence is the story's own (the demo uses no microphone). With
// the phone's animations removed, the whole sentence shows at once.
//
// How it fits: a step with a MicDock draws it while the key listens, through HeardWordsOverlay.kt, which gives it its
// place: beside the top of Gallito's close-up, or beside the small stop key.

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberThemeDrawable
import kotlinx.coroutines.delay

/** The heard words of [sentence], growing word by word, placed by [modifier]. Gives back nothing. */
@Composable
fun HeardWords(sentence: String, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    val words: List<String> = sentence.split(" ")
    // How many words are heard so far.
    val heardCount: MutableState<Int> = remember(sentence) { mutableStateOf(1) }

    // A LaunchedEffect is needed here: the words grow on a clock, one more every HEARD_WORD_MS, while the box is
    // shown. It starts again for a new sentence.
    LaunchedEffect(sentence) {
        if (Motion.animationsOn()) {
            while (heardCount.value < words.size) {
                delay(Motion.HEARD_WORD_MS)
                heardCount.value = heardCount.value + 1
            }
        } else {
            heardCount.value = words.size
        }
    }

    // The first heardCount words, joined again with spaces.
    val shown: StringBuilder = StringBuilder()
    for (index in 0 until heardCount.value) {
        if (index > 0) {
            shown.append(" ")
        }
        shown.append(words[index])
    }

    BasicText(
        text = shown.toString(),
        // The old app's small words in the speech box, so a long sentence takes few lines.
        style = text.small,
        modifier = modifier
            .drawableBehind(rememberThemeDrawable(R.attr.cardBackground))
            .padding(
                start = dimensionResource(R.dimen.gap_m),
                end = dimensionResource(R.dimen.gap_m),
                top = dimensionResource(R.dimen.gap_s),
                bottom = dimensionResource(R.dimen.gap_m),
            ),
    )
}
