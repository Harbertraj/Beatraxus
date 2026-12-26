package com.beatraxus.app.smoothexport

/** Which container and which subtitle codecs the finished copy needs (no Android types, unit tested). */
object MuxPlan {
    /** One stream of the source file, as FFprobe names it. */
    data class Stream(val index: Int, val type: String, val codec: String)

    /** [subtitles]: source stream index to the FFmpeg codec it is written with. */
    data class Plan(val extension: String, val subtitles: List<Pair<Int, String>>)

    private val MP4_AUDIO = setOf("aac", "ac3", "eac3", "mp3", "alac")
    private val TEXT_SUBTITLES = setOf("subrip", "srt", "ass", "ssa", "webvtt", "mov_text", "text")

    /** Closed captions inside the data stream: FFmpeg cannot write them as a track of their own. */
    private val UNWRITABLE = setOf("eia_608", "none", "")

    /**
     * MP4 when everything fits it unchanged, else MKV, which carries any audio and subtitle format. A rotated video
     * stays MP4 (this FFmpeg's MKV writer loses the rotation).
     */
    fun plan(streams: List<Stream>, rotation: Int): Plan {
        val subtitles = streams.filter { it.type == "subtitle" && it.codec !in UNWRITABLE }
        val fitsMp4 = streams.filter { it.type == "audio" }.all { it.codec in MP4_AUDIO } &&
            subtitles.all { it.codec == "mov_text" }
        return if (fitsMp4 || rotation % 360 != 0) mp4(subtitles) else mkv(subtitles)
    }

    fun mkv(subtitles: List<Stream>) = Plan(
        "mkv", subtitles.map { it.index to if (it.codec == "mov_text") "srt" else "copy" }
    )

    private fun mp4(subtitles: List<Stream>) = Plan("mp4", subtitles.mapNotNull {
        when (it.codec) {
            "mov_text", "dvd_subtitle" -> it.index to "copy"
            in TEXT_SUBTITLES -> it.index to "mov_text"
            else -> null   // picture subtitles MP4 cannot hold
        }
    })
}
