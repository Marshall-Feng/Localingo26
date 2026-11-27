package com.localingo.model.app

// AppStore.kt
//
// What this file does: it keeps the app's saved data: a few JSON files in one folder (on the phone, files/data/):
//
// profile.json the shared part of the learner's profile: who they are, places, preferences (no language)
// languages/<key>.json one file for each language the learner learns: its target_language, its history of sessions
// and real uses, and whether the dialect was asked (see languageKey for the key)
// settings.json the app's settings (AppSettings), with the active language
// checkins/<id>.json one check-in each (CheckInRecord), with its language
// phrases.json every phrase (PhraseItem), each with its language
// days.json the days the learner said "Nothing today"
// ratings.json the optional ratings (1 to 4) of conversations and phrase sets (RatingRecord)
//
// resume.json, the file an earlier build wrote to bring unsaved progress back after a restart, is deleted when the store
// is made: unsaved progress never carries over from one run of the app to the next.
//
// Memory is the truth. The store reads every file once, when it is made, and from then on answers from memory. Each
// change updates memory first and then writes the changed file through the `write` function it was given: on the phone,
// the single "io" thread, so the main thread never waits for the disk and the files are written in the order of the
// changes. A file is written safely (AtomicFiles.kt), so a crash leaves the old file or the new one, never an empty one;
// a leftover.tmp file is ignored when the store is made. A file that cannot be read is reported by name, never deleted.
//
// The AI module sees one profile with one target_language: `profile` is the view of the active language (put together
// by LanguageProfile.kt from the shared part and the language's part), and every profile change goes through such a
// view and is cut back into the two kinds of part.
//
// A folder written by the first version of the app (profile.json holding target_language, records with no language)
// is moved to the new layout when the store is made: the language's file is written first and profile.json last, so a
// crash in between is moved again, with the same result.
//
// How it fits: the app makes one store at start (App.kt) and gives it to every presenter through the app services. The
// store is used from the main thread only. It stores no audio, no coordinates and no API key: it saves exactly the
// objects it is given, which hold none. Listeners are told after every change.

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.JsonException
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.SessionRemoval
import com.localingo.ai.framework.deepCopyObject
import com.localingo.ai.framework.getObjectList
import com.localingo.ai.framework.getStringList
import com.localingo.ai.framework.valueAtPath
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TreeSet

/**
 * A file of the store cannot be used: it cannot be read, is not valid JSON, or holds something the app cannot accept.
 * [file] is the file and [problem] says what is wrong, in a sentence; the message has both. A screen shows the name of
 * the file in plain words and offers to move it aside (the app never deletes it by itself).
 */
class StoreException(val file: File, val problem: String, cause: Throwable? = null) :
    Exception("cannot use ${file.path}: $problem", cause)

/** Called after every change of the store, with nothing: the listener asks the store for what it shows. */
typealias StoreListener = () -> Unit

// The names of the store's files and folders.
private const val PROFILE_FILE: String = "profile.json"
private const val LANGUAGES_FOLDER: String = "languages"
private const val SETTINGS_FILE: String = "settings.json"
private const val CHECK_INS_FOLDER: String = "checkins"
private const val PHRASES_FILE: String = "phrases.json"
private const val DAYS_FILE: String = "days.json"
private const val RATINGS_FILE: String = "ratings.json"

// The resume file of an earlier build, deleted when it is found (see the top of this file).
private const val OLD_RESUME_FILE: String = "resume.json"

// How the id of a check-in is written: 2026-10-14_203000.
private val CHECK_IN_ID_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss", Locale.ROOT)

/**
 * A language the learner learns: its [key] (the name of its file), its [name], and two values kept from before this
 * version, which has no dialects: the dialect text in the profile ([variety], empty for none;
 * the export lists it) and whether the old dialect question was asked ([dialectAsked]). Nothing chooses a dialect now.
 */
data class LearnedLanguage(val key: String, val name: String, val variety: String, val dialectAsked: Boolean)

// A change to a profile, kept so that a profile update that was running meanwhile can be given it again (see
// beginMerge). [edit] is applied to the view of the language it was made on ([key]); [forOthers] is applied to the
// view of another language, and is null when the change cannot be one of theirs (it changed only the language's own
// part, or nothing).
private class LoggedEdit(val key: String, val edit: ProfileEdit, val forOthers: ProfileEdit?)

/**
 * The saved data of the app, in the folder [root] (a folder that does not exist yet is an empty store; the first write
 * makes it). [write] runs the job it is given, which writes one file: on the phone it puts the job on the io thread.
 * Making a store throws StoreException when a file in [root] cannot be used.
 */
class AppStore(private val root: File, private val write: (() -> Unit) -> Unit) {

    /** The app's settings. A store with no settings file has the defaults. */
    var settings: AppSettings = AppSettings()
        private set

    /** What was left out when the settings file was read, one sentence each; empty for a clean file. */
    var settingsRepairs: List<String> = emptyList()
        private set

    // The shared part of the profile (profile.json), null until the first launch has made a profile.
    private var sharedPart: JsonObject? = null

    // The content of each languages/<key>.json, in the order the languages are listed (the files by name, then new ones).
    private val languageFiles: LinkedHashMap<String, JsonObject> = LinkedHashMap()

    // The views made from the parts, by language key; emptied by every change of a part. A caller never changes a view.
    private val viewCache: HashMap<String, Profile> = HashMap()

    private val checkInById: LinkedHashMap<String, CheckInRecord> = LinkedHashMap()
    private val phraseList: ArrayList<PhraseItem> = ArrayList()
    private val nothingDaySet: TreeSet<LocalDate> = TreeSet()
    private val ratingList: ArrayList<RatingRecord> = ArrayList()
    private val listeners: ArrayList<StoreListener> = ArrayList()

    // The changes made to the profile since it was last replaced as a whole (see beginMerge). Every change has a number;
    // the list starts at the number logStart. endedAt gives, for a language that was removed, the first number a profile
    // update of it may have begun at.
    private val editLog: ArrayList<LoggedEdit> = ArrayList()
    private var logStart: Int = 0
    private val endedAt: HashMap<String, Int> = HashMap()

    // Reading every file, once, when the store is made.
    init {
        if (root.exists() && !root.isDirectory) {
            throw StoreException(root, "it is not a folder")
        }
        // A resume file left by an earlier build is deleted, through `write` like every file change. It is never read.
        val oldResume = File(root, OLD_RESUME_FILE)
        if (oldResume.isFile) {
            write({ oldResume.delete() })
        }
        val profileFile = File(root, PROFILE_FILE)
        val profileJson = readJsonFile(profileFile)
        val repairs = ArrayList<String>()
        val settingsJson = readJsonFile(File(root, SETTINGS_FILE))
        if (settingsJson != null) {
            settings = parseOrStop(File(root, SETTINGS_FILE), { AppSettings.fromJson(settingsJson, repairs) })
        }
        settingsRepairs = repairs

        readLanguageFiles()

        // The first version of the app wrote the whole profile in profile.json: cut it into the two kinds of part.
        var migrating = false
        if (profileJson != null && profileJson.containsKey("target_language")) {
            val parts: ProfileParts
            try {
                parts = splitView(Profile(profileJson))
            } catch (problem: IllegalArgumentException) {
                throw StoreException(profileFile, messageOf(problem), problem)
            }
            val key = languageKey(languageNameOf(parts.language))
            sharedPart = parts.shared
            // The flag of the old dialect question is written as before (false), so a file reads the same in every
            // version; nothing reads it now.
            val file = LinkedHashMap(parts.language)
            file["dialect_asked"] = false
            languageFiles[key] = file
            if (settings.activeLanguage.isEmpty()) {
                settings = settings.copy(activeLanguage = key)
            }
            migrating = true
            saveLanguage(key)
            saveSettings()
        } else {
            sharedPart = profileJson
        }
        val languagesFolder = File(root, LANGUAGES_FOLDER)
        if (sharedPart == null && languageFiles.isNotEmpty()) {
            throw StoreException(languagesFolder, "there are languages but no profile.json")
        }
        if (sharedPart != null && languageFiles.isEmpty()) {
            throw StoreException(profileFile,
                "there is no language: a profile needs \"target_language.language\" (in this file, or in a file of " +
                    "the folder $LANGUAGES_FOLDER)")
        }
        // Every language must make a profile the AI module accepts, so a bad file is found now and named.
        val shared = sharedPart
        if (shared != null) {
            for (entry in languageFiles.entries) {
                try {
                    composeView(shared, entry.value)
                } catch (problem: IllegalArgumentException) {
                    throw StoreException(File(languagesFolder, "${entry.key}.json"), messageOf(problem), problem)
                }
            }
        }

        readCheckIns()
        readPhrases()
        val daysFile = File(root, DAYS_FILE)
        val daysJson = readJsonFile(daysFile)
        if (daysJson != null) {
            parseOrStop(daysFile, {
                for (text in daysJson.getStringList("nothing_days")) {
                    nothingDaySet.add(parseDate("nothing_days", text))
                }
            })
        }
        readRatings()
        // Last, so that a crash before this point finds the old profile.json again and moves it again.
        if (migrating) {
            saveShared()
        }
    }

    // Reads every languages/<key>.json. A file is named after the language it holds, so a copied or renamed file is
    // found out.
    private fun readLanguageFiles() {
        val languagesFolder = File(root, LANGUAGES_FOLDER)
        for (file in jsonFilesIn(languagesFolder)) {
            val content = readJsonFile(file) as JsonObject
            val name = content.valueAtPath("target_language.language")
            if (name !is String || name.isBlank()) {
                throw StoreException(file, "it has no \"target_language.language\" (a non-empty string)")
            }
            val key = languageKey(name)
            if (file.name != "$key.json") {
                throw StoreException(file, "it holds \"$name\", so it must be named $key.json")
            }
            languageFiles[key] = content
        }
    }

    // Reads every checkins/<id>.json. A check-in file is named after the id it holds, so a copied or renamed file is
    // found out. A record of the first version has no language: it gets the learner's first language and is saved again.
    private fun readCheckIns() {
        for (file in jsonFilesIn(File(root, CHECK_INS_FOLDER))) {
            val json = readJsonFile(file) as JsonObject
            val record = parseOrStop(file, { CheckInRecord.fromJson(json) })
            if (file.name != "${record.id}.json") {
                throw StoreException(file, "it holds the check-in \"${record.id}\", so it must be named ${record.id}.json")
            }
            val own = withActiveLanguage(record)
            checkInById[own.id] = own
            if (own != record) {
                save(file, own.toJson())
            }
        }
    }

    // Reads phrases.json. Two phrases with one id make the file unusable; a phrase with no language gets one and the
    // file is saved again.
    private fun readPhrases() {
        val phraseFile = File(root, PHRASES_FILE)
        val json = readJsonFile(phraseFile)
        if (json == null) {
            return
        }
        val loaded = parseOrStop(phraseFile, { json.getObjectList("phrases", { item -> PhraseItem.fromJson(item) }) })
        // Count the ids in the order they first appear; the first id that appears twice is named.
        val counts = LinkedHashMap<String, Int>()
        for (phrase in loaded) {
            counts[phrase.id] = countOf(counts, phrase.id) + 1
        }
        for (entry in counts.entries) {
            if (entry.value > 1) {
                throw StoreException(phraseFile, "two phrases have the id \"${entry.key}\"")
            }
        }
        val own = ArrayList<PhraseItem>()
        for (phrase in loaded) {
            own.add(withActiveLanguage(phrase))
        }
        phraseList.addAll(own)
        if (own != loaded) {
            savePhrases()
        }
    }

    // Reads ratings.json. A thing has one rating: two with the same kind and source make the file unusable, named like
    // two phrases with one id.
    private fun readRatings() {
        val ratingFile = File(root, RATINGS_FILE)
        val json = readJsonFile(ratingFile)
        if (json == null) {
            return
        }
        val loaded = parseOrStop(ratingFile, { json.getObjectList("ratings", { item -> RatingRecord.fromJson(item) }) })
        // Count each (kind, source) in the order it first appears; the first one that appears twice is named.
        val counts = LinkedHashMap<String, Int>()
        val firstOfKey = LinkedHashMap<String, RatingRecord>()
        for (rating in loaded) {
            val key = rating.kind.name + "\n" + rating.sourceId
            counts[key] = countOf(counts, key) + 1
            if (!firstOfKey.containsKey(key)) {
                firstOfKey[key] = rating
            }
        }
        for (entry in counts.entries) {
            if (entry.value > 1) {
                val rating = firstOfKey.getValue(entry.key)
                throw StoreException(ratingFile,
                    "two ratings are for the same ${rating.kind.name.lowercase()} \"${rating.sourceId}\"")
            }
        }
        val own = ArrayList<RatingRecord>()
        for (rating in loaded) {
            own.add(withActiveLanguage(rating))
        }
        ratingList.addAll(own)
        if (own != loaded) {
            saveRatings()
        }
    }

    // How many times [key] was counted in [counts] so far (0 when not yet).
    private fun countOf(counts: Map<String, Int>, key: String): Int {
        val count = counts[key]
        if (count == null) {
            return 0
        }
        return count
    }

    // The .json files of [folder], sorted by name (none when the folder is not there). A leftover ".tmp" file does not
    // end with ".json", so it is ignored.
    private fun jsonFilesIn(folder: File): List<File> {
        val result = ArrayList<File>()
        val files = folder.listFiles()
        if (files == null) {
            return result
        }
        for (file in files) {
            if (file.name.endsWith(".json")) {
                result.add(file)
            }
        }
        result.sortBy { file -> file.name }
        return result
    }

    // ----- The profile and its languages -----

    /**
     * The learner's profile as the AI module sees it: the view of the active language (a normal Profile with one
     * target_language and that language's history), or null until the first launch has made one. Never change it;
     * every change goes through edit().
     */
    val profile: Profile?
        get() {
            val key = activeLanguage
            if (key == null) {
                return null
            }
            return profileFor(key)
        }

    /** The view of the language whose key is [key], or null when the learner does not learn it (or there is no profile). */
    fun profileFor(key: String): Profile? {
        val shared = sharedPart
        if (shared == null) {
            return null
        }
        val language = languageFiles[key]
        if (language == null) {
            return null
        }
        val cached = viewCache[key]
        if (cached != null) {
            return cached
        }
        val view = composeView(shared, language)
        viewCache[key] = view
        return view
    }

    /** A copy of the shared part of the profile as it is saved (profile.json), or null before the first launch. */
    fun sharedPartCopy(): JsonObject? {
        val shared = sharedPart
        if (shared == null) {
            return null
        }
        return deepCopyObject(shared)
    }

    /** A copy of the file of the language [key] as it is saved, or null when the learner does not learn it. */
    fun languageFileCopy(key: String): JsonObject? {
        val file = languageFiles[key]
        if (file == null) {
            return null
        }
        return deepCopyObject(file)
    }

    /**
     * The languages the learner learns, with their dialects, in alphabetical order of their names (the same after a
     * restart; the sort keeps languages with the same name in their order). Empty until the first launch.
     */
    val learnedLanguages: List<LearnedLanguage>
        get() {
            val result = ArrayList<LearnedLanguage>()
            for (entry in languageFiles.entries) {
                val file = entry.value
                val name = file.valueAtPath("target_language.language") as String
                var variety = ""
                val varietyValue = file.valueAtPath("target_language.variety")
                if (varietyValue is String) {
                    variety = varietyValue
                }
                result.add(LearnedLanguage(entry.key, name, variety, file["dialect_asked"] == true))
            }
            result.sortBy { language -> language.name.lowercase() }
            return result
        }

    /**
     * The key of the language the screens show: the one in the settings, or the first of the languages (in
     * alphabetical order of their keys) when there is none or it is gone. Null without a profile.
     */
    val activeLanguage: String?
        get() {
            if (languageFiles.containsKey(settings.activeLanguage)) {
                return settings.activeLanguage
            }
            var first: String? = null
            for (key in languageFiles.keys) {
                if (first == null || key < first) {
                    first = key
                }
            }
            return first
        }

    /** Makes the language [key] the active one. Nothing else changes. Throws IllegalArgumentException for an unknown key. */
    fun setActiveLanguage(key: String) {
        if (!languageFiles.containsKey(key)) {
            throw IllegalArgumentException("the learner does not learn \"$key\"")
        }
        if (settings.activeLanguage == key) {
            return
        }
        updateSettings({ current -> current.copy(activeLanguage = key) })
    }

    // [record] with its language filled in when it has none: the learner's active language (the only one, for a record
    // of the first version), with that language's dialect text.
    private fun withActiveLanguage(record: CheckInRecord): CheckInRecord {
        if (record.language.isNotEmpty()) {
            return record
        }
        val key = activeLanguage
        if (key == null) {
            return record
        }
        var variety = record.variety
        if (variety.isEmpty()) {
            variety = varietyTextOf(key)
        }
        return record.copy(language = key, variety = variety)
    }

    // [phrase] with its language filled in when it has none (see the version for a check-in).
    private fun withActiveLanguage(phrase: PhraseItem): PhraseItem {
        if (phrase.language.isNotEmpty()) {
            return phrase
        }
        val key = activeLanguage
        if (key == null) {
            return phrase
        }
        var variety = phrase.variety
        if (variety.isEmpty()) {
            variety = varietyTextOf(key)
        }
        return phrase.copy(language = key, variety = variety)
    }

    // [rating] with its language filled in when it has none.
    private fun withActiveLanguage(rating: RatingRecord): RatingRecord {
        if (rating.language.isNotEmpty()) {
            return rating
        }
        val key = activeLanguage
        if (key == null) {
            return rating
        }
        return rating.copy(language = key)
    }

    // The dialect text in the profile of the language [key] ("" for none, or for a language that is not there).
    private fun varietyTextOf(key: String): String {
        val file = languageFiles[key]
        if (file == null) {
            return ""
        }
        val variety = file.valueAtPath("target_language.variety")
        if (variety is String) {
            return variety
        }
        return ""
    }

    // ----- Reading what is saved -----

    /** Every check-in of every language, the oldest first (by the time it was started, then by id). */
    val checkIns: List<CheckInRecord>
        get() {
            val result = ArrayList(checkInById.values)
            result.sortWith(Comparator { first, second ->
                val byTime = first.createdAt.compareTo(second.createdAt)
                if (byTime != 0) {
                    byTime
                } else {
                    first.id.compareTo(second.id)
                }
            })
            return result
        }

    /** The check-in with the id [id], or null. */
    fun checkIn(id: String): CheckInRecord? {
        return checkInById[id]
    }

    /** Every phrase of every language, in the order they were added. */
    val phrases: List<PhraseItem>
        get() {
            return ArrayList(phraseList)
        }

    /** The days the learner said "Nothing today". */
    val nothingDays: Set<LocalDate>
        get() {
            return LinkedHashSet(nothingDaySet)
        }

    /** The check-ins of the active language, the oldest first: what a screen of one language lists. */
    val activeCheckIns: List<CheckInRecord>
        get() {
            val key = textOrEmpty(activeLanguage)
            val result = ArrayList<CheckInRecord>()
            for (record in checkIns) {
                if (record.language == key) {
                    result.add(record)
                }
            }
            return result
        }

    /** The phrases of the active language, in the order they were added. */
    val activePhrases: List<PhraseItem>
        get() {
            val key = textOrEmpty(activeLanguage)
            val result = ArrayList<PhraseItem>()
            for (phrase in phraseList) {
                if (phrase.language == key) {
                    result.add(phrase)
                }
            }
            return result
        }

    /** The short code of the language [key] ("ES"), for a label; based on the key itself for a language no longer learned. */
    fun codeOf(key: String): String {
        for (language in learnedLanguages) {
            if (language.key == key) {
                return languageCode(language.name)
            }
        }
        return languageCode(key)
    }

    // The JSON object in [file], or null when the file is not there. Throws StoreException, naming the file, for a file
    // that is a folder, cannot be read, or is not a JSON object.
    private fun readJsonFile(file: File): JsonObject? {
        if (!file.exists()) {
            return null
        }
        if (!file.isFile) {
            throw StoreException(file, "it is a folder, not a file")
        }
        val text: String
        try {
            text = file.readText(Charsets.UTF_8)
        } catch (problem: IOException) {
            throw StoreException(file, "it cannot be read (${problem.message})", problem)
        }
        try {
            return Json.parseObject(text)
        } catch (problem: JsonException) {
            throw StoreException(file, messageOf(problem), problem)
        }
    }

    // Runs [parse] on the content of [file] and gives back its result. A JsonException or IllegalArgumentException it
    // throws becomes a StoreException naming the file.
    private fun <T> parseOrStop(file: File, parse: () -> T): T {
        try {
            return parse()
        } catch (problem: JsonException) {
            throw StoreException(file, messageOf(problem), problem)
        } catch (problem: IllegalArgumentException) {
            throw StoreException(file, messageOf(problem), problem)
        }
    }

    // The message of [problem], or "it is not valid" when it has none.
    private fun messageOf(problem: Exception): String {
        val message = problem.message
        if (message == null) {
            return "it is not valid"
        }
        return message
    }

    // The language name in a language part ({target_language: {language: ...}}).
    private fun languageNameOf(language: JsonObject): String {
        val target = language["target_language"] as Map<*, *>
        return target["language"] as String
    }

    // ----- Being told about changes -----

    /** Calls [listener] after every change from now on. */
    fun addListener(listener: StoreListener) {
        listeners.add(listener)
    }

    /** Stops calling [listener]. A listener that was not added is ignored. */
    fun removeListener(listener: StoreListener) {
        listeners.remove(listener)
    }

    // Tells every listener. The list is copied first, so a listener may add or remove listeners while it is called.
    private fun changed() {
        for (listener in ArrayList(listeners)) {
            listener()
        }
    }

    // ----- Writing -----

    // Writes [json] to [file] through `write`. The text is made now, on the calling thread, so a change made after this
    // call cannot reach a write that has not run yet: the job only writes that text.
    private fun save(file: File, json: Any?) {
        val text = Json.stringify(json, pretty = true)
        write({ writeTextAtomically(file, text) })
    }

    // Deletes [file] through `write`, after the writes that were asked for before.
    private fun deleteLater(file: File) {
        write({ Files.deleteIfExists(file.toPath()) })
    }

    private fun languageFile(key: String): File {
        return File(File(root, LANGUAGES_FOLDER), "$key.json")
    }

    private fun saveLanguage(key: String) {
        save(languageFile(key), languageFiles.getValue(key))
    }

    private fun saveShared() {
        save(File(root, PROFILE_FILE), sharedPart)
    }

    private fun saveSettings() {
        save(File(root, SETTINGS_FILE), settings.toJson())
    }

    private fun savePhrases() {
        val list = ArrayList<Any?>()
        for (phrase in phraseList) {
            list.add(phrase.toJson())
        }
        val json: JsonObject = LinkedHashMap()
        json["phrases"] = list
        save(File(root, PHRASES_FILE), json)
    }

    private fun saveRatings() {
        val list = ArrayList<Any?>()
        for (rating in ratingList) {
            list.add(rating.toJson())
        }
        val json: JsonObject = LinkedHashMap()
        json["ratings"] = list
        save(File(root, RATINGS_FILE), json)
    }

    /**
     * Replaces the profile as a whole (first launch, a sample learner in the developer options): [profile] is cut into the
     * shared part and the file of its one language, which becomes the active one; every other language the store had is
     * gone (its file too). [dialectAsked] says the learner already answered the question about the dialect. It ends every
     * profile update that was started before: the result of such an update is for a profile that is gone, and
     * saveMerged refuses it.
     */
    fun setProfile(profile: Profile, dialectAsked: Boolean = false) {
        val parts = splitView(profile)
        val key = languageKey(languageNameOf(parts.language))
        val staleKeys = ArrayList<String>()
        for (existing in languageFiles.keys) {
            if (existing != key) {
                staleKeys.add(existing)
            }
        }
        sharedPart = parts.shared
        languageFiles.clear()
        val file = LinkedHashMap(parts.language)
        file["dialect_asked"] = dialectAsked
        languageFiles[key] = file
        viewCache.clear()
        settings = settings.copy(activeLanguage = key)
        // Skipping one number makes every number given out before this call older than the first one of the new log.
        logStart = logStart + editLog.size + 1
        editLog.clear()
        endedAt.clear()
        for (stale in staleKeys) {
            deleteLater(languageFile(stale))
        }
        saveLanguage(key)
        saveSettings()
        saveShared()
        changed()
    }

    // Puts [view], the new view of the language [key], back into the shared part and the language's file, and writes
    // what changed. Gives back true when the shared part changed. Throws IllegalStateException when the view is of
    // another language.
    private fun putView(key: String, view: Profile): Boolean {
        val parts = splitView(view)
        val name = languageNameOf(parts.language)
        if (languageKey(name) != key) {
            throw IllegalStateException("the profile of \"$key\" was given the language \"$name\"")
        }
        val file: JsonObject = LinkedHashMap(languageFiles.getValue(key))
        file["target_language"] = parts.language["target_language"]
        val history = parts.language["history"]
        if (history != null) {
            file["history"] = history
        } else {
            file.remove("history")
        }
        val sharedChanged = parts.shared != sharedPart
        val languageChanged = file != languageFiles[key]
        sharedPart = parts.shared
        languageFiles[key] = file
        viewCache.clear()
        if (languageChanged) {
            saveLanguage(key)
        }
        if (sharedChanged) {
            saveShared()
        }
        return sharedChanged
    }

    /**
     * Applies [change] (see ProfileEdits.kt) to the view of the active language, saves the result (each part that
     * changed, in its own file) and gives it back. The change is remembered so that a profile update that began earlier
     * can still be given it (saveMerged). Throws IllegalStateException when there is no profile yet, and whatever the
     * change throws; nothing changes then.
     */
    fun edit(change: ProfileEdit): Profile {
        val key = activeLanguage
        if (key == null) {
            throw IllegalStateException("there is no profile yet: the first launch makes it")
        }
        return edit(key, change)
    }

    /** Like edit(change), on the view of the language [language] (for example the goals of another language). */
    fun edit(language: String, change: ProfileEdit): Profile {
        val current = profileFor(language)
        if (current == null) {
            throw IllegalStateException("there is no profile of \"$language\" yet: the first launch makes it")
        }
        val updated = change(current)
        val sharedChanged = putView(language, updated)
        var forOthers: ProfileEdit? = null
        if (sharedChanged) {
            forOthers = change
        }
        editLog.add(LoggedEdit(language, change, forOthers))
        changed()
        return updated
    }

    /**
     * Marks the moment a long step (the profile update, which writes a new session into the profile of [language])
     * starts, and gives back its number. Give the number back to saveMerged with the step's result. Throws
     * IllegalArgumentException for a language the learner does not learn.
     */
    fun beginMerge(language: String): Int {
        if (!languageFiles.containsKey(language)) {
            throw IllegalArgumentException("the learner does not learn \"$language\"")
        }
        return logStart + editLog.size
    }

    /**
     * Saves [merged], the profile of [language] that a step made from the view as it was at [base] (a number from
     * beginMerge), and gives back what was saved. Every change made since [base] is applied to [merged] first, so the
     * learner's own changes while the step ran (a phrase marked as used, a goal added, a place added in another
     * language) are never lost: a change made on [language] is applied as it was, a change made on another language
     * only when it changed the shared part. Throws IllegalStateException when the profile was replaced as a whole after
     * [base] (setProfile, deleteAll) or the language was removed: the result is for a profile that is gone and must be
     * dropped, never saved.
     */
    fun saveMerged(language: String, base: Int, merged: Profile): Profile {
        var languageEnd = endedAt[language]
        if (languageEnd == null) {
            languageEnd = 0
        }
        if (base < logStart || base < languageEnd) {
            throw IllegalStateException("the profile was replaced after this merge began, so its result is dropped")
        }
        if (base > logStart + editLog.size) {
            throw IllegalArgumentException("merge number $base is not one that beginMerge gave")
        }
        if (!languageFiles.containsKey(language)) {
            throw IllegalStateException("the language \"$language\" is gone, so its result is dropped")
        }
        var result = merged
        for (index in (base - logStart) until editLog.size) {
            val logged = editLog[index]
            var edit = logged.forOthers
            if (logged.key == language) {
                edit = logged.edit
            }
            if (edit != null) {
                result = edit(result)
            }
        }
        putView(language, result)
        changed()
        return result
    }

    /**
     * Deletes the session [id] of the language [language] from its history, with the items that only that session added,
     * and gives back what went. A shared item that a session of another language also added stays (it is handed to that
     * session); an item of the language's own part is decided by its own sessions only. Throws
     * IllegalArgumentException when the language has no such session.
     */
    fun removeSession(language: String, id: String): SessionRemoval {
        val own = languageFiles[language]
        if (own == null) {
            throw IllegalArgumentException("the learner does not learn \"$language\"")
        }
        if (!sessionIdsOf(own).contains(id)) {
            throw IllegalArgumentException("the profile of \"$language\" has no session with the id \"$id\"")
        }
        val otherKeys = ArrayList<String>()
        val others = ArrayList<JsonObject>()
        for (key in languageFiles.keys) {
            if (key != language) {
                otherKeys.add(key)
                others.add(languageFiles.getValue(key))
            }
        }
        val removal = removalView(sharedPart as JsonObject, own, others)
        // The AI module's removeSession does the deletion; its full name tells it apart from this function.
        val result = com.localingo.ai.framework.removeSession(removal.view, id)
        val settled = settleRemoval(result.profile, removal, own, others)
        val sharedChanged = settled.shared != sharedPart

        // Keep the new parts, then save what changed: the shared part, the language's part, and each other language
        // whose session was handed an item ("!==" asks whether it is a new object, not an equal one).
        sharedPart = settled.shared
        languageFiles[language] = LinkedHashMap(settled.own)
        for (index in otherKeys.indices) {
            languageFiles[otherKeys[index]] = settled.others[index]
        }
        viewCache.clear()
        saveLanguage(language)
        for (index in otherKeys.indices) {
            if (settled.others[index] !== others[index]) {
                saveLanguage(otherKeys[index])
            }
        }
        if (sharedChanged) {
            saveShared()
        }

        // Remember the deletion for a profile update that runs meanwhile: on this language it is replayed as it was;
        // on another language only its shared items count.
        val sharedItems = ArrayList<com.localingo.ai.framework.RemovedItem>()
        for (item in result.removed) {
            if (!item.path.startsWith("target_language.")) {
                sharedItems.add(item)
            }
        }
        var forOthers: ProfileEdit? = null
        if (sharedItems.isNotEmpty()) {
            forOthers = withoutSharedItems(sharedItems)
        }
        editLog.add(LoggedEdit(language, withoutRemoval(id, result.removed), forOthers))
        changed()
        return result
    }

    // The ids of the sessions in a language part (entries that are not objects, or have no id, are skipped).
    private fun sessionIdsOf(language: JsonObject): List<Any> {
        val ids = ArrayList<Any>()
        val history = language["history"]
        if (history !is Map<*, *>) {
            return ids
        }
        val sessions = history["sessions"]
        if (sessions !is List<*>) {
            return ids
        }
        for (entry in sessions) {
            if (entry is Map<*, *>) {
                val sessionId = entry["id"]
                if (sessionId != null) {
                    ids.add(sessionId)
                }
            }
        }
        return ids
    }

    /**
     * Starts a language: [target] is its target_language object (see newLanguage), [dialectAsked] is the flag of the
     * old dialect question, written for files to read the same in every version (nothing reads it now). The language
     * becomes the active one, and its file has no history. Gives back its key. Throws IllegalArgumentException when the
     * learner already learns it (its key is the same) or [target] has no language name, and IllegalStateException when
     * there is no profile yet.
     */
    fun addLanguage(target: JsonObject, dialectAsked: Boolean): String {
        val shared = sharedPart
        if (shared == null) {
            throw IllegalStateException("there is no profile yet: the first launch makes it")
        }
        val name = target["language"]
        if (name !is String) {
            throw IllegalArgumentException("the language has no name")
        }
        val key = languageKey(name)
        if (languageFiles.containsKey(key)) {
            throw IllegalArgumentException("the learner already learns \"$name\"")
        }
        val file: JsonObject = LinkedHashMap()
        file["target_language"] = deepCopyObject(target)
        file["dialect_asked"] = dialectAsked
        // Checked before anything changes: the AI module must accept the profile this language makes.
        composeView(shared, file)
        languageFiles[key] = file
        viewCache.clear()
        settings = settings.copy(activeLanguage = key)
        saveLanguage(key)
        saveSettings()
        changed()
        return key
    }

    /**
     * Removes the language [key]: its file, its check-ins, its phrases and its ratings. The sessions and what they added
     * are not handled here: call removeSession for each of them first (the learner's own items and the other languages'
     * stay). A profile update of this language that is running is ended (its result is dropped). When it was the active
     * language, the first of the others is. Throws IllegalArgumentException for a language the learner does not learn,
     * and IllegalStateException for the last language (the profile needs a target language).
     */
    fun removeLanguage(key: String) {
        if (!languageFiles.containsKey(key)) {
            throw IllegalArgumentException("the learner does not learn \"$key\"")
        }
        if (languageFiles.size <= 1) {
            throw IllegalStateException("the last language cannot be removed: the profile needs a target language")
        }
        val wasActive = activeLanguage == key
        languageFiles.remove(key)
        viewCache.clear()
        deleteLater(languageFile(key))
        // A change number of its own (an edit that changes nothing), so that a profile update that began before this
        // call is older than it.
        editLog.add(LoggedEdit("", { profile -> profile }, null))
        endedAt[key] = logStart + editLog.size
        // Its check-ins, each one deleted on its own (each one tells the listeners).
        val checkInIds = ArrayList<String>()
        for (record in checkInById.values) {
            if (record.language == key) {
                checkInIds.add(record.id)
            }
        }
        for (id in checkInIds) {
            removeCheckIn(id)
        }
        removePhrases({ phrase -> phrase.language == key })
        // Its ratings (of its conversations and of its phrase sets) go with it.
        if (ratingList.removeAll { rating -> rating.language == key }) {
            saveRatings()
        }
        if (wasActive || settings.activeLanguage == key) {
            var first: String? = null
            for (remaining in languageFiles.keys) {
                if (first == null || remaining < first) {
                    first = remaining
                }
            }
            settings = settings.copy(activeLanguage = first as String)
            saveSettings()
        }
        changed()
    }

    /** Changes the settings: [change] gets the settings as they are and gives back the new ones. */
    fun updateSettings(change: (AppSettings) -> AppSettings) {
        settings = change(settings)
        saveSettings()
        changed()
    }

    /**
     * An id for a new check-in started at [now]: the time as 2026-10-14_203000, with _2, _3... added when a check-in
     * already has the id (two check-ins started in the same second). The id is also the name of the session in the
     * profile.
     */
    fun newCheckInId(now: LocalDateTime): String {
        val id = CHECK_IN_ID_TIME.format(now)
        if (!checkInById.containsKey(id)) {
            return id
        }
        var number = 2
        while (checkInById.containsKey("${id}_$number")) {
            number = number + 1
        }
        return "${id}_$number"
    }

    /** Saves [record] as a new check-in, or in place of the one with the same id. A record with no language gets the active one. */
    fun putCheckIn(record: CheckInRecord) {
        // The store keeps its own copy of the JSON, so a caller that changes its object later cannot change what was saved.
        val own = withActiveLanguage(record.copy(checkIn = deepCopyObject(record.checkIn)))
        checkInById[own.id] = own
        save(File(File(root, CHECK_INS_FOLDER), "${own.id}.json"), own.toJson())
        changed()
    }

    /** Deletes the check-in [id], and the rating of its conversation. Gives back false (and changes nothing) when there is none. */
    fun removeCheckIn(id: String): Boolean {
        if (checkInById.remove(id) == null) {
            return false
        }
        deleteLater(File(File(root, CHECK_INS_FOLDER), "$id.json"))
        if (ratingList.removeAll { rating -> rating.kind == RatingKind.CONVERSATION && rating.sourceId == id }) {
            saveRatings()
        }
        changed()
        return true
    }

    /** Adds [items] to the phrases, or replaces the phrase with the same id, in one change. A phrase with no language gets the active one. */
    fun putPhrases(items: List<PhraseItem>) {
        if (items.isEmpty()) {
            return
        }
        for (original in items) {
            val item = withActiveLanguage(original)
            var at = -1
            for (index in phraseList.indices) {
                if (phraseList[index].id == item.id) {
                    at = index
                    break
                }
            }
            if (at >= 0) {
                phraseList[at] = item
            } else {
                phraseList.add(item)
            }
        }
        savePhrases()
        changed()
    }

    /** Deletes every phrase for which [matching] gives true, in one change, and gives back how many there were. */
    fun removePhrases(matching: (PhraseItem) -> Boolean): Int {
        val before = phraseList.size
        phraseList.removeAll { phrase -> matching(phrase) }
        val removed = before - phraseList.size
        if (removed > 0) {
            savePhrases()
            changed()
        }
        return removed
    }

    /** The ratings, the oldest day first (ratings of the same day in the order they were first given). */
    val ratings: List<RatingRecord>
        get() {
            val result = ArrayList(ratingList)
            result.sortBy { rating -> rating.date }
            return result
        }

    /** The rating of the conversation or phrase set [sourceId], or null when the learner gave none. */
    fun ratingOf(kind: RatingKind, sourceId: String): RatingRecord? {
        for (rating in ratingList) {
            if (rating.kind == kind && rating.sourceId == sourceId) {
                return rating
            }
        }
        return null
    }

    /**
     * Saves [record], in place of the rating of the same thing (the same kind and source) when there is one: a new
     * answer replaces the old. A record with no language gets the active one.
     */
    fun putRating(record: RatingRecord) {
        val own = withActiveLanguage(record)
        var at = -1
        for (index in ratingList.indices) {
            if (ratingList[index].kind == own.kind && ratingList[index].sourceId == own.sourceId) {
                at = index
                break
            }
        }
        if (at >= 0) {
            ratingList[at] = own
        } else {
            ratingList.add(own)
        }
        saveRatings()
        changed()
    }

    /** Deletes the rating of [sourceId]. Gives back false (and changes nothing) when there is none. */
    fun removeRating(kind: RatingKind, sourceId: String): Boolean {
        if (!ratingList.removeAll { rating -> rating.kind == kind && rating.sourceId == sourceId }) {
            return false
        }
        saveRatings()
        changed()
        return true
    }

    /** Remembers that the learner said "Nothing today" on [day]. Saying it twice changes nothing. */
    fun markNothingDay(day: LocalDate) {
        if (!nothingDaySet.add(day)) {
            return
        }
        val days = ArrayList<Any?>()
        for (nothingDay in nothingDaySet) {
            days.add(nothingDay.toString())
        }
        val json: JsonObject = LinkedHashMap()
        json["nothing_days"] = days
        save(File(root, DAYS_FILE), json)
        changed()
    }

    /**
     * Deletes everything: memory and every file in the folder (the folder itself stays, empty), and ends every profile
     * update that was started before, like setProfile. The store is then like a new one: no profile, default settings,
     * nothing saved.
     */
    fun deleteAll() {
        sharedPart = null
        languageFiles.clear()
        viewCache.clear()
        settings = AppSettings()
        checkInById.clear()
        phraseList.clear()
        nothingDaySet.clear()
        ratingList.clear()
        logStart = logStart + editLog.size + 1
        editLog.clear()
        endedAt.clear()
        // It goes through `write` like every file change, so it happens after the writes that were asked for before it.
        write({
            val files = root.listFiles()
            if (files != null) {
                for (file in files) {
                    file.deleteRecursively()
                }
            }
        })
        changed()
    }
}
