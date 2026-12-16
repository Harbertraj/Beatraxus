# X-Ray: audit, architecture and limits

## 1. Audit of the previous implementation

| Area | Finding |
| --- | --- |
| `SceneCastRepository.findCast` | Wrapped everything in `catch (_: Exception) { null }`, so a missing key, a 401, a 429, a timeout, an ISP block and "no results" all produced the same message. The API key was sent in the query string of every request. |
| Why matching failed after renaming | Titles were compared only to TMDB's primary `title` (no `original_title`, alternative titles or translations). `Mookuthi Amman 2 Maha Sakthi` was searched as one string; TMDB lists the film under a shorter title with the rest as an alias, so the strict score never reached the threshold. A "starts with" shortcut scored near-matches 0.86 and a wrong year only cost 0.12, so unrelated films could also win. |
| Network | Direct connection only. TMDB (API, images, website) is frequently blocked by Indian ISPs, which showed up as timeouts and, in the old code, as the same generic error. |
| Scene database | `scene-data` exists (3,222 per-title files) but files had no schema/database version, source/licence, integrity data or alias list, `year` was serialised as `"1986.0"`, and `durationMs` was the end of the last scene rather than the film runtime. Runtime matching accepted ±8% and rescaled every timestamp. |
| Workflow | The PR job ran `tools/xray/test_build_scene_database.py`, which did not exist. Publishing force-pushed an orphan branch unconditionally. |
| Playback sync | The navigator was a static list; nothing tracked the active scene. |
| Local detector | Fixed 20 s gap, single threshold on a coarse sample (`duration/150`, ~48 s on a 2 h film), no black-frame/gradual/duplicate handling, timestamps limited to the sample grid. |

## 2. Architecture

```
UI (CinematicSceneNavigator)  <-  VideoPlayerViewModel  <-  repositories (SceneCastRepository, XRaySceneRepository)
                                        |                              |
                                  positionFlow                    xray/ (pure Kotlin core)
                              (= ExoPlayer clock)    TitleParser, TitleMatcher, TmdbMatchingService, TmdbApiImpl,
                                                     SceneTimeline/Tracker, SceneDatabaseParser/Aligner,
                                                     SceneCharacterAssociator, SceneBoundaryTracker, caches, routing
                                                     Android edge: OkHttpTransports, TmdbNetwork, XRayServices
```

* **Providers are interfaces**: `TmdbApi`/`HttpTransport` (metadata), `SceneDataSource` (scene data; `OnlineSceneDataSource` today, user files or other licensed datasets later), local detection (`SceneChangeDetector` + `SceneBoundaryTracker`). Matching, scene recognition and playback sync do not depend on each other.
* **Matching pipeline**: parse file name -> strip release metadata -> title/year/season/episode/language hints -> search with year -> retry without year -> title variants (subtitle splits) -> fetch alternative titles and translations for the closest candidates -> score (name similarity over every alias, year, original language, movie vs series) -> verify the winner against its full alias list -> only then fetch credits. Below 0.80 confidence is rejected; two different titles within 0.05 are reported as ambiguous.
* **Diagnostics** (`XRayFailure`): missing/invalid key, 401/403, 429, timeout, offline, server error, no results, low confidence, ambiguous (with the closest names), no cast credits, database unavailable / not published / invalid / different cut, unsupported title. Messages never contain URLs or keys.
* **Synchronisation**: `positionFlow` mirrors `ExoPlayer.currentPosition`. The active scene is a pure binary-search function of that position, de-duplicated with `distinctUntilChanged`, so only a scene change recomposes the list. There is no timer, so no drift; pause, buffering, speed changes and seeking are all just "a new position". Only a tiny clock composable reads every tick.
* **Character evidence**: `VERIFIED_SCENE` only from scene-level data; TMDB credits (`TRUSTED_CREDIT`) add portraits and the Explore Cast list but never add a character to a scene. `INFERRED`/`UNKNOWN` exist for future optional analysers; nothing produces `INFERRED` today. Descriptions/locations are shown only if a dataset supplies them (the current one does not).
* **Caching/offline**: TMDB matches cached 14 days (negative results 1 h; transient failures never cached); scene files cached under `filesDir`, revalidated with ETag after 24 h, used offline indefinitely; duplicate in-flight requests collapse into one; no network call happens during playback after the initial lookup. Images use the app's Coil memory+disk cache.

## 3. TMDB blocked by ISPs (India)

Only TMDB hosts (`api.themoviedb.org`, `image.tmdb.org`, `*.themoviedb.org`) use a dedicated client; everything else is untouched. Routes, with automatic failover and a remembered working route:

1. **DNS-over-HTTPS** (default bypass, built in): TMDB host names are resolved via Cloudflare/Google DoH using hard-coded bootstrap IPs. Defeats DNS-level blocking. No third-party server sees your TMDB traffic.
2. **Reverse proxy** (optional, `TMDB_PROXY_URL`): deploy `tools/tmdb-proxy/worker.js` on your own Cloudflare Worker. Defeats SNI/IP-level blocking. It only forwards `/3/*` and `/t/p/*`. Your TMDB key is sent to *your* worker, so keep it private.
3. **Direct**.

On devices that look Indian (locale `IN` or `Asia/Kolkata`) the order is proxy (if configured) -> DoH -> direct, so users do not wait on a blocked direct connection; elsewhere direct goes first. HTTP 451 or an HTML page where JSON/image is expected counts as a blocked route.
**Limits:** no public proxy is hard-coded (I cannot vouch for one). If the block is at SNI/IP level and no proxy is configured, DoH alone will not help; deploy the worker and set `TMDB_PROXY_URL` (repo secret and `local.properties`).

## 4. Data sources and licensing

* **TMDB** (metadata, posters, portraits): requires attribution and the notice "This product uses the TMDB API but is not endorsed or certified by TMDB." (shown in the navigator). Use is subject to TMDB's terms.
* **Scene dataset**: "Scene-level movie data from Amazon X-Ray in the US market combined with IMDb" (Shrestha, Heo, Barron, Park), doi:10.5281/zenodo.17659734, **CC BY 4.0**. BeatRaxus publishes a transformed, validated index with attribution in every file, in `DATASET_ATTRIBUTION.md` and in the app. **Coverage is limited to titles in that dataset**; the app and the database never claim to cover all movies and never invent scenes.
* No scraping of streaming services, no DRM circumvention, and no user video is uploaded anywhere: local scene detection runs entirely on-device.

## 5. Known limits

* The dataset has no frames, descriptions or locations, so online scenes show timestamps and characters only; thumbnails come from the on-device detector when a captured frame falls inside the scene.
* Dataset timelines assume a specific cut. Runtimes within 5% are accepted (rescaled; flagged "approximate" beyond 1%); beyond that the app falls back to local detection.
* Local detection samples roughly every 2-8 s (adaptive) and refines each cut with at most 4 extra probes; scenes shorter than ~12 s are intentionally merged.
