package com.beatraxus.app.depth3d.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.beatraxus.app.depth3d.Depth3DQuality
import com.beatraxus.app.fpsbooster.InferenceProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class DepthBenchmarkResult(
    val model: DepthModel,
    val provider: InferenceProvider,
    val quality: Depth3DQuality,
    /** Median time of one depth map, or null when this combination failed. */
    val medianMs: Float?,
    val error: String? = null
)

data class DepthBenchmarkState(
    val running: String? = null,
    val results: List<DepthBenchmarkResult> = emptyList(),
    val message: String? = null
) {
    /** The fastest combination that worked, at [quality]. */
    fun fastest(quality: Depth3DQuality): DepthBenchmarkResult? =
        results.filter { it.quality == quality && it.medianMs != null }.minByOrNull { it.medianMs!! }

    /** Plain text the user can copy and send. */
    fun report(): String = buildString {
        append("BeatRaxus AI 3D benchmark: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
        append(", Android ").append(Build.VERSION.RELEASE).append('\n')
        results.forEach { r ->
            append(r.quality.label).append(' ').append(r.quality.inputWidth).append('x').append(r.quality.inputHeight)
            append(" | ").append(r.model.label).append(" | ").append(r.provider.label).append(" | ")
            append(r.medianMs?.let { "${it.toInt()} ms" } ?: "failed: ${r.error}").append('\n')
        }
    }
}

/**
 * Times every installed model on XNNPACK and CPU at one quality, on a synthetic picture. It measures speed only,
 * not how good the depth is. One session exists at a time and results are kept while the app runs.
 */
object DepthBenchmark {
    private const val TAG = "DepthBenchmark"
    private const val RUNS = 5
    private val PROVIDERS = listOf(InferenceProvider.XNNPACK, InferenceProvider.CPU)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutableState = MutableStateFlow(DepthBenchmarkState())
    val state: StateFlow<DepthBenchmarkState> = mutableState.asStateFlow()
    private var job: Job? = null

    @Synchronized
    fun start(context: Context, quality: Depth3DQuality) {
        // A cancelled run may still be inside its last inference; do not put a second session beside it.
        if (job?.isCompleted == false) return
        val appContext = context.applicationContext
        val models = DepthModel.entries.filter { DepthModelManager.isInstalled(appContext, it) }
        if (models.isEmpty()) return
        mutableState.update { s ->
            s.copy(running = "Starting", message = null, results = s.results.filter { it.quality != quality })
        }
        job = scope.launch {
            var message: String? = null
            try {
                for (model in models) for (provider in PROVIDERS) {
                    ensureActive()
                    if (isLowOnMemory(appContext)) {
                        message = "Stopped: the phone is low on memory. Close other apps and try again."
                        return@launch
                    }
                    mutableState.update { it.copy(running = "${model.label} on ${provider.label}") }
                    val result = measure(appContext, model, provider, quality, this)
                    mutableState.update { it.copy(results = it.results + result) }
                }
            } finally {
                mutableState.update { it.copy(running = null, message = message) }
            }
        }
    }

    /** Stops after the inference that is running now. */
    @Synchronized
    fun cancel() {
        job?.cancel()
    }

    private fun measure(
        context: Context,
        model: DepthModel,
        provider: InferenceProvider,
        quality: Depth3DQuality,
        job: CoroutineScope
    ): DepthBenchmarkResult = try {
        val width = quality.inputWidth
        val height = quality.inputHeight
        val input = ByteBuffer.allocateDirect(3 * width * height * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (i in 0 until input.capacity()) input.put(i, (i % width) / width.toFloat() - 0.5f)
        val depth = FloatArray(width * height)
        val times = FloatArray(RUNS)
        DepthEngine.open(DepthModelManager.file(context, model), provider).use { engine ->
            engine.run(input, width, height, depth) // warm-up
            for (i in times.indices) {
                job.ensureActive()
                val start = System.nanoTime()
                engine.run(input, width, height, depth)
                times[i] = (System.nanoTime() - start) / 1e6f
            }
        }
        times.sort()
        DepthBenchmarkResult(model, provider, quality, times[RUNS / 2])
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) { // includes OutOfMemoryError: report it and keep the player alive
        Log.w(TAG, "${model.label} on ${provider.label} failed", e)
        DepthBenchmarkResult(model, provider, quality, null, e.message?.take(160) ?: e.javaClass.simpleName)
    }

    private fun isLowOnMemory(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }.lowMemory
    }
}
