package com.localingo.controller.mydata

// MyDataState.kt
//
// What this file does: it says what the My data screen shows (MyDataState) and what the learner can do there
// (MyDataActions). The screen lists everything the app saved on this phone, in plain words, the newest first, each with
// "See why" and a delete button; it has a switch for each kind of data, "Export my data" and "Delete everything".
// Deleting is real: a check-in goes with its phrases and with what only it added to the profile. The state holds
// facts, not words: the screen says "Place: gym - 4 a week" from a kind, a text and a number.
//
// How it fits: MyDataStateBuilder.kt builds a MyDataState from the store; MyDataPresenter keeps what only it knows
// (the open "See why", the question, the message) and implements MyDataActions; MyDataScreen (in the app module) draws
// the state and calls the actions.

import com.localingo.controller.core.SaveProblem
import com.localingo.controller.languages.LanguageCounts
import com.localingo.model.app.RatingKind
import java.time.LocalDate

/**
 * The kinds of thing that are saved:
 * - PLACE: a kind of place the learner goes to;
 * - NOTE: a check-in the learner spoke (a voice note);
 * - CHECK_IN: a check-in the learner typed or picked;
 * - PHRASE: a phrase the app keeps (kept, or waiting to be kept);
 * - REPORTED_PHRASE: a phrase the learner said was wrong (it is kept with their reason);
 * - REAL_USE: a phrase the learner used in real life;
 * - MODEL_FILE: a model file kept on the phone (it is deleted after a question; a step that ran on it then says it is
 *   not ready);
 * - LANGUAGE: one of the languages the learner learns (listed when there are two or more; deleting one removes it with
 *   all it holds, after a question);
 * - RATING: the optional 1 to 4 answer to "How well does this fit your life?" about a conversation or a set of
 *   phrases.
 */
enum class DataKind { PLACE, NOTE, CHECK_IN, PHRASE, REPORTED_PHRASE, REAL_USE, MODEL_FILE, LANGUAGE, RATING }

/**
 * What a saved thing was used for, as facts (the screen says it in words). "sealed" means the classes below are the
 * only kinds, so a "when" over one can list them all.
 */
sealed interface UsedFor {
    /** A check-in or a note made [count] phrases; [title] is its conversation's title (empty when it has none). */
    data class MadePhrases(val count: Int, val title: String) : UsedFor

    /** A phrase came from the conversation [title]. */
    data class FromCheckIn(val title: String) : UsedFor

    /** A phrase came from the kind of place [type]. */
    data class FromPlace(val type: String) : UsedFor

    /** [count] phrases were kept for a place. */
    data class KeptForPlace(val count: Int) : UsedFor

    /** A real use was in [text] (the conversation it came from, or what the learner said when they shared it). */
    data class Context(val text: String) : UsedFor

    /** A language holds [counts] (its phrases, check-ins, real uses and sessions). */
    data class Holds(val counts: LanguageCounts) : UsedFor

    /** A model file is one the phone runs. */
    data object OnThisPhone : UsedFor

    /** A rating of a conversation or of a set of phrases ([kind]). */
    data class Rated(val kind: RatingKind) : UsedFor
}

/**
 * One saved thing:
 * - [key]: names it for the actions: "place:gym", "checkin:<id>", "phrase:<id>", "win:<language key>:<index>",
 *   "language:<key>", "rating:<kind>:<source id>" or "model:file:<file name>";
 * - [kind]: what kind of thing it is;
 * - [text]: what it is (the kind of place, what the learner wanted to say, the phrase, the language's name, the model
 *   file's name, the short label of what a rating is about);
 * - [number]: a place's visits a week, a model file's size in megabytes or a rating from 1 to 4 (null when there is
 *   none);
 * - [date]: when it was saved or used; null for a language, a model file, and a place that was added by a profile
 *   update or before the app saved the day;
 * - [detail]: the reason the learner gave for a reported phrase (empty when they gave none, and for every other kind);
 * - [language]: the short code of the language the item belongs to ("ES"), or empty for what no language owns (a
 *   place, a model file) and for a learner who learns only one language;
 * - [usedFor]: what it was used for (null when there is nothing to say).
 */
data class DataItem(
    val key: String,
    val kind: DataKind,
    val text: String,
    val number: Int?,
    val date: LocalDate?,
    val detail: String,
    val language: String,
    val usedFor: UsedFor?,
)

/** One thing a check-in added to the learner's profile: the profile list it went into ([path]) and its [text]. */
data class ProfileAddition(val path: String, val text: String)

/**
 * What "See why" shows for [item]:
 * - for a check-in or a note: the phrases it made ([phrases]) and what it added to the profile ([additions]);
 * - for a phrase: where it came from ([source]: what the learner wanted to say, or the kind of place).
 * The lists and the source are empty when they do not apply.
 */
data class WhyOpen(
    val item: DataItem,
    val phrases: List<String>,
    val additions: List<ProfileAddition>,
    val source: String,
)

/** A question waiting for the learner's answer. */
sealed interface Ask {
    /** Delete [item]? */
    data class DeleteItem(val item: DataItem) : Ask

    /**
     * The learner said yes to deleting the check-in [item], whose phrases they marked as used in real life [uses]
     * times: also remove those real uses? "Yes" (the first button) removes them with the check-in; "No" keeps them and
     * only deletes the check-in.
     */
    data class AlsoRemoveUses(val item: DataItem, val uses: Int) : Ask

    /**
     * The place profile is being switched off: also delete the saved places? "Yes" deletes them; "No" only switches
     * it off.
     */
    data object TurnOffPlaces : Ask

    /** The first of the two questions before everything is deleted. */
    data object EverythingFirst : Ask

    /** The second one: this deletes your profile, check-ins, phrases and settings on this phone. */
    data object EverythingSure : Ask
}

/**
 * What deleting a check-in removed, for Gallito's message: its [phrases], the [profileThings] it had added to the
 * profile, and the real uses of its phrases that went with it ([uses]; 0 when the learner chose to keep them or there
 * were none).
 */
data class Removed(val phrases: Int, val profileThings: Int, val uses: Int)

/** The switches: whether check-ins, the place profile and voice notes are used. */
data class Switches(val checkIns: Boolean, val places: Boolean, val voiceNotes: Boolean)

/**
 * Where "Export my data" is:
 * - Idle: nothing to say;
 * - Saving: the learner is choosing a place, or the file is being written (the button waits);
 * - Saved: the file is where the learner chose;
 * - Failed: it did not work, for the [Failed.problem] (the screen words it).
 * A learner who closes the picker without choosing goes back to Idle.
 */
sealed interface ExportState {
    data object Idle : ExportState
    data object Saving : ExportState
    data object Saved : ExportState
    data class Failed(val problem: SaveProblem) : ExportState
}

/**
 * What My data shows:
 * - [switches]: the switch of each kind of data;
 * - [items]: the saved things, the newest first (the undated ones last);
 * - [why]: the open "See why" panel, or null;
 * - [ask]: the question that waits, or null;
 * - [removed]: Gallito's message after a check-in was deleted, or null;
 * - [export]: where "Export my data" is.
 */
data class MyDataState(
    val switches: Switches,
    val items: List<DataItem>,
    val why: WhyOpen?,
    val ask: Ask?,
    val removed: Removed?,
    val export: ExportState,
)

/** What the learner can do in My data. An action for an item that is not there does nothing. */
interface MyDataActions {
    /** The switch "Check-ins". */
    fun setCheckIns(on: Boolean)

    /** The switch "Place profile". Turning it off, while places are saved, asks "Also delete your saved places?". */
    fun setPlaces(on: Boolean)

    /** The switch "Voice notes I record". */
    fun setVoiceNotes(on: Boolean)

    /** "See why": opens what came from the item [key]. */
    fun seeWhy(key: String)

    /** "Hide": closes the "See why" panel. */
    fun closeWhy()

    /** The delete button: asks to delete the item [key]; confirm does it. */
    fun askDelete(key: String)

    /** "Fix": changes the text of the phrase [key] (a blank text does nothing). */
    fun fix(key: String, text: String)

    /** "Delete everything": two questions follow. */
    fun askDeleteEverything()

    /** "Yes" to the question that waits. */
    fun confirm()

    /** "No" to the question that waits (for the places question: only the switch is turned off). */
    fun cancel()

    /** "OK": hides Gallito's message about what was removed. */
    fun dismissRemoved()

    /**
     * "Export my data": makes the file of everything the app holds and offers the learner a place to save it (the
     * phone's own picker). Nothing is sent anywhere. Does nothing while a save is under way. The state then says
     * Saved, goes back to Idle when the learner closes the picker, or says Failed.
     */
    fun exportData()

    /** "OK": hides the message about the export. */
    fun dismissExport()
}
