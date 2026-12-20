package com.beatraxus.app.engine.smart

import kotlin.math.max

/**
 * Turns the raw community tags of a song (Last.fm style: a name and, usually, a 0..100 listener count) into
 * weights the profiler can use. Before, every tag counted the same, so a tag one listener typed weighed as much
 * as the tag everybody used. Here the weight follows how many listeners used the tag, a sparse song falls back
 * to its artist's tags (weaker), and several tags for the same mood add up instead of just the first winning.
 *
 * Pure Kotlin (no Android classes) so it can be unit tested on the JVM.
 */
object CommunityTags {

    /** [count] is the listener count (0..100 on Last.fm) or null when the source gives only an order. */
    class Tag(val name: String, val count: Int? = null)

    data class Result(
        /** Our mood name -> 0..1. */
        val moods: Map<String, Float>,
        /** Lower-case raw tag -> 0..1, junk removed; the profiler keeps only tags its genre list knows. */
        val genres: Map<String, Float>
    ) {
        val isEmpty: Boolean get() = moods.isEmpty() && genres.isEmpty()
        companion object { val EMPTY = Result(emptyMap(), emptyMap()) }
    }

    /** Raw community tag -> our mood. Several tags may point at the same mood. */
    val MOOD_TAG_MAP: Map<String, String> = mapOf(
        "chill" to "Calm", "chillout" to "Calm", "relax" to "Calm", "relaxing" to "Calm", "relaxation" to "Calm",
        "mellow" to "Calm", "soft" to "Calm", "acoustic" to "Calm",
        "sleep" to "Sleep", "sleep music" to "Sleep", "ambient" to "Sleep", "lullaby" to "Sleep",
        "study" to "Focus", "concentration" to "Focus", "instrumental" to "Focus", "lo-fi" to "Focus", "background music" to "Focus",
        "energetic" to "Energetic", "upbeat" to "Energetic", "power" to "Energetic",
        "workout" to "Workout", "work out" to "Workout", "gym" to "Workout", "running" to "Workout", "cardio" to "Workout",
        "happy" to "Happy", "feel good" to "Happy", "feel-good" to "Happy", "uplifting" to "Happy", "fun" to "Happy",
        "sad" to "Sad", "sad songs" to "Sad", "melancholy" to "Sad", "melancholic" to "Sad", "depressing" to "Sad",
        "romantic" to "Romantic", "love" to "Romantic", "love songs" to "Romantic", "love song" to "Romantic", "romance" to "Romantic", "sensual" to "Romantic",
        "party" to "Party", "dance" to "Party", "club" to "Party", "clubbing" to "Party", "party music" to "Party",
        "motivational" to "Motivational", "inspirational" to "Motivational", "inspiring" to "Motivational", "workout motivation" to "Motivational",
        "aggressive" to "Aggressive", "angry" to "Aggressive", "intense" to "Aggressive", "hardcore" to "Aggressive", "angst" to "Aggressive",
        "meditation" to "Meditation", "yoga" to "Meditation", "spiritual" to "Meditation", "zen" to "Meditation",
        "emotional" to "Emotional", "moody" to "Emotional", "bittersweet" to "Emotional",
        "epic" to "Epic", "epic music" to "Epic", "cinematic" to "Epic", "soundtrack" to "Epic", "orchestral" to "Epic", "trailer music" to "Epic",
        "dark" to "Dark", "gothic" to "Dark", "industrial" to "Dark", "haunting" to "Dark", "creepy" to "Dark", "spooky" to "Dark",
        "late night" to "Late Night", "night" to "Late Night", "midnight" to "Late Night", "nocturnal" to "Late Night", "night drive" to "Late Night",
        "rainy day" to "Rainy Day", "rain" to "Rainy Day", "rainy" to "Rainy Day", "autumn" to "Rainy Day",
        "road trip" to "Road Trip", "driving" to "Road Trip", "roadtrip" to "Road Trip", "driving music" to "Road Trip", "summer" to "Road Trip",
        "heartbreak" to "Heartbreak", "heartache" to "Heartbreak", "broken heart" to "Heartbreak", "breakup" to "Heartbreak", "breakup songs" to "Heartbreak",
        "morning" to "Sunrise", "sunrise" to "Sunrise", "sunny" to "Sunrise",
        "nostalgia" to "Nostalgia", "nostalgic" to "Nostalgia", "retro" to "Nostalgia", "oldies" to "Nostalgia",
        "beast mode" to "Beast Mode", "hype" to "Beast Mode", "pump up" to "Beast Mode", "badass" to "Beast Mode",
        "dreamy" to "Dreamy", "dream pop" to "Dreamy", "ethereal" to "Dreamy", "atmospheric" to "Dreamy", "shoegaze" to "Dreamy",
        "soulful" to "Soulful", "soul" to "Soulful", "blues" to "Soulful", "ghazal" to "Soulful",
        "devotional" to "Devotional", "bhajan" to "Devotional", "gospel" to "Devotional", "worship" to "Devotional", "religious" to "Devotional"
    )

    /** Tags that say nothing about the sound (taste, decade, singer sex, ...). Matched as "contains". */
    private val JUNK = listOf(
        "seen live", "favorites", "favourite", "awesome", "cool", "beautiful",
        "amazing", "love this song", "best", "female vocalists", "male vocalists",
        "under 2000 listeners", "american", "british", "scrobble", "last.fm", "check this out",
        "80s", "90s", "00s", "70s", "60s", "2000s", "2010s", "2020s"
    )

    private fun isJunk(name: String): Boolean {
        if (name.isBlank() || name.length > 40) return true
        // "love" alone is a mood tag; "love this song" is junk: JUNK is checked as "contains" like before.
        return JUNK.any { name.contains(it) }
    }

    /**
     * Normalised 0..1 weights per distinct lower-case tag name: by count when every tag has one, otherwise by
     * rank (first = 1). Tags under [minWeight] of the top tag are dropped as noise.
     */
    fun weights(tags: List<Tag>, minWeight: Float = 0.08f): Map<String, Float> {
        val clean = tags.mapNotNull { t ->
            val n = t.name.lowercase().trim()
            if (isJunk(n)) null else Tag(n, t.count)
        }
        if (clean.isEmpty()) return emptyMap()
        val byCount = clean.all { it.count != null && it.count >= 0 } && clean.any { it.count!! > 0 }
        val out = LinkedHashMap<String, Float>()
        if (byCount) {
            val top = max(1, clean.maxOf { it.count!! })
            for (t in clean) {
                val w = t.count!!.toFloat() / top
                if (w >= minWeight) out[t.name] = max(out[t.name] ?: 0f, w)
            }
        } else {
            // Order only: a gentle decay so the 5th tag is still worth about half the first.
            clean.forEachIndexed { rank, t ->
                val w = 1f / (1f + rank * 0.2f)
                if (w >= minWeight) out[t.name] = max(out[t.name] ?: 0f, w)
            }
        }
        return out
    }

    /** Combines weights of tags that map to the same mood as 1 - prod(1 - w): agreement adds up, never above 1. */
    fun moodWeights(tagWeights: Map<String, Float>): Map<String, Float> {
        val miss = HashMap<String, Float>()
        for ((tag, w) in tagWeights) {
            val mood = MOOD_TAG_MAP[tag] ?: continue
            miss[mood] = (miss[mood] ?: 1f) * (1f - w.coerceIn(0f, 1f))
        }
        return miss.mapValues { 1f - it.value }.filterValues { it > 0f }
    }

    /**
     * Song tags are the real signal; the artist's tags only fill gaps and count [artistFactor] as much.
     * [song] and [artist] come from [weights].
     */
    fun merge(song: Map<String, Float>, artist: Map<String, Float>, artistFactor: Float = 0.6f): Map<String, Float> {
        if (artist.isEmpty()) return song
        val out = LinkedHashMap(song)
        for ((tag, w) in artist) out[tag] = max(out[tag] ?: 0f, w * artistFactor)
        return out
    }

    fun resultOf(tagWeights: Map<String, Float>): Result = Result(moodWeights(tagWeights), tagWeights)
}
