# In-app AI: mood, genre and similarity

How the library "AI" decides a song's genre, mood and neighbours, and what changed in the latest upgrade.
Everything runs on the phone; the only network use is the optional Last.fm lookup.

## Pipeline

1. `AiAnalysisEngine` measures the audio (loudness, dynamics, tone balance, stereo width, tempo, pitch classes).
2. `MoodApiService` fetches community tags (Last.fm top tags with listener counts) and `CommunityTags` turns them into weights.
3. `SongProfiler` fuses tag genre, online genre, title/folder words, language, community tags and the measured sound into
   genres, sound styles, moods, energy, valence and confidence. Contradicting moods are never given to one song.
4. `SmartLibraryEngine.findSimilarSongs` ranks neighbours by sound, shared moods and genre.

## What changed

| Area | Before | Now |
|---|---|---|
| Valence | tone, pace and energy only | also the key's major/minor mode (`modeMajor`, from the pitch-class profile; shifts valence by up to +-0.15) |
| Mood placement | hand-written score per mood | additionally scored on Russell's valence/arousal plane (`AffectModel`) when the key is known |
| Community tags | each tag counted the same, only the song's own tags | weighted by listener count, artist tags fill sparse songs at 0.6x, agreeing tags add up (`CommunityTags`) |
| Community genre tags | one genre string picked by first match | weighted tags, only ones the genre list knows |
| Genres | 100+ names | adds Marathi, Gujarati, Bhojpuri, Hyperpop |
| Confidence | only from a bundled model (none shipped) | `SongProfile.genreConfidence` / `moodConfidence` from source agreement |
| Similar songs | 15-value vector, 8 of them EQ columns that are always 0 now | sound + mood overlap + genre, unknown parts re-weighted |

Existing analyses keep working: `modeMajor` is -1 ("unknown") for them, and with it unknown, scoring is unchanged. New
analyses record the mode. Re-scanning a song measures it.

## Not done on purpose

- **Pretrained mood/genre models.** The best open ones (Essentia / MTG Discogs-EffNet, MTG-Jamendo) are CC BY-NC-SA 4.0
  and published as TensorFlow `.pb` / ONNX, not TFLite, so they cannot be bundled in a distributed app without a separate licence.
  TensorFlow Lite is not bundled; a model whose licence allows it could run on the ONNX Runtime the app already ships.
- **Per-listener learning** (skips, completions, favourites adjusting mood), as in recent on-device research, needs a
  feedback store and UI; not part of this change.
