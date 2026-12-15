package com.beatraxus.app.depth3d.ai

import android.content.Context
import android.os.Process
import android.util.Log
import com.beatraxus.app.depth3d.Depth3DQuality
import com.beatraxus.app.fpsbooster.InferenceProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** What the AI 3D engine is doing, for the settings sheet. */
sealed interface Depth3DStatus {
    /** AI 3D is off, or no frame has been played with it yet. */
    object Idle : Depth3DStatus
    object NoModel : Depth3DStatus
    /** The model is being read and prepared; it is already known which one and on what. */
    data class Loading(val model: DepthModel, val provider: InferenceProvider) : Depth3DStatus
    data class Running(val model: DepthModel, val provider: InferenceProvider, val millis: Int) : Depth3DStatus
    /** The video plays as normal. */
    data class Failed(val reason: String) : Depth3DStatus
}

/** The status of the one engine that runs at a time (one video is playing at a time). */
object Depth3DRuntime {
    private val mutable = MutableStateFlow<Depth3DStatus>(Depth3DStatus.Idle)
    val status: StateFlow<Depth3DStatus> = mutable.asStateFlow()
    internal fun set(status: Depth3DStatus) { mutable.value = status }
}

/**
 * Makes depth maps from video frames, off the render thread.
 *
 * The render thread asks [acquireInput] for the picture buffer. It gets one only when no inference is running and
 * the next one is due, so there is never a queue: at most one frame is being worked on, the others are simply not
 * taken. It fills the buffer and calls [commit]. A single background thread then runs the model and publishes
 * the depth map, which the render thread collects with [pollDepth]. Between maps the last one stays in use.
 *
 * How often a map is made follows how long the model takes on this phone, so a slow phone does fewer, not
 * stalls the video. Any failure ends in [Depth3DStatus.Failed] and the video carries on without the effect.
 */
class DepthFrameProcessor(context: Context) {
    private val appContext = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread({
            // Just short of BACKGROUND (10): that level puts the thread, and the ONNX threads it starts, in
            // Android's background group (slow cores, small CPU share), so depth maps came very late. At normal
            // priority the model competed with the video's own threads and made it stutter. This is in between: the
            // model gets real CPU time but the video threads always go first.
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND - 1)
            runnable.run()
        }, "depth3d-inference").apply { isDaemon = true }
    }

    private val busy = AtomicBoolean(false)
    @Volatile private var closed = false
    @Volatile private var failed = false
    @Volatile var quality: Depth3DQuality = Depth3DQuality.BALANCED
    /**
     * The model the user picked by hand, or null for Auto. A change is picked up on the next frame: the running
     * session is closed and the chosen model is loaded in its place.
     */
    @Volatile var preferredModel: DepthModel? = null
        set(value) {
            if (field == value) return
            field = value
            modelChangeRequested = true
        }
    @Volatile private var modelChangeRequested = false
    private val deviceProfile by lazy { DeviceProfile.from(appContext) }
    @Volatile private var lastCommitNanos = 0L
    @Volatile private var averageMs = 0f
    @Volatile private var resetRequested = true
    /** Raised by [reset]; an inference that started before it must not publish its map. */
    @Volatile private var generation = 0

    // Used by the render thread only until commit(), then by the worker only until it clears [busy].
    private var inputBytes: ByteBuffer? = null
    private var inputW = 0
    private var inputH = 0

    // Worker thread only.
    private var engine: DepthEngine? = null
    private var engineModel: DepthModel? = null
    private var engineProvider: InferenceProvider? = null
    private var filter: DepthTemporalFilter? = null
    private var floatInput: FloatBuffer? = null
    private var rgbaCopy = ByteArray(0)
    private var raw = FloatArray(0)
    private var normalised = FloatArray(0)

    // Handed from the worker to the render thread.
    private val lock = Any()
    private var published = ByteArray(0)
    private var publishedW = 0
    private var publishedH = 0
    private var publishedVersion = 0L
    private var collectedVersion = 0L

    /** True once the model failed to load or run; the effect then shows the original picture. */
    val hasFailed: Boolean get() = failed

    /** Size of the picture the model is given, from the AI quality. */
    val inputWidth: Int get() = quality.inputWidth
    val inputHeight: Int get() = quality.inputHeight

    /** Size of the buffer [acquireInput] handed out last (the quality may have changed since). */
    val acquiredWidth: Int get() = inputW
    val acquiredHeight: Int get() = inputH

    /**
     * The buffer to fill with [inputWidth] x [inputHeight] RGBA pixels (top row first), or null when no new depth
     * map is wanted right now. Every non-null result must be followed by [commit] or [abort].
     */
    fun acquireInput(nowNanos: Long): ByteBuffer? {
        if (closed || failed) return null
        if (nowNanos - lastCommitNanos < intervalNanos()) return null
        if (!busy.compareAndSet(false, true)) return null
        val w = inputWidth
        val h = inputHeight
        var buffer = inputBytes
        if (buffer == null || inputW != w || inputH != h) {
            buffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            inputBytes = buffer
            inputW = w
            inputH = h
        }
        buffer.clear()
        return buffer
    }

    fun abort() {
        busy.set(false)
    }

    /**
     * Loads the model now, in the background, instead of when the first frame arrives. Loading takes a good while
     * (the file is read and the graph optimised), so doing it as soon as AI 3D is switched on makes the first
     * depth map come that much sooner. Safe to call often: it does nothing once the model is loaded.
     */
    fun warmUp() {
        if (closed || failed) return
        try {
            worker.execute {
                try {
                    if (!closed && !failed && engine == null) ensureEngine(quality.inputWidth, quality.inputHeight)
                } catch (e: Throwable) {
                    Log.w(TAG, "Warm-up failed", e)
                }
            }
        } catch (e: Exception) { // the executor was shut down
        }
    }

    fun commit(nowNanos: Long) {
        lastCommitNanos = nowNanos
        val w = inputW
        val h = inputH
        val startedIn = generation
        try {
            worker.execute { work(w, h, startedIn) }
        } catch (e: Exception) { // the executor was shut down
            busy.set(false)
        }
    }

    /**
     * Copies the newest depth map into [target] (width * height bytes, 0 = far .. 255 = near) when there is one the
     * caller has not had yet. Returns its width and height packed as `width shl 16 or height`, or 0 for none.
     */
    fun pollDepth(target: ByteBuffer): Int {
        synchronized(lock) {
            if (publishedVersion == collectedVersion || publishedW == 0) return 0
            if (target.capacity() < publishedW * publishedH) return 0
            target.clear()
            target.put(published, 0, publishedW * publishedH)
            target.flip()
            collectedVersion = publishedVersion
            return (publishedW shl 16) or publishedH
        }
    }

    /** Forget the depth of the picture before a seek or a new video; the next map starts fresh. */
    fun reset() {
        generation++
        resetRequested = true
        synchronized(lock) { publishedW = 0 }
    }

    fun close() {
        if (closed) return
        closed = true
        try {
            worker.execute { releaseEngine() } // runs after the inference in progress, so the session is never closed under it
        } catch (e: Exception) {
            // already shut down
        }
        worker.shutdown()
    }

    private fun intervalNanos(): Long {
        val minMs = when (quality) {
            Depth3DQuality.PERFORMANCE -> 80L
            Depth3DQuality.BALANCED -> 110L
            Depth3DQuality.QUALITY -> 160L
        }
        // Keep the model busy at most about 60% of the time: the rest is for the decoder and the rest of the phone.
        val ms = maxOf(minMs.toFloat(), averageMs * 1.6f).coerceAtMost(1500f)
        return (ms * 1_000_000f).toLong()
    }

    private fun work(w: Int, h: Int, startedIn: Int) {
        try {
            if (closed) return
            val input = inputBytes ?: return
            val depthEngine = ensureEngine(w, h) ?: return
            val start = System.nanoTime()

            if (rgbaCopy.size != w * h * 4) rgbaCopy = ByteArray(w * h * 4)
            input.rewind()
            input.get(rgbaCopy)
            val temporal = filter ?: return
            val sceneCut = temporal.isSceneChange(rgbaCopy)
            val reset = resetRequested || sceneCut
            resetRequested = false

            toModelInput(rgbaCopy, w, h)
            depthEngine.run(floatInput!!, w, h, raw)
            temporal.process(raw, normalised, reset)
            if (startedIn == generation) publish(w, h)

            val ms = (System.nanoTime() - start) / 1e6f
            averageMs = if (averageMs == 0f) ms else averageMs * 0.7f + ms * 0.3f
            val model = engineModel
            val provider = engineProvider
            if (model != null && provider != null) {
                Depth3DRuntime.set(Depth3DStatus.Running(model, provider, averageMs.toInt()))
            }
        } catch (e: Throwable) { // includes OutOfMemoryError: the video must go on
            Log.w(TAG, "Depth inference failed", e)
            failed = true
            Depth3DRuntime.set(Depth3DStatus.Failed(e.message?.take(120) ?: e.javaClass.simpleName))
            releaseEngine()
        } finally {
            busy.set(false)
        }
    }

    private fun ensureEngine(w: Int, h: Int): DepthEngine? {
        val size = w * h
        if (raw.size != size) {
            raw = FloatArray(size)
            normalised = FloatArray(size)
            filter = DepthTemporalFilter(w, h)
            floatInput = ByteBuffer.allocateDirect(3 * size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            resetRequested = true
        }
        if (modelChangeRequested) {
            modelChangeRequested = false
            val wanted = choose()?.first
            if (engine != null && wanted != null && wanted != engineModel) {
                releaseEngine()
                failed = false
                resetRequested = true
            }
        }
        engine?.let { return it }

        val (model, providers) = choose() ?: run {
            Depth3DRuntime.set(Depth3DStatus.NoModel)
            failed = true
            return null
        }
        var lastError: Throwable? = null
        for (provider in providers) {
            Depth3DRuntime.set(Depth3DStatus.Loading(model, provider))
            try {
                val opened = DepthEngine.open(DepthModelManager.file(appContext, model), provider)
                engine = opened
                engineModel = model
                engineProvider = provider
                return opened
            } catch (e: Throwable) {
                Log.w(TAG, "${model.label} on ${provider.label} did not load", e)
                lastError = e
            }
        }
        failed = true
        Depth3DRuntime.set(Depth3DStatus.Failed(lastError?.message?.take(120) ?: "The AI model could not be loaded"))
        return null
    }

    /**
     * The model and providers to try. The model the user picked comes first when it is installed. Otherwise a
     * measured result (the speed test in the sheet) decides, and without one the model that suits this phone
     * ([DepthModelRecommender]) is used. Providers: the measured one, then XNNPACK, then plain CPU. NNAPI is never
     * picked automatically.
     */
    private fun choose(): Pair<DepthModel, List<InferenceProvider>>? {
        val installed = DepthModel.entries.filter { DepthModelManager.isInstalled(appContext, it) }
        if (installed.isEmpty()) return null
        val measured = DepthBenchmark.state.value.fastest(quality)?.takeIf { it.model in installed }
        val recommendation = DepthModelRecommender.recommend(deviceProfile, measured?.model)
        val model = DepthModelRecommender.resolve(preferredModel, installed, recommendation) ?: return null
        val first = measured?.takeIf { it.model == model }?.provider ?: InferenceProvider.XNNPACK
        val providers = listOf(first, InferenceProvider.XNNPACK, InferenceProvider.CPU).distinct()
        return model to providers
    }

    /** RGBA bytes to the model's input: planar RGB, 0..1, minus the ImageNet mean, over its deviation. */
    private fun toModelInput(rgba: ByteArray, w: Int, h: Int) {
        val out = floatInput ?: return
        val plane = w * h
        for (i in 0 until plane) {
            val p = i * 4
            out.put(i, ((rgba[p].toInt() and 0xFF) / 255f - MEAN_R) / STD_R)
            out.put(plane + i, ((rgba[p + 1].toInt() and 0xFF) / 255f - MEAN_G) / STD_G)
            out.put(2 * plane + i, ((rgba[p + 2].toInt() and 0xFF) / 255f - MEAN_B) / STD_B)
        }
    }

    private fun publish(w: Int, h: Int) {
        synchronized(lock) {
            if (published.size != w * h) published = ByteArray(w * h)
            for (i in 0 until w * h) published[i] = (normalised[i] * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            publishedW = w
            publishedH = h
            publishedVersion++
        }
    }

    private fun releaseEngine() {
        try {
            engine?.close()
        } catch (e: Throwable) {
            Log.w(TAG, "Closing the depth engine failed", e)
        }
        engine = null
        engineModel = null
        engineProvider = null
    }

    private companion object {
        const val TAG = "DepthFrameProcessor"
        const val MEAN_R = 0.485f
        const val MEAN_G = 0.456f
        const val MEAN_B = 0.406f
        const val STD_R = 0.229f
        const val STD_G = 0.224f
        const val STD_B = 0.225f
    }
}
