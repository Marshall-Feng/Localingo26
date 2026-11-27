package com.localingo.ai.testkit

// LanguagePairs.kt
//
// What this file does: it holds the six language pairs of this version, each as a fictional learner: the language they speak (the source), the language they learn (the
// target), written as the profile sends them with no dialect, a realistic check-in sentence in the source language (from the storyboards where one fits) and
// a recurring place for a phrase set.
//
// How it fits: LanguagePairsCheck (the model check on Gemma 4 E2B) and LanguageDataTest (the data checks) run every
// pair. The learners are minimal profiles built here, not files: only what the steps read.

import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.Profile

/**
 * One pair: its [key] ("en-es"), the source and target codes ("en", "es", "zh") and the learner's [profile]. [words] is
 * the check-in sentence, [answer] the reply to a follow-up question and [place] the recurring place of the phrase set.
 */
class LanguagePair(
    val key: String,
    val source: String,
    val target: String,
    val profile: Profile,
    val words: String,
    val answer: String,
    val place: JsonObject,
)

/** The six pairs, in the order the team listed them. */
object LanguagePairs {

    /** The names of the three languages, as the profile sends them in this version (no dialect). */
    private val NAMES: Map<String, String> = mapOf("en" to "English", "es" to "Spanish", "zh" to "Chinese")

    /** Every pair. */
    fun all(): List<LanguagePair> {
        val pairs = ArrayList<LanguagePair>()
        // Storyboard 1: Sam's Sunday call with his partner's parents.
        pairs.add(LanguagePair("en-es", "en", "es",
            learner("en", "es", "A2", place("home", "video calls with family")),
            "On Sunday's video call with my partner's parents I sounded too sure of myself. I wanted to say politely " +
                "that I'm not sure yet whether we can visit them in December.",
            "On a video call from home, with my partner's parents.",
            place("home", "video calls with family")))
        // Storyboard 2: Maya at the gym.
        pairs.add(LanguagePair("en-zh", "en", "zh",
            learner("en", "zh", "A1", place("gym", "rowing and weights")),
            "At the gym I wanted to ask the guy on the rowing machine how many minutes he has left, but I didn't " +
                "know how to say it.",
            "At the gym, with another student.",
            place("gym", "rowing and weights")))
        // Storyboard 3: Dara at the hotel's front desk (here a Spanish speaker learning English).
        pairs.add(LanguagePair("es-en", "es", "en",
            learner("es", "en", "A2", place("work", "the hotel front desk")),
            "Un huésped me pidió reservar un taxi más temprano para mañana. Quería decirle \"sí, ¿a qué hora y a " +
                "dónde quiere ir?\", pero le dije por error que todos los conductores estaban reservados esta noche.",
            "En el mostrador del hotel, con un huésped.",
            place("work", "the hotel front desk")))
        // A Spanish speaker learning Mandarin, at a tea shop.
        pairs.add(LanguagePair("es-zh", "es", "zh",
            learner("es", "zh", "A1", place("cafe", "bubble tea after class")),
            "En la tienda de té quería pedir un té con menos azúcar y sin hielo, pero no sabía cómo decirlo.",
            "En la tienda de té, con la dependienta.",
            place("cafe", "bubble tea after class")))
        //
        pairs.add(LanguagePair("zh-en", "zh", "en",
            learner("zh", "en", "A2", place("work", "the hotel front desk")),
            "我想告诉客人，如果他今晚确认，司机明天可以早点来，但是我说不出来。",
            "在酒店前台，跟一位客人。",
            place("work", "the hotel front desk")))
        // Mei at the library (a Chinese speaker learning Spain's Spanish).
        pairs.add(LanguagePair("zh-es", "zh", "es",
            learner("zh", "es", "B1", place("library", "studying and borrowing books")),
            "我想在图书馆续借一本书，但是不知道怎么说。",
            "在大学图书馆的服务台。",
            place("library", "studying and borrowing books")))
        return pairs
    }

    // A minimal learner who speaks [source] and learns [target] at [level], with one recurring [place]. There is no
    // dialect: the team turned the dialect feature off in this version.
    private fun learner(source: String, target: String, level: String, place: JsonObject): Profile {
        val languages: JsonObject = LinkedHashMap()
        languages["preferred_language"] = NAMES.getValue(source)
        val levels: JsonObject = LinkedHashMap()
        levels["overall"] = level
        levels["speaking"] = level
        val targetLanguage: JsonObject = LinkedHashMap()
        targetLanguage["language"] = NAMES.getValue(target)
        targetLanguage["level"] = levels
        val places = ArrayList<Any?>()
        places.add(place)
        val dailyLife: JsonObject = LinkedHashMap()
        dailyLife["recurring_places"] = places
        val history: JsonObject = LinkedHashMap()
        history["sessions"] = ArrayList<Any?>()
        val root: JsonObject = LinkedHashMap()
        root["languages"] = languages
        root["target_language"] = targetLanguage
        root["daily_life"] = dailyLife
        root["history"] = history
        return Profile(root)
    }

    // A recurring place of [type] where the learner does [activity].
    private fun place(type: String, activity: String): JsonObject {
        val activities = ArrayList<Any?>()
        activities.add(activity)
        val json: JsonObject = LinkedHashMap()
        json["type"] = type
        json["activities"] = activities
        return json
    }
}
