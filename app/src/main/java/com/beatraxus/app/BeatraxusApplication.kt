package com.beatraxus.app

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.beatraxus.app.addons.AddonManager
import com.beatraxus.app.model.AppDatabase
import com.beatraxus.app.telegram.TdLibManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class BeatraxusApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        // Only image.tmdb.org / themoviedb.org requests use the TMDB route (DNS-over-HTTPS + optional proxy, for ISPs that
        // block TMDB); every other image request goes through a plain client exactly as before.
        val callFactory: () -> okhttp3.Call.Factory = { com.beatraxus.app.xray.TmdbNetwork.hostAwareCallFactory(this) }
        return ImageLoader.Builder(this)
            .callFactory(callFactory)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }
    val database: AppDatabase by lazy {
        Room.databaseBuilder(
            this,
            AppDatabase::class.java,
            "beatraxus_db"
        ).addMigrations(
            AppDatabase.MIGRATION_11_12, 
            AppDatabase.MIGRATION_12_13, 
            AppDatabase.MIGRATION_13_14, 
            AppDatabase.MIGRATION_14_15, 
            AppDatabase.MIGRATION_15_16,
            AppDatabase.MIGRATION_16_17,
            AppDatabase.MIGRATION_17_18,
            AppDatabase.MIGRATION_18_19,
            AppDatabase.MIGRATION_19_20,
            AppDatabase.MIGRATION_20_21,
            AppDatabase.MIGRATION_21_22,
            AppDatabase.MIGRATION_22_23,
            AppDatabase.MIGRATION_23_24,
            AppDatabase.MIGRATION_24_25,
            AppDatabase.MIGRATION_25_26,
            AppDatabase.MIGRATION_26_27,
            AppDatabase.MIGRATION_27_28,
            AppDatabase.MIGRATION_28_29,
            AppDatabase.MIGRATION_29_30,
            AppDatabase.MIGRATION_30_31,
            AppDatabase.MIGRATION_31_32,
            AppDatabase.MIGRATION_32_33,
            AppDatabase.MIGRATION_33_34,
            AppDatabase.MIGRATION_34_35,
            AppDatabase.MIGRATION_35_36
        )
         .fallbackToDestructiveMigration(false)
         .build()
    }

    val tdLibManager: TdLibManager by lazy {
        TdLibManager.getInstance(this)
    }

    val driveAccountRepository by lazy { com.beatraxus.app.repository.DriveAccountRepository(this) }
    val dropboxAccountRepository by lazy { com.beatraxus.app.repository.DropboxAccountRepository(this) }
    val boxAccountRepository by lazy { com.beatraxus.app.repository.BoxAccountRepository(this) }
    val nextcloudAccountRepository by lazy { com.beatraxus.app.repository.NextcloudAccountRepository(this) }
    val smbConnectionRepository by lazy { com.beatraxus.app.repository.SmbConnectionRepository(this) }
    val ftpConnectionRepository by lazy { com.beatraxus.app.repository.FtpConnectionRepository(this) }
    val smbFolderBrowser by lazy { com.beatraxus.app.network.SmbFolderBrowser() }
    val ftpFolderBrowser by lazy { com.beatraxus.app.network.FtpFolderBrowser() }

    // Released once clearTemporaryCache() has finished (it runs on a background thread, see onCreate).
    private val cacheCleanupDone = CountDownLatch(1)

    val cloudCacheManager by lazy {
        // The startup cleanup deletes files under cloud_cache; wait (briefly, it is only a few file deletes) for it so the cache
        // manager never starts using files the cleanup is about to delete.
        cacheCleanupDone.await(1, TimeUnit.SECONDS)
        com.beatraxus.app.drive.CloudCacheManager.getInstance(
            this,
            driveAccountRepository,
            dropboxAccountRepository,
            boxAccountRepository,
            nextcloudAccountRepository,
            smbConnectionRepository,
            ftpConnectionRepository,
            smbFolderBrowser,
            ftpFolderBrowser
        )
    }

    override fun onCreate() {
        super.onCreate()

        // Cheap, and other code assumes it has run, so it stays on the main thread.
        AddonManager.init(this)
        com.beatraxus.app.ui.theme.FontStore.init(this)
        com.beatraxus.app.livetv.LiveTvStore.init(this)

        // Everything below does disk I/O or loads a large native library (TDLib). It used to run
        // right here on the main thread, which delays the process's first frame and starves the
        // main thread while MainActivity is already asking for AudioPlaybackService to go
        // foreground (the cause of the "stuck on open" hangs and of the occasional
        // "did not call startForeground() in time" crash). Run it on a background thread instead.
        // Three start-up threads instead of one queue. They used to run one after another, and the first-open-only
        // video-codec probe and the TDLib load sat IN FRONT of the database warm-up. On the very first launch (the
        // probe really runs then) the warm-up was therefore late, PlayerViewModel found the database not ready and the
        // MAIN thread created it itself (schema creation, disk I/O): the "hangs the first time, fine afterwards" start.
        //   critical : what the first frame needs, in the order it needs it.
        //   telegram : TDLib's native load (heavy; the UI waits on it only when Telegram is used).
        //   probe    : the codec probe. Nothing waits for it, so it runs at background priority and never competes
        //              with the UI thread for CPU.
        val critical = Executors.newSingleThreadExecutor { r -> Thread(r, "beatraxus-startup") }
        val telegram = Executors.newSingleThreadExecutor { r -> Thread(r, "beatraxus-startup-tdlib") }
        val probe = Executors.newSingleThreadExecutor { r ->
            Thread({
                try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) } catch (_: Throwable) {}
                r.run()
            }, "beatraxus-startup-probe")
        }
        critical.execute {
            // Measured head-related responses for headphone surround (160 KB). Until they are in, the headphone
            // surround stage uses its built-in head model and switches over by itself (see DspPipeline.syncBinauralChannels).
            try {
                assets.open("hrtf/Default HRTF.mhr").use {
                    com.beatraxus.app.engine.HrtfDataset.shared = com.beatraxus.app.engine.HrtfDataset.parse(it.readBytes())
                }
            } catch (t: Throwable) {
                Log.w("BeatraxusApplication", "HRTF dataset not loaded; headphone surround keeps its head model", t)
            }
        }
        critical.execute {
            // Saved screen refresh rate (Settings > Appearance); MainActivity re-applies it when this value arrives.
            try { com.beatraxus.app.perf.RefreshRateManager.init(this) } catch (_: Throwable) {}
        }
        critical.execute {
            // Clear temporary cloud cache on app start
            try {
                clearTemporaryCache()
            } finally {
                cacheCleanupDone.countDown()
            }
        }
        critical.execute {
            // PlayerViewModel is constructed on the main thread before the first frame and touches these
            // lazies. Building them here (they are thread-safe lazies) means the main thread finds them
            // ready instead of opening the Room database / creating the cache manager itself.
            try {
                cacheCleanupDone.await(2, TimeUnit.SECONDS)
                cloudCacheManager
                database.openHelper.writableDatabase // opens the DB and runs any pending migration off the main thread
                driveAccountRepository; dropboxAccountRepository
                boxAccountRepository; nextcloudAccountRepository; smbConnectionRepository; ftpConnectionRepository
            } catch (t: Throwable) {
                Log.w("BeatraxusApplication", "Startup warm-up failed (the UI will build these itself)", t)
            }
        }
        telegram.execute {
            // Initialize TDLib early to ensure it runs once and is ready for use. getInstance() is
            // synchronized, so a concurrent first use from the UI thread just waits for it.
            try {
                TdLibManager.initialize(this)
            } catch (t: Throwable) {
                Log.e("BeatraxusApplication", "TDLib initialization failed", t)
            }
        }
        probe.execute {
            // First open (and after a system update): ask the phone what video it can decode and show, so the video
            // player can pick the best decoder and say up front when a file is beyond the phone.
            try { com.beatraxus.app.engine.VideoCapabilityProbe.ensure(this) } catch (_: Throwable) {}
        }
        critical.shutdown() // queued tasks still run; the threads exit afterwards
        telegram.shutdown()
        probe.shutdown()
    }

    fun clearTelegramCache() {
        try {
            val tdlibFilesDir = java.io.File(cacheDir, "tdlib/files")
            if (tdlibFilesDir.exists()) {
                tdlibFilesDir.deleteRecursively()
                tdlibFilesDir.mkdirs()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun clearTemporaryCache() {
        try {
            val cacheDirRoot = cacheDir
            val cloudCacheDir = java.io.File(cacheDirRoot, "cloud_cache")
            if (cloudCacheDir.exists()) {
                cloudCacheDir.listFiles()?.forEach { 
                    // Only clear files that are definitely from Telegram if we want to be safe,
                    // but the user's current code clears everything.
                    // I will leave the GDrive part alone as requested "dont touch gdrive cache related codes".
                    it.delete() 
                }
            }
            // Also clear the LRU map preferences
            getSharedPreferences("playback_lru_prefs", MODE_PRIVATE).edit().clear().apply()

            // DO NOT clear TDLib's internal raw download cache (clearTelegramCache()) here anymore.
            // TDLib manages its own files and deleting them manually causes "File not found" errors
            // when trying to play songs after an app restart.
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
