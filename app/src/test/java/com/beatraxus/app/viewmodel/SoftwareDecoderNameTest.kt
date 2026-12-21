package com.beatraxus.app.viewmodel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftwareDecoderNameTest {
    @Test fun androidAndFfmpegDecodersAreSoftware() {
        assertTrue(isSoftwareVideoDecoder("c2.android.avc.decoder"))
        assertTrue(isSoftwareVideoDecoder("OMX.google.h264.decoder"))
        assertTrue(isSoftwareVideoDecoder("ffmpeg"))
    }

    @Test fun vendorDecodersAreHardware() {
        assertFalse(isSoftwareVideoDecoder("c2.qti.avc.decoder"))
        assertFalse(isSoftwareVideoDecoder("c2.mtk.avc.decoder"))
        assertFalse(isSoftwareVideoDecoder("OMX.qcom.video.decoder.avc"))
        assertFalse(isSoftwareVideoDecoder(null))
    }
}
