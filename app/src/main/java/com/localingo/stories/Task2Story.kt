package com.localingo.stories

// Task2Story.kt
//
// What this file does: it is the script of Task 2, phrases at a place (Storyboard 2: at the gym). Sam goes to the gym
// three mornings a week and picks what fits today: "Chat with friends" or "Ask about machines" (the two kinds of talk
// in Sam's profile). Each gives three Spanish phrases; "Different ones" gives another set of the same kind of talk,
// and again another, so every set fits what Sam chose at the gym. The first set of each choice is the old app's Demo
// reply for this story (English to Spanish); the "Different ones" sets were written for this demo. The
// words a page shows (each set's title, each phrase's meaning and when to use it) are read in the phone's language
// from res/values/strings_stories.xml (stories/StoryWords.kt), their English copied unchanged; the Spanish phrases,
// how to say them, what they do and their tone stay here. The Spanish lines keep their accents and their opening
// question and exclamation marks: they are sample data in another language.
//
// How it fits: the Task 2 page makes a FakeAi with the replies of the choice Sam taps ([Task2Story.chatReplies] or
// [Task2Story.machineReplies]) and asks it again for each "Different ones".

import com.localingo.R

/**
 * The script of Task 2. An "object" has one instance; a page writes Task2Story.chatWithFriends. Each value is written
 * with get(): it is made again each time a page reads it, so its words are in the phone's language of that moment.
 */
object Task2Story {

    /** The set for "Chat with friends". */
    val chatWithFriends: PhraseSet
        get() {
            return PhraseSet(
                title = storyWords(R.string.story2_chat_title),
                phrases = listOf(
                    Phrase(
                        spanish = "¿Cuántas series te faltan?",
                        meaning = storyWords(R.string.story2_chat_1_meaning),
                        usage = storyWords(R.string.story2_chat_1_usage),
                        pronunciation = "¿KWAHN-tahs SEH-ryehs teh FAHL-tahn?",
                        function = "ask a friend",
                        tone = "casual",
                    ),
                    Phrase(
                        spanish = "¡Vamos, dos más!",
                        meaning = storyWords(R.string.story2_chat_2_meaning),
                        usage = storyWords(R.string.story2_chat_2_usage),
                        pronunciation = "¡BAH-mohs, dohs mahs!",
                        function = "cheer someone on",
                        tone = "casual",
                    ),
                    Phrase(
                        spanish = "¿Entrenamos juntos el jueves?",
                        meaning = storyWords(R.string.story2_chat_3_meaning),
                        usage = storyWords(R.string.story2_chat_3_usage),
                        pronunciation = "¿ehn-treh-NAH-mohs HOON-tohs el HWEH-behs?",
                        function = "make a plan",
                        tone = "casual",
                    ),
                ),
            )
        }

    /** The set for "Ask about machines". */
    val askAboutMachines: PhraseSet
        get() {
            return PhraseSet(
                title = storyWords(R.string.story2_machines_title),
                phrases = listOf(
                    Phrase(
                        spanish = "¿Está libre esta máquina?",
                        meaning = storyWords(R.string.story2_machines_1_meaning),
                        usage = storyWords(R.string.story2_machines_1_usage),
                        pronunciation = "¿ehs-TAH LEE-breh EHS-tah MAH-kee-nah?",
                        function = "ask if it is free",
                        tone = "polite",
                    ),
                    Phrase(
                        spanish = "¿Cómo se ajusta el asiento?",
                        meaning = storyWords(R.string.story2_machines_2_meaning),
                        usage = storyWords(R.string.story2_machines_2_usage),
                        pronunciation = "¿KOH-moh seh ah-HOOS-tah el ah-SYEHN-toh?",
                        function = "ask how something works",
                        tone = "neutral",
                    ),
                    Phrase(
                        spanish = "¿Me enseñas a usarla?",
                        meaning = storyWords(R.string.story2_machines_3_meaning),
                        usage = storyWords(R.string.story2_machines_3_usage),
                        pronunciation = "¿meh ehn-SEH-nyahs ah oo-SAHR-lah?",
                        function = "ask to be shown",
                        tone = "casual",
                    ),
                ),
            )
        }

    /** The set of the first "Different ones" after "Chat with friends": more small talk with friends at the gym. */
    val chatSmallTalk: PhraseSet
        get() {
            return PhraseSet(
                title = storyWords(R.string.story2_smalltalk_title),
                phrases = listOf(
                    Phrase(
                        spanish = "¿Qué tal el entrenamiento hoy?",
                        meaning = storyWords(R.string.story2_smalltalk_1_meaning),
                        usage = storyWords(R.string.story2_smalltalk_1_usage),
                        pronunciation = "¿keh tahl el ehn-treh-nah-MYEHN-toh oy?",
                        function = "start a chat",
                        tone = "casual",
                    ),
                    Phrase(
                        spanish = "¡Te veo más fuerte!",
                        meaning = storyWords(R.string.story2_smalltalk_2_meaning),
                        usage = storyWords(R.string.story2_smalltalk_2_usage),
                        pronunciation = "¡teh BEH-oh mahs FWEHR-teh!",
                        function = "give a compliment",
                        tone = "casual",
                    ),
                    Phrase(
                        spanish = "¿Siempre vienes por la mañana?",
                        meaning = storyWords(R.string.story2_smalltalk_3_meaning),
                        usage = storyWords(R.string.story2_smalltalk_3_usage),
                        pronunciation = "¿SYEHM-preh BYEH-nehs pohr lah mah-NYAH-nah?",
                        function = "ask about a routine",
                        tone = "casual",
                    ),
                ),
            )
        }

    /** The set of the second "Different ones" after "Chat with friends": chatting during and after the workout. */
    val chatAfterTheWorkout: PhraseSet
        get() {
            return PhraseSet(
                title = storyWords(R.string.story2_workout_title),
                phrases = listOf(
                    Phrase(
                        spanish = "¿Qué te toca hoy, pierna o brazo?",
                        meaning = storyWords(R.string.story2_workout_1_meaning),
                        usage = storyWords(R.string.story2_workout_1_usage),
                        pronunciation = "¿keh teh TOH-kah oy, PYEHR-nah oh BRAH-soh?",
                        function = "ask about a workout",
                        tone = "casual",
                    ),
                    Phrase(
                        spanish = "Estoy muerto, pero vale la pena.",
                        meaning = storyWords(R.string.story2_workout_2_meaning),
                        usage = storyWords(R.string.story2_workout_2_usage),
                        pronunciation = "ehs-TOY MWEHR-toh, PEH-roh BAH-leh lah PEH-nah.",
                        function = "share how you feel",
                        tone = "casual",
                    ),
                    Phrase(
                        spanish = "¡Buen trabajo hoy! Nos vemos el lunes.",
                        meaning = storyWords(R.string.story2_workout_3_meaning),
                        usage = storyWords(R.string.story2_workout_3_usage),
                        pronunciation = "¡bwehn trah-BAH-hoh oy! nohs BEH-mohs el LOO-nehs.",
                        function = "say goodbye",
                        tone = "casual",
                    ),
                ),
            )
        }

    /** The set of the first "Different ones" after "Ask about machines": sharing a machine. */
    val shareAMachine: PhraseSet
        get() {
            return PhraseSet(
                title = storyWords(R.string.story2_share_title),
                phrases = listOf(
                    Phrase(
                        spanish = "¿Te falta mucho en esta máquina?",
                        meaning = storyWords(R.string.story2_share_1_meaning),
                        usage = storyWords(R.string.story2_share_1_usage),
                        pronunciation = "¿teh FAHL-tah MOO-choh ehn EHS-tah MAH-kee-nah?",
                        function = "ask when it is free",
                        tone = "casual",
                    ),
                    Phrase(
                        spanish = "¿Puedo hacer una serie mientras descansas?",
                        meaning = storyWords(R.string.story2_share_2_meaning),
                        usage = storyWords(R.string.story2_share_2_usage),
                        pronunciation = "¿PWEH-doh ah-SEHR OO-nah SEH-ryeh MYEHN-trahs dehs-KAHN-sahs?",
                        function = "ask to share",
                        tone = "polite",
                    ),
                    Phrase(
                        spanish = "Claro, nos turnamos.",
                        meaning = storyWords(R.string.story2_share_3_meaning),
                        usage = storyWords(R.string.story2_share_3_usage),
                        pronunciation = "KLAH-roh, nohs toor-NAH-mohs.",
                        function = "offer to share",
                        tone = "casual",
                    ),
                ),
            )
        }

    /** The set of the second "Different ones" after "Ask about machines": more questions about the machines. */
    val moreAboutMachines: PhraseSet
        get() {
            return PhraseSet(
                title = storyWords(R.string.story2_more_title),
                phrases = listOf(
                    Phrase(
                        spanish = "¿Cuánto peso le pongo?",
                        meaning = storyWords(R.string.story2_more_1_meaning),
                        usage = storyWords(R.string.story2_more_1_usage),
                        pronunciation = "¿KWAHN-toh PEH-soh leh POHN-goh?",
                        function = "ask for advice",
                        tone = "casual",
                    ),
                    Phrase(
                        spanish = "Perdón, ¿esta máquina funciona?",
                        meaning = storyWords(R.string.story2_more_2_meaning),
                        usage = storyWords(R.string.story2_more_2_usage),
                        pronunciation = "pehr-DOHN, ¿EHS-tah MAH-kee-nah foon-SYOH-nah?",
                        function = "ask about a problem",
                        tone = "polite",
                    ),
                    Phrase(
                        spanish = "Ya terminé, toda tuya.",
                        meaning = storyWords(R.string.story2_more_3_meaning),
                        usage = storyWords(R.string.story2_more_3_usage),
                        pronunciation = "yah tehr-mee-NEH, TOH-dah TOO-yah.",
                        function = "hand over a machine",
                        tone = "casual",
                    ),
                ),
            )
        }

    /** The two choices at the gym, as Sam's profile names them: the titles of their first sets. */
    val choices: List<String>
        get() {
            return listOf(chatWithFriends.title, askAboutMachines.title)
        }

    /** Gallito's answers after "Chat with friends", then after each "Different ones". */
    val chatReplies: List<AiReply>
        get() {
            return listOf(chatWithFriends, chatSmallTalk, chatAfterTheWorkout)
        }

    /** Gallito's answers after "Ask about machines", then after each "Different ones". */
    val machineReplies: List<AiReply>
        get() {
            return listOf(askAboutMachines, shareAMachine, moreAboutMachines)
        }
}
