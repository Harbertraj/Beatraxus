package com.beatraxus.app.subtitles.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * The viewer's own Groq API key, used by the online auto subtitles and subtitle translation. The app ships without a
 * key. It is kept encrypted on the phone, in its own file so signing out of OpenSubtitles does not erase it.
 */
open class GroqKeyStore(context: Context) {

    private val encryptedPrefs by lazy {
        EncryptedSharedPreferences.create(
            context,
            "groq_credentials",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    /** The saved key, or an empty string. A store that cannot be read counts as no key: the viewer is asked again. */
    open fun get(): String = runCatching { encryptedPrefs.getString(KEY, null) }.getOrNull().orEmpty()

    /** Saves [raw] without the spaces and line breaks a paste can bring. False when nothing could be saved. */
    open fun save(raw: String): Boolean {
        val key = clean(raw)
        if (key.isEmpty()) return false
        return runCatching { encryptedPrefs.edit().putString(KEY, key).commit() }.getOrDefault(false)
    }

    open fun clear() {
        runCatching { encryptedPrefs.edit().remove(KEY).apply() }
    }

    companion object {
        private const val KEY = "api_key"

        /** Keeps printable ASCII only; anything else is not part of a key and cannot go into an HTTP header. */
        fun clean(raw: String): String = raw.filter { it.code in 33..126 }
    }
}
