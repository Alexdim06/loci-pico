package io.github.alexdim06.loci.content

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** The user's API key, stored with Android Keystore-backed encryption. If the Keystore is unusable the key lives in memory only (never plain text on disk). */
class SecureKey(context: Context) {
    private val sp = runCatching {
        EncryptedSharedPreferences.create(
            context, "loci_secure", MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()
    private var mem = ""

    fun get(): String = sp?.let { runCatching { it.getString(NAME, "") }.getOrNull() } ?: mem
    fun set(key: String) { mem = key; sp?.let { runCatching { it.edit().putString(NAME, key).apply() } } }
    private companion object { const val NAME = "api_key" }
}
