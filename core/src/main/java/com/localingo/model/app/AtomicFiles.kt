package com.localingo.model.app

// AtomicFiles.kt
//
// What this file does: it writes a file so that a crash never leaves half a file and a power loss never leaves an empty
// one. The text goes to <name>.tmp first and is forced onto the disk; the temporary file is then renamed over the old
// one in one step; and last the folder is forced onto the disk too, so the rename itself survives a power loss.
//
// How it fits: the store (AppStore.kt) writes every one of its files this way, on the io thread it was given.

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Writes [text] (as UTF-8) to [file] safely, as described at the top of this file. Makes the folder when it is not
 * there. Throws IOException when the disk refuses; the caller decides what to do then (a failure before the rename
 * leaves the old file as it was).
 */
internal fun writeTextAtomically(file: File, text: String) {
    val folder = file.absoluteFile.parentFile
    folder.mkdirs()
    val temporary = File(file.path + ".tmp")
    writeAndSync(temporary, text.toByteArray(Charsets.UTF_8))
    // ATOMIC_MOVE is the system's rename, which replaces the target in one step. Java's plain move deletes the target
    // first, so a crash between its two steps would leave no file at all.
    Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    syncFolder(folder)
}

// Writes [bytes] to [file] (made new) and forces them onto the disk before it returns. "sync" is the system's fsync:
// without it, a power loss right after the rename can leave a file of zero length (the data was still in memory when
// the rename reached the disk); an emulator killed right after a change once left settings.json like that.
private fun writeAndSync(file: File, bytes: ByteArray) {
    val out = FileOutputStream(file)
    try {
        out.write(bytes)
        out.flush()
        out.fd.sync()
    } finally {
        out.close()
    }
}

// Forces the folder's entry (the rename) onto the disk, where the system lets a program do it. A folder is synced by
// opening it for reading and forcing the channel: that works on Linux and on Android. A system that refuses (Windows) is
// ignored, because this last step only makes the rename itself durable. It never throws.
private fun syncFolder(folder: File) {
    try {
        val channel = FileChannel.open(folder.toPath(), StandardOpenOption.READ)
        try {
            channel.force(true)
        } finally {
            channel.close()
        }
    } catch (problem: IOException) {
        // The system does not let a program sync a folder: the rename is as durable as the system makes it.
    } catch (problem: UnsupportedOperationException) {
        // The same, said in another way by some systems.
    }
}
