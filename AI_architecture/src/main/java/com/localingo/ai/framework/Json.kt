package com.localingo.ai.framework

// Json.kt
//
// What this file does: it turns JSON text into plain Kotlin values ("parsing") and plain Kotlin values back into JSON
// text ("writing"). JSON is the text format the app uses for the learner's profile, for saved runs and for the replies
// of the language models. The project uses no third-party library, so this is our own small reader and writer.
//
// How it fits: almost every file of the AI module calls Json.parse, Json.parseObject or Json.stringify. The reading
// itself is done by JsonParser (JsonParser.kt); the helpers that read one field of a JSON object are in JsonFields.kt.
//
// A parsed JSON value is one of these plain Kotlin values:
//   a JSON object  {...}   -> a MutableMap<String, Any?> (the keys keep the order they had in the text)
//   a JSON array   [...]   -> a MutableList<Any?>
//   a JSON string  "..."   -> a String
//   a JSON number          -> a Long for a whole number, otherwise a Double
//   true / false           -> a Boolean
//   null                   -> null

/**
 * A short name for the type of a parsed JSON object: a map from text keys to any value. A "typealias" is only a second
 * name; JsonObject and MutableMap<String, Any?> are the same type.
 */
typealias JsonObject = MutableMap<String, Any?>

/** Thrown for any JSON problem: text that is not valid JSON, a field that is missing, or a value that cannot be written. */
class JsonException(message: String) : Exception(message)

/** The entry points: Json.parse and Json.parseObject read text; Json.stringify writes a value as text. */
object Json {

    /**
     * Reads [text] as one JSON value and gives it back as plain Kotlin values (see the top of this file). The reading is
     * strict (the JSON standard, RFC 8259). Throws JsonException for text that is not valid JSON; the message says what
     * is wrong and where, for example "expected ':' but found 'x' at line 3, column 7".
     */
    fun parse(text: String): Any? {
        val parser = JsonParser(text)
        return parser.parseDocument()
    }

    /**
     * Reads [text] like [parse], but the text must be one JSON object `{...}`. Gives back that object. Throws
     * JsonException for invalid text and for any other kind of value (an array, a string, ...).
     */
    fun parseObject(text: String): JsonObject {
        val value = parse(text)
        val jsonObject = asJsonObjectOrNull(value)
        if (jsonObject == null) {
            throw JsonException("expected a JSON object but found ${typeName(value)}")
        }
        return jsonObject
    }

    /**
     * Writes [value] as JSON text and gives back the text. With [pretty] true, the text has line breaks and an indent of
     * two spaces per level, which is easier for a person to read; with false, it is all on one line. Throws
     * JsonException for a value that JSON cannot hold (a number that is not finite, a map whose keys are not text, or
     * any other kind of object).
     */
    fun stringify(value: Any?, pretty: Boolean = false): String {
        val out = StringBuilder()
        writeValue(out, value, pretty, 0)
        return out.toString()
    }

    // Writes one value into [out]. [level] is how deeply nested the value is; it is used only for the indent.
    private fun writeValue(out: StringBuilder, value: Any?, pretty: Boolean, level: Int) {
        if (value == null) {
            out.append("null")
        } else if (value is String) {
            writeString(out, value)
        } else if (value is Boolean) {
            out.append(value.toString())
        } else if (value is Int || value is Long || value is Short || value is Byte) {
            out.append(value.toString())
        } else if (value is Double || value is Float) {
            val number = (value as Number).toDouble()
            // JSON has no way to write "not a number" or infinity.
            if (number.isNaN() || number.isInfinite()) {
                throw JsonException("cannot write $value as JSON")
            }
            out.append(value.toString())
        } else if (value is Map<*, *>) {
            writeObject(out, value, pretty, level)
        } else if (value is List<*>) {
            writeArray(out, value, pretty, level)
        } else {
            throw JsonException("cannot write a value of type ${typeName(value)} as JSON")
        }
    }

    // Writes a map as a JSON object: {"key": value, ...}.
    private fun writeObject(out: StringBuilder, map: Map<*, *>, pretty: Boolean, level: Int) {
        if (map.isEmpty()) {
            out.append("{}")
            return
        }
        out.append('{')
        // A comma goes between two entries, so the first entry is written without one.
        var isFirstEntry = true
        for (entry in map.entries) {
            val key = entry.key
            if (key !is String) {
                throw JsonException("object keys must be strings, found ${typeName(key)}")
            }
            if (!isFirstEntry) {
                out.append(',')
            }
            isFirstEntry = false
            newLine(out, pretty, level + 1)
            writeString(out, key)
            if (pretty) {
                out.append(": ")
            } else {
                out.append(":")
            }
            writeValue(out, entry.value, pretty, level + 1)
        }
        newLine(out, pretty, level)
        out.append('}')
    }

    // Writes a list as a JSON array: [value, value, ...].
    private fun writeArray(out: StringBuilder, list: List<*>, pretty: Boolean, level: Int) {
        if (list.isEmpty()) {
            out.append("[]")
            return
        }
        out.append('[')
        var isFirstItem = true
        for (item in list) {
            if (!isFirstItem) {
                out.append(',')
            }
            isFirstItem = false
            newLine(out, pretty, level + 1)
            writeValue(out, item, pretty, level + 1)
        }
        newLine(out, pretty, level)
        out.append(']')
    }

    // In pretty mode: a line break followed by two spaces for each level. In compact mode: nothing.
    private fun newLine(out: StringBuilder, pretty: Boolean, level: Int) {
        if (!pretty) {
            return
        }
        out.append('\n')
        for (count in 1..level) {
            out.append("  ")
        }
    }

    // Writes [text] as a quoted JSON string. Letters of every language (Chinese, Spanish accents, ...) are written as
    // they are, so files and prompts stay readable. Only what JSON requires is escaped: the quote, the backslash and
    // the control characters (line break, tab, ...).
    private fun writeString(out: StringBuilder, text: String) {
        out.append('"')
        for (character in text) {
            if (character == '"') {
                out.append("\\\"")
            } else if (character == '\\') {
                out.append("\\\\")
            } else if (character == '\n') {
                out.append("\\n")
            } else if (character == '\r') {
                out.append("\\r")
            } else if (character == '\t') {
                out.append("\\t")
            } else if (character == '\b') {
                out.append("\\b")
            } else if (character == '\u000C') {
                // \u000C is the "form feed" control character; Kotlin has no short escape for it.
                out.append("\\f")
            } else if (character < ' ') {
                // Any other control character (all of them come before the space) is written as \u and four hex
                // digits, for example \u0001.
                out.append(String.format("\\u%04x", character.code))
            } else {
                out.append(character)
            }
        }
        out.append('"')
    }
}
