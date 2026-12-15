package com.beatraxus.app.depth3d

import com.beatraxus.app.depth3d.ai.DepthModel
import com.beatraxus.app.depth3d.ai.DepthModelRecommender
import com.beatraxus.app.depth3d.ai.DeviceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DepthModelRecommenderTest {
    private val gib = 1024L * 1024 * 1024
    private fun phone(ramGib: Long, cores: Int, lowRam: Boolean = false) = DeviceProfile(ramGib * gib, cores, lowRam)

    @Test fun tiersFollowMemoryAndCores() {
        assertEquals(DeviceProfile.Tier.ENTRY, phone(2, 8).tier)
        assertEquals(DeviceProfile.Tier.ENTRY, phone(8, 8, lowRam = true).tier)
        assertEquals(DeviceProfile.Tier.MID, phone(4, 8).tier)
        assertEquals(DeviceProfile.Tier.MID, phone(8, 6).tier)
        assertEquals(DeviceProfile.Tier.HIGH, phone(8, 8).tier)
    }

    @Test fun entryPhoneGetsTheCompactModelFirst() {
        assertEquals(DepthModel.INT8, DepthModelRecommender.recommend(phone(2, 8)).best)
    }

    @Test fun highEndPhoneGetsTheFullModelFirst() {
        val r = DepthModelRecommender.recommend(phone(12, 8))
        assertEquals(listOf(DepthModel.FP32, DepthModel.FP16, DepthModel.INT8), r.ranked)
    }

    @Test fun everyRecommendationListsEveryModelOnce() {
        listOf(phone(2, 4), phone(4, 8), phone(12, 8)).forEach {
            val ranked = DepthModelRecommender.recommend(it).ranked
            assertEquals(DepthModel.entries.toSet(), ranked.toSet())
            assertEquals(DepthModel.entries.size, ranked.size)
        }
    }

    @Test fun aSpeedTestResultComesFirst() {
        val r = DepthModelRecommender.recommend(phone(12, 8), measuredFastest = DepthModel.INT8)
        assertEquals(DepthModel.INT8, r.best)
        assertEquals(DepthModel.entries.size, r.ranked.size)
    }

    @Test fun autoUsesTheBestInstalledModel() {
        val r = DepthModelRecommender.recommend(phone(12, 8))
        assertEquals(DepthModel.FP16, DepthModelRecommender.resolve(null, listOf(DepthModel.FP16, DepthModel.INT8), r))
    }

    @Test fun aManualChoiceWinsWhenInstalled() {
        val r = DepthModelRecommender.recommend(phone(12, 8))
        val installed = listOf(DepthModel.FP32, DepthModel.INT8)
        assertEquals(DepthModel.INT8, DepthModelRecommender.resolve(DepthModel.INT8, installed, r))
    }

    @Test fun aManualChoiceThatIsNotInstalledFallsBackToAuto() {
        val r = DepthModelRecommender.recommend(phone(12, 8))
        assertEquals(DepthModel.FP32, DepthModelRecommender.resolve(DepthModel.INT8, listOf(DepthModel.FP32), r))
    }

    @Test fun nothingInstalledResolvesToNull() {
        assertNull(DepthModelRecommender.resolve(null, emptyList(), DepthModelRecommender.recommend(phone(8, 8))))
    }
}
