package com.localingo.controller.core

// BrokenFiles.kt
//
// What this file does: it says what the app does with a saved file it cannot read. It never deletes it, because the
// learner's data may be recoverable by a developer: the file is moved next to itself under a new name, and the app
// starts with an empty place.
//
// How it fits: when a saved file cannot be read at start, the view's main window says so and offers "start fresh";
// that button calls moveAside on the file and starts the app again.

import java.io.File
import java.nio.file.Files

/**
 * Moves [file] (a file or a folder) aside as "<name>.broken", or "<name>.broken2", "<name>.broken3", ... when that name
 * is taken, and gives back the new file. Nothing is deleted. Throws java.io.IOException when the file cannot be moved.
 */
fun moveAside(file: File): File {
    var target = File(file.parentFile, file.name + ".broken")
    // The next number to try when the name is taken.
    var number = 2
    while (target.exists()) {
        target = File(file.parentFile, file.name + ".broken" + number)
        number = number + 1
    }
    Files.move(file.toPath(), target.toPath())
    return target
}
