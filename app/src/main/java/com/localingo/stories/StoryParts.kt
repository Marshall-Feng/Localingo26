package com.localingo.stories

// StoryParts.kt
//
// What this file does: it gives the shapes of what Gallito answers in a scripted story. The demo has no real language
// model: each task follows a fixed story, and each answer is one of these plain data classes, filled in a story file.
// They are the four kinds of answer the old app's AI steps gave:
//  - Understanding: what Gallito understood from the learner's sentence (the check-in's first step).
//  - Conversation: a short practice talk between the learner and the other person.
//  - Translation: the same talk in Spanish, with how to say it, its key phrases and a few grammar points.
//  - PhraseSet: three phrases for a place (Task 2).
// The stories are English to Spanish (the sample learner Sam speaks English and learns Mexican Spanish). The pages show
// only some fields of each answer (for example a phrase's Spanish words, meaning and tone); the others are kept so that
// every answer has the full shape of the real app's AI answer. The fields a page shows are in the phone's language
// (English, Spanish or Chinese; StoryWords.kt), so a line's "english" field holds its meaning in that language.
//
// How it fits: Task1Story.kt, Task2Story.kt and Task3Story.kt fill these shapes with Sam's lines; FakeAi gives them
// back one after another; the task pages show them.

/** One answer of Gallito in a story. "sealed" means every kind of answer is listed in this file. */
sealed interface AiReply

/**
 * What Gallito understood from the learner's sentence: the situation ([context]), what the learner wanted to say
 * ([intendedMessage]), what got in the way ([issue]) and what Gallito guessed ([assumptions]), which the learner can
 * correct.
 */
data class Understanding(
    val context: String,
    val intendedMessage: String,
    val issue: String,
    val assumptions: List<String>,
) : AiReply

/** Who says a line of a practice talk: the learner, or the other person. */
enum class Speaker {
    LEARNER,
    PARTNER,
}

/** One line of a practice talk: who says it ([speaker]) and what ([text], in the phone's language). */
data class TalkLine(
    val speaker: Speaker,
    val text: String,
)

/**
 * A short practice talk: its [title], where it happens ([setting]), who the other person is ([partnerRole]), its
 * lines ([turns], in the phone's language) and what it practices ([practicePoints]).
 */
data class Conversation(
    val title: String,
    val setting: String,
    val partnerRole: String,
    val turns: List<TalkLine>,
    val practicePoints: List<String>,
) : AiReply

/**
 * One line of the talk in both languages: who says it ([speaker]), the [english] line (its meaning in the phone's
 * language; the name is the real app's), the [spanish] line, how to say it ([pronunciation]), a word-for-word version
 * ([literal], may be empty) and a short note ([notes], may be empty).
 */
data class TranslatedLine(
    val speaker: Speaker,
    val english: String,
    val spanish: String,
    val pronunciation: String,
    val literal: String,
    val notes: String,
)

/** How full a way to say the key answer is: the short, simple one, or the fuller one. */
enum class SayItLevel {
    SIMPLE,
    FULLER,
}

/**
 * One way to say the key answer: its [level] (simple or fuller), the [spanish] words, how to say them
 * ([pronunciation]), their [tone] and where they are used ([region]).
 */
data class SayItVersion(
    val level: SayItLevel,
    val spanish: String,
    val pronunciation: String,
    val tone: String,
    val region: String,
)

/**
 * A phrase worth keeping from the talk: the [spanish] words, their [meaning] in the phone's language, when to use them
 * ([usage]), what they do ([function]), their [tone] and where they are used ([region]).
 */
data class KeyPhrase(
    val spanish: String,
    val meaning: String,
    val usage: String,
    val function: String,
    val tone: String,
    val region: String,
)

/** A short grammar point: its name ([point]), a one-line [explanation] and an [example] in Spanish. */
data class GrammarPoint(
    val point: String,
    val explanation: String,
    val example: String,
)

/**
 * The practice talk in Spanish: its [title], the Spanish it uses ([varietyUsed]), its [lines], two [versions] of the
 * key answer, its [keyPhrases], [grammarPoints] and [cultureNotes].
 */
data class Translation(
    val title: String,
    val varietyUsed: String,
    val lines: List<TranslatedLine>,
    val versions: List<SayItVersion>,
    val keyPhrases: List<KeyPhrase>,
    val grammarPoints: List<GrammarPoint>,
    val cultureNotes: List<String>,
) : AiReply

/**
 * A phrase for a place: the [spanish] words, their [meaning] in the phone's language, when to use them ([usage]), how
 * to say them ([pronunciation]), what they do ([function]) and their [tone].
 */
data class Phrase(
    val spanish: String,
    val meaning: String,
    val usage: String,
    val pronunciation: String,
    val function: String,
    val tone: String,
)

/** Three phrases for a place, with the set's [title]. */
data class PhraseSet(
    val title: String,
    val phrases: List<Phrase>,
) : AiReply
