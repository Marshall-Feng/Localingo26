package com.localingo.controller.settings

// SettingsPresenter.kt
//
// What this file does: it is the presenter of the Settings screen. It shows the languages, goals and roles of the
// profile, the choice of models, the model files, the internet switches, the reminder and the other preferences, and
// changes them only through the learner's own edits (the same edits the first launch uses). A text that is wrong is
// shown as a problem and changes nothing. Setting the reminder asks the phone for notifications once and then
// schedules it. A language is added on the pages of the first launch (Route.AddLanguage); removing one asks first,
// because its phrases, check-ins, sessions and real uses go (the question says how many), while who the learner is,
// their places and settings stay.
//
// How it fits: the app services (AppServices) make it for Route.Settings; the Settings screen draws its state and calls
// its actions. It builds the state with settingsStateOf (SettingsStateBuilder.kt), runs the model files with
// ModelFileDownloads, chooses models through the app's ModelChoices (AppServices.models), and removes a language with
// the Languages feature (removalQuestion, removeLanguage).

import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.StepId
import com.localingo.ai.llm.ProviderId
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.controller.languages.removalQuestion
import com.localingo.controller.languages.removeLanguage
import com.localingo.model.app.AppStore
import com.localingo.model.app.AppTheme
import com.localingo.model.app.NameProblem
import com.localingo.model.app.ProfileEdit
import com.localingo.model.app.goalProblem
import com.localingo.model.app.nameProblem
import com.localingo.model.app.withGoal
import com.localingo.model.app.withOwnLanguage
import com.localingo.model.app.withRole
import com.localingo.model.app.withoutGoal
import com.localingo.model.app.withoutRole
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** The presenter of the Settings screen, with the app [services]. */
class SettingsPresenter(private val services: AppServices) :
    Presenter<SettingsState>(settingsStateOf(services, null, null, modelFilesOf(services, ModelFilesNow()))),
    SettingsActions {

    private val store: AppStore = services.store

    // The problem with the last text, and the key of the language the learner is asked about removing. Both are part
    // of the state (the counts of the question are read again each time).
    private var error: SettingsError? = null
    private var removing: String? = null

    // True once the app dropped this presenter (everything was deleted or replaced): an answer from the phone that
    // arrives later must not write into the new data.
    private var disposed = false

    // The model files: the downloads, the AI module's checks and the files it refused. It calls refresh when something
    // about a file changed.
    private val modelFiles = ModelFileDownloads(services, { refresh() })

    // Called by the store after every change. It is kept in a value so that dispose can take the same function off the
    // store's list again.
    private val refresher: () -> Unit = { refresh() }

    init {
        store.addListener(refresher)
    }

    /** The app dropped this presenter: later answers are ignored and it stops listening to the store. */
    override fun dispose() {
        disposed = true
        modelFiles.disposed = true
        store.removeListener(refresher)
    }

    // A screen that comes back starts clean: no old problem, no old question. The phone's notification setting may have
    // changed while the screen was away, so the state is made again.
    override fun onAttached() {
        error = null
        removing = null
        // A model file that was copied to the phone by hand (a cable, "adb push") is checked and installed now.
        modelFiles.checkCopied()
        refresh()
    }

    // Makes the state again from the saved data and what this presenter keeps.
    private fun refresh() {
        state = settingsStateOf(services, error, removing, modelFiles.states())
    }

    // Shows the problem [problem] of the box [field] and changes nothing.
    private fun showProblem(field: SettingsField, problem: NameProblem) {
        error = SettingsError(field, problem)
        refresh()
    }

    // Applies [edit] (its text was checked first) to the profile and clears the old problem and question. The store
    // tells its listeners, also when the edit changes nothing (a goal that is already there), and the refresher draws
    // the new state.
    private fun saveEdit(edit: ProfileEdit) {
        error = null
        removing = null
        store.edit(edit)
    }

    override fun setOwnLanguage(name: String) {
        if (store.profile == null) {
            return
        }
        // A blank name means English, as at the first launch; any other text must pass the name rule.
        var problem: NameProblem? = null
        if (name.isNotBlank()) {
            problem = nameProblem(name)
        }
        if (problem != null) {
            showProblem(SettingsField.OWN_LANGUAGE, problem)
            return
        }
        saveEdit(withOwnLanguage(name))
    }

    override fun addLanguage() {
        error = null
        removing = null
        services.navigator.go(Route.AddLanguage)
    }

    override fun askRemoveLanguage(key: String) {
        // The last language and a language that is not learned have no question.
        if (removalQuestion(store, key) == null) {
            return
        }
        error = null
        removing = key
        refresh()
    }

    override fun confirmRemoveLanguage() {
        val key = removing
        if (key == null) {
            return
        }
        removing = null
        // The step that runs is stopped, the language goes with its data, and every screen's presenter is made again
        // (replaceData), so this presenter is dropped; Settings is shown again with a new one.
        removeLanguage(services, key)
        services.navigator.open(Route.Settings)
    }

    override fun cancelRemoveLanguage() {
        removing = null
        refresh()
    }

    override fun setInternetAllowed(on: Boolean) {
        services.setInternetAllowed(on)
        refresh()
    }

    override fun setMobileDataAllowed(on: Boolean) {
        store.updateSettings({ settings -> settings.copy(mobileDataAllowed = on) })
        refresh()
    }

    override fun addGoal(text: String) {
        if (store.profile == null) {
            return
        }
        val problem = goalProblem(text)
        if (problem != null) {
            showProblem(SettingsField.GOAL, problem)
            return
        }
        saveEdit(withGoal(text))
    }

    override fun removeGoal(goal: String) {
        if (store.profile == null || goal.isBlank()) {
            return
        }
        saveEdit(withoutGoal(goal))
    }

    override fun addRole(role: String, where: String) {
        if (store.profile == null) {
            return
        }
        val roleProblem = nameProblem(role)
        if (roleProblem != null) {
            showProblem(SettingsField.ROLE, roleProblem)
            return
        }
        // The kind of place is optional; when it is given, it must pass the name rule too.
        var whereProblem: NameProblem? = null
        if (where.isNotBlank()) {
            whereProblem = nameProblem(where)
        }
        if (whereProblem != null) {
            showProblem(SettingsField.WHERE, whereProblem)
            return
        }
        saveEdit(withRole(role, where))
    }

    override fun removeRole(role: String) {
        if (store.profile == null || role.isBlank()) {
            return
        }
        saveEdit(withoutRole(role))
    }

    override fun setReminder(time: LocalTime) {
        // Whole minutes only: the picker gives no seconds, and the file keeps what the learner chose.
        val minute = time.truncatedTo(ChronoUnit.MINUTES)
        // The phone is asked once, here, after the screen said why. A refusal is only shown: the time is kept, and it
        // works as soon as the learner allows notifications in the phone's settings. So the answer itself is not
        // needed: "_" names a value that is not used.
        if (services.notifier.canNotify()) {
            keepReminder(minute)
        } else {
            services.notifier.askPermission({ _ -> keepReminder(minute) })
        }
    }

    // Saves the reminder at [time] and sets the phone's alarm, unless this presenter was dropped while the phone asked.
    private fun keepReminder(time: LocalTime) {
        if (disposed) {
            return
        }
        store.updateSettings({ settings -> settings.copy(reminder = time) })
        services.notifier.scheduleDaily(time)
        refresh()
    }

    override fun turnReminderOff() {
        store.updateSettings({ settings -> settings.copy(reminder = null) })
        services.notifier.cancelDaily()
        refresh()
    }

    override fun setQuietMode(on: Boolean) {
        store.updateSettings({ settings -> settings.copy(quietMode = on) })
    }

    // The phone's services changed what the screen shows (a download made progress or ended).
    override fun phoneChanged() {
        modelFiles.phoneChanged()
        refresh()
    }

    override fun chooseWriter(modelText: String?) {
        // Null means "none chosen". Any other text must name a model, and the small model is no writer: such a choice
        // changes nothing.
        var model: ModelId? = null
        if (modelText != null) {
            model = ModelId.parse(modelText)
            if (model == null || model is ModelId.Bert) {
                return
            }
        }
        services.models.setWriter(model)
    }

    override fun chooseStepModel(step: StepId, modelText: String?) {
        // Null means "follow the writer". Any other text must name a model.
        var model: ModelId? = null
        if (modelText != null) {
            model = ModelId.parse(modelText)
            if (model == null) {
                return
            }
        }
        // The small model is for the understanding step only: the choice is refused for another one.
        if (model is ModelId.Bert && step != StepId.UNDERSTAND) {
            return
        }
        services.models.setStepModel(step, model)
    }

    override fun setSmallModel(on: Boolean) {
        services.models.setSmallModel(on)
    }

    override fun forgetKey(id: String) {
        val provider = ProviderId.fromKey(id)
        if (provider == null) {
            return
        }
        services.ai.disconnect(provider)
        // A writer of that provider has no key now: the choices are applied again, and its steps say so.
        services.models.applyChoices()
        refresh()
    }

    override fun openKeyPage() {
        services.openSetup(keyPage = true)
    }

    override fun openSetup() {
        services.openSetup(keyPage = false)
    }

    override fun downloadModel(id: String) {
        modelFiles.download(id)
    }

    override fun cancelDownload() {
        modelFiles.cancel()
    }

    override fun openMyData() {
        services.navigator.go(Route.MyData)
    }

    override fun openPlaceProfile() {
        services.navigator.go(Route.PlaceProfile)
    }

    override fun openDeveloper() {
        services.navigator.go(Route.Developer)
    }

    override fun setUiLanguage(tag: String) {
        if (!isUiLanguageChoice(tag)) {
            return
        }
        store.updateSettings({ settings -> settings.copy(uiLanguage = tag) })
    }

    override fun setVibration(on: Boolean) {
        store.updateSettings({ settings -> settings.copy(vibration = on) })
    }

    override fun setHearItSlower(on: Boolean) {
        store.updateSettings({ settings -> settings.copy(hearItSlower = on) })
    }

    override fun setTheme(theme: AppTheme) {
        store.updateSettings({ settings -> settings.copy(theme = theme) })
    }

    override fun setHighlights(on: Boolean) {
        store.updateSettings({ settings -> settings.copy(highlights = on) })
    }
}
