package com.localingo.task3

// PracticeLine.kt
//
// What this file does: it picks, from Gallito's practice answer (the talk in Spanish), the one short line the learner
// tries to say: the simple way to say the key answer, how to say it, and what it means in the learner's language.
//
// How it fits: when the scripted AI answers, MomentState keeps practiceLineOf(answer); the "Try to say" step and the
// past notes show it.

import com.localingo.stories.SayItLevel
import com.localingo.stories.SayItVersion
import com.localingo.stories.TranslatedLine
import com.localingo.stories.Translation

/**
 * The line to try to say: the [spanish] words, how to say them ([pronunciation]) and their meaning in the learner's
 * language ([english]).
 */
class PracticeLine(
    val spanish: String,
    val pronunciation: String,
    val english: String,
)

/**
 * Takes Gallito's practice answer [translation] (it must hold at least one way to say the key answer) and gives back
 * the line to try to say: its simple way to say the key answer, with the meaning of the talk's line that has the same
 * Spanish words (empty when no line has them).
 */
fun practiceLineOf(translation: Translation): PracticeLine {
    // The simple way to say the key answer; the first way when none is marked simple.
    var chosen: SayItVersion = translation.versions[0]
    for (version: SayItVersion in translation.versions) {
        if (version.level == SayItLevel.SIMPLE) {
            chosen = version
            break
        }
    }

    // Its meaning: the meaning of the talk's line with the same Spanish words.
    var english: String = ""
    for (line: TranslatedLine in translation.lines) {
        if (line.spanish == chosen.spanish) {
            english = line.english
            break
        }
    }

    return PracticeLine(spanish = chosen.spanish, pronunciation = chosen.pronunciation, english = english)
}
