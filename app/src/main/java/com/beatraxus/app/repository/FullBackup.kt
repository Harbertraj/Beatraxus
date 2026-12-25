package com.beatraxus.app.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.sqlite.db.SupportSQLiteDatabase
import com.beatraxus.app.BeatraxusApplication
import com.beatraxus.app.repository.lastfm.LastFmRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** What the user can tick when exporting. */
enum class BackupSection(val label: String, val detail: String) {
    SETTINGS("Settings", "Appearance, sound and app settings"),
    ACCOUNTS("Accounts", "Google Drive, Telegram channels and Last.fm"),
    DEVICE_SONGS("Device songs and folders", "Scanned songs with their names and details"),
    CLOUD_SONGS("Cloud synced songs", "Songs synced from cloud and network sources"),
    ENRICHED("Enriched data", "Lyrics, artist pictures and song analysis"),
    PLAYLISTS("Playlists and history", "Playlists, favorites, bookmarks and play history")
}

/**
 * One encrypted file holding the ticked [BackupSection]s: gzipped JSON inside [BackupCrypto].
 * Database tables are copied column by column, so new columns are picked up without changes here.
 */
class FullBackup(context: Context) {
    private val context = context.applicationContext
    private val database = (this.context as BeatraxusApplication).database

    // ---------------------------------------------------------------- writing

    suspend fun create(sections: Set<BackupSection>, passphrase: CharArray): ByteArray = withContext(Dispatchers.IO) {
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("created", System.currentTimeMillis())

        val stores = JSONObject()
        val shared = JSONObject()
        val tables = JSONObject()
        val db = database.openHelper.writableDatabase

        if (BackupSection.SETTINGS in sections) {
            settingsStores().forEach { (name, store) -> stores.put(name, encodeStore(store)) }
            SETTINGS_PREFS.forEach { shared.put(it, encodeShared(it)) }
        }
        if (BackupSection.ACCOUNTS in sections) {
            accountStores().forEach { (name, store) -> stores.put(name, encodeStore(store)) }
        }
        val songFilters = buildList {
            if (BackupSection.DEVICE_SONGS in sections) add("source = 'LOCAL'")
            if (BackupSection.CLOUD_SONGS in sections) add("source != 'LOCAL'")
        }
        if (songFilters.isNotEmpty()) tables.put(SONGS, dump(db, SONGS, songFilters.joinToString(" OR ")))
        if (BackupSection.DEVICE_SONGS in sections) FOLDER_TABLES.forEach { tables.put(it, dump(db, it)) }
        if (BackupSection.ENRICHED in sections) ENRICHED_TABLES.forEach { tables.put(it, dump(db, it)) }
        if (BackupSection.PLAYLISTS in sections) {
            PLAYLIST_TABLES.forEach { tables.put(it, dump(db, it)) }
            shared.put(PLAY_STATS_PREFS, encodeShared(PLAY_STATS_PREFS))
        }
        root.put("stores", stores).put("shared", shared).put("tables", tables)

        val zipped = ByteArrayOutputStream()
        GZIPOutputStream(zipped).use { it.write(root.toString().toByteArray(Charsets.UTF_8)) }
        BackupCrypto.encrypt(zipped.toByteArray(), passphrase)
    }

    // ---------------------------------------------------------------- restoring

    /**
     * Restores everything the file holds. Nothing is changed unless the file decrypts and parses.
     * The app must be restarted afterwards ([restartApp]) so that every screen reads the new values.
     *
     * @throws BackupCrypto.WrongPassphraseException wrong password, or the file was changed
     * @throws BackupCrypto.InvalidBackupException not a full backup
     */
    suspend fun restore(blob: ByteArray, passphrase: CharArray, onProgress: (String) -> Unit = {}) =
        withContext(Dispatchers.IO) {
            val plain = BackupCrypto.decrypt(blob, passphrase)
            val root = try {
                JSONObject(
                    GZIPInputStream(ByteArrayInputStream(plain)).use { String(it.readBytes(), Charsets.UTF_8) }
                )
            } catch (e: Exception) {
                throw BackupCrypto.InvalidBackupException("Not a Beatraxus data backup")
            }
            if (root.optString("format") != FORMAT) {
                throw BackupCrypto.InvalidBackupException("Not a Beatraxus data backup")
            }

            onProgress("Restoring your library")
            val device = deviceSongs()
            val needsArt = mutableListOf<ContentValues>()
            val tables = root.optJSONObject("tables") ?: JSONObject()
            val db = database.openHelper.writableDatabase
            database.runInTransaction(Runnable {
                // Songs go first: bookmarks, chapters and the like refer to them.
                for (table in listOf(SONGS) + FOLDER_TABLES + ENRICHED_TABLES + PLAYLIST_TABLES) {
                    val data = tables.optJSONObject(table) ?: continue
                    restoreTable(db, table, data) { row ->
                        if (table != SONGS) true else prepareSong(row, device, needsArt)
                    }
                }
            })

            needsArt.forEachIndexed { index, row ->
                if (index % 20 == 0) onProgress("Restoring cover art ${index + 1} of ${needsArt.size}")
                restoreArt(db, row, device)
            }

            onProgress("Applying your settings")
            val stores = root.optJSONObject("stores") ?: JSONObject()
            settingsStores().forEach { (name, store) ->
                stores.optJSONObject(name)?.let { decodeStore(store, it, replace = true) }
            }
            accountStores().forEach { (name, store) ->
                stores.optJSONObject(name)?.let { decodeStore(store, it, replace = false) }
            }
            val shared = root.optJSONObject("shared") ?: JSONObject()
            (SETTINGS_PREFS + PLAY_STATS_PREFS).forEach { name ->
                shared.optJSONObject(name)?.let { decodeShared(name, it) }
            }
            // A restored library means the welcome screens are not needed again.
            val hasSongs = db.query("SELECT 1 FROM $SONGS LIMIT 1").use { it.moveToFirst() }
            if (hasSongs) {
                context.getSharedPreferences("beatraxus", Context.MODE_PRIVATE).edit()
                    .putBoolean("first_run", false).commit()
            }
            Unit
        }

    // ---------------------------------------------------------------- database

    private fun dump(db: SupportSQLiteDatabase, table: String, where: String? = null): JSONObject {
        val columns = JSONArray()
        val rows = JSONArray()
        db.query("SELECT * FROM $table" + (where?.let { " WHERE $it" } ?: "")).use { c ->
            c.columnNames.forEach { columns.put(it) }
            while (c.moveToNext()) {
                val row = JSONArray()
                for (i in 0 until c.columnCount) {
                    row.put(
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                            Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i).takeIf { it.isFinite() } ?: 0.0
                            Cursor.FIELD_TYPE_STRING -> c.getString(i)
                            else -> JSONObject.NULL
                        }
                    )
                }
                rows.put(row)
            }
        }
        return JSONObject().put("columns", columns).put("rows", rows)
    }

    private fun restoreTable(
        db: SupportSQLiteDatabase,
        table: String,
        data: JSONObject,
        accept: (ContentValues) -> Boolean
    ) {
        val present = HashSet<String>()
        val keys = mutableListOf<String>()
        db.query("PRAGMA table_info($table)").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(c.getColumnIndexOrThrow("name"))
                present += name
                if (c.getInt(c.getColumnIndexOrThrow("pk")) > 0) keys += name
            }
        }
        val columns = data.getJSONArray("columns")
        val rows = data.getJSONArray("rows")
        for (r in 0 until rows.length()) {
            val row = rows.getJSONArray(r)
            val values = ContentValues()
            for (i in 0 until columns.length()) {
                val column = columns.getString(i)
                if (column !in present) continue
                when (val value = row.opt(i)) {
                    null, JSONObject.NULL -> values.putNull(column)
                    is Int -> values.put(column, value.toLong())
                    is Long -> values.put(column, value)
                    is Number -> values.put(column, value.toDouble())
                    else -> values.put(column, value.toString())
                }
            }
            if (!accept(values)) continue
            // A row that no longer fits (its song is gone, say) is skipped rather than failing the restore.
            runCatching {
                // Never REPLACE: replacing a song would delete its bookmarks and chapters with it.
                val inserted = db.insert(table, SQLiteDatabase.CONFLICT_IGNORE, values)
                if (inserted == -1L && keys.isNotEmpty()) {
                    db.update(
                        table, SQLiteDatabase.CONFLICT_IGNORE, values,
                        keys.joinToString(" AND ") { "$it = ?" },
                        keys.map { values.get(it) }.toTypedArray()
                    )
                }
            }
        }
    }

    private class DeviceSong(val albumId: Long, val size: Long)

    private fun deviceSongs(): Map<String, DeviceSong> = runCatching {
        val songs = HashMap<String, DeviceSong>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.SIZE),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) songs[c.getString(0)] = DeviceSong(c.getLong(1), c.getLong(2))
        }
        songs
    }.getOrDefault(HashMap())

    /**
     * False for a device song whose file is not on this phone (deleted, or another phone). Cover files live in the
     * app's private folder, which uninstalling removes, so missing ones are noted to be made again.
     */
    private fun prepareSong(
        row: ContentValues,
        device: Map<String, DeviceSong>,
        needsArt: MutableList<ContentValues>
    ): Boolean {
        val isDeviceFile = row.getAsString("source") == "LOCAL" && row.getAsLong("isFromVideo") != 1L
        if (isDeviceFile && device.isNotEmpty()) {
            val onDevice = device[row.getAsString("id")] ?: return false
            if (onDevice.size != row.getAsLong("fileSizeBytes")) return false
        }
        val art = row.getAsString("albumArtUriString")
        if (art != null && art.startsWith("file:") && Uri.parse(art).path?.let { File(it).exists() } != true) {
            if (isDeviceFile) {
                needsArt += ContentValues(row)
            } else {
                // Cloud art is fetched again by the enrichment pass.
                row.putNull("albumArtUriString")
                row.put("albumArtFetchAttempted", 0L)
            }
        }
        return true
    }

    private fun restoreArt(db: SupportSQLiteDatabase, row: ContentValues, device: Map<String, DeviceSong>) {
        val id = row.getAsString("id") ?: return
        val target = Uri.parse(row.getAsString("albumArtUriString")).path?.let { File(it) } ?: return
        // Reading tags of ALAC files can crash the system's native reader, so those use the media store's cover.
        val written = row.getAsString("format") != "ALAC" && runCatching {
            val retriever = MediaMetadataRetriever()
            val bytes = try {
                retriever.setDataSource(context, Uri.parse(row.getAsString("uriString")))
                retriever.embeddedPicture
            } finally {
                retriever.release()
            } ?: return@runCatching false
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 512 && bounds.outHeight / (sample * 2) >= 512) sample *= 2
            val bitmap = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return@runCatching false
            target.parentFile?.mkdirs()
            FileOutputStream(target).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            bitmap.recycle()
            true
        }.getOrDefault(false)
        if (!written) {
            val albumId = device[id]?.albumId ?: return
            val fallback = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
            db.execSQL("UPDATE $SONGS SET albumArtUriString = ? WHERE id = ?", arrayOf<Any>(fallback.toString(), id))
        }
    }

    // ---------------------------------------------------------------- preferences

    private fun settingsStores(): Map<String, DataStore<Preferences>> = mapOf(
        "appearance" to AppearancePreferences(context).rawStore,
        "dsp" to DspPreferences(context).rawStore
    )

    private fun accountStores(): Map<String, DataStore<Preferences>> = mapOf(
        "lastfm" to LastFmRepository(context).rawStore,
        "telegram" to TelegramChannelRepository(context).rawStore,
        "drive" to DriveAccountRepository(context).rawStore
    )

    // Every value keeps its type, because JSON alone cannot tell an Int from a Long or a Float.
    private fun encode(value: Any?): JSONArray? = when (value) {
        is String -> JSONArray().put("s").put(value)
        is Boolean -> JSONArray().put("b").put(value)
        is Int -> JSONArray().put("i").put(value)
        is Long -> JSONArray().put("l").put(value)
        is Float -> if (value.isFinite()) JSONArray().put("f").put(value.toDouble()) else null
        is Double -> if (value.isFinite()) JSONArray().put("d").put(value) else null
        is Set<*> -> JSONArray().put("ss").put(JSONArray(value.filterIsInstance<String>()))
        else -> null
    }

    private fun strings(array: JSONArray): Set<String> = (0 until array.length()).map { array.getString(it) }.toSet()

    private suspend fun encodeStore(store: DataStore<Preferences>): JSONObject {
        val out = JSONObject()
        store.data.first().asMap().forEach { (key, value) -> encode(value)?.let { out.put(key.name, it) } }
        return out
    }

    private suspend fun decodeStore(store: DataStore<Preferences>, data: JSONObject, replace: Boolean) {
        store.edit { p ->
            if (replace) p.clear()
            for (name in data.keys()) {
                val entry = data.getJSONArray(name)
                when (entry.getString(0)) {
                    "s" -> p[stringPreferencesKey(name)] = entry.getString(1)
                    "b" -> p[booleanPreferencesKey(name)] = entry.getBoolean(1)
                    "i" -> p[intPreferencesKey(name)] = entry.getInt(1)
                    "l" -> p[longPreferencesKey(name)] = entry.getLong(1)
                    "f" -> p[floatPreferencesKey(name)] = entry.getDouble(1).toFloat()
                    "d" -> p[doublePreferencesKey(name)] = entry.getDouble(1)
                    "ss" -> p[stringSetPreferencesKey(name)] = strings(entry.getJSONArray(1))
                }
            }
        }
    }

    private fun encodeShared(name: String): JSONObject {
        val out = JSONObject()
        context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
            if (!isDeviceState(key)) encode(value)?.let { out.put(key, it) }
        }
        return out
    }

    private fun decodeShared(name: String, data: JSONObject) {
        val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
        for (key in data.keys()) {
            if (isDeviceState(key)) continue
            val entry = data.getJSONArray(key)
            when (entry.getString(0)) {
                "s" -> editor.putString(key, entry.getString(1))
                "b" -> editor.putBoolean(key, entry.getBoolean(1))
                "i" -> editor.putInt(key, entry.getInt(1))
                "l" -> editor.putLong(key, entry.getLong(1))
                "f" -> editor.putFloat(key, entry.getDouble(1).toFloat())
                "ss" -> editor.putStringSet(key, strings(entry.getJSONArray(1)))
            }
        }
        editor.commit()
    }

    /** Values that describe this run of the app, not a choice of the user. */
    private fun isDeviceState(key: String) = key == "first_run" || key.startsWith("bg_video_")

    companion object {
        private const val FORMAT = "beatraxus-full"
        private const val SONGS = "songs"
        private const val PLAY_STATS_PREFS = "beatraxus_play_stats"
        private val SETTINGS_PREFS = listOf("beatraxus", "livetv", "beatraxus_display", "stem_prefs")
        private val FOLDER_TABLES = listOf("music_folders", "video_folders")
        private val ENRICHED_TABLES =
            listOf("lyrics", "artist_art_cache", "song_ai_analysis", "song_quality", "loudness_cache")
        private val PLAYLIST_TABLES = listOf(
            "playlists", "video_playlists", "favorites", "recently_played", "recently_played_videos",
            "bookmarks", "chapters", "highlights", "intro_outro_ranges", "video_chapters"
        )

        /** Starts the app afresh so every screen and service reads the restored data. */
        fun restartApp(context: Context) {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
            Runtime.getRuntime().exit(0)
        }
    }
}

/**
 * The backup file inside the "Beatraxus" folder of a place the user picked. The folder is outside the app, so it
 * survives uninstalling; after a reinstall the user picks it once again to give the new app access.
 */
object BackupFolder {
    const val FOLDER_NAME = "Beatraxus"
    const val FILE_NAME = "beatraxus_auto_backup.btxdata"
    private const val TEMP_NAME = "beatraxus_auto_backup.new.btxdata"
    private const val MIME = "application/octet-stream"

    /** Writes next to the old file first, so a backup cut short never destroys the last good one. */
    fun write(context: Context, tree: Uri, bytes: ByteArray) {
        val resolver = context.contentResolver
        val root = rootDocument(tree)
        val folder = if (isBackupFolder(tree)) root else {
            find(context, tree, root, FOLDER_NAME)
                ?: DocumentsContract.createDocument(resolver, root, DocumentsContract.Document.MIME_TYPE_DIR, FOLDER_NAME)
                ?: throw IOException("Could not create the $FOLDER_NAME folder")
        }
        find(context, tree, folder, TEMP_NAME)?.let { DocumentsContract.deleteDocument(resolver, it) }
        val temp = DocumentsContract.createDocument(resolver, folder, MIME, TEMP_NAME)
            ?: throw IOException("Could not create the backup file")
        (resolver.openOutputStream(temp) ?: throw IOException("Could not write the backup file"))
            .use { it.write(bytes) }
        find(context, tree, folder, FILE_NAME)?.let { DocumentsContract.deleteDocument(resolver, it) }
        DocumentsContract.renameDocument(resolver, temp, FILE_NAME)
    }

    /** The backup in the picked folder (or its Beatraxus folder), or null when there is none. */
    fun read(context: Context, tree: Uri): ByteArray? {
        val root = rootDocument(tree)
        val folders = listOfNotNull(root, find(context, tree, root, FOLDER_NAME))
        for (folder in folders) {
            val file = find(context, tree, folder, FILE_NAME) ?: find(context, tree, folder, TEMP_NAME) ?: continue
            return context.contentResolver.openInputStream(file)?.use { it.readBytes() }
        }
        return null
    }

    private fun rootDocument(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun isBackupFolder(tree: Uri): Boolean =
        DocumentsContract.getTreeDocumentId(tree).substringAfterLast(':').substringAfterLast('/') == FOLDER_NAME

    private fun find(context: Context, tree: Uri, folder: Uri, name: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(folder))
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == name) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        return null
    }
}
