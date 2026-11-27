package com.localingo.controller.onboarding

// OnboardingPresenter.kt
//
// What this file does: it runs the first launch. It takes the learner from a welcome, through the two languages (the
// one they speak and the one they learn), to the goals and an optional role, then makes the profile, saves it, marks
// onboarding done and shows Today. No permission is asked and nothing is sent anywhere: the profile stays on the
// phone. The same pages add one more language later (Route.AddLanguage): they start at the language (no dialect),
// ask for no own language and no role (who the learner is stays), and end by adding the language, which becomes the
// active one. On the welcome, a chip changes the language of the app's own words (setUiLanguage), the same setting as
// Settings, Languages.
//
// How it fits: the app services (AppServices) make it for Route.Onboarding, and a second one with addingLanguage for
// Route.AddLanguage; the onboarding screen draws its state and calls its actions. The profile is made by newProfile
// and newLanguage (ProfileEdits.kt) and saved in the store (AppStore). When no model can run the steps yet, it opens
// the setup on top of Today.

import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.controller.core.ownLanguageName
import com.localingo.controller.settings.isUiLanguageChoice
import com.localingo.model.app.NameProblem
import com.localingo.model.app.RoleInput
import com.localingo.model.app.goalProblem
import com.localingo.model.app.languageKey
import com.localingo.model.app.nameProblem
import com.localingo.model.app.newLanguage
import com.localingo.model.app.newProfile
import com.localingo.model.app.tidy
import java.util.Locale

/**
 * The presenter of the first launch, with the app [services]. [addingLanguage] is true for the pages that add one more
 * language (Route.AddLanguage).
 */
class OnboardingPresenter(private val services: AppServices, private val addingLanguage: Boolean = false) :
    Presenter<OnboardingState>(firstState(services, addingLanguage)), OnboardingActions {

    // True when the pages added the language or were left: the next visit starts again from the first page.
    private var done = false

    override fun onAttached() {
        if (done) {
            done = false
            state = firstState(services, addingLanguage)
        }
    }

    override fun start() {
        if (state.page == OnboardingPage.WELCOME) {
            state = state.copy(page = OnboardingPage.LANGUAGES)
        }
    }

    // The Welcome page's chip: the app language is saved at once (the same setting as Settings, Languages), so the
    // window can be made again in it before the learner reads on.
    override fun setUiLanguage(tag: String) {
        if (state.page != OnboardingPage.WELCOME || !isUiLanguageChoice(tag)) {
            return
        }
        services.store.updateSettings({ settings -> settings.copy(uiLanguage = tag) })
        // The own language offered follows the app language, unless the learner already chose another one.
        var own = state.own
        if (own == ownLanguageFor(state.uiLanguage, phoneLanguage())) {
            own = ownLanguageFor(tag, phoneLanguage())
        }
        state = state.copy(uiLanguage = tag, own = own)
    }

    override fun languagesDone(own: String, target: String) {
        if (state.page != OnboardingPage.LANGUAGES) {
            return
        }
        // The language the learner speaks may be left blank (English); the target language may not.
        var ownError: NameProblem? = null
        if (own.isNotBlank()) {
            ownError = nameProblem(own)
        }
        val targetError = nameProblem(target)
        // A language the learner already learns is not added a second time. Its key is the same whatever the case or
        // the spaces, so the tidied text is compared by its key.
        var alreadyLearned = false
        if (addingLanguage && targetError == null) {
            val key = languageKey(tidy(target))
            for (learned in services.store.learnedLanguages) {
                if (learned.key == key) {
                    alreadyLearned = true
                }
            }
        }
        if (ownError != null || targetError != null || alreadyLearned) {
            // The texts stay as the learner typed them (the screen keeps them), so a box is not emptied by an error.
            state = state.copy(
                ownError = ownError,
                targetError = targetError,
                alreadyLearned = alreadyLearned,
            )
            return
        }
        // A language that is added keeps the learner's own language as it is; at the first launch a blank one is
        // English.
        var ownLanguage = state.own
        if (!addingLanguage) {
            ownLanguage = tidy(own)
            if (ownLanguage.isEmpty()) {
                ownLanguage = ownLanguageFor(state.uiLanguage, phoneLanguage())
            }
        }
        state = state.copy(
            page = OnboardingPage.GOALS,
            own = ownLanguage,
            target = tidy(target),
            ownError = null,
            targetError = null,
            alreadyLearned = false,
        )
    }

    override fun toggleGoal(text: String) {
        if (state.page != OnboardingPage.GOALS) {
            return
        }
        val goal = tidy(text)
        val goals = ArrayList(state.goals)
        if (goals.contains(goal)) {
            goals.remove(goal)
        } else {
            goals.add(goal)
        }
        state = state.copy(goals = goals, goalError = null)
    }

    override fun addGoal(text: String) {
        if (state.page != OnboardingPage.GOALS || text.isBlank()) {
            return
        }
        val problem = goalProblem(text)
        if (problem != null) {
            state = state.copy(goalError = problem)
            return
        }
        // A goal that is already chosen is not added twice.
        val goal = tidy(text)
        val goals = ArrayList(state.goals)
        if (!goals.contains(goal)) {
            goals.add(goal)
        }
        state = state.copy(goals = goals, goalError = null)
    }

    override fun finish(ownGoal: String, role: String, where: String) {
        if (state.page != OnboardingPage.GOALS) {
            return
        }
        // The goal typed in the box counts as one more goal (a learner who typed it and pressed Finish meant it).
        var goalError: NameProblem? = null
        if (ownGoal.isNotBlank()) {
            goalError = goalProblem(ownGoal)
        }
        // A language that is added asks for no role: who the learner is stays as it is.
        var roleText = role
        if (addingLanguage) {
            roleText = ""
        }
        var roleError: NameProblem? = null
        if (roleText.isNotBlank()) {
            roleError = nameProblem(roleText)
        }
        // The kind of place belongs to the role: without a role it is ignored, and not checked.
        var whereError: NameProblem? = null
        if (roleText.isNotBlank() && where.isNotBlank()) {
            whereError = nameProblem(where)
        }
        if (goalError != null || roleError != null || whereError != null) {
            state = state.copy(goalError = goalError, roleError = roleError, whereError = whereError)
            return
        }

        // The goals: the chosen ones, and the typed one when it is new.
        val goals = ArrayList(state.goals)
        if (ownGoal.isNotBlank() && !goals.contains(tidy(ownGoal))) {
            goals.add(tidy(ownGoal))
        }

        if (addingLanguage) {
            // Every text was checked above, so newLanguage does not throw.
            services.store.addLanguage(newLanguage(state.target, goals), dialectAsked = false)
            done = true
            services.navigator.resetTo(Route.Today)
            return
        }

        // The optional role, with its optional kind of place.
        val roles = ArrayList<RoleInput>()
        if (roleText.isNotBlank()) {
            var place = ""
            if (where.isNotBlank()) {
                place = where
            }
            roles.add(RoleInput(roleText, place))
        }
        // Every text was checked above, so newProfile does not throw.
        val profile = newProfile(state.own, state.target, goals, roles, services.today())
        services.store.setProfile(profile)
        services.store.updateSettings({ settings -> settings.copy(onboarded = true) })
        services.navigator.resetTo(Route.Today)
        // No model can run the steps yet (a release build has none until the learner chooses): the setup is offered on
        // top of Today, and leaving it, skipped or done, shows Today.
        if (!services.models.isReady()) {
            services.openSetup()
        }
    }

    override fun back() {
        val before: OnboardingPage
        if (state.page == OnboardingPage.WELCOME) {
            return
        } else if (state.page == OnboardingPage.LANGUAGES) {
            if (addingLanguage) {
                // Adding a language: the language page is the first page, and Back leaves the pages.
                done = true
                services.navigator.back()
                return
            }
            before = OnboardingPage.WELCOME
        } else {
            before = OnboardingPage.LANGUAGES
        }
        // The problems belong to the page that is left.
        state = state.copy(
            page = before,
            ownError = null,
            targetError = null,
            goalError = null,
            roleError = null,
            whereError = null,
            alreadyLearned = false,
        )
    }
}

// The first state: the welcome of the first launch; or, for a language that is added, the language page with the
// learner's own language as it is (the page does not ask for it).
private fun firstState(services: AppServices, addingLanguage: Boolean): OnboardingState {
    if (!addingLanguage) {
        // The own language offered first is the app language's (a learner reading the app in Chinese speaks it).
        val uiLanguage = services.store.settings.uiLanguage
        return OnboardingState(uiLanguage = uiLanguage, own = ownLanguageFor(uiLanguage, phoneLanguage()))
    }
    var own = DEFAULT_OWN_LANGUAGE
    val profile = services.store.profile
    if (profile != null) {
        own = ownLanguageName(profile)
    }
    return OnboardingState(page = OnboardingPage.LANGUAGES, own = own, addingLanguage = true,
        uiLanguage = services.store.settings.uiLanguage)
}

// The phone's own language code ("es", "zh", "en"), for the app language "" (the phone's own).
private fun phoneLanguage(): String {
    return Locale.getDefault().language
}
