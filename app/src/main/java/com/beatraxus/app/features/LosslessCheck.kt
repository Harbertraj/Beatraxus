package com.beatraxus.app.features

import android.content.Context
import com.beatraxus.app.engine.AudioSpectrumAnalyzer.LosslessAuthenticity
import com.beatraxus.app.engine.AudioSpectrumAnalyzer.QuickCheck
import com.beatraxus.app.model.Song
import com.beatraxus.app.model.SongSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/**
 * "Lossless audio check": runs the Inspector's spectrum / authenticity analysis over the whole library and
 * remembers one small verdict per song, so the Smart Library can list fake lossless / fake hi-res files
 * and keep them out of the genuine Lossless and Hi-Res Audio lists.
 */
enum class LosslessVerdict(val code: String) {
    /** ORIGINAL or LIKELY lossless: the spectrum looks like a genuine lossless source. */
    REAL("R"),
    /** Possibly upscaled: not certain enough to call fake, so it stays in the normal lists. */
    DOUBTFUL("D"),
    /** Definitely upscaled / transcoded from a lossy source, or zero-padded bit depth. */
    FAKE("F"),
    /** The file itself is lossy, so "lossless" does not apply. */
    LOSSY("L"),
    /** Too short / too quiet, or decoding failed. Retried on the next check. */
    UNKNOWN("U");

    companion object {
        fun fromCode(code: String?): LosslessVerdict = values().firstOrNull { it.code == code } ?: UNKNOWN
    }
}

/** [cutoffHz] is the detected spectral cutoff; 0 when unknown (verdicts saved by older versions have none). */
data class StoredVerdict(val verdict: LosslessVerdict, val sizeBytes: Long, val cutoffHz: Int = 0)

/** Verdict for [song], ignored when the file's size changed since it was checked (file was replaced). */
fun Map<String, StoredVerdict>.verdictOf(song: Song): LosslessVerdict? =
    this[song.id]?.takeIf {
        it.sizeBytes <= 0L || song.fileSizeBytes <= 0L || it.sizeBytes == song.fileSizeBytes
    }?.verdict

/** Same definition the Hi-Res Audio smart list has always used. */
fun isHiResSong(song: Song): Boolean = song.bitDepth >= 24 || song.sampleRateHz >= 88200

fun isLosslessFormatSong(song: Song): Boolean =
    song.format.lowercase().removePrefix(".") in LOSSLESS_FORMATS

fun songExtension(song: Song): String =
    song.format.trim().removePrefix(".").uppercase().ifBlank { "?" }

private fun normalizeForMatch(text: String): String =
    text.lowercase()
        .replace(Regex("[(\\[][^)\\]]*[)\\]]"), " ")
        .filter { it.isLetterOrDigit() }

private fun artistsMatch(a: String, b: String): Boolean {
    val x = normalizeForMatch(a)
    val y = normalizeForMatch(b)
    if (x.isEmpty() || y.isEmpty() || x == "unknown" || y == "unknown" || x == "unknownartist" || y == "unknownartist") return true
    return x == y || x.contains(y) || y.contains(x)
}

/**
 * For every fake song in [fakes], the best other copy of the same track in the library: same title, same artist
 * (or an unknown one) and a duration within 3 seconds. Only lossless-format copies that are not fake qualify;
 * a copy the check found genuine beats one that was never checked, which beats a doubtful one, and hi-res wins ties.
 */
fun findBetterCopies(
    fakes: List<Song>,
    allSongs: List<Song>,
    verdicts: Map<String, StoredVerdict>
): Map<String, Song> {
    if (fakes.isEmpty()) return emptyMap()
    val byTitle = HashMap<String, MutableList<Song>>()
    for (song in allSongs) {
        if (!isLosslessFormatSong(song)) continue
        val key = normalizeForMatch(song.title)
        if (key.isEmpty()) continue
        byTitle.getOrPut(key) { ArrayList() }.add(song)
    }
    fun score(song: Song): Int {
        val base = when (verdicts.verdictOf(song)) {
            LosslessVerdict.REAL -> 30
            null, LosslessVerdict.UNKNOWN -> 20
            LosslessVerdict.DOUBTFUL -> 10
            else -> return -1
        }
        return base + if (isHiResSong(song)) 5 else 0
    }
    val out = HashMap<String, Song>()
    for (fake in fakes) {
        val candidates = byTitle[normalizeForMatch(fake.title)] ?: continue
        val best = candidates
            .filter {
                it.id != fake.id &&
                    kotlin.math.abs(it.durationMs - fake.durationMs) <= 3000L &&
                    artistsMatch(it.artist, fake.artist) &&
                    score(it) >= 0
            }
            .maxByOrNull { score(it) }
        if (best != null) out[fake.id] = best
    }
    return out
}

private fun LosslessAuthenticity?.toVerdict(): LosslessVerdict = when (this) {
    LosslessAuthenticity.ORIGINAL_LOSSLESS, LosslessAuthenticity.LIKELY_LOSSLESS -> LosslessVerdict.REAL
    LosslessAuthenticity.POSSIBLY_UPSCALED -> LosslessVerdict.DOUBTFUL
    LosslessAuthenticity.DEFINITELY_UPSCALED -> LosslessVerdict.FAKE
    LosslessAuthenticity.LOSSY_FORMAT -> LosslessVerdict.LOSSY
    LosslessAuthenticity.INCONCLUSIVE, null -> LosslessVerdict.UNKNOWN
}

/**
 * Compact persistent store (SharedPreferences, so no database migration):
 * "v_<songId>" -> "<code>|<sizeBytes>|<cutoffHz>". The cutoff part is optional so older saved results still load.
 */
object LosslessCheckStore {
    private const val PREFS = "beatraxus_lossless_check"
    private const val PREFIX = "v_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadAll(context: Context): Map<String, StoredVerdict> {
        val out = HashMap<String, StoredVerdict>()
        for ((key, value) in prefs(context).all) {
            if (!key.startsWith(PREFIX) || value !is String) continue
            val parts = value.split('|')
            out[key.removePrefix(PREFIX)] = StoredVerdict(
                LosslessVerdict.fromCode(parts.getOrNull(0)),
                parts.getOrNull(1)?.toLongOrNull() ?: 0L,
                parts.getOrNull(2)?.toIntOrNull() ?: 0
            )
        }
        return out
    }

    fun putAll(context: Context, entries: Map<String, StoredVerdict>) {
        if (entries.isEmpty()) return
        val editor = prefs(context).edit()
        for ((id, sv) in entries) editor.putString(PREFIX + id, "${sv.verdict.code}|${sv.sizeBytes}|${sv.cutoffHz}")
        editor.apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }
}

/** Everything the results card shows. Maps are extension -> count, biggest first. */
class LosslessCheckSummary(
    val realLossless: List<Pair<String, Int>>,
    val realHiRes: List<Pair<String, Int>>,
    val fakeLossless: List<Pair<String, Int>>,
    val fakeHiRes: List<Pair<String, Int>>,
    val doubtful: Int,
    val unjudged: Int,
    /** Lossless-format songs that were not checked yet (or are cloud files, which are never downloaded for this). */
    val notChecked: Int,
    /** Songs in a lossy format: nothing to check. */
    val lossy: Int
) {
    val realLosslessCount get() = realLossless.sumOf { it.second }
    val realHiResCount get() = realHiRes.sumOf { it.second }
    val fakeLosslessCount get() = fakeLossless.sumOf { it.second }
    val fakeHiResCount get() = fakeHiRes.sumOf { it.second }
    val checkedCount get() = realLosslessCount + realHiResCount + fakeLosslessCount + fakeHiResCount + doubtful + unjudged
    val hasResults get() = checkedCount > 0
}

fun summarizeLosslessCheck(songs: List<Song>, verdicts: Map<String, StoredVerdict>): LosslessCheckSummary {
    val realLossless = HashMap<String, Int>()
    val realHiRes = HashMap<String, Int>()
    val fakeLossless = HashMap<String, Int>()
    val fakeHiRes = HashMap<String, Int>()
    var doubtful = 0
    var unjudged = 0
    var notChecked = 0
    var lossy = 0
    for (song in songs) {
        if (!isLosslessFormatSong(song)) { lossy++; continue }
        val ext = songExtension(song)
        val hiRes = isHiResSong(song)
        when (verdicts.verdictOf(song)) {
            LosslessVerdict.REAL -> (if (hiRes) realHiRes else realLossless).merge(ext, 1) { a, b -> a + b }
            LosslessVerdict.FAKE -> (if (hiRes) fakeHiRes else fakeLossless).merge(ext, 1) { a, b -> a + b }
            LosslessVerdict.DOUBTFUL -> doubtful++
            LosslessVerdict.UNKNOWN, LosslessVerdict.LOSSY -> unjudged++
            null -> notChecked++
        }
    }
    fun sorted(m: Map<String, Int>) = m.toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    return LosslessCheckSummary(
        realLossless = sorted(realLossless),
        realHiRes = sorted(realHiRes),
        fakeLossless = sorted(fakeLossless),
        fakeHiRes = sorted(fakeHiRes),
        doubtful = doubtful,
        unjudged = unjudged,
        notChecked = notChecked,
        lossy = lossy
    )
}

/**
 * Process-wide runner. It owns its own scope, so leaving the settings screen does not stop a check; it keeps
 * going while the app process is alive and can be cancelled from the settings card. Progress is saved in
 * batches, so a cancelled / killed check resumes where it stopped (already-checked songs are skipped).
 */
object LosslessCheckRunner {
    data class Progress(
        val running: Boolean = false,
        val done: Int = 0,
        val total: Int = 0,
        val currentTitle: String = "",
        val finished: Boolean = false,
        val cancelled: Boolean = false
    )

    private const val WORKERS = 2
    private const val FLUSH_EVERY = 20

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var loaded = false

    private val _verdicts = MutableStateFlow<Map<String, StoredVerdict>>(emptyMap())
    val verdicts: StateFlow<Map<String, StoredVerdict>> = _verdicts.asStateFlow()

    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    /** Loads the saved verdicts once. Safe to call from any composable; the disk read happens off the main thread. */
    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        val app = context.applicationContext
        val stored = withContext(Dispatchers.IO) { LosslessCheckStore.loadAll(app) }
        synchronized(this) {
            if (!loaded) {
                loaded = true
                _verdicts.update { stored + it }
            }
        }
    }

    fun isRunning(): Boolean = job?.isActive == true

    /**
     * @param force re-check songs that already have a verdict. Without it only new / unchecked songs run.
     * @param analyze the Inspector's analysis for one song (returns null when decoding failed).
     */
    internal fun start(
        context: Context,
        songs: List<Song>,
        force: Boolean,
        analyze: suspend (Song) -> QuickCheck?
    ) {
        if (isRunning()) return
        val app = context.applicationContext
        // Mark as running before the service starts, so its watcher never sees a stale "finished" state.
        _progress.value = Progress(running = true)
        job = scope.launch {
            ensureLoaded(app)
            val existing = _verdicts.value
            // Lossless-format songs on this device only: lossy files have nothing to check and cloud files
            // would have to be downloaded first.
            val todo = songs.filter {
                it.source == SongSource.LOCAL && isLosslessFormatSong(it) &&
                    (force || existing.verdictOf(it).let { v -> v == null || v == LosslessVerdict.UNKNOWN })
            }
            _progress.value = Progress(running = true, total = todo.size)

            val lock = Any()
            val batch = HashMap<String, StoredVerdict>()
            val done = AtomicInteger(0)
            val next = AtomicInteger(0)

            fun flush() {
                val snapshot = synchronized(lock) { HashMap(batch).also { batch.clear() } }
                if (snapshot.isEmpty()) return
                LosslessCheckStore.putAll(app, snapshot)
                _verdicts.update { it + snapshot }
            }

            var cancelled = false
            try {
                coroutineScope {
                    repeat(WORKERS) {
                        launch {
                            while (isActive) {
                                val i = next.getAndIncrement()
                                if (i >= todo.size) break
                                val song = todo[i]
                                _progress.update { it.copy(currentTitle = song.title) }
                                val check = try {
                                    analyze(song)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (t: Throwable) {
                                    null
                                }
                                val pendingCount = synchronized(lock) {
                                    batch[song.id] = StoredVerdict(check?.authenticity.toVerdict(), song.fileSizeBytes, check?.cutoffHz ?: 0)
                                    batch.size
                                }
                                val d = done.incrementAndGet()
                                _progress.update { it.copy(done = d) }
                                if (pendingCount >= FLUSH_EVERY) flush()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                cancelled = true
            } finally {
                withContext(NonCancellable) { flush() }
                _progress.update { it.copy(running = false, finished = !cancelled, cancelled = cancelled, currentTitle = "") }
            }
        }
        // Safety net: if the job dies before reaching its finally block (e.g. cancelled while loading the saved
        // verdicts), never leave the UI / service thinking a check is still running.
        job?.invokeOnCompletion {
            _progress.update { p -> if (p.running) p.copy(running = false, cancelled = true, currentTitle = "") else p }
        }
        // Foreground service + partial wake lock so the check keeps running when the app is left or the
        // screen is locked (it stops itself when the check ends).
        com.beatraxus.app.service.LosslessCheckService.start(app)
    }

    fun cancel() {
        job?.cancel()
    }

    /** Suspends until the current check (if any) has fully finished, including its final save. */
    suspend fun awaitIdle() {
        job?.join()
    }

    /** Forgets every saved verdict (the Smart Library lists go back to the plain format-based filters). */
    fun clearAll(context: Context) {
        if (isRunning()) return
        LosslessCheckStore.clear(context)
        _verdicts.value = emptyMap()
        _progress.value = Progress()
    }
}
