package com.localingo.controller.settings

// SettingsStateBuilder.kt
//
// What this file does: it builds the SettingsState of the Settings screen from the profile, the settings, the phone's
// notification setting, the AI module's models and the languages. It changes nothing.
//
// How it fits: SettingsPresenter calls settingsStateOf every time something changed, with the two things it keeps
// itself (the problem with the last text and the language the learner is asked about removing) and the model files of
// its ModelFileDownloads.

import com.localingo.controller.quick.taskUnderSettings
import com.localingo.ai.framework.DEFAULT_PREFERRED_LANGUAGE
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.asJsonListOrNull
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.valueAtPath
import com.localingo.controller.core.AppServices
import com.localingo.controller.languages.RemovalQuestion
import com.localingo.controller.languages.languageLines
import com.localingo.controller.languages.removalQuestion
import com.localingo.model.app.dataSourceOn

/**
 * The state of the Settings screen of the app [services]: [error] is the problem with the last text (null: none),
 * [removing] the key of the language the learner is asked about removing (null: no question), [files] the model files
 * (none by default).
 */
internal fun settingsStateOf(
    services: AppServices,
    error: SettingsError?,
    removing: String?,
    files: List<ModelFileState> = emptyList(),
): SettingsState {
    val store = services.store
    val profile = store.profile
    val settings = store.settings
    var json: JsonObject? = null
    if (profile != null) {
        json = profile.json
    }

    // The goals and the roles are lists of small objects in the profile; an entry that is not an object with its text
    // is skipped.
    val goals = ArrayList<String>()
    for (entry in listAt(json, "target_language.goals")) {
        val goal = asJsonObjectOrNull(entry)
        if (goal != null) {
            val text = goal["goal"]
            if (text is String) {
                goals.add(text)
            }
        }
    }
    val roles = ArrayList<RoleLine>()
    for (entry in listAt(json, "identity.roles")) {
        val role = asJsonObjectOrNull(entry)
        if (role != null) {
            val text = role["role"]
            if (text is String) {
                // The kind of place is optional: empty when it is missing.
                var where = ""
                val whereText = role["where"]
                if (whereText is String) {
                    where = whereText
                }
                roles.add(RoleLine(text, where))
            }
        }
    }

    // The reminder is set, but the phone does not let the app show notifications: the screen says so.
    val notificationsOff = settings.reminder != null && !services.notifier.canNotify()
    val placeProfileOn = profile != null && dataSourceOn(profile, "location_profile")

    // The question before a language is removed, with the counts read now.
    var question: RemovalQuestion? = null
    if (removing != null) {
        question = removalQuestion(store, removing)
    }

    return SettingsState(
        developer = services.debuggable,
        ownLanguage = textAt(json, "languages.preferred_language", DEFAULT_PREFERRED_LANGUAGE),
        targetLanguage = textAt(json, "target_language.language", ""),
        goals = goals,
        roles = roles,
        reminder = settings.reminder,
        notificationsOff = notificationsOff,
        quietMode = settings.quietMode,
        placeProfileOn = placeProfileOn,
        error = error,
        internetAllowed = settings.internetAllowed,
        mobileDataAllowed = settings.mobileDataAllowed,
        modelFiles = files,
        models = modelsStateOf(services),
        languages = languageLines(store),
        removeLanguage = question,
        uiLanguage = settings.uiLanguage,
        vibration = settings.vibration,
        theme = settings.theme,
        hearItSlower = settings.hearItSlower,
        returnsTo = taskUnderSettings(services.navigator.stack),
        highlights = settings.highlights,
        version = services.appVersion,
    )
}

// The list at [path] of the profile [json]; empty when there is no profile or no list there.
private fun listAt(json: JsonObject?, path: String): List<Any?> {
    if (json == null) {
        return emptyList()
    }
    val list = asJsonListOrNull(json.valueAtPath(path))
    if (list == null) {
        return emptyList()
    }
    return list
}

// The text at [path] of the profile [json], or [default] when there is no profile or no text there.
private fun textAt(json: JsonObject?, path: String, default: String): String {
    if (json == null) {
        return default
    }
    val value = json.valueAtPath(path)
    if (value is String) {
        return value
    }
    return default
}
