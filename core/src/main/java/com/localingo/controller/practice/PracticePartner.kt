package com.localingo.controller.practice

// PracticePartner.kt
//
// What this file does: it plays the other person in the practice chat. ScriptedPartner follows the approved
// translation of the check-in line by line (Gallito reads the script): it opens the talk, and it answers what the
// learner said with a soft tip and the next lines. A script answers at once, so no model is asked during practice.
//
// How it fits: PracticePresenter makes a ScriptedPartner from the check-in's translation and asks it for each move.
// The soft tip comes from tipFor (model/app/Tips.kt).

import com.localingo.ai.framework.TranslatedLine
import com.localingo.ai.framework.Translation
import com.localingo.model.app.TipKind
import com.localingo.model.app.tipFor

/**
 * One line in the language being learned: the [target] text, its [pronunciation] guide and its [meaning] in the
 * learner's own language.
 */
data class TargetLine(val target: String, val pronunciation: String, val meaning: String)

/**
 * What the learner is asked to say next: [line] is the expected line (the target text and how to say it), and [wanted]
 * is what the learner wants to say, in their own language (the original text of the turn).
 */
data class Expected(val line: TargetLine, val wanted: String)

/**
 * One move of the partner: the [lines] the partner says now (none when the learner starts), what the learner is
 * [expected] to say next (null when the talk is over), the [tip] for the answer just given (null for the opening) and
 * [over]: the talk has no more turns.
 */
data class PartnerMove(val lines: List<TargetLine>, val expected: Expected?, val tip: TipKind?, val over: Boolean)

/**
 * The partner that follows the approved [translation]: its lines, in order. The partner's lines are said as they come;
 * each line of the learner is the expected one, and an answer moves on to the next line of the learner whatever was
 * typed (the tip says how near it was). The conversation has the same speakers and turns as its translation (the AI
 * module checks it). Both calls answer at once, on the main thread.
 */
class ScriptedPartner(private val translation: Translation) {

    // The next line of the script that has not been used.
    private var position: Int = 0

    // The line the learner is expected to say now, or null.
    private var expected: TranslatedLine? = null

    /** Starts the talk: the partner's first lines, or only what the learner is to say when the learner starts. */
    fun open(): PartnerMove {
        position = 0
        return advance(null)
    }

    /**
     * The learner said [text] for the turn that was expected: the tip, and the partner's reply with the next expected
     * line. When nothing was expected, the move only says that the talk is over.
     */
    fun answer(text: String): PartnerMove {
        val wanted = expected
        if (wanted == null) {
            // Nothing was expected: the talk is over.
            return PartnerMove(emptyList(), null, null, true)
        }
        val tip = tipFor(text, wanted.target)
        return advance(tip)
    }

    // Says the partner's lines up to the learner's next line, which becomes the expected one; [tip] is the tip for the
    // answer just given (null for the opening). The position then points after that line.
    private fun advance(tip: TipKind?): PartnerMove {
        val lines = translation.lines
        val said = ArrayList<TargetLine>()
        while (position < lines.size && lines[position].speaker != "user") {
            said.add(lineOf(lines[position]))
            position = position + 1
        }
        // The learner's next line, or none when the script has ended.
        if (position < lines.size) {
            expected = lines[position]
        } else {
            expected = null
        }
        position = position + 1
        val learnerLine = expected
        var next: Expected? = null
        if (learnerLine != null) {
            next = Expected(lineOf(learnerLine), learnerLine.source)
        }
        return PartnerMove(said, next, tip, next == null)
    }

    // A translated [line] as the chat shows it. The meaning is the original text of the turn, in the learner's
    // language.
    private fun lineOf(line: TranslatedLine): TargetLine {
        return TargetLine(line.target, line.pronunciation, line.source)
    }
}
