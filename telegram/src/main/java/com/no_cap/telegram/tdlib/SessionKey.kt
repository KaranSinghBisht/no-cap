package com.no_cap.telegram.tdlib

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The 32-byte key that encrypts TDLib's session database. It is stored wrapped by an AES key that never
 * leaves Android Keystore, so a copied app folder can't be opened elsewhere.
 */
internal object SessionKey {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "nocap.tdlib.session"
    private const val PREFS = "nocap.tdlib"
    private const val PREF_WRAPPED = "wrapped"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** [isNew] is true when no usable key existed, so any old session database must be wiped. */
    class Loaded(val key: ByteArray, val isNew: Boolean)

    fun load(context: Context): Loaded {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(PREF_WRAPPED, null)
        if (stored != null) {
            try {
                return Loaded(unwrap(Base64.decode(stored, Base64.NO_WRAP)), isNew = false)
            } catch (e: GeneralSecurityException) {
                // The Keystore key is gone (for example after a device restore): start a new session below.
                prefs.edit().remove(PREF_WRAPPED).apply()
            }
        }
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString(PREF_WRAPPED, Base64.encodeToString(wrap(key), Base64.NO_WRAP)).apply()
        return Loaded(key, isNew = true)
    }

    fun forget(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS)
    }

    private fun keystoreKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    private fun wrap(raw: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keystoreKey()) }
        return cipher.iv + cipher.doFinal(raw)
    }

    private fun unwrap(blob: ByteArray): ByteArray {
        if (blob.size <= IV_BYTES) throw GeneralSecurityException("Stored session key is damaged")
        val iv = blob.copyOfRange(0, IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            .apply { init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(TAG_BITS, iv)) }
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }
}
