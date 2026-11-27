package com.localingo.controller.mydata

// MyDataPresenter.kt
//
// What this file does: it decides what the My data screen does. The screen lists what the app saved on this phone in
// plain words, the newest first, with "See why" and delete for each; it has a switch for each kind of data (check-ins,
// the place profile, voice notes: turning one off never breaks another); "Export my data"; and "Delete everything"
// (two questions). Deleting a check-in removes its record, its phrases and what only it added to the profile, and
// Gallito says how much went. When the learner had marked phrases of that check-in as used in real life, a second
// question asks whether those real uses go too ("Yes", the first button, removes them). Nothing is ever deleted
// without a question.
//
// How it fits: the app services (AppServices) make one MyDataPresenter for the My data route; MyDataScreen draws its
// MyDataState and calls its MyDataActions. The state is built by myDataStateOf (MyDataStateBuilder.kt); a check-in is
// deleted by deleteCheckIn (CheckInRemoval.kt); a language is removed by the Languages feature (removeLanguage); the
// export file is made by the store's exportOf and saved through the phone's picker (services.documentSaver).

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.SavedRun
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.controller.core.SaveResult
import com.localingo.controller.languages.removeLanguage
import com.localingo.controller.place.placeEntries
import com.localingo.model.app.ExportModelFile
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseVersion
import com.localingo.model.app.RatingKind
import com.localingo.model.app.SourceKind
import com.localingo.model.app.dataSourceOn
import com.localingo.model.app.exportFileName
import com.localingo.model.app.exportOf
import com.localingo.model.app.withDataSource
import com.localingo.model.app.withoutPlace
import com.localingo.model.app.withoutWin

// The type of the exported file.
private const val EXPORT_MIME = "application/json"

// The names of the profile's data sources that the three switches turn on and off.
private const val CHECK_INS = "check_ins"
private const val PLACES = "location_profile"
private const val VOICE_NOTES = "voice_notes"

// The longest text a fixed phrase keeps.
private const val FIXED_PHRASE_MAX = 200

// One or more white-space characters in a row (spaces, tabs, line breaks), for tidying a fixed phrase.
private val WHITE_SPACE = Regex("\\s+")

/** The presenter of My data, with the app's [services]. */
class MyDataPresenter(private val services: AppServices) :
    Presenter<MyDataState>(myDataStateOf(services, null, null, null, ExportState.Idle)),
    MyDataActions {

    private val store = services.store

    // What only this presenter knows: the open "See why" panel, the question that waits, Gallito's message after a
    // delete, and where the export is.
    private var why: WhyOpen? = null
    private var ask: Ask? = null
    private var removed: Removed? = null
    private var export: ExportState = ExportState.Idle

    // True once the app dropped this presenter: a save that ends later must not touch it.
    private var disposed: Boolean = false

    // The function given to the store, kept so that dispose can take the same one off again.
    private val refresher: () -> Unit = { refresh() }

    init {
        store.addListener(refresher)
    }

    /** The app dropped this presenter: it stops listening, and a save that ends later is ignored. */
    override fun dispose() {
        disposed = true
        store.removeListener(refresher)
    }

    /**
     * The learner went to another screen: the message about the export goes (a save that is still under way is not
     * forgotten).
     */
    override fun left() {
        if (export == ExportState.Saving) {
            return
        }
        export = ExportState.Idle
        refresh()
    }

    override fun onAttached() {
        refresh()
    }

    // Builds the state again from the store and what this presenter knows.
    private fun refresh() {
        state = myDataStateOf(services, why, ask, removed, export)
    }

    // ----- Export -----

    override fun exportData() {
        if (export == ExportState.Saving) {
            return
        }
        // Everything the app holds, as one pretty-printed JSON file. It is made here, on the main thread, because the
        // store belongs to it; then it is handed to the phone's picker.
        val modelFiles = ArrayList<ExportModelFile>()
        for (entry in installedModels(services)) {
            modelFiles.add(ExportModelFile(entry.fileName, entry.megabytes))
        }
        val everything = exportOf(store, services.appVersion, services.now(), modelFiles)
        val text = Json.stringify(everything, true)
        val bytes = text.toByteArray(Charsets.UTF_8)
        export = ExportState.Saving
        refresh()
        services.documentSaver.save(exportFileName(services.today()), EXPORT_MIME, bytes, { result ->
            exportEnded(result)
        })
    }

    // The phone's picker answered with [result].
    private fun exportEnded(result: SaveResult) {
        if (disposed) {
            return
        }
        if (result is SaveResult.Saved) {
            export = ExportState.Saved
        } else if (result is SaveResult.Failed) {
            export = ExportState.Failed(result.problem)
        } else {
            // The learner closed the picker: that is not an error, and nothing is said.
            export = ExportState.Idle
        }
        refresh()
    }

    override fun dismissExport() {
        if (export == ExportState.Saving) {
            return
        }
        export = ExportState.Idle
        refresh()
    }

    // ----- The switches -----

    override fun setCheckIns(on: Boolean) {
        turnSource(CHECK_INS, on)
    }

    override fun setVoiceNotes(on: Boolean) {
        turnSource(VOICE_NOTES, on)
    }

    override fun setPlaces(on: Boolean) {
        val profile = store.profile
        if (profile == null) {
            return
        }
        if (dataSourceOn(profile, PLACES) == on) {
            return
        }
        // Turning it off while places are saved asks whether the saved places go too.
        if (!on && placeEntries(profile).isNotEmpty()) {
            ask = Ask.TurnOffPlaces
            refresh()
        } else {
            turnSource(PLACES, on)
        }
    }

    // Turns the data source [source] on or off in the profile. The store's change draws the state again.
    private fun turnSource(source: String, on: Boolean) {
        if (store.profile == null) {
            return
        }
        store.edit(withDataSource(source, on))
    }

    // ----- See why -----

    override fun seeWhy(key: String) {
        val item = itemWithKey(key)
        if (item == null) {
            return
        }
        if (item.kind == DataKind.CHECK_IN || item.kind == DataKind.NOTE) {
            why = checkInWhy(item)
        } else if (item.kind == DataKind.PHRASE || item.kind == DataKind.REPORTED_PHRASE) {
            why = phraseWhy(item)
        } else {
            // A place, a real use, a rating, a language or a model file came from nothing but the learner.
            why = WhyOpen(item, emptyList(), emptyList(), "")
        }
        refresh()
    }

    override fun closeWhy() {
        why = null
        refresh()
    }

    // The item of the list whose key is [key], or null.
    private fun itemWithKey(key: String): DataItem? {
        for (item in state.items) {
            if (item.key == key) {
                return item
            }
        }
        return null
    }

    // The phrase whose list key ("phrase:<id>") is [key], or null.
    private fun phraseWithKey(key: String): PhraseItem? {
        for (phrase in store.phrases) {
            if (("phrase:" + phrase.id) == key) {
                return phrase
            }
        }
        return null
    }

    // What came from a check-in or a note: the phrases it made and what its session added to the profile.
    private fun checkInWhy(item: DataItem): WhyOpen {
        val id = item.key.removePrefix("checkin:")
        val phrases = ArrayList<String>()
        for (phrase in store.phrases) {
            if (isPhraseOfCheckIn(phrase, id)) {
                phrases.add(phrase.text)
            }
        }
        // What the session added is in the profile of the language the check-in was made in.
        val record = store.checkIn(id)
        var profile: Profile? = null
        if (record != null) {
            profile = store.profileFor(record.language)
        }
        return WhyOpen(item, phrases, additionsOf(profile, id), "")
    }

    // Where a phrase came from: what the learner wanted to say in its check-in, or the kind of place.
    private fun phraseWhy(item: DataItem): WhyOpen {
        val phrase = phraseWithKey(item.key)
        var source = ""
        if (phrase != null && phrase.source.kind == SourceKind.CHECK_IN) {
            val record = store.checkIn(phrase.source.id)
            if (record != null) {
                // The situation's message once the understanding step found it, else the learner's own words.
                val checkIn = SavedRun.fromJson(record.checkIn)
                val situation = checkIn.situation
                if (situation != null) {
                    source = situation.intendedMessage
                } else {
                    source = checkIn.words
                }
            }
        } else if (phrase != null && phrase.source.kind == SourceKind.PLACE) {
            source = phrase.source.label
        }
        return WhyOpen(item, emptyList(), emptyList(), source)
    }

    // ----- Deleting -----

    override fun askDelete(key: String) {
        val item = itemWithKey(key)
        if (item == null) {
            return
        }
        ask = Ask.DeleteItem(item)
        removed = null
        refresh()
    }

    override fun askDeleteEverything() {
        ask = Ask.EverythingFirst
        refresh()
    }

    override fun confirm() {
        val question = ask
        if (question == null) {
            return
        }
        when (question) {
            is Ask.DeleteItem -> {
                val item = question.item
                var uses = 0
                if (item.kind == DataKind.CHECK_IN || item.kind == DataKind.NOTE) {
                    uses = usesOf(services, item.key.removePrefix("checkin:")).size
                }
                if (uses > 0) {
                    // The check-in's phrases were used in real life: ask about them before anything is deleted.
                    ask = Ask.AlsoRemoveUses(item, uses)
                    refresh()
                } else {
                    ask = null
                    delete(item, false)
                }
            }
            is Ask.AlsoRemoveUses -> {
                ask = null
                delete(question.item, true)
            }
            Ask.TurnOffPlaces -> {
                ask = null
                // Yes: the switch goes off and the saved places go with it. Their types are read before the first
                // change. The store's changes draw the state again.
                val types = ArrayList<String>()
                val profile = store.profile
                if (profile != null) {
                    for (entry in placeEntries(profile)) {
                        // placeEntries gives only entries whose type is a text.
                        types.add(entry["type"] as String)
                    }
                }
                store.edit(withDataSource(PLACES, false))
                for (type in types) {
                    store.edit(withoutPlace(type))
                }
            }
            Ask.EverythingFirst -> {
                ask = Ask.EverythingSure
                refresh()
            }
            Ask.EverythingSure -> {
                ask = null
                why = null
                removed = null
                // Every presenter is dropped and onboarding is shown.
                services.deleteEverything()
            }
        }
    }

    override fun cancel() {
        val question = ask
        if (question == null) {
            return
        }
        ask = null
        if (question == Ask.TurnOffPlaces) {
            // "No" to "Also delete your saved places?" still turns the switch off: only the places stay.
            store.edit(withDataSource(PLACES, false))
        } else if (question is Ask.AlsoRemoveUses) {
            // "No" to "Also remove the real uses?" still deletes the check-in: only the real uses stay.
            delete(question.item, false)
        } else {
            refresh()
        }
    }

    override fun dismissRemoved() {
        removed = null
        refresh()
    }

    // Deletes [item] and what goes with it. [removeUses]: the real uses of a check-in's phrases go too.
    private fun delete(item: DataItem, removeUses: Boolean) {
        why = null
        removed = null
        when (item.kind) {
            DataKind.CHECK_IN, DataKind.NOTE -> {
                removed = deleteCheckIn(services, item.key.removePrefix("checkin:"), removeUses)
            }
            DataKind.PLACE -> {
                store.edit(withoutPlace(item.text))
            }
            DataKind.PHRASE, DataKind.REPORTED_PHRASE -> {
                store.removePhrases({ phrase -> ("phrase:" + phrase.id) == item.key })
            }
            DataKind.RATING -> {
                // The key is "rating:<kind>:<source id>" (the source id may hold a colon, so only the first one
                // splits). Only the rating goes, never the conversation or the phrases it was about.
                val parts = item.key.removePrefix("rating:").split(":", limit = 2)
                store.removeRating(RatingKind.valueOf(parts[0]), parts[1])
            }
            DataKind.REAL_USE -> {
                // The key is "win:<language key>:<index>": the real use is in the history of that language.
                val parts = item.key.removePrefix("win:").split(":")
                store.edit(parts[0], withoutWin(parts[1].toInt()))
            }
            DataKind.LANGUAGE -> {
                // The language goes with its data. Every presenter is made again, this one too, so My data is opened
                // again with a new one, and this one draws nothing more.
                removeLanguage(services, item.key.removePrefix("language:"))
                services.navigator.open(Route.MyData)
                return
            }
            DataKind.MODEL_FILE -> {
                // The key is "model:file:<file name>": that file goes from the phone (the learner may have several).
                // A step that ran on it then says it is not ready: the choice stays, and the setup says what is
                // missing.
                val name = item.key.removePrefix("model:file:")
                for (entry in installedModels(services)) {
                    if (entry.fileName == name) {
                        services.ai.uninstall(entry)
                        break
                    }
                }
                services.models.applyChoices()
            }
        }
        refresh()
    }

    override fun fix(key: String, text: String) {
        val phrase = phraseWithKey(key)
        if (phrase == null) {
            return
        }
        // The text without spaces at the ends, each run of white space made one space, and at most 200 characters.
        val trimmed = text.trim()
        val oneSpace = trimmed.replace(WHITE_SPACE, " ")
        val fixed = oneSpace.take(FIXED_PHRASE_MAX)
        if (fixed.isEmpty()) {
            return
        }
        // Only the chosen version changes. Its pronunciation guide was for the old text, so it is dropped rather
        // than left wrong.
        val versions = ArrayList<PhraseVersion>()
        for (index in phrase.versions.indices) {
            val version = phrase.versions[index]
            if (index == phrase.chosen) {
                versions.add(version.copy(text = fixed, pronunciation = ""))
            } else {
                versions.add(version)
            }
        }
        store.putPhrases(listOf(phrase.copy(versions = versions, edited = true)))
    }
}
