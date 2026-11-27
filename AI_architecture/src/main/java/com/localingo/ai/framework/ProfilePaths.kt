package com.localingo.ai.framework

// ProfilePaths.kt
//
// What this file does: it holds small helpers that find a list or an object inside the profile JSON by a dotted path
// (making it when it is not there yet), and that tell whether two items of a profile list are the same item.
//
// How it fits: the profile merge (ProfileMerge.kt) uses them to add a session's items to the profile, and the removal
// of a session (SessionRemoval.kt) uses them to take a session's items out again.

/**
 * True when [existing] (an item already in a profile list) is the same item as [value] (a new item). For a list of
 * strings ([keyField] null), two strings are the same when they are equal ignoring capital letters and the spaces at
 * either end: "Gym equipment" and " gym equipment " are the same item. For a list of objects, two objects are the same
 * when their [keyField] (for example "type" for a place) is the same in that way.
 */
internal fun isSameItem(existing: Any?, value: Any, keyField: String?): Boolean {
    if (keyField == null) {
        if (existing !is String) {
            return false
        }
        return existing.trim().equals(value as String, ignoreCase = true)
    }
    val wanted = (value as Map<*, *>)[keyField] as String
    if (existing !is Map<*, *>) {
        return false
    }
    // An existing item without a text in its key field never counts as the same.
    val existingKey = existing[keyField]
    if (existingKey !is String) {
        return false
    }
    return existingKey.trim().equals(wanted.trim(), ignoreCase = true)
}

/**
 * The list at the dotted [path] of [root] (for example "target_language.grammar.struggles"). Objects that are missing
 * on the way, and the list itself, are made. Throws IllegalArgumentException when something that is not a list is
 * already stored there, or something that is not an object is in the way: what is there is never overwritten.
 */
internal fun listAtPath(root: JsonObject, path: String): MutableList<Any?> {
    val parts = path.split('.')
    // Everything except the last part is a chain of objects; the last part is the list's name.
    val parentParts = parts.subList(0, parts.size - 1)
    val listName = parts[parts.size - 1]
    val parent = objectAtPath(root, parentParts)
    val existing = parent[listName]
    if (existing == null) {
        val newList = ArrayList<Any?>()
        parent[listName] = newList
        return newList
    }
    val list = asJsonListOrNull(existing)
    if (list == null) {
        throw IllegalArgumentException("cannot add to \"$path\": it is not a list")
    }
    return list
}

/** The object at the dotted [path] of [root], made when it is missing (see the version that takes the parts). */
internal fun objectAtPath(root: JsonObject, path: String): JsonObject {
    return objectAtPath(root, path.split('.'))
}

/**
 * The object at the path given as [parts] (for example ["daily_life", "places"]) inside [root]. It walks down one part
 * at a time and makes a missing object on the way. Throws IllegalArgumentException, naming the part of the path, when
 * something that is not an object is in the way.
 */
internal fun objectAtPath(root: JsonObject, parts: List<String>): JsonObject {
    var node = root
    for (index in parts.indices) {
        val part = parts[index]
        val next = node[part]
        if (next == null) {
            // Not there yet: make an empty object, store it, and go on inside it.
            val newObject: JsonObject = LinkedHashMap()
            node[part] = newObject
            node = newObject
        } else {
            val nextObject = asJsonObjectOrNull(next)
            if (nextObject == null) {
                val pathSoFar = parts.subList(0, index + 1).joinToString(".")
                throw IllegalArgumentException("cannot add under \"$pathSoFar\": it is not an object")
            }
            node = nextObject
        }
    }
    return node
}
