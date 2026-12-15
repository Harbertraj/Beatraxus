package com.beatraxus.app.depth3d.ai

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import com.beatraxus.app.fpsbooster.InferenceProvider
import java.io.File
import java.nio.FloatBuffer

/**
 * One ONNX Runtime session of the depth model on one provider. Input `[1, 3, H, W]` float32 (ImageNet-normalised
 * RGB), output `[1, H, W]` relative inverse depth (larger = nearer).
 *
 * Not thread safe: create, run and close it from a single thread, so that a session is never closed while it runs.
 */
class DepthEngine private constructor(
    private val environment: OrtEnvironment,
    private val session: OrtSession,
    private val inputName: String
) : AutoCloseable {

    /** Runs the model once and writes the depth map into [depth] (width * height values). */
    fun run(input: FloatBuffer, width: Int, height: Int, depth: FloatArray) {
        input.rewind()
        val shape = longArrayOf(1, 3, height.toLong(), width.toLong())
        OnnxTensor.createTensor(environment, input, shape).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { result ->
                val output = result.get(0) as? OnnxTensor ?: error("The model returned no tensor")
                val values = output.floatBuffer ?: error("The model output is not numeric")
                check(values.remaining() == depth.size) {
                    "Unexpected depth size ${values.remaining()}, expected ${depth.size}"
                }
                values.get(depth)
            }
        }
    }

    override fun close() = session.close()

    companion object {
        // One core is left for the video decoder, the renderer and the UI.
        private const val THREADS = 3

        /** Throws when [provider] cannot load the model. */
        fun open(model: File, provider: InferenceProvider): DepthEngine {
            val environment = OrtEnvironment.getEnvironment()
            val session = OrtSession.SessionOptions().use { options ->
                options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                options.setInterOpNumThreads(1)
                when (provider) {
                    InferenceProvider.XNNPACK -> {
                        // XNNPACK has its own thread pool; a second one would oversubscribe the cores.
                        options.addXnnpack(mapOf("intra_op_num_threads" to "$THREADS"))
                        options.setIntraOpNumThreads(1)
                    }
                    InferenceProvider.NNAPI -> {
                        options.addNnapi()
                        options.setIntraOpNumThreads(THREADS)
                    }
                    InferenceProvider.CPU -> options.setIntraOpNumThreads(THREADS)
                }
                environment.createSession(model.absolutePath, options)
            }
            try {
                val name = session.inputNames.first()
                val type = (session.inputInfo.getValue(name).info as? TensorInfo)?.type
                check(type == OnnxJavaType.FLOAT) { "This model needs $type input, which is not supported" }
                return DepthEngine(environment, session, name)
            } catch (e: Throwable) {
                session.close()
                throw e
            }
        }
    }
}
