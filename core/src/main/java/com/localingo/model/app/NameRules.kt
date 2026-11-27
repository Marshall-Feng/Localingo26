package com.localingo.model.app

// NameRules.kt
//
// What this file does: it holds the rules for the texts a learner types into their profile: a name (a language, a
// variety, a role, a place type), a goal, and the texts of a real-world win. The profile is sent with every prompt, so
// a name may hold only letters, spaces and - ( ) ' . (at most 40 characters): an address or a line of markup can never
// be entered as a language, a role or a place.
//
// How it fits: the profile edits (ProfileEdits.kt) check every text with these rules before it goes in; a screen asks
// nameProblem or goalProblem to say in plain words what to fix.

/** What is wrong with a name or a goal: see nameProblem and goalProblem. */
enum class NameProblem { EMPTY, TOO_LONG, BAD_CHARACTERS }

// The longest name, and the shape of one: it starts with a letter and goes on with letters, marks, spaces and
// - ( ) ' . In the pattern, \p{L} is a letter of any script and \p{M} a combining mark; {0,39} allows up to 39 more
// characters after the first.
private const val MAX_NAME: Int = 40
private val NAME: Regex = Regex("[\\p{L}\\p{M}][\\p{L}\\p{M} ()'.-]{0,${MAX_NAME - 1}}")

// The longest goal, and the characters a goal may not have. Line breaks and tabs are turned into spaces before the
// check, so what is left to refuse is the other control characters (\p{Cc}) and the marks that structure a prompt or a
// page. The braces are escaped so that the pattern means the same in Java's regular expressions and in Android's.
private const val MAX_GOAL: Int = 120
private val BAD_GOAL_CHARACTER: Regex = Regex("[\\p{Cc}#\\{\\}<>`]")

// The longest phrase and context of a real-world win.
private const val MAX_WIN_TEXT: Int = 200

// One or more white space characters in a row (spaces, tabs, line breaks).
private val WHITE_SPACE: Regex = Regex("\\s+")

/** [text] with its ends trimmed and every run of spaces, tabs and line breaks made one space. */
internal fun tidy(text: String): String {
    return text.trim().replace(WHITE_SPACE, " ")
}

/**
 * What is wrong with [text] as a name (a language, a variety, a role or a place type), or null when it is a name. The
 * text is tidied first (ends trimmed, runs of spaces made one), as the edits do.
 */
fun nameProblem(text: String): NameProblem? {
    val name = tidy(text)
    if (name.isEmpty()) {
        return NameProblem.EMPTY
    }
    if (name.length > MAX_NAME) {
        return NameProblem.TOO_LONG
    }
    if (!NAME.matches(name)) {
        return NameProblem.BAD_CHARACTERS
    }
    return null
}

/** [text] as a name, tidied. Throws IllegalArgumentException, starting with [field], when it is not one. */
internal fun validName(field: String, text: String): String {
    val problem = nameProblem(text)
    if (problem == NameProblem.EMPTY) {
        throw IllegalArgumentException("$field is empty")
    }
    if (problem == NameProblem.TOO_LONG) {
        throw IllegalArgumentException("$field is longer than $MAX_NAME characters")
    }
    if (problem == NameProblem.BAD_CHARACTERS) {
        throw IllegalArgumentException("$field has other characters than letters, spaces and - ( ) ' .")
    }
    return tidy(text)
}

/**
 * What is wrong with [text] as a goal, or null when it is one: empty, longer than 120 characters, or holding a control
 * character or one of # { } < > ` (after line breaks and tabs are made spaces). It reuses NameProblem for the three
 * cases (the word "name" in the type's name is only about where it began).
 */
fun goalProblem(text: String): NameProblem? {
    val goal = tidy(text)
    if (goal.isEmpty()) {
        return NameProblem.EMPTY
    }
    if (goal.length > MAX_GOAL) {
        return NameProblem.TOO_LONG
    }
    if (BAD_GOAL_CHARACTER.containsMatchIn(goal)) {
        return NameProblem.BAD_CHARACTERS
    }
    return null
}

/** A goal as the learner typed it, tidied. Throws IllegalArgumentException, starting with "goal", when it is not one. */
internal fun goalText(text: String): String {
    val problem = goalProblem(text)
    if (problem == NameProblem.EMPTY) {
        throw IllegalArgumentException("goal is empty")
    }
    if (problem == NameProblem.TOO_LONG) {
        throw IllegalArgumentException("goal is longer than $MAX_GOAL characters")
    }
    if (problem == NameProblem.BAD_CHARACTERS) {
        throw IllegalArgumentException("goal has a character that is not allowed (a control character or # { } < > `)")
    }
    return tidy(text)
}

/**
 * The text of an entry to remove, tidied. Only emptiness is refused (IllegalArgumentException starting with [field]):
 * an entry that came from somewhere else (the profile update adds places too) can always be removed.
 */
internal fun textToRemove(field: String, text: String): String {
    val tidied = tidy(text)
    if (tidied.isEmpty()) {
        throw IllegalArgumentException("$field is empty")
    }
    return tidied
}

/**
 * A phrase or a context of a real-world win, tidied and cut to MAX_WIN_TEXT characters. It comes from the app (the
 * phrase the learner used, the title of the conversation), not from a text box, so it is shortened and not refused.
 */
internal fun winText(text: String): String {
    return tidy(text).take(MAX_WIN_TEXT)
}
