package com.beatraxus.app.model

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists")
    fun getAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM recently_played_videos WHERE videoId = :videoId")
    suspend fun getRecentlyPlayedByVideoId(videoId: String): VideoRecentlyPlayedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)
}

@Dao
interface VideoPlaylistDao {
    @Query("SELECT * FROM video_playlists")
    fun getAllPlaylists(): Flow<List<VideoPlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: VideoPlaylistEntity)

    @Query("DELETE FROM video_playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites")
    fun getAllFavorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM recently_played_videos WHERE videoId = :videoId")
    suspend fun getRecentlyPlayedByVideoId(videoId: String): VideoRecentlyPlayedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun removeFavorite(songId: String)

    @Query("DELETE FROM favorites WHERE LOWER(accountEmail) = LOWER(:email)")
    suspend fun deleteByAccount(email: String)
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    suspend fun getLyrics(songId: String): LyricsEntity?

    @Query("DELETE FROM lyrics WHERE songId IN (:songIds)")
    suspend fun deleteLyricsBySongIds(songIds: List<String>)

    @Query("SELECT * FROM recently_played_videos WHERE videoId = :videoId")
    suspend fun getRecentlyPlayedByVideoId(videoId: String): VideoRecentlyPlayedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLyrics(lyrics: LyricsEntity)
}

@Dao
interface RecentlyPlayedDao {
    @Query("SELECT * FROM recently_played ORDER BY timestamp DESC")
    fun getAllRecentlyPlayed(): Flow<List<RecentlyPlayedEntity>>

    @Query("SELECT * FROM recently_played_videos WHERE videoId = :videoId")
    suspend fun getRecentlyPlayedByVideoId(videoId: String): VideoRecentlyPlayedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addRecentlyPlayed(item: RecentlyPlayedEntity)

    @Query("DELETE FROM recently_played WHERE songId = :songId")
    suspend fun removeRecentlyPlayed(songId: String)

    @Query("DELETE FROM recently_played WHERE LOWER(accountEmail) = LOWER(:email)")
    suspend fun deleteByAccount(email: String)
}

@Dao
interface VideoRecentlyPlayedDao {
    @Query("SELECT * FROM recently_played_videos ORDER BY timestamp DESC")
    fun getAllRecentlyPlayed(): Flow<List<VideoRecentlyPlayedEntity>>

    @Query("SELECT * FROM recently_played_videos WHERE videoId = :videoId")
    suspend fun getRecentlyPlayedByVideoId(videoId: String): VideoRecentlyPlayedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addRecentlyPlayed(item: VideoRecentlyPlayedEntity)

    @Query("DELETE FROM recently_played_videos WHERE videoId = :videoId")
    suspend fun removeRecentlyPlayed(videoId: String)

    @Query("DELETE FROM recently_played_videos WHERE LOWER(accountEmail) = LOWER(:email)")
    suspend fun deleteByAccount(email: String)

    @Query("SELECT * FROM recently_played_videos ORDER BY timestamp DESC LIMIT :limit")
    fun getContinueWatching(limit: Int): Flow<List<VideoRecentlyPlayedEntity>>
}

@Database(
    entities = [
        PlaylistEntity::class, FavoriteEntity::class, SongEntity::class, RecentlyPlayedEntity::class,
        LyricsEntity::class, FolderEntity::class, VideoFolderEntity::class, AiAnalysisEntity::class, ArtistArtEntity::class,
        SongQualityEntity::class, BookmarkEntity::class, ChapterEntity::class, HighlightEntity::class,
        LoudnessEntity::class, VideoRecentlyPlayedEntity::class, IntroOutroRange::class, VideoChapterEntity::class,
        VideoPlaylistEntity::class
    ],
    version = 36,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun videoPlaylistDao(): VideoPlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun songDao(): SongDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun folderDao(): FolderDao
    abstract fun videoFolderDao(): VideoFolderDao
    abstract fun recentlyPlayedDao(): RecentlyPlayedDao
    abstract fun videoRecentlyPlayedDao(): VideoRecentlyPlayedDao
    abstract fun aiAnalysisDao(): AiAnalysisDao
    abstract fun artistArtDao(): ArtistArtDao
    abstract fun songQualityDao(): SongQualityDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun chapterDao(): ChapterDao
    abstract fun highlightDao(): HighlightDao
    abstract fun loudnessDao(): LoudnessDao
    abstract fun introOutroDao(): IntroOutroDao
    abstract fun videoChapterDao(): VideoChapterDao

    companion object {
        /** The old AI EQ "learning" table is gone: AI EQ now keeps its profiles in a JSON cache (engine/aieq). */
        /** Video playlists get their own table (they used to be mixed into the audio playlists). */
        // Google Drive songs that have no cover, or only Drive's expiring thumbnail link, read their embedded cover
        // once more (the cloud art pass was improved), so songs that do have a cover in the file now show it.
        // Cloud WAV songs without a cover read their embedded cover again (the WAV cover reader was fixed for cloud files).
        /** AI analysis keeps the song's major/minor-ness (-1 = not measured yet) so mood can use it. */
        val MIGRATION_35_36 = object : Migration(35, 36) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE song_ai_analysis ADD COLUMN modeMajor REAL NOT NULL DEFAULT -1")
            }
        }
        val MIGRATION_34_35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE songs SET albumArtFetchAttempted = 0 " +
                    "WHERE source IN ('GDRIVE','DROPBOX','BOX','NEXTCLOUD','TELEGRAM') " +
                    "AND (albumArtUriString IS NULL OR albumArtUriString LIKE 'http%') " +
                    "AND (LOWER(format) LIKE '%wav%' OR LOWER(uriString) LIKE '%.wav%')"
                )
            }
        }
        val MIGRATION_33_34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE songs SET albumArtFetchAttempted = 0 " +
                    "WHERE source = 'GDRIVE' AND (albumArtUriString IS NULL OR albumArtUriString LIKE 'http%')"
                )
            }
        }
        val MIGRATION_32_33 = object : Migration(32, 33) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `video_playlists` " +
                        "(`id` TEXT NOT NULL, `name` TEXT NOT NULL, `videoIds` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }
        val MIGRATION_31_32 = object : Migration(31, 32) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS ai_eq_corrections")
            }
        }
        val MIGRATION_30_31 = object : Migration(30, 31) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lyrics ADD COLUMN providerId TEXT")
                db.execSQL("ALTER TABLE lyrics ADD COLUMN fetchedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lyrics ADD COLUMN isValidated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lyrics ADD COLUMN durationMs INTEGER")
            }
        }
        val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {}
        }
        val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS ai_eq_corrections (
                        id TEXT NOT NULL PRIMARY KEY,
                        genre TEXT NOT NULL,
                        mood TEXT NOT NULL,
                        delta31 REAL NOT NULL DEFAULT 0.0,
                        delta62 REAL NOT NULL DEFAULT 0.0,
                        delta125 REAL NOT NULL DEFAULT 0.0,
                        delta250 REAL NOT NULL DEFAULT 0.0,
                        delta500 REAL NOT NULL DEFAULT 0.0,
                        delta1k REAL NOT NULL DEFAULT 0.0,
                        delta2k REAL NOT NULL DEFAULT 0.0,
                        delta4k REAL NOT NULL DEFAULT 0.0,
                        delta8k REAL NOT NULL DEFAULT 0.0,
                        delta16k REAL NOT NULL DEFAULT 0.0,
                        updateCount INTEGER NOT NULL DEFAULT 0,
                        lastUpdated INTEGER NOT NULL)
                """.trimIndent())
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_ai_eq_corrections_genre_mood ON ai_eq_corrections(genre, mood)")
            }
        }
        val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recently_played_videos ADD COLUMN lastAudioTrackIndex INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE recently_played_videos ADD COLUMN lastSubtitleTrackIndex INTEGER NOT NULL DEFAULT -1")
            }
        }
        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS video_chapters (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        videoId TEXT NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        label TEXT NOT NULL,
                        thumbnailPath TEXT)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_chapters_videoId ON video_chapters(videoId)")
            }
        }
        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recently_played_videos RENAME COLUMN lastPosition TO lastPositionMs")
                db.execSQL("ALTER TABLE recently_played_videos ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS intro_outro_ranges (
                        folderPath TEXT NOT NULL PRIMARY KEY,
                        startMs INTEGER NOT NULL,
                        endMs INTEGER NOT NULL,
                        lastUpdated INTEGER NOT NULL)
                """.trimIndent())
            }
        }
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recently_played_videos ADD COLUMN lastAspectRatio TEXT")
            }
        }
        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN isFromVideo INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE songs ADD COLUMN videoUriString TEXT")
            }
        }
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recently_played_videos ADD COLUMN lastPosition INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN telegramChatId INTEGER")
                db.execSQL("ALTER TABLE songs ADD COLUMN telegramMessageId INTEGER")
                db.execSQL("ALTER TABLE songs ADD COLUMN telegramFileId INTEGER")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN albumArtFetchAttempted INTEGER NOT NULL DEFAULT 0")
                // Reset the flag for cloud songs that are missing art so they get
                // picked up by the new enrichment pass on the next scan.
                db.execSQL(
                    "UPDATE songs SET albumArtFetchAttempted = 0 " +
                    "WHERE albumArtUriString IS NULL AND (source = 'GDRIVE' OR source = 'TELEGRAM')"
                )
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS artist_art_cache (
                        normalizedKey TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        imageUrl TEXT,
                        fetchedAt INTEGER NOT NULL)
                """.trimIndent())
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE song_ai_analysis ADD COLUMN moodTags TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS song_quality (
                        songId TEXT NOT NULL PRIMARY KEY,
                        bitrateKbps INTEGER NOT NULL,
                        sampleRateHz INTEGER NOT NULL,
                        bitDepth INTEGER NOT NULL,
                        codec TEXT NOT NULL,
                        lufs REAL NOT NULL,
                        dynamicRange REAL NOT NULL,
                        truePeakDb REAL NOT NULL,
                        clippedSamplePct REAL NOT NULL,
                        stereoWidth REAL NOT NULL,
                        freqRangeLowHz REAL NOT NULL,
                        freqRangeHighHz REAL NOT NULL,
                        qualityScore INTEGER NOT NULL,
                        qualityTier TEXT NOT NULL,
                        analysisVersion INTEGER NOT NULL,
                        lastAnalyzed INTEGER NOT NULL)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_song_quality_songId ON song_quality(songId)")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN telegramChannelUrl TEXT")
                db.execSQL("ALTER TABLE songs ADD COLUMN isEnriched INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE songs ADD COLUMN lastSyncTimestamp INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN lyricsOffsetMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS bookmarks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        songId TEXT NOT NULL,
                        timeMs INTEGER NOT NULL,
                        label TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(songId) REFERENCES songs(id) ON UPDATE NO ACTION ON DELETE CASCADE)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bookmarks_songId ON bookmarks(songId)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS chapters (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        songId TEXT NOT NULL,
                        startMs INTEGER NOT NULL,
                        label TEXT NOT NULL,
                        color INTEGER NOT NULL,
                        FOREIGN KEY(songId) REFERENCES songs(id) ON UPDATE NO ACTION ON DELETE CASCADE)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chapters_songId ON chapters(songId)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS highlights (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        songId TEXT NOT NULL,
                        timeMs INTEGER NOT NULL,
                        type TEXT NOT NULL,
                        label TEXT NOT NULL,
                        FOREIGN KEY(songId) REFERENCES songs(id) ON UPDATE NO ACTION ON DELETE CASCADE)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_highlights_songId ON highlights(songId)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS loudness_cache (
                        songId TEXT NOT NULL PRIMARY KEY,
                        data TEXT NOT NULL,
                        lastAnalyzed INTEGER NOT NULL,
                        FOREIGN KEY(songId) REFERENCES songs(id) ON UPDATE NO ACTION ON DELETE CASCADE)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_loudness_cache_songId ON loudness_cache(songId)")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE music_folders ADD COLUMN lastModified INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS recently_played_videos (
                        videoId TEXT NOT NULL PRIMARY KEY,
                        timestamp INTEGER NOT NULL,
                        accountEmail TEXT)
                """.trimIndent())
            }
        }
    }
}
