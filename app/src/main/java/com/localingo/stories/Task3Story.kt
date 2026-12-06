package com.localingo.stories

// Task3Story.kt
//
// What this file does: it is the script of Task 3, a missed moment saved by voice and practiced (Storyboard 3: a hotel
// front desk, a guest who asks whether the driver can come earlier). Sam taps the record key and says what they
// wanted to say. The first time, the pretend recording mishears one word ("tonight" comes out as "to fight", the
// planted error the learner is meant to catch); said again, the words are right. Gallito then answers with the talk
// in Spanish, and the page picks from it the short line Sam tries to say. The note is listed under the title "Driver
// booking". The Spanish answer is the old app's Demo reply for this story (English to Spanish). The words a page shows
// (what the record key hears, the note's title, the talk's lines and the meanings and tips of the key phrases) are
// read in the phone's language from res/values/strings_stories.xml (stories/StoryWords.kt), their English copied
// unchanged; the notes, grammar and culture no page shows stay here in English. The Spanish lines keep their accents
// and their opening question and exclamation marks: they are sample data in another language.
//
// How it fits: the check-in's Tell (on the Task 1 page, task1/Task1Page.kt) gives [Task3Story.heardWords] to its
// microphone while "Couldn't say it" is chosen; the Task 3 page (task3/) gives [Task3Story.learnerSays] to the
// microphone of "Check Notes", makes a FakeAi with [Task3Story.replies], and shows [Task3Story.noteTitle] in the past
// notes.

import com.localingo.R

/**
 * The script of Task 3. An "object" has one instance; a page writes Task3Story.learnerSays. Each value is written
 * with get(): it is made again each time a page reads it, so its words are in the phone's language of that moment.
 */
object Task3Story {

    /**
     * What the pretend recording hears the first time Sam taps the record key: the sentence with one word misheard
     * ("to fight" for "tonight"). Gallito does not point it out; the learner finds it on "Check Notes".
     */
    val heardWords: String
        get() {
            return storyWords(R.string.story3_heard_words)
        }

    /** What Sam says into the microphone, heard right (when Sam says it again on "Check Notes"). */
    val learnerSays: String
        get() {
            return storyWords(R.string.story3_learner_says)
        }

    /** The note's short title in the past notes. */
    val noteTitle: String
        get() {
            return storyWords(R.string.story3_note_title)
        }

    /**
     * Gallito's answer when the note is saved: the practice talk in Spanish, with two ways to say the key answer. The
     * "Try to say" step shows its simple way ("Si, si confirma esta noche.") with its meaning in the phone's language.
     */
    val translation: Translation
        get() {
            return Translation(
                title = "Un chofer más temprano mañana",
                varietyUsed = "Mexican Spanish",
                lines = listOf(
                    TranslatedLine(
                        speaker = Speaker.LEARNER,
                        english = storyWords(R.string.story3_line1_english),
                        spanish = "Buenas tardes, ¿en qué le puedo ayudar?",
                        pronunciation = "BWEH-nahs TAHR-dehs, ¿ehn keh leh PWEH-doh ah-yoo-DAHR?",
                        literal = "good afternoons, in what you can-I help?",
                        notes = "\"Le\" is the polite usted form, right for a guest.",
                    ),
                    TranslatedLine(
                        speaker = Speaker.PARTNER,
                        english = storyWords(R.string.story3_line2_english),
                        spanish = "¿Puede venir el chofer más temprano mañana?",
                        pronunciation = "¿PWEH-deh beh-NEER el choh-FEHR mahs tehm-PRAH-noh mah-NYAH-nah?",
                        literal = "can come the driver more early tomorrow?",
                        notes = "\"Chofer\" is the usual word for a driver in Mexico.",
                    ),
                    TranslatedLine(
                        speaker = Speaker.LEARNER,
                        english = storyWords(R.string.story3_line3_english),
                        spanish = "Sí, si confirma esta noche.",
                        pronunciation = "see, see kohn-FEER-mah EHS-tah NOH-cheh.",
                        literal = "yes, if confirm-you this night.",
                        notes = "\"Sí\" with an accent is yes; \"si\" without one is if.",
                    ),
                    TranslatedLine(
                        speaker = Speaker.PARTNER,
                        english = storyWords(R.string.story3_line4_english),
                        spanish = "Muy bien, entonces lo confirmo ahora. A las siete, por favor.",
                        pronunciation = "mwee byehn, ehn-TOHN-sehs loh kohn-FEER-moh ah-OH-rah. ah lahs SYEH-teh, pohr fah-BOHR.",
                        literal = "",
                        notes = "\"A las siete\" = at seven.",
                    ),
                    TranslatedLine(
                        speaker = Speaker.LEARNER,
                        english = storyWords(R.string.story3_line5_english),
                        spanish = "Perfecto. El chofer estará aquí a las siete.",
                        pronunciation = "pehr-FEHK-toh. el choh-FEHR ehs-tah-RAH ah-KEE ah lahs SYEH-teh.",
                        literal = "",
                        notes = "\"Estará\" = will be.",
                    ),
                    TranslatedLine(
                        speaker = Speaker.PARTNER,
                        english = storyWords(R.string.story3_line6_english),
                        spanish = "Muchas gracias.",
                        pronunciation = "MOO-chahs GRAH-syahs.",
                        literal = "",
                        notes = "",
                    ),
                ),
                versions = listOf(
                    SayItVersion(
                        level = SayItLevel.SIMPLE,
                        spanish = "Sí, si confirma esta noche.",
                        pronunciation = "see, see kohn-FEER-mah EHS-tah NOH-cheh.",
                        tone = "polite",
                        region = "general",
                    ),
                    SayItVersion(
                        level = SayItLevel.FULLER,
                        spanish = "Sí, el chofer puede venir más temprano si confirma esta noche.",
                        pronunciation = "see, el choh-FEHR PWEH-deh beh-NEER mahs tehm-PRAH-noh see kohn-FEER-mah EHS-tah NOH-cheh.",
                        tone = "polite",
                        region = "general",
                    ),
                ),
                keyPhrases = listOf(
                    KeyPhrase(
                        spanish = "Sí, si confirma esta noche.",
                        meaning = storyWords(R.string.story3_phrase1_meaning),
                        usage = storyWords(R.string.story3_phrase1_usage),
                        function = "say yes with a condition",
                        tone = "polite",
                        region = "general",
                    ),
                    KeyPhrase(
                        spanish = "¿Puede venir el chofer más temprano mañana?",
                        meaning = storyWords(R.string.story3_phrase2_meaning),
                        usage = storyWords(R.string.story3_phrase2_usage),
                        function = "understand a request",
                        tone = "polite",
                        region = "general",
                    ),
                    KeyPhrase(
                        spanish = "¿en qué le puedo ayudar?",
                        meaning = storyWords(R.string.story3_phrase3_meaning),
                        usage = storyWords(R.string.story3_phrase3_usage),
                        function = "offer help",
                        tone = "polite",
                        region = "general",
                    ),
                    KeyPhrase(
                        spanish = "estará aquí a las siete",
                        meaning = storyWords(R.string.story3_phrase4_meaning),
                        usage = storyWords(R.string.story3_phrase4_usage),
                        function = "confirm a time",
                        tone = "neutral",
                        region = "general",
                    ),
                ),
                grammarPoints = listOf(
                    GrammarPoint(
                        point = "sí and si",
                        explanation = "\"Sí\" (yes) has an accent; \"si\" (if) has none.",
                        example = "Sí, si confirma esta noche.",
                    ),
                    GrammarPoint(
                        point = "si + present tense",
                        explanation = "After \"si\" (if), use the present tense, as in English.",
                        example = "si confirma esta noche",
                    ),
                ),
                cultureNotes = listOf(
                    "At a hotel desk in Mexico, \"usted\" is the safe choice with every guest.",
                ),
            )
        }

    /** Gallito's answers in the order the missed moment asks for them: one, the practice. */
    val replies: List<AiReply>
        get() {
            return listOf(translation)
        }
}
