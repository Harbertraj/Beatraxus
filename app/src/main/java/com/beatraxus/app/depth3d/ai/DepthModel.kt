package com.beatraxus.app.depth3d.ai

/**
 * The downloadable files of Depth Anything V2 Small (weights: Apache-2.0; see ATTRIBUTION.md). The larger Base and
 * Large models are non-commercial (CC-BY-NC-4.0) and must not be added here.
 *
 * Every URL is pinned to one commit of the export repository and every file to its SHA-256.
 */
enum class DepthModel(
    val label: String,
    val remoteName: String,
    val sha256: String,
    /** A shorter file cannot be complete. */
    val minBytes: Long,
    val sizeLabel: String
) {
    FP16(
        "Standard (fp16)",
        "model_fp16.onnx",
        "2df6223f206b5164e21f664ace61dabeb9bb6a49b8b5a3e00510b4807d0f5b04",
        45_000_000L,
        "50 MB"
    ),
    INT8(
        "Compact (8-bit)",
        "model_quantized.onnx",
        "fcf51f1b230362b28690bb9d1809bf0431f29cad20534e3f589bd7285547f20d",
        24_000_000L,
        "27 MB"
    ),
    FP32(
        "Full (fp32)",
        "model.onnx",
        "afb6a5c28f3b6bf1618c6e43f02073ef9dfdc70e937502d51603e57b0a1df10c",
        90_000_000L,
        "99 MB"
    );

    val url: String
        get() = "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/$REVISION/onnx/$remoteName"

    /** Name on disk; prefixed because the folder is shared with other models. */
    val fileName: String get() = "depth_anything_v2_small_$remoteName"

    companion object {
        const val REVISION = "f7421df0cc30f121782ab050d42f0a423291dcde"
    }
}
