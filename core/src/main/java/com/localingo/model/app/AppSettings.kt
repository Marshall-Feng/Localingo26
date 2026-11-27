package com.localingo.model.app

// AppSettings.kt
//
// What this file does: it describes the app's settings as they are saved in data/settings.json. Every field has a
// default, and a file that lacks a field (an older one) reads with its default, so a new setting never breaks a saved
// file. A key that an older version wrote and this one no longer uses is ignored when read, never written again, and
// mentioned in the repairs.
//
// How it fits: the store (AppStore.kt) reads and writes the settings; the Settings screen, the setup and the model
// choice (ModelChoices in the controller) read and change them through store.updateSettings.

import com.localingo.ai.framework.JsonException
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.getObjectOrNull
import com.localingo.ai.framework.getStringList
import com.localingo.ai.framework.getStringOrNull
import com.localingo.ai.framework.typeName
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

/** How many new phrases a check-in offers: ONE (the learner's main message, with its two versions), TWO, or ALL of them. */
enum class PhrasesPerCheckIn { ONE, TWO, ALL }

/**
 * The colors Gallito is drawn in: CLASSIC (his own) or ORANGE, an experiment that only a debug build carries and that
 * Developer options switch on.
 */
enum class GallitoColors { CLASSIC, ORANGE }

/**
 * The look of the app the learner chose in Settings (Look): one of the five themes, CLAY by default, or MATCH_PHONE,
 * which shows Clay while the phone is in light mode and Night while it is in dark mode.
 */
enum class AppTheme { CLAY, NIGHT, GALAXY, COMIC, NOTEBOOK, MATCH_PHONE }

/**
 * The app's settings:
 * - [onboarded]: the first launch is done;
 * - [writer]: the language model of every writing step, as ModelId text ("online:groq:openai/gpt-oss-120b",
 * "phone:gemma-4-e2b", "fake"), "" when none was chosen; [stepModels]: the steps whose model differs (the step's key
 * such as "understand", and the model's text). An API key is never part of the settings;
 * - [quietMode]; [reminder]: the time of the daily reminder, or null when it is off;
 * - [pausedPlaces]: place types that never send a notification; [placeOffers]: for each place type (lower case), the
 * day the app last offered practice there, so a place is offered once a day;
 * - [activeLanguage]: the key of the language the screens show (empty until the store has a language);
 * - [phrasesPerCheckIn]: how many new phrases a check-in offers (one by default);
 * - [realUseGoal]: how many real uses of phrases a week the learner aims for (3 by default). It is a weekly goal, never
 * a streak of days;
 * - [internetAllowed]: the switch "Use the internet" (off by default); [mobileDataAllowed]: a download may use mobile data
 * (off by default);
 * - [uiLanguage]: the language of the app's own words, a tag the learner chose ("en", "es", "zh-Hans"), or "" for the
 * phone's own language.
 */
data class AppSettings(
    val onboarded: Boolean = false,
    val writer: String = "",
    val quietMode: Boolean = true,
    val reminder: LocalTime? = null,
    val pausedPlaces: List<String> = listOf("home"),
    val placeOffers: Map<String, LocalDate> = emptyMap(),
    val activeLanguage: String = "",
    val phrasesPerCheckIn: PhrasesPerCheckIn = PhrasesPerCheckIn.ONE,
    val realUseGoal: Int = 3,
    val internetAllowed: Boolean = false,
    val mobileDataAllowed: Boolean = false,
    val uiLanguage: String = "",
    val vibration: Boolean = true,
    val smallModel: Boolean = true,
    val stepModels: Map<String, String> = emptyMap(),
    val bigMoments: Map<String, LocalDate> = emptyMap(),
    val gallitoColors: GallitoColors = GallitoColors.CLASSIC,
    val reactionDays: Map<String, LocalDate> = emptyMap(),
    val theme: AppTheme = AppTheme.CLAY,
    val hintsSeen: List<String> = emptyList(),
    val hearItSlower: Boolean = false,
    val bubbleLine: String = "",
    val bubbleShownOn: LocalDate? = null,
    val highlights: Boolean = true,
) {
    /** These settings as the JSON object of settings.json, with the keys in the order the file has always had. */
    fun toJson(): JsonObject {
        val offers = LinkedHashMap<String, Any?>()
        for (entry in placeOffers.entries) {
            offers[entry.key] = entry.value.toString()
        }
        val json: JsonObject = LinkedHashMap()
        json["onboarded"] = onboarded
        json["quiet_mode"] = quietMode
        var reminderText: String? = null
        if (reminder != null) {
            reminderText = reminder.toString()
        }
        json["reminder"] = reminderText
        json["paused_places"] = pausedPlaces
        json["place_offers"] = offers
        json["phrases_per_check_in"] = writtenName(phrasesPerCheckIn)
        // A Long, the type the JSON reader gives a whole number, so settings read back equal.
        json["real_use_goal"] = realUseGoal.toLong()
        json["internet_allowed"] = internetAllowed
        json["mobile_data_allowed"] = mobileDataAllowed
        json["vibration"] = vibration
        // The rest is written only when it differs from "nothing chosen", so an older settings file stays as it was.
        if (activeLanguage.isNotEmpty()) {
            json["active_language"] = activeLanguage
        }
        if (writer.isNotEmpty()) {
            json["writer"] = writer
        }
        if (stepModels.isNotEmpty()) {
            json["step_models"] = LinkedHashMap(stepModels)
        }
        // Written only when the switch is off (on is the default).
        if (!smallModel) {
            json["small_model"] = false
        }
        if (uiLanguage.isNotEmpty()) {
            json["ui_language"] = uiLanguage
        }
        if (bigMoments.isNotEmpty()) {
            val moments = LinkedHashMap<String, Any?>()
            for (entry in bigMoments.entries) {
                moments[entry.key] = entry.value.toString()
            }
            json["big_moments"] = moments
        }
        // Written only when it is not his own colors (the default).
        if (gallitoColors != GallitoColors.CLASSIC) {
            json["gallito_colors"] = writtenName(gallitoColors)
        }
        if (reactionDays.isNotEmpty()) {
            val days = LinkedHashMap<String, Any?>()
            for (entry in reactionDays.entries) {
                days[entry.key] = entry.value.toString()
            }
            json["reaction_days"] = days
        }
        // Written only when it is not Clay (the default).
        if (theme != AppTheme.CLAY) {
            json["theme"] = writtenName(theme)
        }
        // Written only once the learner met a step.
        if (hintsSeen.isNotEmpty()) {
            json["hints_seen"] = hintsSeen
        }
        // Written only when the switch is on (off is the default).
        if (hearItSlower) {
            json["hear_it_slower"] = true
        }
        // Written only once Gallito said a line on Today.
        if (bubbleLine.isNotEmpty()) {
            json["bubble_line"] = bubbleLine
        }
        if (bubbleShownOn != null) {
            json["bubble_shown_on"] = bubbleShownOn.toString()
        }
        // Written only when the switch is off (on is the default).
        if (!highlights) {
            json["highlights"] = false
        }
        return json
    }

    companion object {
        /**
         * The settings in [json]. A value that cannot be used (a step or a model this version does not know) is left out,
         * and a sentence that says so is added to [repairs] when it is given: the file is read, never refused, for a
         * mistake that costs only one choice. Throws JsonException, naming the field, for a field of the wrong kind.
         */
        fun fromJson(json: JsonObject, repairs: MutableList<String>? = null): AppSettings {
            val defaults = AppSettings()
            // Read first, as it always was: null when the field is missing, and then the default is used.
            val offersJson = json.getObjectOrNull("place_offers")
            val momentsJson = json.getObjectOrNull("big_moments")
            val reactionsJson = json.getObjectOrNull("reaction_days")

            val onboarded = readBooleanOr(json, "onboarded", defaults.onboarded)
            val writer = readWriter(json["writer"], repairs)
            val quietMode = readBooleanOr(json, "quiet_mode", defaults.quietMode)

            // A missing or null reminder means the reminder is off.
            var reminder: LocalTime? = null
            val reminderText = json.getStringOrNull("reminder")
            if (reminderText != null) {
                try {
                    reminder = LocalTime.parse(reminderText)
                } catch (problem: DateTimeParseException) {
                    throw JsonException("\"reminder\" must be a time like 20:30, found \"$reminderText\"")
                }
            }

            var pausedPlaces = defaults.pausedPlaces
            if (json["paused_places"] != null) {
                pausedPlaces = json.getStringList("paused_places")
            }

            var placeOffers: Map<String, LocalDate> = defaults.placeOffers
            if (offersJson != null) {
                placeOffers = readDays(offersJson, "place_offers")
            }

            var bigMoments: Map<String, LocalDate> = defaults.bigMoments
            if (momentsJson != null) {
                bigMoments = readDays(momentsJson, "big_moments")
            }

            var reactionDays: Map<String, LocalDate> = defaults.reactionDays
            if (reactionsJson != null) {
                reactionDays = readDays(reactionsJson, "reaction_days")
            }

            var activeLanguage = defaults.activeLanguage
            val activeText = json.getStringOrNull("active_language")
            if (activeText != null) {
                activeLanguage = activeText
            }

            // A value this version does not know (a newer one) means the default.
            var phrasesPerCheckIn = defaults.phrasesPerCheckIn
            val phrasesText = json.getStringOrNull("phrases_per_check_in")
            for (choice in PhrasesPerCheckIn.entries) {
                if (writtenName(choice) == phrasesText) {
                    phrasesPerCheckIn = choice
                    break
                }
            }

            // A goal that is missing, or is not a positive whole number, is the default.
            var realUseGoal = defaults.realUseGoal
            if (json["real_use_goal"] != null) {
                val goal = readWholeNumber(json, "real_use_goal")
                if (goal > 0) {
                    realUseGoal = goal
                }
            }

            // A file from before a switch existed reads with the switch's default.
            val internetAllowed = readBooleanOr(json, "internet_allowed", defaults.internetAllowed)
            val mobileDataAllowed = readBooleanOr(json, "mobile_data_allowed", defaults.mobileDataAllowed)
            var uiLanguage = defaults.uiLanguage
            val uiText = json.getStringOrNull("ui_language")
            if (uiText != null) {
                uiLanguage = uiText
            }
            val vibration = readBooleanOr(json, "vibration", defaults.vibration)
            val smallModel = readBooleanOr(json, "small_model", defaults.smallModel)
            val stepModels = readStepModels(json.getObjectOrNull("step_models"), repairs)

            // A value this version does not know means his own colors.
            var gallitoColors = defaults.gallitoColors
            val colorsText = json.getStringOrNull("gallito_colors")
            for (choice in GallitoColors.entries) {
                if (writtenName(choice) == colorsText) {
                    gallitoColors = choice
                    break
                }
            }

            // A theme this version does not know means Clay.
            var theme = defaults.theme
            val themeText = json.getStringOrNull("theme")
            for (choice in AppTheme.entries) {
                if (writtenName(choice) == themeText) {
                    theme = choice
                    break
                }
            }

            // The steps the learner has met (missing in an older file: none).
            var hintsSeen = defaults.hintsSeen
            if (json["hints_seen"] != null) {
                hintsSeen = json.getStringList("hints_seen")
            }

            // The switch "Hear it slower" (missing in an older file: off).
            val hearItSlower = readBooleanOr(json, "hear_it_slower", defaults.hearItSlower)
            // The switch "Highlight key words" (missing in an older file: on).
            val highlights = readBooleanOr(json, "highlights", defaults.highlights)

            // Gallito's last line on Today and its day (missing in an older file: none). A day that cannot be read only
            // costs "Good to see you!" once, so it is dropped and said in the repairs, never refused.
            var bubbleLine = defaults.bubbleLine
            val lineText = json.getStringOrNull("bubble_line")
            if (lineText != null) {
                bubbleLine = lineText
            }
            var bubbleShownOn = defaults.bubbleShownOn
            val shownText = json.getStringOrNull("bubble_shown_on")
            if (shownText != null) {
                try {
                    bubbleShownOn = LocalDate.parse(shownText)
                } catch (problem: DateTimeParseException) {
                    if (repairs != null) {
                        repairs.add("settings: \"bubble_shown_on\" is not a date like 2026-11-24 and was dropped")
                    }
                }
            }

            val settings = AppSettings(onboarded, writer, quietMode, reminder, pausedPlaces, placeOffers, activeLanguage,
                phrasesPerCheckIn, realUseGoal, internetAllowed, mobileDataAllowed, uiLanguage, vibration, smallModel,
                stepModels, bigMoments, gallitoColors, reactionDays, theme, hintsSeen, hearItSlower, bubbleLine,
                bubbleShownOn, highlights)

            // A retired setting that still holds a value is said in the repairs.
            if (repairs != null) {
                for (key in RETIRED_SETTINGS) {
                    if (isRetiredValue(json[key])) {
                        repairs.add("settings: the setting \"$key\" is no longer used and was dropped")
                    }
                }
            }
            return settings
        }
    }
}

/**
 * The settings keys that older versions wrote and this one ignores: the page Personalize (the app color, the colors of
 * the parts, the pictures behind the tabs), the layouts the developer could choose, the unlock of Personalize, and the
 * first version's choice of model (a preset, the address of a model on a computer, the model file, which profile was
 * sent). They are never written again.
 */
val RETIRED_SETTINGS: List<String> =
    listOf("theme_seed", "part_colors", "backgrounds", "layouts", "personalize_unlocked", "model", "profile_sent",
        "model_source")

// True for a value worth a repair line: anything but a missing key, an empty list or object, or an empty text (the older
// files always wrote an empty "layouts").
private fun isRetiredValue(value: Any?): Boolean {
    if (value == null) {
        return false
    }
    if (value is Map<*, *>) {
        return value.isNotEmpty()
    }
    if (value is List<*>) {
        return value.isNotEmpty()
    }
    if (value is String) {
        return value.isNotEmpty()
    }
    return true
}

// A field of the file that keeps a day for each name ([daysJson], the field [field]): place_offers (each place type and
// the day it was last offered), big_moments (each big moment and the day Gallito celebrated it) and reaction_days (each
// of Gallito's rare reactions and the day it last came).
// Throws JsonException, naming the field and the name, for a value that is not a date.
private fun readDays(daysJson: JsonObject, field: String): Map<String, LocalDate> {
    val days = LinkedHashMap<String, LocalDate>()
    for (entry in daysJson.entries) {
        val name = entry.key
        val day = entry.value
        try {
            if (day !is String) {
                throw JsonException("\"$field.$name\" must be a date, found ${typeName(day)}")
            }
            days[name] = LocalDate.parse(day)
        } catch (problem: DateTimeParseException) {
            throw JsonException("\"$field.$name\" must be a date like 2026-10-14, found \"$day\"")
        }
    }
    return days
}

// The model of every writing step as the file keeps it ([found]): a model's text such as "phone:gemma-4-e2b". Anything
// that is not one is dropped (the writer is then chosen again) and said in [repairs].
private fun readWriter(found: Any?, repairs: MutableList<String>?): String {
    if (found !is String) {
        return ""
    }
    if (found.isEmpty() || ModelId.parse(found) != null) {
        return found
    }
    if (repairs != null) {
        repairs.add("settings: the writer \"$found\" is not a model this version knows and was dropped")
    }
    return ""
}

// The models of single steps in the file ([found]): a step this version does not know, and a model that is not a
// model's text, are dropped and said in [repairs]. A file of the first version holds preset names such as "DEMO" under
// the step ids "llm1" to "llm5": all of them are dropped here. The result is in the order of the steps, so a file is the
// same however it was written.
private fun readStepModels(found: JsonObject?, repairs: MutableList<String>?): Map<String, String> {
    val known = LinkedHashMap<String, String>()
    if (found != null) {
        for (entry in found.entries) {
            val step = entry.key
            val value = entry.value
            if (StepId.fromKey(step) == null) {
                if (repairs != null) {
                    repairs.add("settings: the step \"$step\" is not known and its model was dropped")
                }
            } else if (value !is String || ModelId.parse(value) == null) {
                if (repairs != null) {
                    repairs.add("settings: the model \"$value\" of the step \"$step\" is not known and was dropped")
                }
            } else {
                known[step] = value
            }
        }
    }
    val ordered = LinkedHashMap<String, String>()
    for (step in StepId.entries) {
        val model = known[step.key]
        if (model != null) {
            ordered[step.key] = model
        }
    }
    return ordered
}
