package com.localingo.view.platform

// AndroidKeys.kt
//
// What this file does: it keeps the learner's provider keys on the phone. The keys are kept by EncryptedKeys
// (model/app) in one small file of the app's private folder, encrypted with AES-GCM; the AES key itself is made and
// kept by the Android Keystore (framework classes only, no AndroidX security library), so it never leaves the phone's
// secure storage and the file is useless anywhere else. The file is in the app's private folder (not on shared
// storage), the manifest turns Android's cloud backup off, and "Delete everything" calls clear, which removes the file
// and the Keystore key.
//
// How it fits: this fills in the AI module's Keys port. The view's App makes one AndroidKeys and gives it to the AI
// module; nothing else reads a key.

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.localingo.ai.framework.Keys
import com.localingo.model.app.EncryptedKeys
import java.io.File
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

// The name of the Keystore entry that holds the AES key. The version lets a later format use another entry.
private const val KEY_ALIAS: String = "localingo_keys_v1"

// The Keystore provider of Android.
private const val KEYSTORE: String = "AndroidKeyStore"

/** The phone's Keys: EncryptedKeys in "files/ai/keys.bin", with an AES key of the Android Keystore. */
class AndroidKeys(context: Context) : Keys {

    // The encrypted file. Its AES key is asked for (keystoreKey) only when the file is first read or written.
    private val keys: EncryptedKeys = EncryptedKeys(File(context.filesDir, "ai/keys.bin"), { keystoreKey() })

    /** Why the saved keys could not be read, or null (see EncryptedKeys.problem). */
    val problem: String?
        get() {
            return keys.problem
        }

    override fun get(provider: String): String? {
        return keys.get(provider)
    }

    override fun put(provider: String, key: String) {
        keys.put(provider, key)
    }

    override fun remove(provider: String) {
        keys.remove(provider)
    }

    /** Forgets every key: removes the file and the Keystore entry ("Delete everything"). */
    fun clear() {
        keys.clear()
        // "load(null)" opens the Keystore; deleteEntry does nothing when the alias is not there.
        val store = KeyStore.getInstance(KEYSTORE)
        store.load(null)
        store.deleteEntry(KEY_ALIAS)
    }
}

// The AES key of the Keystore: the entry that is there, or a new 256-bit one (made on the first need). The key can
// encrypt and decrypt with GCM and cannot be read out of the Keystore.
private fun keystoreKey(): SecretKey {
    val store = KeyStore.getInstance(KEYSTORE)
    store.load(null)
    // A null password: the app's Keystore entries are not protected by one. There is no entry the first time.
    val existing = store.getKey(KEY_ALIAS, null)
    if (existing is SecretKey) {
        return existing
    }
    // The description of the new key: what it may do, how it encrypts, and its size in bits. A "builder" collects the
    // settings one call at a time and makes the description at the end (build).
    val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    val builder = KeyGenParameterSpec.Builder(KEY_ALIAS, purposes)
    builder.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
    builder.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
    builder.setKeySize(256)
    val spec = builder.build()
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
    generator.init(spec)
    return generator.generateKey()
}
