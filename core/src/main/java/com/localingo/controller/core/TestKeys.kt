package com.localingo.controller.core

// TestKeys.kt
//
// What this file does: it handles the test keys of a debug build. The team keeps a key file for a provider outside
// every repository; a debug build of the app carries those keys, and at its start the app saves each one into the
// encrypted key store (Keys) when that provider has no saved key, so nobody types a key again after a reinstall,
// "Clear storage" or on a new phone.
//
// A release build can never carry a key: the Gradle build leaves the field empty for it, and this class ignores the
// field unless the app is a debug build (two guards). The keys reach the app as one text, "provider:base64,
// provider:base64": a light encoding so that a text search of the build folders does not show a key as it is. It is
// against accidental printing, not a protection: the key is plain text for anyone who unpacks a debug APK, so a debug
// APK is never shared. Nothing here prints or logs a key, and no message names one.
//
// How it fits: the view's App makes one TestKeys from the build's field and calls install before the app services are
// made; the app services hold it, and Settings asks isTestKey to say "Test key from this build" on a provider's row.

import com.localingo.ai.framework.KeyCheck
import com.localingo.ai.framework.Keys
import com.localingo.ai.framework.checkKeyShape
import com.localingo.ai.llm.ProviderId
import java.util.Base64

/**
 * Reads the build's field [encoded]: "provider:base64,provider:base64", each provider a key of ProviderId ("groq") and
 * each key encoded as UTF-8 base64. Gives back the keys by provider, in the order of the field. An empty text is no
 * keys. Throws IllegalArgumentException, naming the provider or the number of the entry but never showing a key, for
 * an entry that is not "provider:encoded", a provider that does not exist, a text that is not base64 or a key that does
 * not have the shape of a key. It is a mistake of the build, so it is loud.
 */
internal fun decodeTestKeys(encoded: String): Map<String, String> {
    val keys = LinkedHashMap<String, String>()
    if (encoded.isBlank()) {
        return keys
    }
    val entries = encoded.split(',')
    for (index in entries.indices) {
        val entry = entries[index]
        // The entry's number counts from 1. A message gives the number, never the entry's text: an entry without a
        // colon would be a whole key.
        val number = index + 1
        val colon = entry.indexOf(':')
        if (colon <= 0) {
            throw IllegalArgumentException("entry $number of the test keys field is not provider:encoded")
        }
        val provider = entry.substring(0, colon)
        if (ProviderId.fromKey(provider) == null) {
            throw IllegalArgumentException("entry $number of the test keys field names no provider")
        }
        val key: String
        try {
            val bytes = Base64.getDecoder().decode(entry.substring(colon + 1))
            key = String(bytes, Charsets.UTF_8)
        } catch (error: IllegalArgumentException) {
            // The decoder's own message may quote a character of the text, so it is not passed on.
            throw IllegalArgumentException("the test key of $provider is not base64")
        }
        val shape: KeyCheck = checkKeyShape(key)
        if (!shape.ok) {
            throw IllegalArgumentException("the test key of $provider does not look like a key (${shape.message})")
        }
        keys[provider] = key.trim()
    }
    return keys
}

/**
 * The test keys of this build. [keys] is the app's key store, [encoded] the build's field, and [debuggable] is true for
 * a debug build. In any other build the keys are ignored (the field is empty there as well): providers is empty and
 * install saves nothing. Throws IllegalArgumentException for a field that cannot be read (see decodeTestKeys).
 */
class TestKeys(private val keys: Keys, encoded: String, debuggable: Boolean) {

    // The keys by provider; empty in a release build, whatever the field holds.
    private val built: Map<String, String> = keysOfBuild(encoded, debuggable)

    // The field's keys in a debug build, nothing in any other.
    private fun keysOfBuild(encoded: String, debuggable: Boolean): Map<String, String> {
        if (debuggable) {
            return decodeTestKeys(encoded)
        }
        return emptyMap()
    }

    /** The providers this build has a test key for (their ids, never a key). */
    val providers: Set<String>
        get() {
            return built.keys
        }

    /**
     * Saves each test key whose provider has no saved key (a key the learner typed is never replaced; a key the
     * learner removed comes back at the next start). Gives back the providers saved now. Called once at the start of
     * the app, before the models are applied.
     */
    fun install(): List<String> {
        // First find every provider without a saved key, then save them, in the order of the field.
        val missing = ArrayList<String>()
        for (provider in built.keys) {
            if (keys.get(provider) == null) {
                missing.add(provider)
            }
        }
        for (provider in missing) {
            keys.put(provider, built.getValue(provider))
        }
        return missing
    }

    /**
     * True when the key saved for [provider] is the build's test key (the learner has not typed another one): Settings
     * says so on the provider's row. The two keys are compared and never shown.
     */
    fun isTestKey(provider: String): Boolean {
        val testKey = built[provider]
        if (testKey == null) {
            return false
        }
        return testKey == keys.get(provider)
    }

    // A "companion object" holds values of the class itself; a caller writes TestKeys.NONE.
    companion object {

        /** No test keys: what the app services have unless the app gives them the build's. */
        val NONE: TestKeys = TestKeys(NoKeys, "", false)
    }
}

// A key store that holds nothing, for TestKeys.NONE.
private object NoKeys : Keys {

    override fun get(provider: String): String? {
        return null
    }

    override fun put(provider: String, key: String) {
    }

    override fun remove(provider: String) {
    }
}
