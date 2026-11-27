package com.localingo.controller.practice

// PracticePresenter.kt
//
// What this file does: it is the practice chat of one check-in. Gallito, through a ScriptedPartner, plays the other
// person of the approved conversation in the language being learned; the learner answers and gets a soft tip (never
// "wrong"). Quiet mode (on by default) keeps the mic away and is saved in the settings; nothing is ever read aloud by
// itself, only on a tap on "Hear it". The talk is kept while the learner goes elsewhere and comes back: "Practice again" starts
// it afresh, and the terminate key and "Back to Today" drop this presenter. Nothing of a talk is kept when the app is
// closed. At the end the
// learner may say they used a kept phrase in real life ("I used it"), practice again, or rate the conversation. The
// end of the learner's first practice is a big moment Gallito celebrates (BigMoments.kt).
//
// How it fits: the app services make one PracticePresenter for each check-in id (the route "practice:<id>"); the
// check-in's done page, the New phrases screen and Today open it. PracticeScreen calls it through
// PracticeActions. It reads the conversation and its translation from the saved check-in (store.checkIn).

import com.localingo.controller.core.UnsavedProgress
import com.localingo.ai.framework.Conversation
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.SavedRun
import com.localingo.ai.framework.Translation
import com.localingo.ai.framework.normalizeText
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.BigMoment
import com.localingo.controller.core.PackOffer
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.goalReachedNow
import com.localingo.controller.core.RatingPrompt
import com.localingo.controller.core.Route
import com.localingo.controller.core.Voice
import com.localingo.controller.core.VoiceCapture
import com.localingo.controller.core.VoiceStatus
import com.localingo.controller.core.celebrate
import com.localingo.controller.core.getSpeechPack
import com.localingo.controller.core.practicePackOffer
import com.localingo.controller.core.practiceVoiceOffered
import com.localingo.controller.core.ratingPromptFor
import com.localingo.controller.core.saveRating
import com.localingo.controller.core.takeBackRating
import com.localingo.controller.core.targetLanguageName
import com.localingo.controller.core.voiceTagOf
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.RatingKind
import com.localingo.model.app.SourceKind
import com.localingo.model.app.withWin
import com.localingo.model.app.highlightsFor

// The state before the talk is loaded.
private fun emptyState(): PracticeState {
    return PracticeState(
        title = "",
        partnerRole = "",
        chat = emptyList(),
        turn = null,
        over = false,
        bigMoment = null,
        quietMode = true,
        voiceTag = null,
        voiceAvailable = false,
        draft = PracticeDraft("", 0),
        missing = false,
        kept = emptyList(),
        usedNotice = false,
        voiceOffered = false,
        voice = Voice.Idle,
        voiceStarting = false,
        pack = PackOffer.NONE,
        packLanguage = "",
        rating = null,
    )
}

/** The practice chat of the check-in [checkInId], with the app's [services]. Every function runs on the main thread. */
class PracticePresenter(private val services: AppServices, private val checkInId: String) :
    Presenter<PracticeState>(emptyState()), PracticeActions, UnsavedProgress {

    private val store = services.store

    // What the practice is made from (null: the check-in or its translation is missing), and the partner that plays
    // the other person.
    private var conversation: Conversation? = null
    private var translation: Translation? = null
    private var partner: ScriptedPartner? = null

    // Where the talk is: the bubbles so far, what the learner is expected to say next (null: nothing now), and the end.
    private var chat: List<PracticeItem> = emptyList()
    private var expected: Expected? = null
    private var over: Boolean = false

    // The big moment Gallito celebrates at the end of this talk (the first practice finished), or null.
    private var bigMoment: BigMoment? = null

    // True once the learner skipped the optional rating question at the end of this talk: it is not asked again until
    // the talk begins again. An answer keeps the question shown, with the answer chosen.
    private var ratingClosed: Boolean = false

    // The text put in the box, and whether "I used it" was just tapped.
    private var draft: PracticeDraft = PracticeDraft("", 0)
    private var usedNotice: Boolean = false

    // How many times a real use reached the week's goal (each one is Gallito's confetti toss).
    private var confetti: Int = 0

    // The mic: what it hears goes into the box.
    private val voiceCapture: VoiceCapture = VoiceCapture(services, { refresh() })

    // The words in the answer box now, as the screen last said (keepTyped); kept for the question asked before the
    // task is ended (hasUnsavedProgress), and to put the words back in the box of a new screen (onAttached).
    private var typed: String = ""

    // Called when the store changes (the quiet mode, kept phrases); kept so that dispose can take it off again.
    private val storeListener: () -> Unit = { refresh() }

    init {
        store.addListener(storeListener)
        load()
        begin()
    }

    override fun dispose() {
        store.removeListener(storeListener)
        voiceCapture.cancel()
    }

    // Reads the approved conversation and its translation from the saved check-in, and makes the partner.
    private fun load() {
        val record = store.checkIn(checkInId)
        conversation = null
        translation = null
        if (record != null) {
            val checkIn = SavedRun.fromJson(record.checkIn)
            conversation = checkIn.conversation
            translation = checkIn.translation
        }
        val script = translation
        if (script == null) {
            partner = null
        } else {
            partner = ScriptedPartner(script)
        }
    }

    // Starts (or starts again) the talk: the partner opens. Without a partner there is nothing to practice.
    private fun begin() {
        val current = partner
        if (current == null) {
            refresh()
            return
        }
        chat = emptyList()
        expected = null
        over = false
        bigMoment = null
        ratingClosed = false
        draft = PracticeDraft("", draft.serial + 1)
        typed = ""
        showMove(current.open())
    }

    // Shows what the partner said ([move]), and the next turn or the end. The tip of the move belongs to the learner's
    // last bubble.
    private fun showMove(move: PartnerMove) {
        val items = ArrayList(chat)
        if (items.isNotEmpty()) {
            val last = items[items.size - 1]
            if (move.tip != null && last is PracticeItem.Learner && last.tip == null) {
                items[items.size - 1] = last.copy(tip = move.tip)
            }
        }
        for (line in move.lines) {
            items.add(PracticeItem.Partner(line, false))
        }
        chat = items
        expected = move.expected
        // The talk ends now: the end of the learner's first practice is a big moment.
        if (move.over && !over && celebrate(services, BigMoment.FIRST_PRACTICE)) {
            bigMoment = BigMoment.FIRST_PRACTICE
        }
        over = move.over
        refresh()
    }

    // --- What the learner does ---------------------------------------------------------------------------------------

    override fun send(text: String) {
        val asked = expected
        val current = partner
        if (asked == null || current == null || text.isBlank()) {
            return
        }
        val said = text.trim()
        // The bubble goes in at once, without its tip; the partner's move brings the tip and the reply.
        val items = ArrayList(chat)
        items.add(PracticeItem.Learner(said, null, asked.line))
        chat = items
        expected = null
        // The words are sent: the box is emptied.
        draft = PracticeDraft("", draft.serial + 1)
        typed = ""
        showMove(current.answer(said))
    }

    override fun holdStart() {
        val profile = profile()
        if (profile == null) {
            return
        }
        val tag = voiceTag()
        if (tag == null) {
            return
        }
        if (expected == null || !practiceVoiceOffered(services, profile)) {
            return
        }
        // The heard text goes into the box; it is never sent by itself.
        voiceCapture.hold(tag, { text ->
            draft = PracticeDraft(text, draft.serial + 1)
        })
    }

    override fun holdEnd() {
        voiceCapture.release()
    }

    override fun getSpeechPack() {
        getSpeechPack(services, voiceTag())
        refresh()
    }

    override fun useReply(text: String) {
        if (expected == null) {
            return
        }
        draft = PracticeDraft(text, draft.serial + 1)
        refresh()
    }

    override fun toggleLine(index: Int) {
        if (index < 0 || index >= chat.size) {
            return
        }
        val item = chat[index]
        if (item !is PracticeItem.Partner) {
            return
        }
        val items = ArrayList(chat)
        items[index] = item.copy(open = !item.open)
        chat = items
        refresh()
    }

    override fun hear(text: String) {
        val tag = voiceTag()
        if (tag == null) {
            return
        }
        if (services.speaker.available(tag)) {
            services.speaker.speak(text, tag)
        }
    }

    override fun setQuietMode(on: Boolean) {
        store.updateSettings({ settings -> settings.copy(quietMode = on) })
    }

    override fun used(id: String) {
        // The kept phrase of this check-in with that id.
        var item: PhraseItem? = null
        for (phrase in store.phrases) {
            if (phrase.id == id && phrase.status == PhraseStatus.KEPT && phrase.source.id == checkInId) {
                item = phrase
                break
            }
        }
        if (item == null) {
            return
        }
        usedNotice = true
        // One tap, one win in the phrase's own language (an older phrase with none belongs to the active language):
        // the phrase as the learner has it, and where it came from.
        var language = item.language
        if (language.isEmpty()) {
            val active = store.activeLanguage
            if (active == null) {
                return
            }
            language = active
        }
        store.edit(language, withWin(services.today(), item.text, item.source.label))
        // The week's goal reached with this use: Gallito throws his confetti (once a week).
        if (goalReachedNow(services)) {
            confetti = confetti + 1
        }
        refresh()
    }

    override fun practiceAgain() {
        if (!over) {
            return
        }
        usedNotice = false
        begin()
    }

    override fun rate(rating: Int) {
        val prompt = ratingPrompt()
        if (prompt == null) {
            return
        }
        // A second tap on the answer already chosen takes the rating back; the question stays.
        if (takeBackRating(services, prompt, rating)) {
            refresh()
            return
        }
        // The rating is saved in the language of the check-in ("" when the check-in is gone).
        var language = ""
        val record = store.checkIn(checkInId)
        if (record != null) {
            language = record.language
        }
        // A number outside 1 to 4 is refused and the question stays.
        if (!saveRating(services, prompt, language, rating)) {
            return
        }
        // The question stays, with this answer chosen, until the learner leaves the page: another answer changes the
        // rating and a second tap on this one takes it back (review).
        refresh()
    }

    override fun skipRating() {
        if (ratingPrompt() == null) {
            return
        }
        ratingClosed = true
        refresh()
    }

    // The lines said so far and the words in the box live only here: a practice that began, or has words typed, and is
    // not over would start again. A finished talk is kept
    // while the learner goes elsewhere, but its results (kept phrases, real uses) are saved, so nothing of it is lost.
    override fun hasUnsavedProgress(): Boolean {
        if (over) {
            return false
        }
        return chat.isNotEmpty() || typed.isNotBlank()
    }

    override fun leave() {
        if (services.navigator.current is Route.Practice) {
            services.navigator.back()
        }
    }

    override fun finish() {
        if (services.navigator.current is Route.Practice) {
            services.terminate.finishTask()
        }
    }

    override fun keepTyped(text: String) {
        typed = text
    }

    // The screen is new (after Settings or a new window): the words the learner typed in the answer box go back into
    // it, as a new draft. The talk itself goes on where it was.
    override fun onAttached() {
        if (!over && draft.text != typed) {
            draft = PracticeDraft(typed, draft.serial + 1)
            refresh()
        }
    }

    // --- The state ---------------------------------------------------------------------------------------------------

    // The question "How well does this fit your life?" about the conversation, once at the end of the talk, with the
    // rating of the check-in's end chosen when there is one. Null when there is nothing to ask.
    private fun ratingPrompt(): RatingPrompt? {
        val current = conversation
        if (current == null) {
            return null
        }
        if (!over || ratingClosed || store.checkIn(checkInId) == null) {
            return null
        }
        return ratingPromptFor(store, RatingKind.CONVERSATION, checkInId, current.title)
    }

    // The profile of the language the check-in was made in (this talk practices that check-in, whatever language is
    // active now); the active profile when the check-in or that profile is gone.
    private fun profile(): Profile? {
        val record = store.checkIn(checkInId)
        if (record != null) {
            val profile = store.profileFor(record.language)
            if (profile != null) {
                return profile
            }
        }
        return store.profile
    }

    // The tag of the check-in's own language (null: no such check-in, or the phone does not know it).
    private fun voiceTag(): String? {
        val record = store.checkIn(checkInId)
        if (record == null) {
            return null
        }
        return voiceTagOf(store, record.language)
    }

    // The phone's speech engine became ready: the buttons and the mic say so.
    override fun phoneChanged() {
        refresh()
    }

    // Builds the state again. The parts are worked out in the order the screen's state lists them.
    private fun refresh() {
        val tag = voiceTag()
        var title = ""
        var partnerRole = ""
        val current = conversation
        if (current != null) {
            title = current.title
            partnerRole = current.partnerRole
        }
        // The learner's turn, while the talk goes on.
        var turn: YourTurn? = null
        val asked = expected
        if (asked != null && !over) {
            turn = YourTurn(asked.wanted, asked.line, repliesFor(asked.line.target))
        }
        val rating = ratingPrompt()
        var voiceAvailable = false
        var voiceStarting = false
        if (tag != null) {
            voiceAvailable = services.speaker.available(tag)
            voiceStarting = services.speaker.status(tag) == VoiceStatus.STARTING
        }
        val micOffered = practiceVoiceOffered(services, profile())
        val pack = practicePackOffer(services, profile())
        var packLanguage = ""
        val profile = profile()
        if (profile != null) {
            packLanguage = targetLanguageName(profile)
        }
        // The phrases of this check-in the learner kept.
        val kept = ArrayList<KeptPhrase>()
        for (phrase in store.phrases) {
            if (phrase.status == PhraseStatus.KEPT && phrase.source.kind == SourceKind.CHECK_IN &&
                phrase.source.id == checkInId) {
                kept.add(KeptPhrase(phrase.id, phrase.text))
            }
        }
        // What the keyword colors are found from: this check-in's phrases and the learner's other kept ones.
        val record = store.checkIn(checkInId)
        var language = ""
        if (record != null) {
            language = record.language
        }
        val highlights = highlightsFor(store, language, translation, checkInId)
        state = PracticeState(
            highlights = highlights,
            title = title,
            partnerRole = partnerRole,
            chat = chat,
            turn = turn,
            over = over,
            bigMoment = bigMoment,
            quietMode = store.settings.quietMode,
            voiceTag = tag,
            voiceAvailable = voiceAvailable,
            draft = draft,
            missing = translation == null,
            kept = kept,
            usedNotice = usedNotice,
            voiceOffered = micOffered,
            voice = voiceCapture.voice,
            voiceStarting = voiceStarting,
            pack = pack,
            packLanguage = packLanguage,
            rating = rating,
            confetti = confetti,
        )
    }

    // The chips for a turn whose expected text is [line]: the expected line; the other ways of saying the learner's
    // main message when this line holds one of them; and the phrases the learner kept that are in the line. Each text
    // once, in that order. Texts are compared with normalizeText (case and punctuation do not matter).
    private fun repliesFor(line: String): List<String> {
        val here = normalizeText(line)
        val replies = ArrayList<String>()
        replies.add(line)

        // The versions of the main message that have a text; all of them are offered when the line holds one.
        val versions = ArrayList<String>()
        val script = translation
        if (script != null) {
            for (version in script.versions) {
                if (version.target.isNotBlank()) {
                    versions.add(version.target)
                }
            }
        }
        var lineHoldsVersion = false
        for (version in versions) {
            if (here.contains(normalizeText(version))) {
                lineHoldsVersion = true
            }
        }
        if (lineHoldsVersion) {
            replies.addAll(versions)
        }

        // The kept phrases of the check-in's language (any language when the check-in is gone) that are in the line.
        var language = ""
        val record = store.checkIn(checkInId)
        if (record != null) {
            language = record.language
        }
        for (phrase in store.phrases) {
            if (phrase.status != PhraseStatus.KEPT || (language.isNotEmpty() && phrase.language != language)) {
                continue
            }
            var inLine = false
            for (version in phrase.versions) {
                if (here.contains(normalizeText(version.text))) {
                    inLine = true
                }
            }
            if (inLine) {
                replies.add(phrase.text)
            }
        }

        // Each text once, in the order it was first added.
        val distinct = ArrayList<String>()
        for (reply in replies) {
            if (!distinct.contains(reply)) {
                distinct.add(reply)
            }
        }
        return distinct
    }
}
