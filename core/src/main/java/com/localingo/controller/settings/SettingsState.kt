package com.localingo.controller.settings

// SettingsState.kt
//
// What this file does: it says what the Settings screen shows and what the learner can do there: the languages, the
// goals and roles, the choice of models and the model files, the internet switches, the daily reminder, quiet mode,
// vibration, the language of the app's own words, the look (the theme), and the ways on to the place profile, My data and (debug builds)
// Developer options. The state holds what is saved, and what is wrong with a text as a kind of problem, never as
// words: the screen says it in the learner's language.
//
// How it fits: SettingsPresenter builds this state (with settingsStateOf, SettingsStateBuilder.kt) and does the
// actions; the Settings screen draws it. The model parts of the state are in ModelChoiceState.kt and
// ModelFileStates.kt; the languages are LanguageLine and RemovalQuestion of the Languages feature.

import com.localingo.controller.quick.TaskUnder
import com.localingo.ai.framework.StepId
import com.localingo.controller.languages.LanguageLine
import com.localingo.controller.languages.RemovalQuestion
import com.localingo.model.app.AppTheme
import com.localingo.model.app.NameProblem
import java.time.LocalTime

/** A role the learner plays, as the profile has it. [where] is a kind of place and may be empty. */
data class RoleLine(val role: String, val where: String)

/** Which box of the screen a problem is about. */
enum class SettingsField { OWN_LANGUAGE, GOAL, ROLE, WHERE }

/** What is wrong with the text the learner gave for [field]. */
data class SettingsError(val field: SettingsField, val problem: NameProblem)

/**
 * What the Settings screen shows:
 * - [developer]: the "Developer" row is shown (a debug build);
 * - [ownLanguage] and [targetLanguage]: the languages as saved (no variety: this version has no dialects);
 * - [goals] and [roles]: what the profile holds;
 * - [reminder]: the time of the daily reminder, or null when it is off; [notificationsOff] is true when a reminder is
 *   set but the phone does not let the app show notifications;
 * - [quietMode]: the default for the practice chat; [placeProfileOn]: whether the place profile is on;
 * - [error]: the problem with the last text, or null;
 * - [languages]: the languages the learner learns (the active one is marked); [removeLanguage]: the question before one
 *   is removed, or null;
 * - [internetAllowed]: the switch "Use the internet", on only while the learner wants the app to use the internet (a
 *   download they ask for, the online writer they chose); [mobileDataAllowed]: a download may use mobile data
 *   (otherwise it waits for Wi-Fi);
 * - [modelFiles]: one entry for each model file the app can have on this phone (the small model and the language
 *   models), with what can be done about it; [models]: the choice of models (the writer, one row for each step, the
 *   learner's keys);
 * - [uiLanguage]: the language of the app's own words the learner chose (a tag of UI_LANGUAGES, or empty for the
 *   phone's language); [uiLanguages]: the choices;
 * - [vibration]: the switch "Vibration", short vibrations as feedback to the learner's own actions (on by default);
 * - [theme]: the look the learner chose (Clay by default, or Match the phone);
 * - [hearItSlower]: the switch "Hear it slower", "Hear it" at three quarters of the phone's speed (off by default);
 * - [returnsTo]: the task Settings was opened over (the quick sheet's All settings, a problem's "Open Settings"), for
 *   the line that Back returns to it; null when it was opened from a tab's own page;
 * - [highlights]: the switch "Highlight key words" (on by default), the keyword colors on the practice and phrase pages;
 * - [version]: the app's version name (the plain line at the end of the screen; a tap on it does nothing).
 */
data class SettingsState(
    val developer: Boolean,
    val ownLanguage: String,
    val targetLanguage: String,
    val goals: List<String>,
    val roles: List<RoleLine>,
    val reminder: LocalTime?,
    val notificationsOff: Boolean,
    val quietMode: Boolean,
    val placeProfileOn: Boolean,
    val error: SettingsError?,
    val languages: List<LanguageLine>,
    val removeLanguage: RemovalQuestion?,
    val internetAllowed: Boolean,
    val mobileDataAllowed: Boolean,
    val modelFiles: List<ModelFileState> = emptyList(),
    val models: ModelsState? = null,
    val uiLanguage: String = "",
    val uiLanguages: List<String> = UI_LANGUAGES,
    val vibration: Boolean = true,
    val theme: AppTheme = AppTheme.CLAY,
    val hearItSlower: Boolean = false,
    val returnsTo: TaskUnder? = null,
    val highlights: Boolean = true,
    val version: String = "",
)

/**
 * What the learner can do on the Settings screen. A text that is wrong is shown as the state's error and changes
 * nothing.
 */
interface SettingsActions {

    /** Sets the language the learner speaks to [name] (blank: English). */
    fun setOwnLanguage(name: String)

    /**
     * Opens the pages that add a language to learn (the language and its goals). Nothing already learned
     * changes.
     */
    fun addLanguage()

    /**
     * Asks before the language [key] is removed: the state's removeLanguage says how much goes with it. The last
     * language cannot be removed, and a language the learner does not learn does nothing.
     */
    fun askRemoveLanguage(key: String)

    /**
     * Yes to the question: the language, its phrases, check-ins, sessions and real uses are removed, and the shared
     * items only it added.
     */
    fun confirmRemoveLanguage()

    /** No to the question: nothing changes. */
    fun cancelRemoveLanguage()

    /**
     * Turns "Use the internet" on or off ([on]). While it is off the app starts no download (a model file, the phone's
     * speech pack) and uses no online writer; turning it off ends the download that is under way.
     */
    fun setInternetAllowed(on: Boolean)

    /**
     * Chooses the writer of every writing step by its model text ([modelText], the modelText of a ModelChoiceLine);
     * null: none, the default applies.
     */
    fun chooseWriter(modelText: String?)

    /**
     * Gives [step] the model [modelText] (the modelText of one of its choices), or with null makes it follow the writer
     * again. A model that cannot run now may be chosen: the step then says why it is not ready.
     */
    fun chooseStepModel(step: StepId, modelText: String?)

    /** Turns "small model first" for the understanding step on or off ([on]). */
    fun setSmallModel(on: Boolean)

    /** Forgets the learner's key of the online provider [id] (the id of a ProviderLine). */
    fun forgetKey(id: String)

    /** Opens the setup on its key page, to connect a key. */
    fun openKeyPage()

    /** Opens the setup ("How should Gallito think?"). */
    fun openSetup()

    /**
     * Starts the download of the model file [id] (a catalog entry of the AI module), only after the learner pressed the
     * button. Nothing starts while "Use the internet" is off, when the address is not allowed, when the address is not
     * set yet or when the phone has too little free space: the state then says why (ModelFileKind.FAILED). When the
     * file arrives it is checked and installed by the AI module.
     */
    fun downloadModel(id: String)

    /** Ends the download that is under way and removes what arrived. */
    fun cancelDownload()

    /**
     * Lets a download use the phone's mobile data ([on]), or only Wi-Fi. A download that runs keeps the choice it
     * started with.
     */
    fun setMobileDataAllowed(on: Boolean)


    /** Adds the goal [text]; one that is already there is not added twice. */
    fun addGoal(text: String)

    /** Takes the goal [goal] off. */
    fun removeGoal(goal: String)

    /** Adds the role [role] with an optional kind of place ([where] may be blank). */
    fun addRole(role: String, where: String)

    /** Takes the role [role] off. */
    fun removeRole(role: String)

    /**
     * Turns the daily reminder on at [time], or moves it. When the phone does not let the app show notifications it is
     * asked once first (the screen said why); the time is kept whatever the answer is.
     */
    fun setReminder(time: LocalTime)

    /** Turns the daily reminder off. */
    fun turnReminderOff()

    /** Quiet mode on or off ([on]): the default for the practice chat. */
    fun setQuietMode(on: Boolean)

    /** Opens the place profile. */
    fun openPlaceProfile()

    /** Opens My data: what is saved on this phone. */
    fun openMyData()

    /** Opens Developer options. */
    fun openDeveloper()

    /**
     * Chooses the language of the app's own words: [tag] is a tag of UI_LANGUAGES, or empty for the phone's language.
     * A tag that is neither does nothing. The screen sees the new state and draws the window again in that language;
     * nothing the learner was doing is lost (the presenters live in the app services).
     */
    fun setUiLanguage(tag: String)

    /** Vibration on or off ([on]): whether the app gives short vibrations as feedback to the learner's own actions. */
    fun setVibration(on: Boolean)

    /** "Hear it slower" on or off ([on]): whether "Hear it" reads at three quarters of the phone's speed. */
    fun setHearItSlower(on: Boolean)

    /**
     * Chooses the look of the app: one of the five themes, or Match the phone ([theme]). The screen sees the new state
     * and draws the window again in that look; nothing the learner was doing is lost (the presenters live in the app
     * services).
     */
    fun setTheme(theme: AppTheme)

    /**
     * "Highlight key words" on or off ([on]): whether the phrases to notice, the words of the language being learned and
     * the buttons Gallito names are colored. Off, every text looks as it did before the keyword colors.
     */
    fun setHighlights(on: Boolean)
}
