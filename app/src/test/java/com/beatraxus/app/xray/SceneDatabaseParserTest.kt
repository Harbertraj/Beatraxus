package com.beatraxus.app.xray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneDatabaseParserTest {
    private val v1 = """{"tmdbId":10017,"title":"The Wraith","year":"1986.0","durationMs":262000,"scenes":[
        {"scene":1,"startMs":0,"endMs":24000,"characters":[]},
        {"scene":2,"startMs":24000,"endMs":130000,"characters":[{"person":"Randy Quaid","character":"Sheriff Loomis"}]},
        {"scene":3,"startMs":130000,"endMs":262000,"characters":[{"person":"Nick Cassavetes","character":"Packard Walsh"},{"person":"David Sherrill","character":"Skank"}]}]}"""

    // Digest computed independently in Python with the same canonical form as tools/xray/build_scene_database.py.
    private val digest = "68f5494f748189b5b4fdeb013e5d2e3b96f1c0d47157613f8a171d6f968aa4b3"
    private fun v2(d: String = digest, extra: String = "") = """{"schemaVersion":2,"databaseVersion":"2026-12-16","generatedAt":"2026-12-16T00:00:00Z",
        "tmdbId":10017,"title":"The Wraith","year":"1986","aliases":["Wraith"],"sceneSpanMs":262000,
        "source":{"name":"X","license":"CC BY 4.0","attribution":"Shrestha et al."},"integrity":{"algorithm":"sha256","scenesDigest":"$d"},$extra
        "scenes":[{"scene":1,"startMs":0,"endMs":24000,"characters":[]},
        {"scene":2,"startMs":24000,"endMs":130000,"characters":[{"person":"Randy Quaid","character":"Sheriff Loomis"}]},
        {"scene":3,"startMs":130000,"endMs":262000,"characters":[{"person":"Nick Cassavetes","character":"Packard Walsh"},{"person":"David Sherrill","character":"Skank"}]}]}"""

    private fun ok(r: SceneDatabaseParser.Result) = (r as SceneDatabaseParser.Result.Ok)

    @Test fun legacySchemaV1StillParsesAndYearIsNormalised() {
        val db = ok(SceneDatabaseParser.parse(v1, 10017)).db
        assertEquals(1, db.schemaVersion); assertEquals("1986", db.year)
        assertEquals(3, db.scenes.size); assertEquals(262000L, db.sceneSpanMs)
        assertEquals(Evidence.VERIFIED_SCENE, db.scenes[1].characters.single().evidence)
        assertEquals("Sheriff Loomis", db.scenes[1].characters.single().characterName)
        assertNull(db.databaseVersion)
    }

    @Test fun schemaV2CarriesMetadataAndVerifiesTheIntegrityDigest() {
        val db = ok(SceneDatabaseParser.parse(v2(), 10017)).db
        assertEquals("2026-12-16", db.databaseVersion); assertEquals(listOf("Wraith"), db.aliases)
        assertEquals("CC BY 4.0", db.license); assertEquals("Shrestha et al.", db.attribution)
    }

    @Test fun tamperedDataFailsIntegrity() {
        val bad = v2().replace("Sheriff Loomis", "Sheriff Someone Else")
        val r = SceneDatabaseParser.parse(bad, 10017)
        assertEquals(XRayFailure.DATABASE_INVALID, (r as SceneDatabaseParser.Result.Invalid).failure)
    }

    @Test fun wrongTmdbIdUnsupportedSchemaAndGarbageAreRejected() {
        assertTrue(SceneDatabaseParser.parse(v1, 999) is SceneDatabaseParser.Result.Invalid)
        assertTrue(SceneDatabaseParser.parse(v2().replace("\"schemaVersion\":2", "\"schemaVersion\":99"), 10017) is SceneDatabaseParser.Result.Invalid)
        assertTrue(SceneDatabaseParser.parse("not json", 1) is SceneDatabaseParser.Result.Invalid)
        assertTrue(SceneDatabaseParser.parse("""{"tmdbId":1,"scenes":[]}""", 1) is SceneDatabaseParser.Result.Invalid)
        assertTrue(SceneDatabaseParser.parse("""{"scenes":[{"startMs":0,"endMs":5}]}""", null) is SceneDatabaseParser.Result.Invalid)
    }

    @Test fun invalidAndOverlappingScenesAreCleanedNotTrusted() {
        val raw = """{"tmdbId":5,"title":"T","scenes":[{"scene":1,"startMs":10,"endMs":5},{"scene":2,"startMs":100,"endMs":300},{"scene":3,"startMs":200,"endMs":400}]}"""
        val r = ok(SceneDatabaseParser.parse(raw, 5))
        assertEquals(1, r.droppedScenes)
        assertEquals(listOf(2, 3), r.db.scenes.map { it.number })
        assertEquals(200L, r.db.scenes[0].endMs)
    }

    @Test fun optionalDescriptionAndLocationAreOnlyPresentWhenTheSourceProvidesThem() {
        val none = ok(SceneDatabaseParser.parse(v1, 10017)).db
        assertTrue(none.scenes.all { it.description == null && it.location == null })
        val raw = """{"tmdbId":5,"title":"T","scenes":[{"scene":1,"startMs":0,"endMs":50,"description":"Opening chase","location":"Chennai","characters":[]}]}"""
        val s = ok(SceneDatabaseParser.parse(raw, 5)).db.scenes.single()
        assertEquals("Opening chase", s.description); assertEquals("Chennai", s.location)
    }

    @Test fun alignmentAcceptsSameCutScalesPalSpeedupAndRejectsDifferentCuts() {
        val db = ok(SceneDatabaseParser.parse(v1, 10017)).db
        val same = SceneAligner.align(db, 262_000)!!
        assertEquals(24_000L, same.scenes[1].startMs); assertEquals(false, same.approximate)
        val pal = SceneAligner.align(db, 251_520)!! // 25fps speed-up of 23.976 content (ratio ~0.96)
        assertTrue(pal.approximate); assertTrue(pal.scenes[1].startMs < 24_000)
        assertNull(SceneAligner.align(db, 400_000))
        assertNull(SceneAligner.align(db, 100_000))
        assertNotNull(SceneAligner.align(db, 0)) // unknown runtime -> no scaling
    }
}
