package com.harroyuz.bemanichartviewer.data

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Wrap only a random data key in Android Keystore. Song bytes never go through Binder. */
internal class AudioKey(private val prefs: SharedPreferences) {
    val value: SecretKey by lazy {
        val alias = "bemani-playback-v1"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(alias, null) as? SecretKey
        val master = existing ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val saved = prefs.getString("wrapped", null)
        if (existing != null && saved != null) {
            val bytes = Base64.getDecoder().decode(saved)
            cipher.init(Cipher.DECRYPT_MODE, master, GCMParameterSpec(128, bytes, 0, 12))
            SecretKeySpec(cipher.doFinal(bytes, 12, bytes.size - 12), "AES")
        } else {
            val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            cipher.init(Cipher.ENCRYPT_MODE, master)
            val encoded = Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(key.encoded))
            check(prefs.edit().putString("wrapped", encoded).commit())
            key
        }
    }
}
