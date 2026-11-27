package com.localingo.view.ui

// RatingBox.kt
//
// What this file does: it draws the optional question "How well does this fit your life?" with four answers (1 to 4)
// and "Skip". It draws a RatingPrompt and decides nothing: a tap on an answer goes to onRate with the number (a tap on
// the answer already chosen too: the presenter then takes the rating back, takeBackRating), a tap on "Skip" to onSkip.
// The answer given so far is drawn as chosen (a check mark before its words, never color alone) and marked as selected
// for the screen reader; the box stays after an answer, so the learner can change it or take it back, until they leave
// the page. After a tap redraws the answers, the screen reader's focus goes back to the answer tapped, so it reads its
// new state. The box is hidden when there is nothing to ask. Nothing waits for it: it is only a row next to the
// buttons that carry on.
//
// How it fits: the new phrases, the practice and the place phrases put one in their layouts; the rules of the answers
// are the controller's (Ratings.kt).

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.RatingPrompt
import com.localingo.controller.core.answerOfRating
import com.localingo.controller.core.ratingOfAnswer

/**
 * The rating question. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the
 * attributes of a layout).
 */
class RatingBox @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private val chips: ChipRow

    /** Called with the number (1 to 4) the learner chose. */
    var onRate: ((Int) -> Unit)? = null

    /** Called when the learner presses "Skip". */
    var onSkip: (() -> Unit)? = null

    // The answer (its index, 0 for the first) the learner just tapped, while the answers are drawn again for it; null
    // otherwise. The screen reader's focus goes back to it.
    private var tappedAnswer: Int? = null

    init {
        orientation = VERTICAL
        View.inflate(context, R.layout.ui_rating, this)
        chips = findViewById(R.id.rating_chips)
    }

    // The words of the four answers, in order, from the lowest.
    private val answers: IntArray =
        intArrayOf(R.string.rating_1, R.string.rating_2, R.string.rating_3, R.string.rating_4)

    /** Shows [prompt], or hides the box when it is null. */
    fun show(prompt: RatingPrompt?) {
        if (prompt == null) {
            visibility = GONE
            return
        }
        visibility = VISIBLE
        val words = ArrayList<String>()
        for (answer in answers) {
            words.add(context.getString(answer))
        }
        chips.showChips(words, answerOfRating(prompt.current), { index -> answerTapped(index) })
        // "Skip" is the fifth chip, drawn as the others but never as chosen.
        val skip = LayoutInflater.from(context).inflate(R.layout.ui_chip, chips, false) as TextView
        skip.setText(R.string.rating_skip)
        skip.setOnClickListener({ skipped() })
        chips.addView(skip)
        focusTappedAnswer()
    }

    // The learner tapped the answer at [index]: it is remembered for the screen reader, then onRate is told.
    private fun answerTapped(index: Int) {
        tappedAnswer = index
        rate(ratingOfAnswer(index))
    }

    // After the answers were drawn again for a tap, gives the screen reader's focus back to the answer tapped (when a
    // screen reader is on), so it reads whether that answer is chosen now.
    private fun focusTappedAnswer() {
        val index = tappedAnswer
        tappedAnswer = null
        if (index == null || index >= chips.childCount) {
            return
        }
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        if (!manager.isEnabled) {
            return
        }
        val chip = chips.getChildAt(index)
        chip.post({ chip.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) })
    }

    // Tells onRate the [rating], when it listens.
    private fun rate(rating: Int) {
        val listener = onRate
        if (listener != null) {
            listener(rating)
        }
    }

    // Tells onSkip, when it listens.
    private fun skipped() {
        val listener = onSkip
        if (listener != null) {
            listener()
        }
    }
}
