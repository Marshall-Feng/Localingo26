package com.localingo.controller.core

// VoiceOffers.kt
//
// What this file does: it decides whether a screen offers the mic, or offers to get a speech pack instead. The mic
// listens in the learner's OWN language for the check-in (what they wanted to say), and in the
// language being learned in the practice chat (what they say to Gallito). It is offered only when the learner switched
// the voice data source on in the profile AND the phone has an on-device recognizer for that language. When the
// recognizer lacks the language's speech pack, the screens offer to get it instead (PackOffer).
//
// How it fits: Today, the check-in and the practice use these functions, so the screens never disagree. The
// language tags come from LanguageTags.kt; the phone's recognizer is the SpeechInput port.

import com.localingo.ai.framework.Profile
import com.localingo.model.app.dataSourceOn

/**
 * The speech pack of a language as a screen offers it, in place of the mic:
 * - NONE: nothing;
 * - GET: a button to get it (the phone can fetch it, or the learner can add it in the phone's speech settings);
 * - GETTING: "getting it" while the phone works;
 * - INTERNET_OFF: the phone could fetch it but the Settings switch "Use the internet" is off: the screen says to turn
 *   it on, or to type.
 */
enum class PackOffer { NONE, GET, GETTING, INTERNET_OFF }

/**
 * The offer for the language [tag] (null: the language has no tag, nothing is offered), from what the phone says about
 * its speech pack. A pack that can be had is GET only while the internet is allowed: fetching it is a download, and the
 * app starts none while the switch is off.
 */
fun packOfferFor(services: AppServices, tag: String?): PackOffer {
    if (tag == null) {
        return PackOffer.NONE
    }
    val availability = services.speechInput.availability(tag)
    if (availability == SpeechAvailability.CAN_GET_PACK) {
        if (services.store.settings.internetAllowed) {
            return PackOffer.GET
        }
        return PackOffer.INTERNET_OFF
    }
    if (availability == SpeechAvailability.GETTING_PACK) {
        return PackOffer.GETTING
    }
    return PackOffer.NONE
}

/**
 * The speech pack card's button. While the Settings switch "Use the internet" is off the button reads "Turn on the
 * internet" and a tap turns the switch on, nothing more; the card then offers the pack, and a second tap fetches it. With the switch on, the phone is asked for
 * the speech pack of [tag] when it can get it. A call for a language whose pack is there, is being fetched, or cannot
 * be fetched does nothing, so a second tap while the phone works is harmless.
 */
fun getSpeechPack(services: AppServices, tag: String?) {
    if (!services.store.settings.internetAllowed) {
        services.setInternetAllowed(true)
        return
    }
    if (tag != null && services.speechInput.availability(tag) == SpeechAvailability.CAN_GET_PACK) {
        services.speechInput.getPack(tag)
    }
}

/**
 * The speech pack offer of the check-in: voice notes on (the check-in has no mic without them) and the pack of the
 * learner's own language. NONE when there is no [profile] yet.
 */
fun voicePackOffer(services: AppServices, profile: Profile?): PackOffer {
    if (profile == null || !dataSourceOn(profile, "voice_notes")) {
        return PackOffer.NONE
    }
    return packOfferFor(services, ownLanguageTag(profile))
}

/** The speech pack offer of the practice chat: voice on, quiet mode off, and the pack of the language being learned. */
fun practicePackOffer(services: AppServices, profile: Profile?): PackOffer {
    if (profile == null || !dataSourceOn(profile, "voice_notes") || services.store.settings.quietMode) {
        return PackOffer.NONE
    }
    return packOfferFor(services, targetLanguageTag(profile))
}

/**
 * True when the mic is offered for what the learner wants to say in their own language (the check-in, a note): voice
 * on and a recognizer.
 */
fun voiceOffered(services: AppServices, profile: Profile?): Boolean {
    if (profile == null || !dataSourceOn(profile, "voice_notes")) {
        return false
    }
    val tag = ownLanguageTag(profile)
    if (tag == null) {
        return false
    }
    return services.speechInput.available(tag)
}

/**
 * True when the mic is offered in the practice chat: voice on, quiet mode off and a recognizer for the language being
 * learned.
 */
fun practiceVoiceOffered(services: AppServices, profile: Profile?): Boolean {
    if (profile == null || !dataSourceOn(profile, "voice_notes") || services.store.settings.quietMode) {
        return false
    }
    val tag = targetLanguageTag(profile)
    if (tag == null) {
        return false
    }
    return services.speechInput.available(tag)
}
