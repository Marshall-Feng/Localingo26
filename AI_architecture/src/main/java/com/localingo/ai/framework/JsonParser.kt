package com.localingo.ai.framework

// JsonParser.kt
//
// What this file does: it reads one JSON text, character by character, and builds the plain Kotlin values it stands
// for (maps, lists, strings, numbers, true, false, null). When the text is not valid JSON it stops with a JsonException
// that says what is wrong and on which line and column.
//
// How it fits: only Json.parse (Json.kt) uses this class. Everyone else calls Json.parse or Json.parseObject.

/**
 * Arrays and objects may be nested at most this deep. Without a limit, a text like [[[[[... thousands deep would use up
 * the program's call stack and crash with a confusing error, instead of a clear message.
 */
internal const val JSON_MAX_DEPTH: Int = 100

/**
 * Reads one JSON document from [text]. One parser reads one text: make a new parser for each text. The parser
 * remembers where it is in the text ([position]); every read function moves the position forward.
 */
internal class JsonParser(private val text: String) {

    // The index of the next character to read. Every read function moves it forward.
    private var position: Int = 0

    /**
     * Reads the whole text as exactly one value, with only whitespace before and after it, and gives back that value.
     * Throws JsonException for anything else.
     */
    fun parseDocument(): Any? {
        skipWhitespace()
        val value = parseValue(0)
        skipWhitespace()
        if (position < text.length) {
            fail("unexpected text after the value, found ${describeCurrent()}")
        }
        return value
    }

    // The character at the current position, without moving. At the end of the text it gives the special character
    // \uFFFF, which cannot start any JSON value, so every caller then reports a clear error.
    private fun currentCharacter(): Char {
        if (position < text.length) {
            return text[position]
        }
        return '\uFFFF'
    }

    // Moves past whitespace. JSON allows exactly four whitespace characters: space, tab, line feed, carriage return.
    private fun skipWhitespace() {
        while (position < text.length) {
            val character = text[position]
            val isWhitespace = character == ' ' || character == '\t' || character == '\n' || character == '\r'
            if (!isWhitespace) {
                return
            }
            position = position + 1
        }
    }

    // The current character in words, for an error message. Invisible characters (a line break, a tab) are named,
    // because quoting them would show nothing useful.
    private fun describeCurrent(): String {
        if (position >= text.length) {
            return "the end of the text"
        }
        val character = text[position]
        if (character == '\n') {
            return "a line break"
        }
        if (character == '\r') {
            return "a carriage return"
        }
        if (character == '\t') {
            return "a tab"
        }
        return "'$character'"
    }

    // Stops reading with a JsonException that says [what] went wrong and the line and column of [at] (the current
    // position unless another one is given). The return type "Nothing" tells the compiler that this function never
    // returns normally: it always throws.
    private fun fail(what: String, at: Int = position): Nothing {
        var line = 1
        var column = 1
        // Count the lines and columns of every character before the error: a line feed starts a new line and puts the
        // column back to 1; any other character moves one column to the right.
        val end = minOf(at, text.length)
        for (index in 0 until end) {
            if (text[index] == '\n') {
                line = line + 1
                column = 1
            } else {
                column = column + 1
            }
        }
        throw JsonException("$what at line $line, column $column")
    }

    // Reads one value of any kind. [depth] is how deeply nested it is (0 at the top). The first character says which
    // kind of value comes next.
    private fun parseValue(depth: Int): Any? {
        val character = currentCharacter()
        if (character == '{') {
            return parseObject(depth + 1)
        }
        if (character == '[') {
            return parseArray(depth + 1)
        }
        if (character == '"') {
            return parseString()
        }
        if (character == 't') {
            return parseWord("true", true)
        }
        if (character == 'f') {
            return parseWord("false", false)
        }
        if (character == 'n') {
            return parseWord("null", null)
        }
        // A number starts with a minus sign or a digit.
        if (character == '-' || character in '0'..'9') {
            return parseNumber()
        }
        fail("expected a value but found ${describeCurrent()}")
    }

    // Reads one of the fixed words true, false and null, and gives back its Kotlin value ([value]).
    private fun parseWord(word: String, value: Any?): Any? {
        if (!text.startsWith(word, position)) {
            fail("expected '$word'")
        }
        position = position + word.length
        return value
    }

    // Called when an object or an array starts: refuses nesting deeper than JSON_MAX_DEPTH.
    private fun checkDepth(depth: Int) {
        if (depth > JSON_MAX_DEPTH) {
            fail("nesting is deeper than $JSON_MAX_DEPTH levels")
        }
    }

    // Reads an object {"key": value, ...}. The keys keep the order they had in the text (a LinkedHashMap keeps the
    // order in which keys were added).
    private fun parseObject(depth: Int): JsonObject {
        checkDepth(depth)
        // Move past the opening brace "{".
        position = position + 1
        val map = LinkedHashMap<String, Any?>()
        skipWhitespace()
        // An empty object {} ends right away.
        if (currentCharacter() == '}') {
            position = position + 1
            return map
        }
        while (true) {
            skipWhitespace()
            if (currentCharacter() != '"') {
                fail("expected a string key but found ${describeCurrent()}")
            }
            val key = parseString()
            skipWhitespace()
            if (currentCharacter() != ':') {
                fail("expected ':' but found ${describeCurrent()}")
            }
            position = position + 1
            skipWhitespace()
            map[key] = parseValue(depth)
            skipWhitespace()
            // After a value comes either a comma (another entry follows) or the closing brace (the object ends).
            val next = currentCharacter()
            if (next == ',') {
                position = position + 1
            } else if (next == '}') {
                position = position + 1
                return map
            } else {
                fail("expected ',' or '}' but found ${describeCurrent()}")
            }
        }
    }

    // Reads an array [value, value, ...]. It works like parseObject, without keys.
    private fun parseArray(depth: Int): MutableList<Any?> {
        checkDepth(depth)
        // Move past the opening bracket "[".
        position = position + 1
        val list = ArrayList<Any?>()
        skipWhitespace()
        // An empty array [] ends right away.
        if (currentCharacter() == ']') {
            position = position + 1
            return list
        }
        while (true) {
            skipWhitespace()
            list.add(parseValue(depth))
            skipWhitespace()
            val next = currentCharacter()
            if (next == ',') {
                position = position + 1
            } else if (next == ']') {
                position = position + 1
                return list
            } else {
                fail("expected ',' or ']' but found ${describeCurrent()}")
            }
        }
    }

    // Reads a "quoted string" and turns escape sequences such as \n and \u00e9 into the characters they stand for.
    private fun parseString(): String {
        // Remember where the string began, so that "unterminated string" points at its opening quote.
        val start = position
        // Move past the opening quote.
        position = position + 1
        val result = StringBuilder()
        while (true) {
            if (position >= text.length) {
                fail("unterminated string", start)
            }
            val character = text[position]
            if (character == '"') {
                position = position + 1
                return result.toString()
            } else if (character == '\\') {
                parseEscape(result)
            } else if (character < ' ') {
                // JSON does not allow a raw control character (one that comes before the space) inside a string.
                fail("a raw control character is not allowed inside a string, found ${describeCurrent()}")
            } else {
                result.append(character)
                position = position + 1
            }
        }
    }

    // Reads one backslash escape and adds the character it stands for to [result].
    // A character outside the Basic Multilingual Plane (for example U+1D11E, a music sign) is written in JSON as two
    // \u escapes (a "surrogate pair"). They are added as two characters, and Kotlin then treats those two characters
    // as one, so nothing special is needed here.
    private fun parseEscape(result: StringBuilder) {
        val start = position
        // Move past the backslash.
        position = position + 1
        if (position >= text.length) {
            fail("unterminated string", start)
        }
        val escape = text[position]
        if (escape == '"') {
            result.append('"')
        } else if (escape == '\\') {
            result.append('\\')
        } else if (escape == '/') {
            result.append('/')
        } else if (escape == 'b') {
            result.append('\b')
        } else if (escape == 'f') {
            // The form feed control character; Kotlin has no short escape for it, so it is written by its code.
            result.append('\u000C')
        } else if (escape == 'n') {
            result.append('\n')
        } else if (escape == 'r') {
            result.append('\r')
        } else if (escape == 't') {
            result.append('\t')
        } else if (escape == 'u') {
            // \u must be followed by exactly four hex digits. The position is on the "u", so the digits are at the
            // next four positions, and the text must be long enough to hold them.
            var hexDigits = ""
            if (position + 4 < text.length) {
                hexDigits = text.substring(position + 1, position + 5)
            }
            if (hexDigits.length != 4 || !isHexText(hexDigits)) {
                fail("invalid \\u escape, expected 4 hex digits", start)
            }
            result.append(hexDigits.toInt(16).toChar())
            // Move onto the last hex digit. The step at the end of this function moves past it.
            position = position + 4
        } else {
            fail("invalid escape '\\$escape'", start)
        }
        position = position + 1
    }

    // True when every character of [digits] is a hexadecimal digit: 0 to 9, a to f, or A to F.
    private fun isHexText(digits: String): Boolean {
        for (character in digits) {
            val isHexDigit = character in '0'..'9' || character in 'a'..'f' || character in 'A'..'F'
            if (!isHexDigit) {
                return false
            }
        }
        return true
    }

    // Reads a number: an optional minus sign, the whole part, an optional fraction (.5) and an optional exponent (e3).
    // Gives back a Long for a whole number that fits in one, otherwise a Double.
    private fun parseNumber(): Any {
        val start = position
        if (currentCharacter() == '-') {
            position = position + 1
        }
        // The whole part.
        val first = currentCharacter()
        if (first == '0') {
            position = position + 1
            // JSON does not allow 01 or 007: a leading zero must stand alone.
            if (currentCharacter() in '0'..'9') {
                fail("leading zeros are not allowed in numbers")
            }
        } else if (first in '1'..'9') {
            skipDigits()
        } else {
            fail("expected a digit but found ${describeCurrent()}")
        }
        // A fraction or an exponent makes the number a Double instead of a Long.
        var isWholeNumber = true
        if (currentCharacter() == '.') {
            isWholeNumber = false
            position = position + 1
            if (currentCharacter() !in '0'..'9') {
                fail("expected a digit after '.' but found ${describeCurrent()}")
            }
            skipDigits()
        }
        if (currentCharacter() == 'e' || currentCharacter() == 'E') {
            isWholeNumber = false
            position = position + 1
            if (currentCharacter() == '+' || currentCharacter() == '-') {
                position = position + 1
            }
            if (currentCharacter() !in '0'..'9') {
                fail("expected a digit in the exponent but found ${describeCurrent()}")
            }
            skipDigits()
        }
        val numberText = text.substring(start, position)
        if (isWholeNumber) {
            // toLongOrNull gives null when the whole number is too big for a Long; it is then read as a Double below.
            val wholeNumber = numberText.toLongOrNull()
            if (wholeNumber != null) {
                return wholeNumber
            }
        }
        val number = numberText.toDouble()
        if (number.isInfinite()) {
            fail("number is too large", start)
        }
        return number
    }

    // Moves past a run of the digits 0 to 9.
    private fun skipDigits() {
        while (currentCharacter() in '0'..'9') {
            position = position + 1
        }
    }
}
