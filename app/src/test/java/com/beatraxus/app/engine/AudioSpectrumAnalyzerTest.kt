package com.beatraxus.app.engine

import org.junit.Assert.*
import org.junit.Test

class AudioSpectrumAnalyzerTest {

    @Test
    fun testDetectSpectralCutoff_FullBandwidth() {
        val buckets = 128
        val accum = DoubleArray(buckets) { 1.0 } // Flat spectrum
        val cutoff = AudioSpectrumAnalyzer.detectSpectralCutoff(accum, 1, 22050)
        assertEquals(22050, cutoff)
    }

    @Test
    fun testDetectSpectralCutoff_SharpCliff() {
        val buckets = 128
        val nyquist = 22050
        val hzPerBucket = nyquist.toDouble() / buckets
        // Cutoff at ~16kHz
        val cutoffBucket = (16000 / hzPerBucket).toInt()
        val accum = DoubleArray(buckets) { b ->
            if (b <= cutoffBucket) 1.0 else 1e-9
        }
        val cutoff = AudioSpectrumAnalyzer.detectSpectralCutoff(accum, 1, nyquist)
        // Should be around 16kHz
        assertTrue("Cutoff $cutoff should be near 16000", cutoff in 15500..16500)
    }

    @Test
    fun testIsSuspiciousCutoff() {
        // Normal 44.1kHz (Nyquist 22050), cutoff 21000 -> not suspicious (ratio > 0.92)
        assertFalse(AudioSpectrumAnalyzer.isSuspiciousCutoff(21000, 22050))
        
        // Cutoff 16000 -> suspicious
        assertTrue(AudioSpectrumAnalyzer.isSuspiciousCutoff(16000, 22050))
        
        // High-res 96kHz (Nyquist 48000), cutoff 22050 -> not suspicious by the < 21500 rule
        // (Most lossy encoders don't go this high, so 22kHz content in a 96kHz container 
        // is likely "real" or at least not a simple MP3 transcode).
        assertFalse(AudioSpectrumAnalyzer.isSuspiciousCutoff(22050, 48000))
    }

    @Test
    fun testDetectBitDepthPadding_Padded() {
        val histogram = IntArray(256)
        histogram[0] = 900 // 90% are 0
        histogram[128] = 100
        assertTrue(AudioSpectrumAnalyzer.detectBitDepthPadding(histogram, 1000, 24))
    }

    @Test
    fun testDetectBitDepthPadding_NotPadded() {
        val histogram = IntArray(256) { 4 } // Uniform distribution
        assertFalse(AudioSpectrumAnalyzer.detectBitDepthPadding(histogram, 1024, 24))
    }

    @Test
    fun testDetectBitDepthPadding_16Bit() {
        val histogram = IntArray(256)
        histogram[0] = 1000
        // Should return false regardless of histogram if declared bit depth is 16
        assertFalse(AudioSpectrumAnalyzer.detectBitDepthPadding(histogram, 1000, 16))
    }

    // ---- Authenticity logic (spectral edge + scoring) --------------------------------

    /** Builds a fake long-term power spectrum: gentle -dB/octave roll-off, optional brick wall. */
    private fun spectrum(nyquist: Int, wallHz: Int?): DoubleArray {
        val bins = 1024
        val bw = nyquist.toDouble() / bins
        return DoubleArray(bins) { i ->
            val f = (i + 0.5) * bw
            var db = -45.0 - 12.0 * kotlin.math.log10(1.0 + f / 1000.0) * 3.0 // natural roll-off
            if (wallHz != null && f > wallHz) db = -125.0                      // digital silence above the wall
            Math.pow(10.0, db / 10.0)
        }
    }

    private fun verdict(edge: AudioSpectrumAnalyzer.Companion.SpectralEdge, nyq: Int, padded: Boolean = false): Int =
        AudioSpectrumAnalyzer.scoreAuthenticity(edge, nyq, padded, mutableListOf())

    @Test
    fun fullBandCdIsOriginal() {
        val edge = AudioSpectrumAnalyzer.findSpectralEdge(spectrum(22050, null), 22050)
        assertFalse(edge.hasBrickWall)
        assertTrue(verdict(edge, 22050) >= 90)
    }

    @Test
    fun mp3StyleCutoffAt16kIsFlagged() {
        val edge = AudioSpectrumAnalyzer.findSpectralEdge(spectrum(22050, 16000), 22050)
        assertTrue(edge.hasBrickWall)
        assertTrue("edge ${edge.edgeHz}", edge.edgeHz in 15500..16500)
        assertTrue(verdict(edge, 22050) < 40)
    }

    @Test
    fun cutoffNear20kIsOnlyPossiblyUpscaled() {
        val edge = AudioSpectrumAnalyzer.findSpectralEdge(spectrum(22050, 20200), 22050)
        assertTrue(edge.hasBrickWall)
        val s = verdict(edge, 22050)
        assertTrue("score $s", s in 40..69)
    }

    @Test
    fun hiRes96kUpsampledFromCdIsFlagged() {
        val edge = AudioSpectrumAnalyzer.findSpectralEdge(spectrum(48000, 22050), 48000)
        assertTrue(edge.hasBrickWall)
        assertTrue(verdict(edge, 48000) < 40)
    }

    @Test
    fun genuineHiRes96kIsOriginal() {
        val edge = AudioSpectrumAnalyzer.findSpectralEdge(spectrum(48000, null), 48000)
        assertTrue(verdict(edge, 48000) >= 90)
    }

    @Test
    fun paddedBitDepthCapsScore() {
        val edge = AudioSpectrumAnalyzer.findSpectralEdge(spectrum(22050, null), 22050)
        assertTrue(verdict(edge, 22050, padded = true) <= 40)
    }

    // ---- Regression tests for the verified fixes ----------------------------------------

    @Test
    fun gentleLowpassSpreadOverSeveralKhzIsStillFlagged() {
        // 16 kHz low-pass spread over ~3 kHz: only ~15 dB per 600 Hz (missed before), ~40 dB over 1.5 kHz.
        val bins = 1024
        val bw = 22050.0 / bins
        val spec = DoubleArray(bins) { i ->
            val f = (i + 0.5) * bw
            val db = if (f < 16000) -50.0 else (-50.0 - (f - 16000) * 45.0 / 1500.0).coerceAtLeast(-120.0)
            Math.pow(10.0, db / 10.0)
        }
        val edge = AudioSpectrumAnalyzer.findSpectralEdge(spec, 22050)
        assertTrue("wall expected, drop=${edge.dropDb}", edge.hasBrickWall)
        assertTrue("edge ${edge.edgeHz}", edge.edgeHz in 15500..18500)
    }

    @Test
    fun naturalRollOffIsNotFlagged() {
        val bins = 1024
        val bw = 22050.0 / bins
        val spec = DoubleArray(bins) { i ->
            val f = (i + 0.5) * bw
            Math.pow(10.0, (-40.0 - 9.0 * kotlin.math.log10(1.0 + f / 500.0) * 3.0) / 10.0)
        }
        assertFalse(AudioSpectrumAnalyzer.findSpectralEdge(spec, 22050).hasBrickWall)
    }

    @Test
    fun sixteenBitGridDetectedWhatever24BitScaleTheDecoderUsed() {
        for (scale in doubleArrayOf(32768.0, 32767.0)) {
            for (k in intArrayOf(1, 3, 12345, 16385, 30000, -30000)) {
                assertTrue("k=$k scale=$scale", AudioSpectrumAnalyzer.isOnGrid(k / scale, scale))
            }
        }
        // a genuine 24-bit sample (noise a few LSBs below the 16-bit step) is off the grid
        assertFalse(AudioSpectrumAnalyzer.isOnGrid((12345 + 0.37) / 32768.0, 32768.0))
    }

    @Test
    fun paddedGridDetectionNeedsMostSamplesOnGridAndDeclaredHiRes() {
        assertTrue(AudioSpectrumAnalyzer.detectBitDepthPaddingGrid(4950, 5000, 24))
        assertFalse(AudioSpectrumAnalyzer.detectBitDepthPaddingGrid(150, 5000, 24))   // ~3% = genuine 24-bit
        assertFalse(AudioSpectrumAnalyzer.detectBitDepthPaddingGrid(5000, 5000, 16))  // 16-bit declared
        assertFalse(AudioSpectrumAnalyzer.detectBitDepthPaddingGrid(1000, 1000, 24))  // too few samples
    }

    @Test
    fun spectrogramBrightnessIsAbsoluteNotPerFrame() {
        val n = 2048
        fun peak(levelDb: Double): Float {
            val a = Math.pow(10.0, levelDb / 20.0)
            val buf = FloatArray(n) { (a * kotlin.math.sin(2.0 * Math.PI * 3000.0 * it / 44100.0)).toFloat() }
            return AudioSpectrumAnalyzer.computeSpectrogramFrame(buf, 44100).maxOrNull()!!
        }
        val loud = peak(-6.0)
        val mid = peak(-40.0)
        val quiet = peak(-70.0)
        assertTrue("loud=$loud", loud > 0.95f)
        assertTrue("mid=$mid should be dimmer than loud", mid < loud - 0.2f)
        assertTrue("quiet=$quiet should be dimmer than mid", quiet < mid - 0.2f)
    }

    @Test
    fun spectrogramBucketMatchesToneFrequency() {
        val n = 2048
        val sr = 44100
        for (f in intArrayOf(1000, 5000, 10000, 15000, 19000, 21000)) {
            val buf = FloatArray(n) { (0.5 * kotlin.math.sin(2.0 * Math.PI * f * it / sr)).toFloat() }
            val frame = AudioSpectrumAnalyzer.computeSpectrogramFrame(buf, sr)
            val b = frame.indices.maxByOrNull { frame[it] }!!
            val lo = b * (sr / 2.0) / frame.size
            val hi = (b + 1) * (sr / 2.0) / frame.size
            assertTrue("tone $f Hz in bucket $b ($lo..$hi)", f >= lo - 1 && f <= hi + 1)
        }
    }

    @Test
    fun testIsDeclaredLossless_AlacAndAmbiguousM4a() {
        val minute = 60_000L
        val mb = 1024L * 1024L
        // Explicit codec names
        assertTrue(AudioSpectrumAnalyzer.isDeclaredLossless("alac", 4 * minute, 20 * mb, 0))
        assertTrue(AudioSpectrumAnalyzer.isDeclaredLossless("FLAC", 4 * minute, 20 * mb, 0))
        assertFalse(AudioSpectrumAnalyzer.isDeclaredLossless("aac", 4 * minute, 20 * mb, 0))
        assertFalse(AudioSpectrumAnalyzer.isDeclaredLossless("mp3", 4 * minute, 40 * mb, 320000))
        // Bare m4a: ALAC-sized (about 5 MB/min) is lossless, a 256 kbps AAC (about 1.9 MB/min) is not
        assertTrue(AudioSpectrumAnalyzer.isDeclaredLossless("m4a", 4 * minute, 20 * mb, 0))
        assertFalse(AudioSpectrumAnalyzer.isDeclaredLossless("m4a", 4 * minute, 8 * mb, 256000))
        assertFalse(AudioSpectrumAnalyzer.isDeclaredLossless("m4a", 4 * minute, 20 * mb, 256000))
    }
}
