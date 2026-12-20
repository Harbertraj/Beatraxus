package com.beatraxus.app.engine.smart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Covers what the AI upgrade added: key/mode valence, weighted community tags, confidence, new genres. */
class SongProfilerUpgradeTest {

    private fun measured(modeMajor: Float) = SongProfiler.profile(
        ProfileInput(
            title = "x", measured = true, tempoBpm = 100f, lufs = -14f, dynamicRange = 10f,
            bass = 0.33f, mid = 0.33f, treble = 0.33f, modeMajor = modeMajor
        )
    )

    @Test fun majorKeySoundsMorePositiveThanMinorWithTheSameAudio() {
        val major = measured(1f)
        val minor = measured(0f)
        assertTrue(major.valence - minor.valence > 0.25f)
        assertEquals(major.energy, minor.energy, 1e-6f)
    }

    @Test fun unknownModeChangesNothing() {
        assertEquals(measured(-1f).valence, measured(0.5f).valence, 1e-6f)
    }

    @Test fun weightedMoodTagsDecideAndStrongerTagWins() {
        val only = SongProfiler.profile(ProfileInput(title = "x", moodTagWeights = mapOf("Sad" to 1f)))
        assertEquals(listOf("Sad"), only.moods)

        val both = SongProfiler.profile(ProfileInput(title = "x", moodTagWeights = mapOf("Happy" to 1f, "Sad" to 0.2f)))
        assertEquals("Happy", both.moods.first())
        assertFalse("Sad" in both.moods)
    }

    @Test fun communityGenreTagsCountOnlyWhenTheGenreListKnowsThem() {
        val known = SongProfiler.profile(ProfileInput(title = "x", genreTagWeights = mapOf("hip hop" to 1f)))
        assertEquals(listOf("Hip-Hop"), known.genres)

        val junk = SongProfiler.profile(ProfileInput(title = "x", genreTagWeights = mapOf("seen live" to 1f)))
        assertEquals(listOf(GenreTaxonomy.UNKNOWN), junk.genres)
    }

    @Test fun confidenceIsHighForARealTagAndZeroForNothing() {
        val tagged = SongProfiler.profile(ProfileInput(title = "x", tagGenre = "Jazz"))
        assertEquals("Jazz", tagged.primaryGenre)
        assertTrue(tagged.genreConfidence >= 0.9f)

        val nothing = SongProfiler.profile(ProfileInput(title = "x"))
        assertEquals(0f, nothing.genreConfidence, 1e-6f)
        assertEquals(0f, nothing.moodConfidence, 1e-6f)
    }

    @Test fun marathiAndGujaratiSongsGetTheirOwnGenres() {
        val mr = SongProfiler.profile(ProfileInput(title = "x", language = "Marathi"))
        assertTrue("Marathi Film Music" in mr.genres)
        val gu = SongProfiler.profile(ProfileInput(title = "x", language = "Gujarati"))
        assertTrue("Gujarati" in gu.genres)
    }

    @Test fun newTaxonomyEntries() {
        assertEquals(listOf("Hyperpop"), GenreTaxonomy.canonical("Hyperpop"))
        assertEquals(listOf("Gujarati"), GenreTaxonomy.canonical("garba"))
        assertEquals(listOf("Bhojpuri"), GenreTaxonomy.canonical("bhojpuri songs"))
        assertEquals("Hip-Hop", GenreTaxonomy.lookup("hip hop"))
        assertNull(GenreTaxonomy.lookup("seen live"))
        assertNull(GenreTaxonomy.lookup(null))
    }
}
