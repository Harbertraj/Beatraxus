package com.beatraxus.app.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The daily backup: its switch, ticked sections, folder and password. These live in their own preference file,
 * which is never part of a backup. The password is kept encrypted with a key that stays in this phone's Keystore.
 */
object AutoBackup {
    private const val PREFS = "full_backup"
    private const val WORK = "beatraxus_daily_backup"
    private const val KEY_ALIAS = "beatraxus_backup_password"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean("enabled", false)

    fun lastBackup(context: Context) = prefs(context).getLong("last_backup", 0L)

    fun lastError(context: Context): String? = prefs(context).getString("last_error", null)

    fun sections(context: Context): Set<BackupSection> {
        val saved = prefs(context).getStringSet("sections", null) ?: return BackupSection.entries.toSet()
        return BackupSection.entries.filter { it.name in saved }.toSet()
    }

    fun setSections(context: Context, sections: Set<BackupSection>) {
        prefs(context).edit().putStringSet("sections", sections.map { it.name }.toSet()).apply()
    }

    /** Turns the daily backup on. The first one runs straight away. */
    fun enable(context: Context, folder: Uri, passphrase: CharArray) {
        context.contentResolver.takePersistableUriPermission(
            folder, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val bytes = String(passphrase).toByteArray(Charsets.UTF_8)
        val secret = cipher.doFinal(bytes)
        bytes.fill(0)
        prefs(context).edit()
            .putBoolean("enabled", true)
            .putString("folder", folder.toString())
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("secret", Base64.encodeToString(secret, Base64.NO_WRAP))
            .remove("last_error")
            .commit()
        schedule(context)
    }

    fun disable(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        prefs(context).edit().putBoolean("enabled", false).remove("iv").remove("secret").apply()
    }

    private fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS).build()
        )
    }

    /** Writes one backup now with the saved folder, password and sections. */
    suspend fun runNow(context: Context) = withContext(Dispatchers.IO) {
        try {
            val folder = prefs(context).getString("folder", null) ?: error("No backup folder chosen")
            val passphrase = passphrase(context)
            try {
                val bytes = FullBackup(context).create(sections(context), passphrase)
                BackupFolder.write(context, Uri.parse(folder), bytes)
            } finally {
                passphrase.fill('\u0000')
            }
            prefs(context).edit().putLong("last_backup", System.currentTimeMillis()).remove("last_error").apply()
        } catch (e: Exception) {
            prefs(context).edit().putString("last_error", e.message ?: "Backup failed").apply()
            throw e
        }
    }

    private fun passphrase(context: Context): CharArray {
        val iv = Base64.decode(prefs(context).getString("iv", null) ?: error("No password saved"), Base64.NO_WRAP)
        val secret = Base64.decode(prefs(context).getString("secret", null) ?: error("No password saved"), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(secret), Charsets.UTF_8).toCharArray()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!AutoBackup.isEnabled(applicationContext)) return Result.success()
        return try {
            AutoBackup.runNow(applicationContext)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}
