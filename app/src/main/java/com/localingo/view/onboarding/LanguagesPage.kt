package com.localingo.view.onboarding

// LanguagesPage.kt
//
// What this file does: it draws the second page of the first launch, which is also the first page of "Add a
// language": the learner's own language (asked once, so hidden when a language is added) and the language they learn.
// A language is chosen from chips only: English, Spanish and Chinese, the app's languages in this version; the chosen chip is marked. There is no dialect. What is wrong is said under its
// question.
//
// How it fits: OnboardingScreen makes it and gives it every state. Its views are in onboarding_languages.xml. The
// names are shown in the app language and saved by their English names (LanguageNames.kt).

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.onboarding.OnboardingActions
import com.localingo.controller.onboarding.OnboardingPage
import com.localingo.controller.onboarding.OnboardingState
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.languageDisplayName

// The two values the page was last filled from.
private data class FilledValues(val own: String, val target: String)

/** The languages page of the first-launch screen [screen], in the window [context]. */
class LanguagesPage(screen: View, private val context: Context, actions: OnboardingActions) {

    private val page: View = screen.findViewById(R.id.onboarding_languages)
    private val header: AppHeader = screen.findViewById(R.id.onboarding_languages_header)
    private val ownBlock: View = screen.findViewById(R.id.onboarding_own_block)
    private val targetBlock: View = screen.findViewById(R.id.onboarding_target_block)
    private val ownChips: ChipRow = screen.findViewById(R.id.onboarding_own_chips)
    private val targetChips: ChipRow = screen.findViewById(R.id.onboarding_target_chips)
    private val ownError: TextView = screen.findViewById(R.id.onboarding_own_error)
    private val targetError: TextView = screen.findViewById(R.id.onboarding_target_error)

    // The values the page was last filled from, so that a redraw does not overwrite what the learner is choosing, and a
    // value the presenter tidied replaces it.
    private var filled: FilledValues? = null

    // The languages offered (their saved English names: the chips of onboarding_languages) and the ones chosen now
    // (purely visual memory until "Next" hands them to the presenter; "" while none is chosen).
    private val languages: List<String> = context.resources.getStringArray(R.array.onboarding_languages).toList()
    private var ownChoice: String = ""
    private var targetChoice: String = ""

    // Purely visual memory: the page asks one question at a time.
    // True while it asks for the learner's own language, false once it asks for the language they learn. The state
    // last drawn, to draw the page again when the question changes.
    private var askingOwn: Boolean = true
    private var last: OnboardingState? = null
    private var lastPage: OnboardingPage? = null
    init {
        showChoices()

        screen.findViewById<Button>(R.id.onboarding_languages_next).setOnClickListener({
            val state = last
            if (state != null && !state.addingLanguage && askingOwn) {
                // The first question is answered: the page asks the second one (the presenter checks both at the end).
                askingOwn = false
                render(state)
            } else {
                // The chosen chips are saved names already (English names). A question with no chip chosen hands ""
                // and the presenter says it is missing.
                actions.languagesDone(ownChoice, targetChoice)
            }
        })
        screen.findViewById<Button>(R.id.onboarding_languages_back).setOnClickListener({
            if (!back()) {
                actions.back()
            }
        })
    }

    /**
     * Goes back to the first question when the page asks the second one. Returns true when it did, false when the page
     * has no question before (the screen then goes to the page before).
     */
    fun back(): Boolean {
        val state = last
        if (state == null || state.page != OnboardingPage.LANGUAGES || state.addingLanguage || askingOwn) {
            return false
        }
        askingOwn = true
        render(state)
        return true
    }

    /**
     * Shows the page while the state is on it, marks the chips when the state's values change, and says what is wrong.
     */
    fun render(state: OnboardingState) {
        if (state.page == OnboardingPage.LANGUAGES) {
            page.visibility = View.VISIBLE
        } else {
            page.visibility = View.GONE
        }
        val values = FilledValues(state.own, state.target)
        if (filled != values) {
            ownChoice = state.own
            targetChoice = state.target
            filled = values
            showChoices()
        }

        // One question at a time: the learner's own language first (asked again when the presenter says it is wrong),
        // then the language they learn. Adding a language asks only the second one, and the caption says what the
        // pages do. The header's bar counts the questions: four at the first launch (with the goals and the role), two
        // when a language is added.
        // Back from the goals: the page shows its last question again; from the welcome, its first.
        if (state.page == OnboardingPage.LANGUAGES && lastPage == OnboardingPage.GOALS) {
            askingOwn = false
        }
        if (state.page == OnboardingPage.WELCOME) {
            askingOwn = true
        }
        lastPage = state.page
        if (state.ownError != null) {
            askingOwn = true
        }
        last = state
        val ownShown = !state.addingLanguage && askingOwn
        if (ownShown) {
            ownBlock.visibility = View.VISIBLE
            targetBlock.visibility = View.GONE
        } else {
            ownBlock.visibility = View.GONE
            targetBlock.visibility = View.VISIBLE
        }
        if (state.addingLanguage) {
            header.show(context.getString(R.string.addlanguage_title),
                context.getString(R.string.onboarding_target_label), null, 1, 2)
        } else if (ownShown) {
            header.show(null, context.getString(R.string.onboarding_own_label), null, 1, 4)
        } else {
            header.show(null, context.getString(R.string.onboarding_target_label), null, 2, 4)
        }

        showProblem(ownError, state.ownError)
        showProblem(targetError, state.targetError, missingIsTarget = true)
        // A language the learner already learns is said in the target language's line.
        if (state.alreadyLearned) {
            targetError.setText(R.string.onboarding_error_already_learned)
            targetError.visibility = View.VISIBLE
        }
    }

    // Draws both rows of chips, each language in the app language, the chosen one marked. A tap chooses that language
    // (the other question's choice stays as it is).
    private fun showChoices() {
        val names = ArrayList<String>()
        for (saved in languages) {
            names.add(languageDisplayName(context, saved))
        }
        ownChips.showChips(names, chosenIndex(ownChoice), { index ->
            ownChoice = languages[index]
            showChoices()
        })
        targetChips.showChips(names, chosenIndex(targetChoice), { index ->
            targetChoice = languages[index]
            showChoices()
        })
    }

    // The position of [saved] among the offered languages, or null when it is none of them (nothing chosen yet, or a
    // language from before this version, which is then chosen again).
    private fun chosenIndex(saved: String): Int? {
        for (index in languages.indices) {
            if (languages[index].equals(saved, ignoreCase = true)) {
                return index
            }
        }
        return null
    }
}
