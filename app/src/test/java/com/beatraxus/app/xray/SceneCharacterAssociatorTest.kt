package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneCharacterAssociatorTest {
    private val credits = listOf(
        CastMember("Amman", "Nayanthara", "https://img/n.jpg", 0),
        CastMember("Rajesh", "RJ Balaji", "https://img/r.jpg", 1),
        CastMember("Villain", "Someone Else", null, 2)
    )

    @Test fun creditsNeverAddCharactersToScenesThatSourceDataLeftEmpty() {
        val scenes = listOf(XRayScene(1, 0, 1000, emptyList()), XRayScene(2, 1000, 2000, emptyList()))
        val out = SceneCharacterAssociator.enrich(scenes, credits)
        assertTrue(out.all { it.characters.isEmpty() })
    }

    @Test fun verifiedAppearancesGetPortraitsButOtherCreditedCharactersAreNotAdded() {
        val scene = XRayScene(1, 0, 1000, listOf(SceneCharacter("Amman", "Nayanthara", null, Evidence.VERIFIED_SCENE)))
        val out = SceneCharacterAssociator.enrich(listOf(scene), credits).single()
        assertEquals(1, out.characters.size)
        assertEquals("https://img/n.jpg", out.characters.single().actorProfileUrl)
        assertEquals(Evidence.VERIFIED_SCENE, out.characters.single().evidence)
    }

    @Test fun actorNameMatchingIgnoresCaseAndDiacritics() {
        val scene = XRayScene(1, 0, 1000, listOf(SceneCharacter("Rajesh", "rj balaji", null, Evidence.VERIFIED_SCENE)))
        assertEquals("https://img/r.jpg", SceneCharacterAssociator.enrich(listOf(scene), credits).single().characters.single().actorProfileUrl)
    }

    @Test fun actorMissingFromCreditsKeepsNoPortraitAndStaysVerified() {
        val scene = XRayScene(1, 0, 1000, listOf(SceneCharacter("Guard", "Unlisted Actor", null, Evidence.VERIFIED_SCENE)))
        val c = SceneCharacterAssociator.enrich(listOf(scene), credits).single().characters.single()
        assertNull(c.actorProfileUrl); assertEquals(Evidence.VERIFIED_SCENE, c.evidence)
    }

    @Test fun movieLevelCreditsAreLabelledAsCreditsNeverAsSceneAppearances() {
        val rows = SceneCharacterAssociator.creditsAsCharacters(credits)
        assertTrue(rows.all { it.evidence == Evidence.TRUSTED_CREDIT })
        assertEquals("Movie credit", SceneCharacterAssociator.label(Evidence.TRUSTED_CREDIT))
        assertEquals("Verified in this scene", SceneCharacterAssociator.label(Evidence.VERIFIED_SCENE))
    }

    @Test fun unknownEvidenceIsNotPromotedToVerified() {
        val scene = XRayScene(1, 0, 1000, listOf(SceneCharacter("?", "?", null, Evidence.UNKNOWN)))
        assertEquals(Evidence.UNKNOWN, SceneCharacterAssociator.enrich(listOf(scene), credits).single().characters.single().evidence)
    }
}
