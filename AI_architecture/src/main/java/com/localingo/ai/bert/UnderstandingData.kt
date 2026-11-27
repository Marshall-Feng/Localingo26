package com.localingo.ai.bert

// UnderstandingData.kt
//
// What this file does: it reads the two data files of the understanding step from one folder:
// - labels.json: short English descriptions of every situation, every kind of problem and every unsafe topic, and the
// numbers ("thresholds") that decide when the small model answers and when it hands over;
// - templates.json: the sentences the learner reads, in each language that has them (English, Spanish, Chinese), and
// the names by which a learner's language is recognized.
// Both files are reviewed, like a prompt: no text or number may change without approval. labels.json may
// hold more sections than this code reads; they are ignored.
//
// How it fits: ModelRegistry calls UnderstandingData.load when it opens the small model; understandByLabels
// (UnderstandByLabels.kt) reads the labels, the thresholds and the sentences.

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.JsonException
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.getObject
import java.io.File

/**
 * The numbers that decide when the small model answers and when it hands over (labels.json, "thresholds"). Cosines of
 * the small model's vectors sit high, about 0.7 to 0.9:
 * - [situation]: the least score of the best situation; [situationMargin]: how far ahead of the second it must be;
 * - [issue]: the least score of the best kind of problem; [issueSecondMargin]: how close the second kind may be to be
 *   named too;
 * - [safety]: the score at which an unsafe topic is flagged.
 */
data class Thresholds(
    val situation: Double,
    val situationMargin: Double,
    val issue: Double,
    val issueSecondMargin: Double,
    val safety: Double,
)

/**
 * labels.json: the [thresholds], and the English descriptions of the built-in [situations], the kinds of problem
 * ([issues]) and the unsafe topics ([safety]), each a map from a label's key to its descriptions.
 */
class UnderstandingLabels(
    val thresholds: Thresholds,
    val situations: Map<String, List<String>>,
    val issues: Map<String, List<String>>,
    val safety: Map<String, List<String>>,
) {
    companion object {
        /** The labels in [json]. Throws JsonException, naming the key, for a part that is missing or wrong. */
        fun fromJson(json: JsonObject): UnderstandingLabels {
            val numbers = json.getObject("thresholds")
            val thresholds = Thresholds(
                situation = threshold(numbers, "situation"),
                situationMargin = threshold(numbers, "situation_margin"),
                issue = threshold(numbers, "issue"),
                issueSecondMargin = threshold(numbers, "issue_second_margin"),
                safety = threshold(numbers, "safety"),
            )
            val situations = labelGroup(json, "situations")
            val issues = labelGroup(json, "issues")
            val safety = labelGroup(json, "safety")
            return UnderstandingLabels(thresholds, situations, issues, safety)
        }

        // The number [key] of the thresholds. Throws JsonException when it is not a number.
        private fun threshold(numbers: JsonObject, key: String): Double {
            val value = numbers[key]
            if (value !is Number) {
                throw JsonException("\"thresholds.$key\" must be a number")
            }
            return value.toDouble()
        }

        // The group [key] of labels.json: each label's key and its list of descriptions, in the file's order. Throws
        // JsonException when an entry is not a list of texts.
        private fun labelGroup(json: JsonObject, key: String): Map<String, List<String>> {
            val group = LinkedHashMap<String, List<String>>()
            for (entry in json.getObject(key).entries) {
                val name = entry.key
                val list = entry.value
                if (list !is List<*>) {
                    throw JsonException("\"$key.$name\" must be a list of texts")
                }
                val descriptions = ArrayList<String>()
                for (item in list) {
                    if (item !is String) {
                        throw JsonException("\"$key.$name\" must be a list of texts")
                    }
                    descriptions.add(item)
                }
                group[name] = descriptions
            }
            return group
        }
    }
}

/**
 * The sentences of one language (templates.json, "texts"): the sentence of each built-in [situation] and its short
 * form ([situationShort]), the sentence of each kind of problem ([issue]), and the other [texts], which have
 * {placeholders} that fill() replaces.
 */
class TemplateSet(
    val situation: Map<String, String>,
    val situationShort: Map<String, String>,
    val issue: Map<String, String>,
    val texts: Map<String, String>,
) {
    /**
     * The text [key] with each {name} replaced by its value. [values] are pairs written as `"name" to value` (Kotlin's
     * "to" makes a Pair), for example fill("place", "place" to "gym"). Throws IllegalStateException, naming the key,
     * when the text is missing.
     */
    fun fill(key: String, vararg values: Pair<String, String>): String {
        val text = texts[key]
        if (text == null) {
            throw IllegalStateException("understanding/templates.json has no text \"$key\"")
        }
        var filled: String = text
        for (pair in values) {
            filled = filled.replace("{${pair.first}}", pair.second)
        }
        return filled
    }
}

/**
 * templates.json: the names by which each language is recognized ([languages], by language code) and the sentences of
 * each language that has them ([sets], by language code).
 */
class UnderstandingTemplates(
    private val languages: Map<String, List<String>>,
    private val sets: Map<String, TemplateSet>,
) {
    /**
     * The language code ("en", "es", "zh") of a learner's own language such as "Spanish", or null when there are no
     * templates for it. A listed name counts alone, or as a whole word inside a longer name: a profile may say
     * "Mandarin Chinese (Simplified)" or "Spanish (Mexico)". The first language with a matching name decides.
     */
    fun codeOf(languageName: String): String? {
        val name = languageName.trim().lowercase()
        for (entry in languages.entries) {
            for (alias in entry.value) {
                if (namesLanguage(name, alias)) {
                    // The first matching language decides, even when it has no sentences.
                    if (sets.containsKey(entry.key)) {
                        return entry.key
                    }
                    return null
                }
            }
        }
        return null
    }

    // True when [name] is [alias], or holds it as a whole word. The pattern's "lookarounds" (?<!\p{L}) and (?!\p{L})
    // refuse a letter right before or after the alias, so "english" is not found inside "englishes".
    private fun namesLanguage(name: String, alias: String): Boolean {
        if (name == alias) {
            return true
        }
        val pattern = Regex("(?<!\\p{L})" + Regex.escape(alias) + "(?!\\p{L})")
        return pattern.containsMatchIn(name)
    }

    /** The sentences of the language [code]. Throws NoSuchElementException for a code without sentences. */
    fun set(code: String): TemplateSet {
        return sets.getValue(code)
    }

    companion object {
        /** The templates in [json]. Throws JsonException, naming the key, for a part that is missing or wrong. */
        fun fromJson(json: JsonObject): UnderstandingTemplates {
            // The names of each language, in lower case.
            val languages = LinkedHashMap<String, List<String>>()
            for (entry in json.getObject("languages").entries) {
                val list = entry.value
                if (list !is List<*>) {
                    throw JsonException("\"languages.${entry.key}\" must be a list of names")
                }
                val names = ArrayList<String>()
                for (item in list) {
                    names.add((item as String).lowercase())
                }
                languages[entry.key] = names
            }
            // The sentences of each language.
            val sets = LinkedHashMap<String, TemplateSet>()
            for (entry in json.getObject("texts").entries) {
                val code = entry.key
                val language = asJsonObjectOrNull(entry.value)
                if (language == null) {
                    throw JsonException("\"texts.$code\" must be an object")
                }
                val situation = textMap(language, code, "situation")
                val situationShort = textMap(language, code, "situation_short")
                val issue = textMap(language, code, "issue")
                // The other texts: every key of the language whose value is a text.
                val texts = LinkedHashMap<String, String>()
                for (item in language.entries) {
                    val value = item.value
                    if (value is String) {
                        texts[item.key] = value
                    }
                }
                sets[code] = TemplateSet(situation, situationShort, issue, texts)
            }
            return UnderstandingTemplates(languages, sets)
        }

        // The map [key] of one language [code]: each key and its text. Throws JsonException when a value is not a text.
        private fun textMap(language: JsonObject, code: String, key: String): Map<String, String> {
            val result = LinkedHashMap<String, String>()
            for (entry in language.getObject(key).entries) {
                val value = entry.value
                if (value !is String) {
                    throw JsonException("\"texts.$code.$key.${entry.key}\" must be a text")
                }
                result[entry.key] = value
            }
            return result
        }
    }
}

/** The two data files of the understanding step: the [labels] and the [templates]. */
class UnderstandingData(val labels: UnderstandingLabels, val templates: UnderstandingTemplates) {
    companion object {
        /**
         * Reads labels.json and templates.json from the folder [folder]. Throws IllegalArgumentException, naming the
         * file, for a file that is missing or cannot be used.
         */
        fun load(folder: File): UnderstandingData {
            try {
                val labels = UnderstandingLabels.fromJson(readJsonFile(folder, "labels.json"))
                val templates = UnderstandingTemplates.fromJson(readJsonFile(folder, "templates.json"))
                return UnderstandingData(labels, templates)
            } catch (problem: JsonException) {
                throw IllegalArgumentException("understanding data in ${folder.path} is not usable: ${problem.message}")
            }
        }

        // The JSON object in the file [name] of [folder]. Throws IllegalArgumentException, naming the file, when it is
        // missing or is not valid JSON.
        private fun readJsonFile(folder: File, name: String): JsonObject {
            val file = File(folder, name)
            if (!file.isFile) {
                throw IllegalArgumentException("there is no file ${file.path} (the understanding step needs it)")
            }
            try {
                return Json.parseObject(file.readText(Charsets.UTF_8))
            } catch (problem: JsonException) {
                throw IllegalArgumentException("${file.path} is not usable: ${problem.message}")
            }
        }
    }
}
