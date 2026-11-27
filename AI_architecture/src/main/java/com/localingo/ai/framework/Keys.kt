package com.localingo.ai.framework

// Keys.kt
//
// What this file does: it says how the AI module reaches the learner's own API keys (the Keys port), and how a key the
// learner pasted is checked before it is used: its shape here, and the answer of connecting it (KeyCheck, KeyProblem).
//
// How it fits: the module never stores a key itself. The app gives it a Keys object that keeps the keys encrypted, only
// on the phone. ModelRegistry (connect, disconnect) and the online writers use it. A key is never logged, never written
// into a record or a message, never exported, and can be removed in Settings.

/** The app's encrypted store of keys, one for each provider ("groq", "gemini", "openrouter"). */
interface Keys {
    /** The key of [provider], or null when there is none. */
    fun get(provider: String): String?

    /** Keeps [key] for [provider], in place of an older one. */
    fun put(provider: String, key: String)

    /** Forgets the key of [provider]. */
    fun remove(provider: String)
}

/** Why a key was not accepted when the learner connected it. The app has a sentence for each. */
enum class KeyProblem {
    /** The field was empty. */
    EMPTY,

    /** The text is not shaped like a key (too short, too long, a space, an address, odd characters). */
    MALFORMED,

    /** The provider refused the key (a wrong, revoked or not yet active one). */
    REFUSED,

    /** There was no connection, or the provider did not answer, so the key could not be checked. */
    NO_CONNECTION,

    /** The provider said "too many requests" to the check; trying again in a moment may work. */
    RATE_LIMIT,

    /** Any other answer of the provider: the key could not be checked now. */
    OTHER,
}

/**
 * The answer of connecting a key: [ok] is true when the provider accepted it (and it was stored); otherwise [problem]
 * says why it was not, and [message] says it in plain words (never with the key in it).
 */
data class KeyCheck(val ok: Boolean, val problem: KeyProblem?, val message: String) {
    companion object {
        /** The answer for a key that was accepted. */
        fun ok(message: String = "ok"): KeyCheck {
            return KeyCheck(true, null, message)
        }

        /** The answer for a key that was not accepted, with the reason. */
        fun refused(problem: KeyProblem, message: String): KeyCheck {
            return KeyCheck(false, problem, message)
        }
    }
}

/**
 * Checks the SHAPE of a [key] the learner pasted; whether it works is known only to the provider (connecting asks it
 * with one small request). A key is one word of letters, digits and keyboard signs, 8 to 512 characters long, with no
 * space or line break (a pasted key often brings one along) and no address. This refuses text that was copied by
 * mistake. Gives back KeyCheck.ok() or the reason it was refused.
 */
fun checkKeyShape(key: String): KeyCheck {
    val trimmed = key.trim()
    if (trimmed.isEmpty()) {
        return KeyCheck.refused(KeyProblem.EMPTY, "paste your key first")
    }
    if (trimmed.length < 8) {
        return KeyCheck.refused(KeyProblem.MALFORMED, "that is too short for a key")
    }
    if (trimmed.length > 512) {
        return KeyCheck.refused(KeyProblem.MALFORMED, "that is too long for a key")
    }
    if (trimmed.startsWith("http", ignoreCase = true) || trimmed.startsWith("Bearer", ignoreCase = true)) {
        return KeyCheck.refused(KeyProblem.MALFORMED, "paste only the key, not an address or a header")
    }
    for (character in trimmed) {
        if (character.isWhitespace()) {
            return KeyCheck.refused(KeyProblem.MALFORMED, "a key has no spaces or line breaks; paste only the key")
        }
    }
    for (character in trimmed) {
        // 0x21 to 0x7E are the visible characters of a keyboard: "!" up to "~" in the ASCII table.
        if (character.code < 0x21 || character.code > 0x7E) {
            return KeyCheck.refused(KeyProblem.MALFORMED,
                "a key has only letters, digits and signs found on a keyboard")
        }
    }
    return KeyCheck.ok()
}
