package com.localingo.model.app

// EncryptedKeys.kt
//
// What this file does: it keeps the learner's own API keys encrypted in one small file. It is the Keys store the AI
// module asks for (Keys.kt in the framework). The encryption key comes from the phone (on Android, a key of the Android
// Keystore that never leaves the phone's secure hardware or system service), so the file is useless anywhere else.
//
// How it fits: the view's AndroidKeys gives it the phone's key and hands it to the AI module. This class is plain
// Kotlin and uses only javax.crypto. A key is never logged, never put into a message or a problem text, and never
// written anywhere but this file; the file is not part of the saved data folder, so "Export my data" never reaches it.
//
// The file's layout: one version byte, one byte with the length of the nonce (a number used once), the nonce, then the
// encrypted text (AES-GCM, which also detects any change to the file).

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.Keys
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// The file starts with this version byte, so a later format can be told from this one.
private const val FORMAT_VERSION: Byte = 1

// AES-GCM: the length of the authentication tag in bits. The tag makes a changed or foreign file fail to open.
private const val TAG_BITS: Int = 128

// Data that is checked together with the text but not stored: a file made for another purpose does not open.
private val ASSOCIATED_DATA: ByteArray = "localingo-keys-v1".toByteArray(Charsets.US_ASCII)

/**
 * The store of keys in [file]. [secretKey] gives the AES key; it is called each time the file is read or written,
 * because the Android Keystore hands out a reference to a key and not the key itself. Every function may be called from
 * any thread: the AI module reads a key on its worker thread, a screen stores one on the main thread.
 */
class EncryptedKeys(private val file: File, private val secretKey: () -> SecretKey) : Keys {

    // One reader or writer at a time: a write replaces the whole file.
    private val lock = Any()

    /**
     * Why the file could not be read the last time (a plain sentence with no key in it), or null. A file that cannot be
     * read (the phone's key is gone, the file is damaged) counts as no keys; the learner pastes them again, and the next
     * put replaces the file. Nothing is deleted by a failed read.
     */
    @Volatile
    var problem: String? = null
        private set

    override fun get(provider: String): String? {
        synchronized(lock) {
            return read()[provider]
        }
    }

    override fun put(provider: String, key: String) {
        synchronized(lock) {
            val keys = LinkedHashMap(read())
            keys[provider] = key
            write(keys)
        }
    }

    override fun remove(provider: String) {
        synchronized(lock) {
            val keys = read()
            if (keys.containsKey(provider)) {
                val remaining = LinkedHashMap(keys)
                remaining.remove(provider)
                write(remaining)
            }
        }
    }

    /** The providers that have a key now (never the keys themselves). */
    fun providers(): Set<String> {
        synchronized(lock) {
            return read().keys
        }
    }

    /** Removes the file: every key is forgotten ("Delete everything"). */
    fun clear() {
        synchronized(lock) {
            file.delete()
            problem = null
        }
    }

    // The keys in the file, or none when there is no file or it cannot be read ([problem] then says why).
    private fun read(): Map<String, String> {
        if (!file.isFile) {
            problem = null
            return emptyMap()
        }
        try {
            val bytes = file.readBytes()
            if (bytes.size < 2 || bytes[0] != FORMAT_VERSION) {
                throw IllegalArgumentException("unknown format")
            }
            // "and 0xFF" reads the byte as a number from 0 to 255 (a Kotlin Byte is from -128 to 127).
            val nonceLength = bytes[1].toInt() and 0xFF
            if (bytes.size < 2 + nonceLength) {
                throw IllegalArgumentException("cut off")
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, bytes, 2, nonceLength))
            cipher.updateAAD(ASSOCIATED_DATA)
            val textStart = 2 + nonceLength
            val text = String(cipher.doFinal(bytes, textStart, bytes.size - textStart), Charsets.UTF_8)
            val parsed = Json.parse(text)
            if (parsed !is Map<*, *>) {
                throw IllegalArgumentException("not a table")
            }
            // Only text values are keys; anything else in the table is ignored.
            val keys = LinkedHashMap<String, String>()
            for (entry in parsed.entries) {
                val name = entry.key
                val value = entry.value
                if (name is String && value is String) {
                    keys[name] = value
                }
            }
            problem = null
            return keys
        } catch (failure: Exception) {
            // Every kind of failure is the same to the learner: the keys cannot be read. The exception's text is not
            // kept: in some libraries it could name the file's content.
            problem = "The saved keys could not be read on this phone. Paste them again."
            return emptyMap()
        }
    }

    // Writes [keys] to the file: encrypted with a new nonce, to a temporary file first and then renamed, so a cut-off
    // write never leaves half a file.
    private fun write(keys: Map<String, String>) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        // No nonce is given: the cipher makes a new random one, which AES-GCM must never repeat for one key.
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        cipher.updateAAD(ASSOCIATED_DATA)
        val nonce = cipher.iv
        val sealed = cipher.doFinal(Json.stringify(keys).toByteArray(Charsets.UTF_8))
        // The layout: the version byte, the nonce's length, the nonce, the encrypted text.
        val bytes = ByteArray(2 + nonce.size + sealed.size)
        bytes[0] = FORMAT_VERSION
        bytes[1] = nonce.size.toByte()
        System.arraycopy(nonce, 0, bytes, 2, nonce.size)
        System.arraycopy(sealed, 0, bytes, 2 + nonce.size, sealed.size)
        val folder = file.parentFile
        if (folder != null) {
            folder.mkdirs()
        }
        val temporary = File(file.path + ".tmp")
        temporary.writeBytes(bytes)
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        problem = null
    }
}
