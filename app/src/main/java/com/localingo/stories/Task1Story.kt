package com.localingo.stories

// Task1Story.kt
//
// What this file does: it is the script of Task 1, a daily check-in to get ready for a conversation (Storyboard 1: a
// Sunday video call with a partner's parents). Sam, who speaks English and learns Mexican Spanish, says what is coming
// up; Gallito answers with what he understood, a practice talk, and the talk in Spanish. The lines are the old app's
// Demo replies for this story (English to Spanish). The lines a page shows are read in the phone's language from
// res/values/strings_stories.xml (stories/StoryWords.kt): what Sam says, what Gallito understood, the talk's title,
// the other person, the talk's lines and the meanings and tips of the key phrases; their English is the old app's,
// copied unchanged. The fields no page shows (what got in the way, Gallito's guesses, the setting, what the talk
// practices, the notes, grammar and culture) stay here in English, so every answer keeps the full shape of the real
// app's AI answer. The Spanish lines keep their accents and their opening question and exclamation marks: they are
// sample data in another language.
//
// How it fits: the Task 1 page (task1/Task1Page.kt) makes one FakeAi for each answer (understanding, then
// correctedUnderstanding after "Not quite", conversation and translation) and shows each answer as it comes. Its two
// phrase cards are the translation's first two key phrases, and its practice talk uses the translation's second and
// third lines (the partner's mother's question and Sam's answer). The microphone of the first page gives learnerSays.

import com.localingo.R

/**
 * The script of Task 1. An "object" has one instance; a page writes Task1Story.understanding. Each value is written
 * with get(): it is made again each time a page reads it, so its words are in the phone's language of that moment.
 */
object Task1Story {

    /** What Sam says on the check-in's first page (the page's example sentence, and what the microphone gives). */
    val learnerSays: String
        get() {
            return storyWords(R.string.story1_learner_says)
        }

    /** Gallito's first answer: what he understood. */
    val understanding: Understanding
        get() {
            return firstUnderstanding()
        }

    /**
     * Gallito's second try, when Sam says the first answer was "Not quite" (whatever the reason): later on the same
     * call, a hopeful maybe about the dates.
     */
    val correctedUnderstanding: Understanding
        get() {
            return secondUnderstanding()
        }

    /** Gallito's second answer: the practice talk. */
    val conversation: Conversation
        get() {
            return practiceTalk()
        }

    /** Gallito's third answer: the practice talk in Spanish. */
    val translation: Translation
        get() {
            return talkInSpanish()
        }

    // Makes Gallito's first answer, in the phone's language.
    private fun firstUnderstanding(): Understanding {
        return Understanding(
            context = storyWords(R.string.story1_understanding_context),
            intendedMessage = storyWords(R.string.story1_understanding_message),
            issue = "You wanted to thank them warmly and give an honest maybe about December, but you did not know how to say \"not certain yet, but it looks good\" in Spanish, so you only said thank you.",
            assumptions = listOf(
                "They invited you both to spend December with them in Mexico.",
                "You want to thank them first and leave the dates open.",
            ),
        )
    }

    // Makes Gallito's second try, in the phone's language.
    private fun secondUnderstanding(): Understanding {
        return Understanding(
            context = storyWords(R.string.story1_corrected_context),
            intendedMessage = storyWords(R.string.story1_corrected_message),
            issue = "The question came fast, and you did not know how to answer with a hopeful maybe in Spanish, so you said yes even though nothing is booked yet.",
            assumptions = listOf(
                "Your partner's mother asked the question in Spanish.",
                "You expect to know the dates on Friday.",
            ),
        )
    }

    // Makes the practice talk, in the phone's language (its lines are the same as the translated lines' meanings).
    private fun practiceTalk(): Conversation {
        return Conversation(
            title = storyWords(R.string.story1_talk_title),
            setting = "A Sunday video call with your partner's parents in Mexico.",
            partnerRole = storyWords(R.string.story1_talk_partner),
            turns = listOf(
                TalkLine(speaker = Speaker.LEARNER, text = storyWords(R.string.story1_line1_english)),
                TalkLine(speaker = Speaker.PARTNER, text = storyWords(R.string.story1_line2_english)),
                TalkLine(speaker = Speaker.LEARNER, text = storyWords(R.string.story1_line3_english)),
                TalkLine(speaker = Speaker.PARTNER, text = storyWords(R.string.story1_line4_english)),
                TalkLine(speaker = Speaker.LEARNER, text = storyWords(R.string.story1_line5_english)),
                TalkLine(speaker = Speaker.PARTNER, text = storyWords(R.string.story1_line6_english)),
            ),
            practicePoints = listOf(
                "thanking someone for an invitation",
                "saying \"not certain yet, but it looks good\"",
                "answering \"when will you know?\"",
            ),
        )
    }

    // Makes the practice talk in Spanish, with its meanings in the phone's language.
    private fun talkInSpanish(): Translation {
        return Translation(
            title = "Gracias por la invitación de diciembre",
            varietyUsed = "Mexican Spanish",
            lines = listOf(
                TranslatedLine(
                    speaker = Speaker.LEARNER,
                    english = storyWords(R.string.story1_line1_english),
                    spanish = "¡Muchas gracias por la invitación para diciembre!",
                    pronunciation = "¡MOO-chahs GRAH-syahs pohr lah een-bee-tah-SYOHN PAH-rah dee-SYEHM-breh!",
                    literal = "",
                    notes = "\"Muchas gracias\" = thank you so much.",
                ),
                TranslatedLine(
                    speaker = Speaker.PARTNER,
                    english = storyWords(R.string.story1_line2_english),
                    spanish = "Entonces, ¿ya es seguro que vienen?",
                    pronunciation = "ehn-TOHN-sehs, ¿yah ehs seh-GOO-roh keh BYEH-nehn?",
                    literal = "then, already is sure that come-you-all?",
                    notes = "\"Vienen\" is the ustedes form: she means both of you.",
                ),
                TranslatedLine(
                    speaker = Speaker.LEARNER,
                    english = storyWords(R.string.story1_line3_english),
                    spanish = "Todavía no es seguro, pero se ve bien.",
                    pronunciation = "toh-dah-BEE-ah noh ehs seh-GOO-roh, PEH-roh seh beh byehn.",
                    literal = "still not is sure, but itself sees well.",
                    notes = "\"Se ve bien\" = it looks good; it works for plans too.",
                ),
                TranslatedLine(
                    speaker = Speaker.PARTNER,
                    english = storyWords(R.string.story1_line4_english),
                    spanish = "¿Y cuándo lo van a saber?",
                    pronunciation = "¿ee KWAHN-doh loh BAHN ah sah-BEHR?",
                    literal = "and when it go-you-all to know?",
                    notes = "She asks both of you, with \"ustedes\": \"van a saber\" is the ustedes form, like \"vienen\" in her first question.",
                ),
                TranslatedLine(
                    speaker = Speaker.LEARNER,
                    english = storyWords(R.string.story1_line5_english),
                    spanish = "El viernes, creo. Les aviso.",
                    pronunciation = "el BYEHR-nehs, KREH-oh. lehs ah-BEE-soh.",
                    literal = "the friday, believe-I. to-you-all notify-I.",
                    notes = "\"Les aviso\" = I'll let you (all) know.",
                ),
                TranslatedLine(
                    speaker = Speaker.PARTNER,
                    english = storyWords(R.string.story1_line6_english),
                    spanish = "¡Perfecto! Esperamos verlos a los dos.",
                    pronunciation = "¡pehr-FEHK-toh! ehs-peh-RAH-mohs BEHR-lohs ah lohs dohs.",
                    literal = "",
                    notes = "\"Verlos a los dos\" = to see you both.",
                ),
            ),
            versions = listOf(
                SayItVersion(
                    level = SayItLevel.SIMPLE,
                    spanish = "Todavía no es seguro.",
                    pronunciation = "toh-dah-BEE-ah noh ehs seh-GOO-roh.",
                    tone = "neutral",
                    region = "general",
                ),
                SayItVersion(
                    level = SayItLevel.FULLER,
                    spanish = "Todavía no es seguro, pero se ve bien.",
                    pronunciation = "toh-dah-BEE-ah noh ehs seh-GOO-roh, PEH-roh seh beh byehn.",
                    tone = "polite",
                    region = "general",
                ),
            ),
            keyPhrases = listOf(
                KeyPhrase(
                    spanish = "Todavía no es seguro, pero se ve bien.",
                    meaning = storyWords(R.string.story1_phrase1_meaning),
                    usage = storyWords(R.string.story1_phrase1_usage),
                    function = "give a hopeful maybe",
                    tone = "neutral",
                    region = "general",
                ),
                KeyPhrase(
                    spanish = "¿Y cuándo lo van a saber?",
                    meaning = storyWords(R.string.story1_phrase2_meaning),
                    usage = storyWords(R.string.story1_phrase2_usage),
                    function = "understand a follow-up question",
                    tone = "casual",
                    region = "general",
                ),
                KeyPhrase(
                    spanish = "El viernes, creo.",
                    meaning = storyWords(R.string.story1_phrase3_meaning),
                    usage = storyWords(R.string.story1_phrase3_usage),
                    function = "give a likely time",
                    tone = "casual",
                    region = "general",
                ),
                KeyPhrase(
                    spanish = "Les aviso.",
                    meaning = storyWords(R.string.story1_phrase4_meaning),
                    usage = storyWords(R.string.story1_phrase4_usage),
                    function = "promise to follow up",
                    tone = "neutral",
                    region = "Latin America",
                ),
            ),
            grammarPoints = listOf(
                GrammarPoint(
                    point = "todavía no = not yet",
                    explanation = "Put \"todavía no\" before the verb to say \"not yet\".",
                    example = "Todavía no es seguro.",
                ),
                GrammarPoint(
                    point = "se ve + adjective",
                    explanation = "\"Se ve bien\" means \"it looks good\", for things and for plans.",
                    example = "Se ve bien.",
                ),
                GrammarPoint(
                    point = "les for a group",
                    explanation = "In Latin America, \"les\" speaks to a group, both friendly and polite.",
                    example = "Les aviso.",
                ),
            ),
            cultureNotes = listOf(
                "Thanking the parents first, before any answer about dates, is a warm and polite way to start.",
            ),
        )
    }
}
