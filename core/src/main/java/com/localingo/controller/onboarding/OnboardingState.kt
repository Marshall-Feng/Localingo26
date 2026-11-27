package com.localingo.controller.onboarding

// OnboardingState.kt
//
// What this file does: it says what the first-launch screen shows and what the learner can do there. There are three
// pages: Welcome, Languages, and Goals and roles. The state holds what the learner entered and what is wrong with it,
// as a kind of problem, never as words: the screen says it in the learner's language. A text typed in a box is given
// to an action when the learner presses the button, so the screen keeps only what is being typed.
//
// How it fits: OnboardingPresenter builds this state and does the actions; the onboarding screen draws it. The same
// pages add one more language later (Route.AddLanguage), with addingLanguage set.

import com.localingo.controller.settings.UI_LANGUAGES
import com.localingo.model.app.NameProblem

/** The pages, in order. */
enum class OnboardingPage { WELCOME, LANGUAGES, GOALS }

/** The language the learner speaks until they say otherwise, when the app's language tells nothing better. */
const val DEFAULT_OWN_LANGUAGE: String = "English"

/**
 * The learner's own language to offer first for the app language [uiLanguage] ("es", "zh-Hans", "en", or "" for the
 * phone's own language, then [phoneLanguage], the phone's language code): a learner who reads the app in Spanish or
 * Chinese most likely speaks it, so it is offered before English. The names are those of the app's table of languages.
 */
fun ownLanguageFor(uiLanguage: String, phoneLanguage: String): String {
    var language = uiLanguage
    if (language.isEmpty()) {
        language = phoneLanguage
    }
    if (language.startsWith("es")) {
        return "Spanish"
    }
    if (language.startsWith("zh")) {
        return "Chinese (Mandarin)"
    }
    return DEFAULT_OWN_LANGUAGE
}

/**
 * What the first-launch screen shows:
 * - [page]: where the learner is;
 * - [own] and [target]: the languages as last accepted (tidied; no variety: this version has no dialects); [goals]: the
 * goals chosen so far;
 * - the problems, each null when there is none: [ownError], [targetError] (EMPTY means the target language is
 * missing), [goalError] (about the goal typed in the box), [roleError] and [whereError] (about the
 * optional role);
 * - [addingLanguage]: the pages add one more language to a learner who has already started (no welcome page, no
 * question about the learner's own language, no role);
 * - [alreadyLearned]: the language typed there is one the learner already learns;
 * - [uiLanguage]: the language of the app's own words as saved (a tag of UI_LANGUAGES, or "" for the phone's
 * language), which the Welcome page's chip shows and changes; [uiLanguages]:
 * the choices.
 */
data class OnboardingState(
    val page: OnboardingPage = OnboardingPage.WELCOME,
    val own: String = DEFAULT_OWN_LANGUAGE,
    val target: String = "",
    val goals: List<String> = emptyList(),
    val ownError: NameProblem? = null,
    val targetError: NameProblem? = null,
    val goalError: NameProblem? = null,
    val roleError: NameProblem? = null,
    val whereError: NameProblem? = null,
    val addingLanguage: Boolean = false,
    val alreadyLearned: Boolean = false,
    val uiLanguage: String = "",
    val uiLanguages: List<String> = UI_LANGUAGES,
)

/**
 * What the learner can do during the first launch. Each action only works on its own page; on another it does nothing.
 */
interface OnboardingActions {

    /** Welcome: go to the languages page. */
    fun start()

    /**
     * Welcome: the language of the app's own words is now [tag] (a tag of UI_LANGUAGES, or "" for the phone's
     * language); it is saved at once, and the window is made again in it. A tag that is not a choice does nothing.
     */
    fun setUiLanguage(tag: String)

    /**
     * Languages: check the three texts and go to the goals page, or show what is wrong and stay. [own] blank means
     * English; [target] is required.
     */
    fun languagesDone(own: String, target: String)

    /** Goals: choose the goal [text] (a suggestion), or take it off when it is already chosen. */
    fun toggleGoal(text: String)

    /** Goals: add the learner's own goal [text] (blank: nothing), or show what is wrong with it. */
    fun addGoal(text: String)

    /**
     * Goals: finish. [ownGoal] is the text in the box for the learner's own goal (blank: none), [role] the optional
     * role ("front desk staff") and [where] the kind of place of the role ("hotel"; ignored without a role). Anything
     * wrong is shown and the learner stays; otherwise the profile is made and saved and the app shows Today.
     */
    fun finish(ownGoal: String, role: String, where: String)

    /** Languages and Goals: go back one page. */
    fun back()
}
