package com.localingo.ai.framework

// JsonFields.kt
//
// What this file does: it holds small helpers for reading parsed JSON. Each "get" helper reads one field of a JSON
// object and checks its kind; when the field is missing or has the wrong kind it throws a JsonException that names the
// field, for example "\"title\" is missing (expected a string)". The file also has helpers that copy JSON values and
// that check whether a value is an object or a list.
//
// How it fits: every file that reads a model's reply, a saved run or the profile uses these helpers. The values are
// the plain Kotlin values described at the top of Json.kt.
//
// Most helpers here are "extension functions": they are written as `fun JsonObject.getString(key: String)`, and that
// lets a caller write `reply.getString("title")` as if getString belonged to the map. Inside such a function, `this`
// is the map it was called on.

/**
 * The kind of [value] in words ("a string", "an array", ...), for error messages. The saved data of ":core"
 * (AppSettings.kt, StoredJson.kt) words its own JSON errors with it too, so it is public.
 */
fun typeName(value: Any?): String {
    if (value == null) {
        return "null"
    }
    if (value is String) {
        return "a string"
    }
    if (value is Boolean) {
        return "a boolean"
    }
    if (value is Number) {
        return "a number"
    }
    if (value is Map<*, *>) {
        return "an object"
    }
    if (value is List<*>) {
        return "an array"
    }
    // Any other kind of value: its class name, which only a developer will ever read.
    val simpleName = value::class.simpleName
    if (simpleName != null) {
        return simpleName
    }
    return value.javaClass.name
}

/**
 * Gives back [value] as a JSON object when it is one, or null when it is anything else (a list, a string, null...).
 * Every map in parsed JSON is a MutableMap<String, Any?>, so the conversion is safe. Kotlin cannot check the key and
 * value types of a map while the program runs, which is why the warning about the unchecked conversion is turned off
 * here, in this one place, instead of everywhere a JSON object is read.
 */
fun asJsonObjectOrNull(value: Any?): JsonObject? {
    if (value !is Map<*, *>) {
        return null
    }
    @Suppress("UNCHECKED_CAST")
    val jsonObject = value as JsonObject
    return jsonObject
}

/**
 * Gives back [value] as a JSON array (a MutableList<Any?>) when it is one, or null when it is anything else. Safe for
 * the same reason as [asJsonObjectOrNull].
 */
fun asJsonListOrNull(value: Any?): MutableList<Any?>? {
    if (value !is List<*>) {
        return null
    }
    @Suppress("UNCHECKED_CAST")
    val list = value as MutableList<Any?>
    return list
}

// Builds the error for the field [key] that is missing or has the wrong kind. The two cases read differently:
//   "x" is missing (expected a string)        and        "x" must be a string, found a number
private fun JsonObject.fieldProblem(key: String, expected: String): JsonException {
    if (!this.containsKey(key)) {
        return JsonException("\"$key\" is missing (expected $expected)")
    }
    return JsonException("\"$key\" must be $expected, found ${typeName(this[key])}")
}

/** The field [key] as a string. Throws JsonException, naming the field, when it is missing or not a string. */
fun JsonObject.getString(key: String): String {
    val value = this[key]
    if (value !is String) {
        throw fieldProblem(key, "a string")
    }
    return value
}

/**
 * The field [key] as a string, or null when the field is missing or null. Throws JsonException, naming the field, when
 * it is there with another kind of value.
 */
fun JsonObject.getStringOrNull(key: String): String? {
    val value = this[key]
    if (value == null) {
        return null
    }
    if (value !is String) {
        throw fieldProblem(key, "a string")
    }
    return value
}

/** The field [key] as an object. Throws JsonException, naming the field, when it is missing, null or not an object. */
fun JsonObject.getObject(key: String): JsonObject {
    val value = getObjectOrNull(key)
    if (value == null) {
        throw fieldProblem(key, "an object")
    }
    return value
}

/**
 * The field [key] as an object, or null when the field is missing or null. Throws JsonException, naming the field, when
 * it is there with another kind of value.
 */
fun JsonObject.getObjectOrNull(key: String): JsonObject? {
    val value = this[key]
    if (value == null) {
        return null
    }
    val jsonObject = asJsonObjectOrNull(value)
    if (jsonObject == null) {
        throw fieldProblem(key, "an object")
    }
    return jsonObject
}

/** The field [key] as an array. Throws JsonException, naming the field, when it is missing, null or not an array. */
fun JsonObject.getList(key: String): MutableList<Any?> {
    val list = asJsonListOrNull(this[key])
    if (list == null) {
        throw fieldProblem(key, "an array")
    }
    return list
}

/**
 * The field [key] as an array of strings. Throws JsonException when the field is not an array, or when one of its items
 * is not a string; the message then names the item, for example "\"issue_types[2]\" must be a string".
 */
fun JsonObject.getStringList(key: String): List<String> {
    val list = getList(key)
    val strings = ArrayList<String>()
    for (index in list.indices) {
        val item = list[index]
        if (item !is String) {
            throw JsonException("\"$key[$index]\" must be a string, found ${typeName(item)}")
        }
        strings.add(item)
    }
    return strings
}

/**
 * The field [key] as an array of objects, each one turned into a Kotlin value by [readItem] (for example a function that
 * reads one conversation turn). Throws JsonException when the field is not an array or an item is not an object. When
 * [readItem] fails on item number i, the message is given the item's place, so "\"text\" is missing" becomes
 * "turns[2]: \"text\" is missing".
 */
fun <T> JsonObject.getObjectList(key: String, readItem: (JsonObject) -> T): List<T> {
    val list = getList(key)
    val results = ArrayList<T>()
    for (index in list.indices) {
        val item = asJsonObjectOrNull(list[index])
        if (item == null) {
            throw JsonException("\"$key[$index]\" must be an object, found ${typeName(list[index])}")
        }
        try {
            results.add(readItem(item))
        } catch (problem: JsonException) {
            throw JsonException("$key[$index]: ${problem.message}")
        }
    }
    return results
}

/**
 * The value at a dotted [path] such as "target_language.vocabulary.gap_domains": each name between the dots is one
 * level down into an object. Gives back null when a part of the path is missing, null or not an object.
 */
fun JsonObject.valueAtPath(path: String): Any? {
    var current: Any? = this
    for (part in path.split('.')) {
        // Step one level down. When this level is not an object, the path does not exist.
        val level = asJsonObjectOrNull(current)
        if (level == null) {
            return null
        }
        current = level[part]
        if (current == null) {
            return null
        }
    }
    return current
}

/**
 * A full copy of a JSON [value]: new maps and new lists all the way down, so that changing the copy never changes the
 * original. Strings, numbers, booleans and null cannot be changed, so they are shared instead of copied.
 */
fun deepCopy(value: Any?): Any? {
    if (value is Map<*, *>) {
        val copy = LinkedHashMap<String, Any?>()
        for (entry in value.entries) {
            copy[entry.key as String] = deepCopy(entry.value)
        }
        return copy
    }
    if (value is List<*>) {
        val copy = ArrayList<Any?>(value.size)
        for (item in value) {
            copy.add(deepCopy(item))
        }
        return copy
    }
    return value
}

/** A full copy of the JSON object [value] (see [deepCopy]), given back as a JSON object. */
fun deepCopyObject(value: JsonObject): JsonObject {
    val copy = LinkedHashMap<String, Any?>()
    for (entry in value.entries) {
        copy[entry.key] = deepCopy(entry.value)
    }
    return copy
}
