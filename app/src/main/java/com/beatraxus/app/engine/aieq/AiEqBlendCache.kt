package com.beatraxus.app.engine.aieq

/**
 * Remembers the merged EQ (song curve + output device) per song AND per output, so switching between the speaker,
 * a DAC with IEMs and Bluetooth - or skipping back to a song - is instant and never repeats the work.
 *
 * What is expensive (genre / mood / tempo / key / spectrum analysis) is done once per song and kept in [AiEqStore];
 * only the cheap device part is recomputed when the output changes. An entry is keyed by the song, the exact profile
 * (a re-predicted song gets a new one), the device (output + pairing + curve) and the strength, so a stale merge can
 * never be served.
 */
object AiEqBlendCache {
    private const val CAPACITY = 512

    private data class Key(val songId: String, val profileAt: Long, val deviceKey: String, val strength: Int)

    private val lock = Any()
    private val entries = object : LinkedHashMap<Key, AiEqBlend.Result>(CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, AiEqBlend.Result>?): Boolean = size > CAPACITY
    }

    fun get(profile: AiEqProfile, device: AiEqDevice?, strengthPercent: Int): AiEqBlend.Result {
        val strength = strengthPercent.coerceIn(0, 100)
        val key = Key(profile.songId, profile.createdAt, device?.key.orEmpty() + "#" + (device?.curve?.contentHashCode() ?: 0), strength)
        synchronized(lock) { entries[key]?.let { return it } }
        val result = AiEqBlend.blend(profile.gains, device, strength, profile.blendTraits())
        synchronized(lock) { entries[key] = result }
        return result
    }

    /** Number of merges currently remembered. */
    val size: Int get() = synchronized(lock) { entries.size }

    fun clear() = synchronized(lock) { entries.clear() }
}
