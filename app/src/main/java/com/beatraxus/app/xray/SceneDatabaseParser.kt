package com.beatraxus.app.xray

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Parses and validates per-title scene JSON (schema v1 as originally published, and v2 with
 * metadata + integrity digest). Android-free apart from org.json.
 */
object SceneDatabaseParser {
    const val MAX_SCHEMA = 2

    sealed class Result {
        data class Ok(val db: SceneDatabase, val droppedScenes: Int) : Result()
        data class Invalid(val failure: XRayFailure, val detail: String) : Result()
    }

    fun parse(raw: String, expectedTmdbId: Long? = null): Result {
        val root = try { JSONObject(raw) } catch (e: Exception) {
            return Result.Invalid(XRayFailure.DATABASE_INVALID, "not valid JSON")
        }
        val schema = root.optInt("schemaVersion", 1)
        if (schema < 1 || schema > MAX_SCHEMA) return Result.Invalid(XRayFailure.DATABASE_INVALID, "unsupported schema $schema")
        val tmdbId = root.optLong("tmdbId", -1L)
        if (tmdbId <= 0L) return Result.Invalid(XRayFailure.DATABASE_INVALID, "missing tmdbId")
        if (expectedTmdbId != null && tmdbId != expectedTmdbId) {
            return Result.Invalid(XRayFailure.DATABASE_INVALID, "tmdbId mismatch")
        }
        val arr = root.optJSONArray("scenes") ?: return Result.Invalid(XRayFailure.DATABASE_INVALID, "no scenes array")
        val parsed = ArrayList<XRayScene>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val start = item.optLong("startMs", -1L)
            val end = item.optLong("endMs", -1L)
            val people = item.optJSONArray("characters")
            val chars = ArrayList<SceneCharacter>()
            if (people != null) for (p in 0 until people.length()) {
                val o = people.optJSONObject(p) ?: continue
                val character = clean(o.optString("character")) ?: continue
                val actor = clean(o.optString("person")) ?: "Unknown actor"
                chars.add(SceneCharacter(character, actor, clean(o.optString("profile")), Evidence.VERIFIED_SCENE))
            }
            parsed.add(
                XRayScene(
                    number = item.optInt("scene", i + 1), startMs = start, endMs = end,
                    characters = chars.distinctBy { it.characterName.lowercase() + "|" + it.actorName.lowercase() },
                    description = clean(item.optString("description")), location = clean(item.optString("location"))
                )
            )
        }
        val cleaned = SceneValidator.clean(parsed)
        if (cleaned.scenes.isEmpty()) return Result.Invalid(XRayFailure.DATABASE_INVALID, "no valid scenes")

        val integrity = root.optJSONObject("integrity")
        if (integrity != null) {
            val expected = integrity.optString("scenesDigest")
            if (expected.isNotBlank() && !expected.equals(digestOfJson(arr), ignoreCase = true)) {
                return Result.Invalid(XRayFailure.DATABASE_INVALID, "integrity digest mismatch")
            }
        }
        val src = root.optJSONObject("source")
        val aliasesArr = root.optJSONArray("aliases")
        val aliases = ArrayList<String>()
        if (aliasesArr != null) for (i in 0 until aliasesArr.length()) clean(aliasesArr.optString(i))?.let { aliases.add(it) }
        val span = root.optLong("sceneSpanMs", 0L).takeIf { it > 0 }
            ?: root.optLong("durationMs", 0L).takeIf { it > 0 }
            ?: cleaned.scenes.maxOf { it.endMs }
        return Result.Ok(
            SceneDatabase(
                schemaVersion = schema,
                databaseVersion = clean(root.optString("databaseVersion")),
                tmdbId = tmdbId,
                title = clean(root.optString("title")) ?: "Matched movie",
                year = normalizeYear(root.optString("year")),
                aliases = aliases,
                sceneSpanMs = span,
                scenes = cleaned.scenes,
                source = clean(src?.optString("name") ?: root.optString("source")),
                license = clean(src?.optString("license")),
                attribution = clean(src?.optString("attribution")),
                generatedAt = clean(root.optString("generatedAt"))
            ),
            cleaned.dropped
        )
    }

    /**
     * SHA-256 over a canonical string of the raw scenes array (before any cleaning), so it matches what
     * the Python generator hashed. Per scene: `number|startMs|endMs|character\u001fperson;...`, scenes joined by `\n`.
     */
    fun digestOfJson(scenes: JSONArray): String {
        val sb = StringBuilder()
        for (i in 0 until scenes.length()) {
            val s = scenes.optJSONObject(i) ?: continue
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(s.optInt("scene", i + 1)).append('|').append(s.optLong("startMs")).append('|').append(s.optLong("endMs")).append('|')
            val people = s.optJSONArray("characters")
            if (people != null) for (p in 0 until people.length()) {
                val o = people.optJSONObject(p) ?: continue
                if (p > 0) sb.append(';')
                sb.append(o.optString("character")).append('\u001f').append(o.optString("person"))
            }
        }
        val bytes = MessageDigest.getInstance("SHA-256").digest(sb.toString().toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun clean(v: String?): String? = v?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    fun normalizeYear(v: String?): String? {
        val s = clean(v) ?: return null
        val m = Regex("^(\\d{4})(?:\\.0+)?$").find(s) ?: return s.takeIf { Regex("^\\d{4}$").matches(it) }
        return m.groupValues[1]
    }
}

/** Aligns a scene database to the actual file runtime, refusing clearly different cuts. */
object SceneAligner {
    const val MIN_RATIO = 0.95
    const val MAX_RATIO = 1.05
    /** Beyond this the alignment is flagged as approximate in the UI. */
    const val EXACT_TOLERANCE = 0.01

    data class Aligned(val scenes: List<XRayScene>, val ratio: Double, val approximate: Boolean)

    /** Returns null when the runtimes differ too much to be the same cut. */
    fun align(db: SceneDatabase, actualDurationMs: Long): Aligned? {
        val ratio = if (actualDurationMs > 0L) actualDurationMs.toDouble() / db.sceneSpanMs else 1.0
        if (ratio < MIN_RATIO || ratio > MAX_RATIO) return null
        val scale = if (abs(ratio - 1.0) < 0.0005) 1.0 else ratio
        val scenes = db.scenes.map {
            val start = (it.startMs * scale).roundToLong().coerceAtLeast(0L)
            val end = (it.endMs * scale).roundToLong().coerceAtLeast(start + 1L)
            it.copy(startMs = start, endMs = end)
        }
        return Aligned(scenes, ratio, abs(ratio - 1.0) > EXACT_TOLERANCE)
    }
}
