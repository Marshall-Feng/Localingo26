package com.localingo.model.app.rig

// CritterPaths.kt
//
// What this file does: it holds where the critters of Gallito's distractions are at each frame of their clips (the
// butterfly, the falling leaf, the ladybug, the soap bubble, and the middle of the dizzy stars' circle), as the 3D
// pipeline wrote them next to his clips, and gives the place at any moment, also between two frames. His head and
// eyes in the clips follow these very places, so the app never copies their numbers.
//
// How it fits: the app's CritterMove reads the file res/raw/critter_paths.json once with readCritterPaths (it is
// written by gallito3d/clips/critters.py) and asks placeAt for each frame it draws; CritterDrawing and DizzyStars draw
// at that place. Plain Kotlin, no Android.

import com.localingo.ai.framework.Json

/** The canvas x of his middle in his full-body clips (the critters' places are measured on that canvas). */
const val CRITTER_CANVAS_MIDDLE: Double = 500.0

/**
 * Where a critter is at one moment: ([x], [y]) in canvas pixels of Gallito's full-body clips, its [turn] in degrees
 * (clockwise), how much it shows ([shown], 0 to 1) and a number of its own ([extra]: how open the ladybug's wings are,
 * how far the bubble's burst has gone; 0 for the others).
 */
class CritterPlace(val x: Double, val y: Double, val turn: Double, val shown: Double, val extra: Double)

/** The places of every critter, by the name of the clip it goes with ("critter_butterfly", "dizzy" ...). */
class CritterPaths(private val rows: Map<String, List<DoubleArray>>) {

    /** True when the clip named [clip] has a critter. */
    fun has(clip: String): Boolean {
        return rows.containsKey(clip)
    }

    /**
     * Where the critter of the clip [clip] is at frame [frame]: between two frames, part of the way from one to the
     * next. Null when the clip has no critter.
     */
    fun placeAt(clip: String, frame: Double): CritterPlace? {
        val list = rows[clip]
        if (list == null || list.isEmpty()) {
            return null
        }
        // The frame before and after, and how far between them.
        val last = list.size - 1
        var before = frame.toInt()
        if (before < 0) {
            before = 0
        }
        if (before > last) {
            before = last
        }
        var after = before + 1
        if (after > last) {
            after = last
        }
        var part = frame - before
        if (part < 0.0) {
            part = 0.0
        }
        if (part > 1.0) {
            part = 1.0
        }
        val first = list[before]
        val second = list[after]
        val values = DoubleArray(5)
        for (index in 0 until 5) {
            values[index] = first[index] + (second[index] - first[index]) * part
        }
        return CritterPlace(values[0], values[1], values[2], values[3], values[4])
    }

    /**
     * Which side of him the critter of the clip [clip] is on, on the whole: above 0 to his right on the screen, below
     * 0 to his left (the average of how far it is from his middle, in canvas pixels, over the frames it shows). 0 when
     * the clip has no critter.
     */
    fun side(clip: String): Double {
        val list = rows[clip]
        if (list == null) {
            return 0.0
        }
        var total = 0.0
        var count = 0
        for (row in list) {
            if (row[3] > 0.0) {
                total = total + (row[0] - CRITTER_CANVAS_MIDDLE)
                count = count + 1
            }
        }
        if (count == 0) {
            return 0.0
        }
        return total / count
    }
}

/**
 * Reads the critter paths file [text] (JSON: clip name -> {"frames": its length, "rows": one [x, y, turn, shown,
 * extra] for each frame}). Throws IllegalArgumentException when it is not such a file.
 */
fun readCritterPaths(text: String): CritterPaths {
    val root = Json.parse(text)
    if (root !is Map<*, *>) {
        throw IllegalArgumentException("the critter paths file must be a JSON object")
    }
    val rows = LinkedHashMap<String, List<DoubleArray>>()
    for (entry in root.entries) {
        val clip = entry.value
        if (clip !is Map<*, *>) {
            throw IllegalArgumentException("a critter path must be a JSON object")
        }
        val list = clip["rows"]
        if (list !is List<*>) {
            throw IllegalArgumentException("a critter path has no rows")
        }
        val read = ArrayList<DoubleArray>()
        for (row in list) {
            read.add(readRow(row))
        }
        rows[entry.key.toString()] = read
    }
    return CritterPaths(rows)
}

// One row of a critter path: five numbers. Throws IllegalArgumentException when it is not.
private fun readRow(row: Any?): DoubleArray {
    if (row !is List<*> || row.size != 5) {
        throw IllegalArgumentException("a critter path row must have five numbers")
    }
    val values = DoubleArray(5)
    for (index in 0 until 5) {
        val value = row[index]
        if (value !is Number) {
            throw IllegalArgumentException("a critter path row must have five numbers")
        }
        values[index] = value.toDouble()
    }
    return values
}
