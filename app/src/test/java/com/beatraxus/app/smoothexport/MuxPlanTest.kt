package com.beatraxus.app.smoothexport

import com.beatraxus.app.smoothexport.MuxPlan.Stream
import org.junit.Assert.assertEquals
import org.junit.Test

class MuxPlanTest {
    private val video = Stream(0, "video", "h264")

    @Test fun dolbyAndAacStayInMp4() {
        val plan = MuxPlan.plan(listOf(video, Stream(1, "audio", "eac3"), Stream(2, "audio", "aac")), 0)
        assertEquals("mp4", plan.extension)
    }

    @Test fun dtsAndSubtitlesGoToMkv() {
        val plan = MuxPlan.plan(
            listOf(video, Stream(1, "audio", "dts"), Stream(2, "subtitle", "hdmv_pgs_subtitle"), Stream(3, "subtitle", "mov_text")), 0
        )
        assertEquals("mkv", plan.extension)
        assertEquals(listOf(2 to "copy", 3 to "srt"), plan.subtitles)
    }

    @Test fun rotatedVideoStaysMp4() {
        val plan = MuxPlan.plan(listOf(video, Stream(1, "audio", "opus"), Stream(2, "subtitle", "subrip")), 90)
        assertEquals("mp4", plan.extension)
        assertEquals(listOf(2 to "mov_text"), plan.subtitles)
    }
}
