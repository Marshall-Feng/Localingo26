package com.localingo.ui

// GallitoSays.kt
//
// What this file does: it draws the box of Gallito's line under a task's step bar (the old app's "Gallito says"): a
// white card with one line of body text, such as "Here is what I understood. Is it right?". When the line changes
// inside a step, the old words fade into the new ones (Motion.wordsFade).
//
// How it fits: the task steps that have a line of his (Focus, the practice after the answer, Done) put a GallitoSays
// at the top of their content; Gallito talks while it is new (ui/TalkThen.kt).

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.localingo.animation.Motion
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/** The box of Gallito's line with [words], as wide as the card, placed by [modifier]. Gives back nothing. */
@Composable
fun GallitoSays(words: String, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    Card(modifier = modifier.fillMaxWidth()) {
        Crossfade(targetState = words, animationSpec = Motion.wordsFade(), label = "gallito says") { shown: String ->
            BasicText(text = shown, style = text.body)
        }
    }
}
