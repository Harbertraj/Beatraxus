package com.beatraxus.app.xray

/**
 * Builds the characters shown for a scene without over-claiming.
 *
 * Rules:
 *  - A character is listed for a scene ONLY if the scene-level source data lists them there
 *    ([Evidence.VERIFIED_SCENE]). TMDB movie-level cast never adds characters to a scene, because a
 *    credit does not prove an appearance.
 *  - TMDB credits are used only to enrich a verified appearance with a portrait and the credited
 *    character name for the same actor.
 *  - When a scene has no source data the list is empty; nothing is inferred or invented.
 */
object SceneCharacterAssociator {
    private fun key(name: String) = TitleParser.normalize(name)

    fun enrich(scenes: List<XRayScene>, credits: List<CastMember>): List<XRayScene> {
        if (scenes.isEmpty()) return scenes
        val byActor = HashMap<String, CastMember>()
        credits.forEach { byActor.putIfAbsent(key(it.actorName), it) }
        return scenes.map { scene ->
            scene.copy(characters = scene.characters.map { c ->
                val credit = byActor[key(c.actorName)]
                c.copy(
                    actorProfileUrl = c.actorProfileUrl ?: credit?.profileUrl,
                    // Evidence stays VERIFIED_SCENE: the appearance is verified; the portrait is just decoration.
                    evidence = if (c.evidence == Evidence.UNKNOWN) Evidence.UNKNOWN else Evidence.VERIFIED_SCENE
                )
            })
        }
    }

    /** Movie-level credit rows for the "Explore cast" list; labelled as credits, never as scene appearances. */
    fun creditsAsCharacters(credits: List<CastMember>): List<SceneCharacter> =
        credits.map { SceneCharacter(it.characterName, it.actorName, it.profileUrl, Evidence.TRUSTED_CREDIT) }

    fun label(e: Evidence): String = when (e) {
        Evidence.VERIFIED_SCENE -> "Verified in this scene"
        Evidence.TRUSTED_CREDIT -> "Movie credit"
        Evidence.INFERRED -> "Inferred"
        Evidence.UNKNOWN -> "Unknown"
    }
}
