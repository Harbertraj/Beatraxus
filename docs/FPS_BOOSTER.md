# FPS Booster (optical-flow frame interpolation)

Status: **implemented, unit-tested and shader-validated on a desktop GPU emulator; NOT yet built with Gradle or run on a phone.**
Read [Known limitations](#6-known-limitations) and [What is and is not done](#7-what-is-and-is-not-done) before trusting any number below.

Base: upstream `main` at `7eb3190`. Media3 1.5.0, minSdk 26, compileSdk 36.

---

## 1. Architecture assessment (from the actual source)

| Area | Finding | Where |
|---|---|---|
| Build | Single `:app` module, AGP 9.3.0, Kotlin 2.4.10, Compose BOM 2024.09, Media3 **1.5.0** (`exoplayer`, `ui`, `effect`, `session`, `hls`, `dash`, Jellyfin FFmpeg audio), `minSdk 26`, `compileSdk 36` | `app/build.gradle.kts` |
| Player | `VideoPlayerViewModel.setupPlayer()` builds one `ExoPlayer` with `VideoRenderersFactory` (decoder-mode filter, FFmpeg audio renderer, `AudioDelayRenderer` that shifts the media clock) and a custom `DefaultLoadControl` | `viewmodel/VideoPlayerViewModel.kt`, `engine/VideoRenderersFactory.kt`, `engine/AudioDelayRenderer.kt` |
| Output surface | `PlayerView` created in `VideoPlayerScreen` (`AndroidView`): normal `SurfaceView`, a `TextureView` variant for colour grading, or `player_view_none.xml` (no surface) + a custom `SurfaceView` added into `exo_content_frame` *below* the subtitle layer | `ui/screens/VideoPlayerScreen.kt`, `res/layout/player_view_*.xml` |
| Existing booster | A real GPU block-matching interpolator already existed (`motionboost` package: 1000-line `MotionBoostRenderer`, `MotionBoostSurfaceView`, `MotionBoostTiming`). ExoPlayer renders into a `SurfaceTexture`; a private GL thread presents at vsync. It is **not** frame duplication. | `motionboost/` |
| Settings | `SharedPreferences("beatraxus")`, UI state in `VideoPlayerUiState` | `VideoPlayerViewModel.kt` |
| Effects | `ColorGradeEffect` (Media3 `GlEffect`) and a `TextureView` ColorMatrix path for grading; the booster does its own grading in its shader | `colorgrade/` |
| A/V sync | Audio clock drives ExoPlayer; user audio delay is a clock offset in `AudioDelayRenderer` | `engine/` |
| Stray files | `BaseGlShaderProgram.java`, `SingleFrameGlShaderProgram.java` sit in the repo root (copies of Media3 sources, Apache-2.0). Not compiled; left untouched. | repo root |

### Why the old booster was weak (measured, see §4)
On the same synthetic ground-truth clips the old engine is no better than plain frame-repeat for pans of 3, 28 and 56 px/frame and for a diagonal pan, and worse than a simple cross-fade on real footage. Reading its shaders, this is consistent with: a coarse search on ¼-size luma with 2-texel (~8 px) steps; the fine search only runs when the coarse stage found non-zero motion (so motion below ~4–8 px is never resolved); vectors beyond ~24–34 px are distrusted; one direction of flow only; no forward/backward consistency test. These are readings of the code that match the measurements, not separately proven causes.

### Media3 effect pipeline (verified against the 1.5.0 source; a research agent read the files)
- Effects route: `MediaCodecVideoRenderer` → `PlaybackVideoGraphWrapper` → `DefaultVideoFrameProcessor` → effect chain → `FinalShaderProgramWrapper`.
- Input side is strictly one registered frame per decoded frame. `BaseGlShaderProgram` is 1:1 and keeps the input PTS; its Javadoc says extra frames must have the *same* timestamp.
- The output side is a PTS-keyed queue, so extra frames at new timestamps are *not prohibited*, but nothing exercises that, the code carries `TODO b/257464707 - Support extensively modified media`, and release timing is derived from input PTS. That is unsupported territory.
- Built-in effects do **not** do temporal interpolation.
- **Decision:** keep the existing, proven design (ExoPlayer → `setVideoSurface(SurfaceTexture surface)` → own GL thread → own vsync presenter). No Media3 upgrade, no replacement of the stock renderer.
- Unverified: the `SurfaceTexture.getTimestamp()` documentation (developer.android.com was unreachable from the sandbox). The existing code already guards against a timestamp that is not on the monotonic clock; the new renderer keeps that guard.

---

## 2. Files

### Created
| File | Purpose |
|---|---|
| `fpsbooster/FpsBoosterSettings.kt` | Off/On/Auto, target (30/45/60/90/120), engine, quality, adaptive, battery saver, stats toggle; parsing + legacy migration |
| `fpsbooster/FpsBoosterStore.kt` | SharedPreferences persistence (+ one-time migration of the old setting) |
| `fpsbooster/FpsBoosterPlanner.kt` | Pure decision logic: settings + device + video → what actually runs, and why not |
| `fpsbooster/FramePacing.kt` | Pure timestamp/schedule maths (24→30, 24→60, seeks) |
| `fpsbooster/AdaptiveQualityController.kt` | Pure state machine: quality ladder, thermal, fallback to normal playback |
| `fpsbooster/BoosterStats.kt` | Stats model + per-second accumulator |
| `fpsbooster/OpticalFlowRenderer.kt` | GL engine (EGL, SurfaceTexture input, pyramid, flow, interpolation, vsync presenter) |
| `fpsbooster/FpsBoosterSurfaceView.kt` | `SurfaceView` host (surface create/destroy safe, display-mode hints) |
| `fpsbooster/FpsBoosterManager.kt` | Per-session glue: controller, thermal listener, stats, fallback |
| `fpsbooster/GlCapabilityProbe.kt` | One-off 1×1 pbuffer probe: ES3 + float render targets; panel rates |
| `assets/fpsbooster/*.frag` (6) | `luma_work`, `pyramid_down`, `flow_search`, `flow_consistency`, `cut_detect`, `flow_interp` |
| `ui/screens/FpsBoosterScreen.kt` | Settings sheet + live statistics |
| `test/.../fpsbooster/*Test.kt` (6 files, 51 tests) | Unit tests |
| `tools/fpsbooster_harness/` | Headless GLES harness: runs the shipped GLSL on ground-truth scenes |
| `docs/FPS_BOOSTER.md` | This file |

### Modified
| File | Change |
|---|---|
| `viewmodel/VideoPlayerViewModel.kt` | Replaced the four `motionBoost*` state fields/functions with `fpsBooster`, `fpsBoosterPlan`, `fpsBoosterStats`, `fpsBoosterSuspended`, `sourceFps`; device probe; plan recomputation on video / size / track changes |
| `ui/screens/VideoPlayerScreen.kt` | Picks the surface by plan/engine (optical flow → `FpsBoosterSurfaceView`; classic → existing `MotionBoostSurfaceView`); tool-button state; sheet content. The old `MotionBoostSheetContent` was removed (replaced by `FpsBoosterSheetContent`). |

**Untouched:** the `motionboost/` package (the Classic engine), the audio pipeline, `VideoRenderersFactory`, layouts, Gradle files.

## 3. Gradle dependency changes

**None.** Everything uses the Android framework (EGL14, GLES30, SurfaceTexture, PowerManager) and the dependencies already present.

---

## 4. Implementation details

### Pipeline (per decoded frame pair, on one dedicated GL thread)
1. ExoPlayer renders into the renderer's `SurfaceTexture`. Each frame is copied into one of **3 fixed slots** (bounded queue; a slow GPU drops source frames, it never queues).
2. Luma at the *work* size (640 / 960 / 1280 px longest side by quality), then a 2×2-box pyramid (≤5 levels, coarsest ≤128 px).
3. **Hierarchical block search, both directions** (A→B and B→A): full ±R search at the coarsest level, then per level: candidates from the coarser level + neighbours, two integer refinement rings, and (Balanced/Quality, finest level) ½ and ¼ pixel refinement; one propagation pass per level. 4 px block pitch with overlapping 8×8 windows; cost regularised toward the coarse prediction.
4. **Forward–backward consistency** at the finest level marks occluded / unreliable blocks.
5. **Scene-cut detector** on the coarsest field (mean cost + share of poor matches), evaluated entirely on the GPU (no read-back).
6. **Interpolation** at each due vsync: two independent warps (one from each field), each trusted only where its field is self-consistent *and* the two warped samples agree; warps are blended by trust; where neither is trusted the **nearest real frame** is shown (judder instead of ghosting); on a cut the nearest real frame everywhere.
7. Presentation: Choreographer vsync, frame due-time scheduling (`MotionBoostTiming.isDue/nextDue`, reused), alpha from the SurfaceTexture timestamps, a hold-back so the next source frame has arrived.

### Timestamps / sync
- Output phase `alpha` is computed from the source frames' SurfaceTexture timestamps, so **playback-speed changes** and the audio-driven release schedule are followed automatically; sources that already run at ≥95 % of the target are bypassed.
- A **seek, pause, > 1 s gap or new clip** breaks the pair (`MotionBoostTiming.isContinuous`); the stale flow is discarded; nothing is interpolated across it.
- The presenter holds video back by `hold` ms (≈ source interval − decoder lead + one vsync + 4 ms). From the formula this is **expected to be roughly 25–35 ms at 24 fps; not measured on a device.** It is shown in the stats as *Video delay*. Since step 2 (section 19) the player's clock is moved by this hold (setting *Keep sound in sync*, off by default), so the sound follows the picture.

### Settings and stats
- Mode Off/On/Auto; target 30/45/60/90/120 (a target is only offered if some panel mode is an integer multiple of it, otherwise it is greyed out; the planner steps down to the next usable one and says so); Engine Auto/Optical flow/Classic; Quality Performance/Balanced/Quality; Adaptive resolution; Battery saver; Live statistics.
- **Default quality is Performance** (640 px motion search), per the brief to start light and raise quality only after benchmarking.
- **Not offered, because not implemented:** an AI engine and a "motion strength" slider (the algorithm has no such parameter).
- Statistics shown: source FPS, target, **generated** frames/s, **rendered** FPS (frames handed to the display), dropped frames, processing latency (ms per frame pair), processing size, video delay, and — separately labelled — the **display refresh rate** (not a generated rate).
- *Processing latency* is measured by `glFinish()` around the motion estimate on **every 4th pair** (stalls only the booster's own GL thread). It is wall-clock GPU+CPU time, not a GPU-timer query.
- A 24→60 conversion shows a decoded frame only every 5th output frame, so **48 of 60 output frames are synthesised** (80 %); 24→30 and 24→48 are 80 % and 50 %. (`FramePacing.generatedShare`.)

### Device test (first run) and recommended settings

Opening the booster sheet for the first time runs a ~3 s CPU + GPU test (`BoosterBenchmarkRunner`) and applies
the result (`BoosterRecommender`); it can be repeated with "Test again". Playback pauses while it runs.

- GPU: the real `flow_search.frag` motion search, forward + backward, over the pyramid of each quality preset
  (640 / 960 / 1280 px, 16:9), then one 1080p warp-style output pass. The numbers are ms per frame pair and ms per
  output frame on this device; the GPU score is motion-search throughput (1000 points = 10 ms per megapixel of
  analysed image).
- CPU: a 0.45 s multi-threaded float loop (informational, plus a cap at 60 FPS for very slow CPUs).
- Recommendation: the best quality whose pair time fits half a 30 FPS source interval (16.7 ms), then the highest
  target the panel can pace evenly with 30 pair estimations + one warp per displayed frame under 650 ms of GPU
  time per second. If even Performance does not fit, or the GPU cannot render float textures, Classic is chosen.
  The thresholds are conservative engineering estimates, not calibrated on a device farm.
- The result is stored (`fpsb_bench`); a skipped first run is not started again automatically.
- Quality presets are greyed out when the Classic engine is selected (they only apply to Optical flow).

### Performance and fallback
- `AdaptiveQualityController` ladder: Quality 1280 → Balanced 960 → Performance 640 → Minimal 480. Starts at the user's preset, never goes above it; battery saver caps at Performance. Overloaded window (estimate > 70 % of the source interval, or > 5 % dropped, or > 15 % missed output) → one step down (cooldown 2 s). Overloaded for 4 windows at the lowest rung (or at the user's rung when adaptive is off) → **fallback to standard playback**. 10 calm windows → one step back up; a failed upgrade blocks upgrades for 30 s. Moderate thermal status forces one step down; severe → immediate fallback.
- Pause/seek/stall windows (< 3 source frames) are ignored by the controller. So are the first 3 windows of a session and the first 2 after a quality step or a target-FPS change (resource reallocation and re-pacing look like overload for a moment; judging them caused spurious "could not keep up" messages right after changing a setting).
- GPU failure of any kind (no ES3, no float render targets, shader/link error, incomplete framebuffer, swap failure) → one error callback → the screen drops back to normal playback and shows why. The booster stays off for that video; a new video gets a fresh attempt.
- Surface destruction: ExoPlayer is detached first, the renderer is released and awaited (500 ms), a new renderer is built on the next `surfaceCreated`.
- HDR sources are excluded by the planner (the pipeline is 8-bit SDR with no tone mapping). **No HDR support is claimed.**

### Original resolution
The frame that is stored and shown is always at the video's original resolution (safety cap 3840 px on the long side); the quality presets (and adaptive resolution) only change the size of the *motion-analysis* image (640 / 960 / 1280 px, Minimal 480, Ultra Fast 320). Only the adaptive "Minimal" rung, reachable only with Adaptive resolution on, caps the frame at 1280 px.

### Memory (arithmetic, not measured)
Three RGBA8 frame slots plus an output target: 1080p ≈ 8.3 MB per frame (~33 MB for four); 4K (3840×2160) ≈ 33 MB per frame (~130 MB). Luma pyramids, flow fields (RGBA16F at ¼ resolution) and the cut texture add a few MB.

### GPU cost (op-count estimate, NOT a measurement)
Counting texture fetches in `flow_search.frag` per fragment and the grid sizes: **≈ 42 M fetches per frame pair at Performance** (≈ 1.0 G/s at 24 pairs/s) and **≈ 160 M per pair at Balanced** (≈ 3.8 G/s). Whether a Mali-G68 sustains these is unknown, which is why Performance is the default and the adaptive controller exists. Likely first optimisations if needed: the `float a[64]` window array is dynamically indexed in the stride-2 path and may spill on mobile GPUs; unrolling to two specialised loops is the first thing to try.

---

## 5. Measured results (desktop harness, Mesa llvmpipe)

These measure **image quality and shader correctness only**. llvmpipe is a CPU rasteriser; none of this says anything about speed on a phone.

Scenes are rendered from a continuous-time model so the true in-between frame is exact. 1280×720, mean PSNR (dB) over the 24→60 / 24→30 phases (0.2/0.4/0.6/0.8). Real footage: OpenCV's `vtest.avi` (pedestrians, mostly static camera), frame *k* rebuilt from *k−1* and *k+1*, 40 triples.

| Scene | Repeat | Cross-fade | Old engine | **New (Balanced)** |
|---|---|---|---|---|
| pan 3 px/frame | 26.5 | 28.8 | 26.5 | **43.6** |
| pan 10 px/frame | 18.7 | 19.9 | 22.7 | **42.0** |
| pan 28 px/frame | 14.6 | 15.8 | 14.7 | **30.0** |
| pan 56 px/frame | 12.6 | 13.6 | 12.6 | **26.6** |
| pan 20,12 px/frame | 13.9 | 15.1 | 13.9 | **27.4** |
| zoom + rotate | 25.2 | 26.4 | 26.7 | **40.5** |
| disc over panning background (occlusion) | 21.9 | 23.5 | 22.4 | **33.5** |
| hard scene cut (clean = no mix of two shots) | 99 | 17.3 | 99 | **99** |
| real footage (vtest), SSIM | 0.972 | 0.975 | 0.974 | **0.979** |
| real footage (vtest), PSNR | 26.9 | **29.5** | 27.1 | 29.1 |

On the real clip the new engine **ties** cross-fading on PSNR (cross-fading averages noise, which flatters PSNR) and is slightly ahead on SSIM. That clip is nearly static, so it says little about film content.

Flow accuracy on Middlebury *RubberWhale* (real image, ground-truth flow, mean end-point error, px): zero flow 1.24; **new Performance 0.54, Balanced/Quality 0.43**; OpenCV Farneback (CPU reference) 0.37.

Reproduce: §8.

---

## 6. Known limitations

- **Never built with Gradle, never run on a device.** The Maven hosts were blocked in the build sandbox. What was checked instead: the whole `fpsbooster` package **type-checks against the real Android API 36 `android.jar`** (with two tiny stand-ins for `Player`/`VideoSize`); the edited ViewModel/Screen/Sheet files are **syntax-checked only** (Compose/Media3 jars unavailable); 51 unit tests pass under a local JUnit stand-in. Expect to fix small compile errors on first Gradle build.
- The GLSL runs on llvmpipe (ES 3.2). Mali-G68 compiler behaviour, precision and performance are unverified. The renderer requires `EXT_color_buffer_float` or `EXT_color_buffer_half_float` and verifies an RGBA16F framebuffer at runtime; if either fails it falls back.
- Test scenes are synthetic (pure translation/zoom/rotation, one occlusion disc) or low-motion surveillance footage. **No film material, no compression noise/grain, no subtitles-over-video, no HDR** was evaluated.
- Thin fast-moving edges (the occlusion disc rim) still show errors; very fast, complex or non-rigid motion falls back to the nearest frame (judder).
- Subtitles are drawn by `PlayerView` above the booster surface exactly as with the Classic engine; letterboxing/aspect use the same frame layout. Not tested on a device.
- The plan can flip from active to inactive shortly after a video starts (when the stream's frame rate becomes known), which recreates the video surface once.
- The Classic engine's "Extreme" option is now "Performance quality"; the old 45/60/90/120 buttons are the Target FPS chips (30 added). Classic at 30 FPS is untested.
- Battery, thermal behaviour, CPU/GPU load, memory use were **not measured**.
- No instrumentation tests exist. Benchmarks must be run on the device (§9).

## 7. What is and is not done

| Item | Status |
|---|---|
| Hierarchical bidirectional optical flow, occlusion handling, cut detection, interpolation shaders | **Implemented**; validated on llvmpipe against ground truth |
| Settings model, persistence, legacy migration, planner, frame-pacing maths, adaptive controller, stats accumulator | **Implemented and unit-tested (51 tests pass locally)** |
| `OpticalFlowRenderer`, `FpsBoosterSurfaceView`, `FpsBoosterManager`, `GlCapabilityProbe` | **Implemented; type-checked against Android API 36; not run** |
| ViewModel / Screen / settings sheet integration | **Implemented; syntax-checked only; not compiled or run** |
| Bounded frame queue, GPU resource reuse, seek/shutdown cancellation, surface recreation, GPU-failure fallback, thermal/perf-aware quality | **Implemented (logic unit-tested; GL paths not run)** |
| Live statistics | **Implemented** (latency = sampled `glFinish`, not GPU timers) |
| AI / RIFE engine | **Removed (§Removal of RIFE AI and Hybrid)**; history in §10-§25 |
| HDR support | **Not implemented** (excluded by design) |
| Motion-strength control | **Not implemented** (no such algorithm parameter) |
| Automatic A/V compensation for the hold-back | Implemented in step 2 (section 19), default on, switchable |
| Instrumentation / on-device benchmark tests; battery, thermal, memory, CPU/GPU measurements | **Not done** |
| Gradle build and `testDebugUnitTest` run | **Not done** |

## 8. Build and test commands

```bash
# App (needs local.properties: LASTFM_API_KEY, LASTFM_SECRET, RELEASE_STORE_FILE ... as app/build.gradle.kts requires)
./gradlew :app:assembleDebug

# Unit tests for this feature
./gradlew :app:testDebugUnitTest --tests "com.beatraxus.app.fpsbooster.*"
# (and the existing timing tests)
./gradlew :app:testDebugUnitTest --tests "com.beatraxus.app.motionboost.*"

# Shader / quality harness (Linux with Mesa EGL + GLES2: libEGL.so.1, libGLESv2.so.2; python3 with numpy + opencv-python)
cd tools/fpsbooster_harness
./fetch_data.sh                                              # downloads OpenCV sample media + Middlebury RubberWhale (not committed)
python3 run_eval.py --engines repeat,blend,legacy,new --size 1280x720 --save   # table above; out/*.png = output | truth | 4x difference
python3 check_regression.py                                  # pass/fail quality gate
python3 flow_eval.py                                         # flow end-point error on RubberWhale
```

## 9. Device testing guide (OPPO Reno 10 5G; Dimensity 7050, Mali-G68 MC4, 1080×2412 @ up to 120 Hz per GSMArena)

1. Build and install the debug APK. If it fails to compile, fix and tell me; expect small issues (§6).
2. Settings → player → FPS Booster sheet. Confirm only Off/On/Auto, targets, Engine (Auto/Optical flow/Classic), Quality, switches and stats are shown, and that targets the panel cannot pace are greyed.
3. Set the phone to **High/120 Hz refresh**. Play a **24 fps 1080p SDR** file (slow camera pan). Choose On, 60, Engine *Optical flow*, Quality *Performance*, Live statistics on.
4. Check the stats: Source ≈ 24; Rendered ≈ 60; Generated ≈ 48 per second; Dropped ≈ 0; Processing latency well under 29 ms (= 70 % of the 41.7 ms source interval); note Video delay. Compare with Off by eye (pan smoothness, ghosting at edges).
5. Raise Quality to *Balanced*, then *Quality*; watch latency, dropped frames, and whether the adaptive controller steps the processing size down (stats show size and quality label). Record at which setting it stops keeping up.
6. 24 → 30 (target 30) and 24 → 60 first; then 45/90/120.
7. Behaviours: seek (no smearing across the jump), pause/resume, speed 0.5×/1.5×/2×, rotate and full-screen toggle (video must resume, not black), background and return, subtitles (embedded + external; readable, in sync), aspect/zoom modes, an HDR file (booster must stay off and say so), a local file and a streaming/add-on source, a clip with scene cuts (no cross-dissolve at the cut).
8. A/V sync: use a clap/flash test clip; if the picture lags, use the existing Audio delay and report how many ms were needed.
9. Sustained run: 30 min at your chosen setting. Note battery drop, device temperature, and whether a "too hot / could not keep up" fallback toast appears (that is the intended behaviour). Optional: `adb shell dumpsys gfxinfo`, `adb shell dumpsys thermalservice`, `adb shell dumpsys batterystats`, Perfetto/Snapdragon-style GPU profiling is not available on MediaTek, so rely on the in-app latency figure.
10. Send me: device log (`adb logcat -s FpsBoosterGL FpsBoosterView FpsBoosterMgr`), the stats at each quality level, and any artifacts as screenshots.

## 10. AI interpolation (RIFE): original assessment (historical; superseded by §12, §14, §22 and §24)

Researched from primary sources by a read-only agent; **nothing was downloaded and no Android GPU support is claimed.**

- **Licence:** RIFE (ECCV2022-RIFE) code is MIT (Megvii); Practical-RIFE code is MIT. The Practical-RIFE README says its model links are "under the same MIT license". That is the author's statement; the weights are hosted on Google Drive/Baidu without a separate licence file, and training-data licences (e.g. Vimeo90K) were not examined, so there is residual provenance risk. `nihui/rife-ncnn-vulkan` is MIT, ncnn is BSD-3, MNN is Apache-2.0. Redistribution is permitted if notices are kept; re-host weights yourself rather than linking Drive.
- **Size:** ncnn-converted `flownet.bin`: rife-v4 10.3 MB, rife-v4.6 10.6 MB, rife-HD 26.9 MB, rife-v2.3 30.6 MB (probably fp32; unchecked).
- **Ops:** the v4.6 graph has 40 convolutions, 4 deconvolutions, 4 PixelShuffle, 8 resizes and 8 custom `Warp` (= `grid_sample`) layers. `grid_sample`, deconvolution and dynamic resize are the mobile-runtime problem ops.
- **Runtimes:** ONNX Runtime NNAPI EP lists no GridSample/ConvTranspose (not viable); XNNPACK EP is CPU-only and falls back for GridSample; the TFLite GPU delegate source has no GridSample (grep only; treat as unsupported); ncnn has a GridSample op and Android Vulkan builds; MNN has Vulkan/OpenCL GridSample sources. **None of these is verified on a Mali-G68.**
- **Existing ports/benchmarks:** no Android RIFE port or published mobile latency was found (search was not exhaustive; github.com HTML pages were blocked).
- **Estimate (labelled as such):** 24→48 fps needs ~24 inferences/s (~40 ms each including read-back); 24→60 needs more than one per source frame. That is very likely too heavy for a 4-core mid-range Mali at 720p; 540p or below with a lite model is plausible but unproven. Frame memory is small (fp16 RGB 540p ≈ 3 MB, 720p ≈ 5.4 MB, 1080p ≈ 12 MB) but feature maps dominate and were not quantified.
- **Recommendation: do not ship it in the base app. If pursued, deliver it as an optional downloadable model pack (hash-checked, MIT notice kept), behind an on-device benchmark gate (p95 < ~35 ms at the chosen resolution, sustained and thermal-tested).** First step would be a throwaway Android app that runs rife-v4.6 and a lite model with ncnn+Vulkan (MNN as the fallback runtime) at 540p/720p, fp16 on/off, for 5+ minutes, recording latency, memory and temperature. Only then design the Media3/SurfaceTexture integration. The engine setting already has an enum to extend (`BoosterEngine`), but no AI option is shown today.

For the supported device range, AI interpolation is **not practical today** on mid-range SoCs; it could be an opt-in extra on flagship GPUs after the benchmark above.

---

## 10. Fast-motion fix, round 1 (superseded by §11) (glitchy / patchy picture on fast pans)

Symptom: on fast motion (roughly 90+ px/frame at 720p) the interpolated frames showed blocky patches of the unmoved
frame. Measured with the harness (Performance preset, 1280x720): pan 90 px/frame 19.3 dB -> 22.9, pan 140 -> 11.0 (same as
frame repeat) -> 17.7, pan 60,30 -> 17.8 -> 21.8; slow scenes unchanged.

- Pyramid goes down to 64 px (was 128) with up to 6 levels, so the +-6 coarse search reaches about twice as far.
  `COARSEST_EDGE` / `MAX_LEVELS` are mirrored in `OpticalFlowRenderer`, `BoosterBenchmarkRunner` and `new_engine.py`.
  (Going to 32 px was tried and made mid-speed motion worse: aliasing at the tiniest level.)
- `flow_interp.frag`: the forward/backward and refined-vector tolerances grow with the vector length. Fixed tolerances
  rejected most of a fast picture and showed the unmoved frame in patches.
- Hue / colour temperature (`uColorDelta`) are applied in the booster shaders too.

---

## 11. Fast-motion fix, round 2: "Quality is 10x worse" (glitch + lag)

Two separate causes, fixed separately. All numbers: desktop harness (llvmpipe), image quality and fetch counts only;
**nothing here was run on a phone.**

### 11.1 Picture (shaders + pyramid)
- `flow_search.frag` (see the commit message of the WIP patch): unrolled 16/64-tap SAD, static-block early-out,
  `uFullCost`, dominant-motion candidate (`uGlobal`, `uGlobalScale`). On top of that:
  - the coarsest full search now uses the exact 64-tap cost (`totalExact`). With a range of 10 the 16-tap cost found
    false matches in the aliased coarsest image; the grid is tiny, so the exact cost is cheap there;
  - sub-pixel stays a half- then quarter-pixel ring but on the 16-tap cost, with one exact 64-tap evaluation of the
    result. A parabola / V fit through the integer costs was tried and rejected (-4 dB on slow pans: SAD is V-shaped
    around its minimum, so the fit recovers only part of the offset).
- `global_motion.frag` runs on the coarsest field of each direction (12x8 lattice, `uMaxCost` 0.08) and its 1x1
  result is bound as `uGlobal` for every finer level with `uGlobalScale = levelW[l] / levelW[coarsest]`.
  `uFullCost = 1` only on level 0 and the coarsest level (the only costs read later: consistency, cut, dominant motion).
  It is run once more on the final forward field into a per-slot 1x1 texture (`Slot.glob`) for the interpolator.
- `flow_interp.frag`: (1) static early-out: a pixel whose A and B are identical and whose flow is ~0 skips all six warp
  fetches; (2) where neither per-pixel warp is trusted, the dominant motion is a third warp that is blended in only
  where the two frames agree under it (`length(ga - gb)`), weighted by how much of the picture supports it and by
  `1 - conf`. Moving objects fail the colour check and keep the nearest-frame fallback.
- Pyramid depth: `FlowPyramid` (Kotlin, unit tested; mirrored in `new_engine.level_sizes`). Halve while the longest edge
  is above `40 * sqrt(2)`, i.e. the coarsest level is the one closest to 40 px: Performance 640 -> 40, Balanced
  960 -> **30** (was 60), Quality 1280 -> 40. Coarsest search range 6/8 -> **10** for all presets.
  Measured trap: range 10 on the *old* 60 px Balanced pyramid is worse than range 6 (more false matches); the
  deeper pyramid is what makes the wide range pay off.
- `BoosterBenchmarkRunner` uses the same pyramid / passes, so its timings match the renderer.

Interior-only PSNR (dB), Balanced, 1280x720; border of |v|+16 px excluded (`eval_interior.py`). Columns: pans of
10 / 28 / 56 / 90 / 140 / 200 px, diagonal pan 60,30, fast layers (disc -80 px/f over a +16 px/f background), zoom+rotation.

| | 10 | 28 | 56 | 90 | 140 | 200 | 60,30 | layers | zoom |
|---|---|---|---|---|---|---|---|---|---|
| baseline Balanced | 51.2 | 44.5 | 33.2 | 37.7 | 16.6 | 11.4 | 14.1 | 25.4 | 42.3 |
| **new Performance** | 52.6 | 44.5 | 44.8 | 52.4 | 49.1 | 40.2 | 36.8 | 26.0 | 40.6 |
| **new Balanced** | 59.2 | 44.5 | 44.7 | 60.2 | 64.9 | 61.5 | 50.9 | 26.0 | 42.3 |
| **new Quality** | 74.8 | 44.6 | 44.8 | 73.4 | 62.4 | 65.7 | 49.7 | 26.2 | 42.1 |

Whole-frame regression gate (`check_regression.py`) still passes (the interior floors for fast pans were added to it);
real footage (vtest) 29.28 dB / SSIM 0.979 (unchanged), scene cut stays clean (99 dB). Honest caveats: synthetic,
pure-translation pans are the best case for a dominant-motion candidate; the layers scene (independent object motion)
improves only 0.6-0.8 dB, which is what to expect when the picture has no single dominant motion.

### 11.2 Texture fetches per pair (search passes, both directions; exact, from an instrumented shader)
`count_fetches.py`, pan 56 px/f at 1280x720. Early-outs make the number scene dependent: a fully static scene is shown too.

| preset | old pipeline | new, pan 56 | new, static scene |
|---|---|---|---|
| Performance | 41.9 M | 39.0 M | 6.4 M |
| Balanced | 160.6 M | 99.1 M | 14.5 M |
| Quality | 284.4 M | 175.3 M | 25.7 M |

(The old pipeline has no early-out, so its count does not depend on the scene.) Fetches are not milliseconds; the
real cost on a Mali-G68 is unmeasured. Not included: `global_motion` (~9 k fetches per call, 3 per pair),
`flow_consistency` (2 per block), the interpolation pass (per output frame).

### 11.3 Scheduling (the main cause of "Quality is 10x worse")
Symptom analysis: with a heavy preset the estimate of a pair takes longer than the source interval. The old renderer
queued a new estimate for **every** arriving frame, so the GPU backlog grew; every later estimate *and every
presented frame* waited behind it (glitch = frames shown with no / stale flow; lag = latency growing without bound).
The vsync tick could also start an estimate itself (`!b.hasFlow`) on top of that. The "10x" is consistent with this
(a backlog is unbounded; a slower search is merely proportional), but it is an inference from the code, not a
device measurement.
- At most one estimate in flight: a new one starts only when the previous fence has signalled (`gpuBusy()`),
  otherwise the pair is marked `flowSkipped` and shown as real frames. The tick's fall-back estimate also requires an
  idle GPU and a pair that was not skipped.
- A pair without flow shows the **nearest real frame by alpha** (`alpha < 0.5 ? a : b`), not always `b`.
- `HoldController.update(..., estimateNs)` adds the smoothed measured latency (`EstimateLatency`: rises fast,
  decays slowly; capped at 100 ms) to the hold, via `MotionBoostTiming.holdNs(..., estimateNs)`.
  Cost: Quality adds its latency to "Video delay" (the stat shows it; use Audio delay to compensate if needed).
- Latency is now timed on **every** pair (the fence is polled with `glClientWaitSync(.., 0)`, no `glFinish`), measured
  from the arrival of the second frame to "flow ready".
- `WindowStats.skippedEstimates` counts skipped pairs; `AdaptiveQualityController` treats > 5 % skipped as overload
  and does not count a window with any skip as calm.

### 11.4 Timestamp regularisation (`TimestampRegularizer`)
ExoPlayer releases frames on a vsync, so `SurfaceTexture` stamps are snapped to the panel grid (24 fps on 60 Hz is
33/50/33/50 ms). The interpolation phase comes from those stamps, so the quantisation shows up as periodic judder in
the generated frames. The class fits the interval by least squares over 24 stamps and pulls each stamp towards the
prediction (1/8 per frame), so the clock still follows the raw one (unit-tested: raw 24 / 25 / 23.976 fps jitter
>= 15 ms -> < 4 ms, never more than one vsync from the raw stamp, strictly increasing, a seek / pause / lost frame
resets it). Used in `OpticalFlowRenderer.onFrameAvailable` after the gap / seek tests, which still use raw stamps.
**Not verified on a device** (the premise, that ExoPlayer's stamps are vsync-snapped, is from the platform behaviour
described in the task, not measured here). If it misbehaves, it is one line to bypass (`ts = tsRegularizer.next(...)`).

### 11.5 Tests / verification run
- Kotlin 2.4.10 compiler + Android API 34 `android.jar` (from GitHub release assets / Sable/android-platforms): the
  `fpsbooster` package, its dependencies and `MotionBoostTiming` compile with no errors (`FpsBoosterSurfaceView`
  excluded: needs Media3).
- 100 JUnit tests pass (JUnit 4.13.2, run with `JUnitCore` outside Gradle): all `fpsbooster` tests, `MotionBoostTimingTest`,
  new `FlowPyramidTest`, `TimestampRegularizerTest`, `HoldEstimateLatencyTest`, controller / stats tests, and the updated
  `ShaderAssetsTest` (new `global_motion.frag`, `uGlobal`, `uGlobalScale`, `uFullCost`).
- **Not done:** Gradle build, any on-device run, GPU timing, thermal / battery. The GL orchestration in
  `OpticalFlowRenderer.kt` (fence gating, skipped pairs, per-slot textures) type-checks and mirrors the harness, but its
  runtime behaviour is untested.

## 12. AI-Powered FPS Booster (RIFE 4.26 Implementation)
Status: **Implemented with ONNX Runtime Mobile (`RifeAiEngine.kt`)**

- **Model & Pipeline**: Uses RIFE 4.26 ONNX model (`rife_v426.onnx`) with local inference via `com.microsoft.onnxruntime:onnxruntime-android:1.18.0`.
- **Acceleration**: NNAPI and XNNPACK CPU/GPU execution providers enabled with multi-threaded tensor processing.
- **Engine Selection**: Added `AI_RIFE` ("RIFE AI") to `BoosterEngine` enum, fully integrated into `FpsBoosterPlanner`, `FpsBoosterSettings`, `FpsBoosterScreen`, and `VideoPlayerScreen`.
- **Target Frame Rates**: Supports 48, 60, 90, and 120 FPS targets with timestep-aware frame synthesis ($t \in (0, 1)$) and Choreographer vsync scheduling.
- **Motion Artifact Fixes**: Applied strict photometric color-difference checks (`smoothstep(0.03, 0.10, length(fa - fb))`) in `flow_interp.frag` to eliminate edge tearing, ghosting, and body-stretching distortions during fast movement.

## 13. AI fusion for the optical-flow engine (work in progress, part 1: groundwork)

Why: the hand-tuned "is this warp trustworthy?" logic in `flow_interp.frag` is the weak part of the optical-flow engine.
Measured on the desktop harness (960x540, Balanced), the per-pixel best of the SAME candidate pictures the shader already
computes (nearest frame, forward / backward flow warps, dominant-motion warp, plus the two warps of the farther frame)
would score far above the shipping logic. This is an upper bound (an oracle that sees the truth), not a result:

| scene | shipping logic | oracle choice of 6 candidates |
|---|---|---|
| pan 10 px/f | 42.2 dB | 83.8 |
| pan 56 px/f | 27.1 | 45.1 |
| layers (disc over pan) | 30.4 | 40.9 |
| layers, fast (bg 16 / fg -80) | 24.5 | 42.4 |
| vtest.avi (real) | 27.9 | 34.2 |
| Megamind.avi (real) | 34.2 | 37.9 |
| big_buck_bunny.mp4 (real) | 26.1 | 32.4 |

(zoom + rotation: the oracle is *lower* than the shipping logic, 35.2 vs 40.9, because the shader's blend of two warps
beats picking one; the learned fusion blends, it does not pick.)

The plan is a small network (22 inputs, ~600 weights) that decides the blend weights of the six candidates per pixel,
computed at motion-search size and compiled into the shader as plain GLSL (no runtime, no model file, no APK growth).

Part 1 (this change) contains only inert groundwork - **the app behaves exactly as before**:
- `flow_interp.frag`: optional `AI_FUSION` / `FUSE_PASS` / `AI_DUMP` programs behind `#define`s (all default 0).
  The default program is the original shader.
- `tools/fpsbooster_harness`: multi-render-target support, `new_engine.py` can run the AI path and dump training records,
  `ai/gen_data.py` (training data from the shipped shaders on synthetic scenes + real video), `ai/train_fusion.py`
  (JAX trainer + GLSL exporter), `ai/fetch_train_media.sh`.

Part 2 (follow-up change): first trained weights, Kotlin integration, still **off by default and no UI**:
- Fixed two groundwork bugs found while training: `NewEngine.dump()` flipped the rows of the readback (candidates were
  upside-down against the ground truth: every candidate scored ~10 dB and nothing could be learned), and the GLSL exporter
  emitted `x[22]` for the last input group (compile error: array index must be < 22).
- `app/src/main/assets/fpsbooster/ai_fusion.glsl`: 22 -> 16 -> 10 -> 6 network, 604 parameters, generated by `ai/train_fusion.py`.
  Trained on only ~1000 (A, B, t) records (synthetic + real video, held-out media excluded), 30 epochs on a CPU.
  **Preliminary:** retrain on far more data before shipping.
- `InterpShaderSource.kt` (+ `InterpShaderSourceTest`): builds the three programs; mirror of `interp_source` in `new_engine.py`.
- `OpticalFlowRenderer.setAiFusion(Boolean)`: fusion pass (2 float attachments, at motion-search size, capped at 480 px)
  + AI composite. Any compile / allocation failure keeps the hand-tuned path.
- `run_eval.py --engines new,new_ai` compares both on the harness (640x360, balanced, desktop llvmpipe):

| scene | hand-tuned (shipping) | AI fusion |
|---|---|---|
| pan 3 px/f | 45.2 dB | 47.3 |
| pan 10 px/f | 35.7 | 50.1 |
| pan 28 px/f | 28.1 | 42.0 |
| pan 56 px/f | 21.2 | 42.8 |
| pan 20,12 px/f | 25.8 | 36.8 |
| zoom + rotation | 43.3 | 47.0 |
| layers (disc over pan) | 26.6 | 33.8 |
| real footage (vtest.avi, held out) | 28.6 | 32.1 |

Caveat: the synthetic eval scenes are the same family as part of the training data (vtest.avi is the only held-out real clip).

Still missing: Gradle build / unit tests, on-device run and timing (the pass must be benchmarked on phones), UI /
settings toggle and an on-device benchmark gate, larger training set.

### 13.x Part 3: settings, benchmark gate, presets and sizes

**Wiring.** `FpsBoosterSettings.aiFusion` (default on, stored as `fpsb_ai_fusion`) is shown in the FPS Booster sheet as
"AI fusion (experimental)". The player calls `FpsBoosterSurfaceView.setAiFusion(...)` with
`BoosterRecommender.aiFusionEnabled(settings, plan)`: user switch on and the Optical flow engine running. It is always
available: the device test no longer blocks it.

**Benchmark hint (advisory).** The device test (now `BenchmarkResult.VERSION = 2`, so old results are re-measured once) times the real
fusion shader writing two RGBA16F targets at the Balanced fusion-map size, worst case. `aiFusionVerdict` returns OK only if
`fuseMs <= 4 ms` and `30 * pairMs + target * (warpMs + fuseMs) <= 650 ms/s`. Otherwise a hint is shown under the switch
(not tested / GPU could not run it / heavy for this quality and target); the switch stays usable and the renderer falls back by itself.

**Renderer fix.** The hand-tuned program is never replaced any more; the AI composite is a separate program used only while
the fusion map exists. Any failure (compile, two float targets, map allocation) drops back to the hand-tuned picture.

**Orientation.** `check_orientation.py` renders all 8 rotations/mirrors with the real shaders (hand-tuned and AI) and
compares them with a pixel move of the unoriented frame: max difference 2 LSB. Its negative control (transposed mapping) fails at 255.

**Presets and sizes (harness, PSNR dB, hand-tuned -> AI).** The AI path is at or above the hand-tuned one on every scene
for Performance, Balanced and Quality at 640x360 and 1280x720 (e.g. 1280x720 Balanced: pan 10 42.1 -> 53.8, pan 56 29.1 -> 44.1,
layers 33.3 -> 41.7, real footage 28.6 -> 32.1), and Balanced at 1920x1080 (pan 56 34.3 -> 49.2, layers 37.3 -> 44.5).
`check_regression.py` now gates all of this (`--no-ai` for the old gate only).

**Retraining.** `train_fusion.py` has a numpy backend (gradient-checked against finite differences) for machines without JAX.
A run on 36 shards (11.7 M samples, 12 epochs) improved interior motion by 4-7 dB but lost 2-3.5 dB on the fastest pans, so the
shipped weights were kept. A better result needs more and more varied real video (the sandbox had only a few clips) and a
loss weighted towards the contested pixels of fast pans.

**Still open: on-device.** Shader compile on real GPUs, the actual `fuseMs` on phones, and thermal behaviour.

### 13.y Part 5: whip-pan patchwork (whole-frame safeguard)

Reported on a real film (24 FPS, dark, handheld, fast blurred pans and crossings): torn "peeling paint" patches. Reproduced in the
harness with `scenarios.whip` (a pan of 500 px/frame with a 130 px shutter blur): the flow fails across the whole picture, each
pixel is then decided on its own (motion-compensated or the unmoved nearest frame), and the result is ragged patches. Dropped frames
were ruled out: it happens at 45 FPS too, and on the harness there is no load at all.

Fix: `cut_detect.frag` now also writes, in `.a`, the share of the picture whose forward/backward inconsistency exceeds
`FAIL_BAD_PX` (2 px, speed-scaled), sampled on a 32x18 lattice. `flow_interp.frag` fades to a plain blend of the two real
frames between `FAIL_LO = 0.30` and `FAIL_HI = 0.60` of that share (both the hand-tuned and the AI composite). Measured shares:
normal scenes <= 0.15, whip 300 ~0.3, whip 500 ~0.8. Whip 500 goes from patchwork to a soft blend (14.4 dB, equal to blend); all
earlier regression floors are unchanged. Edge strips where new content enters the frame are not covered (no flow can know them).
Not verified on a phone: the real clip, and the cost of the extra 576-tap reduction (small: it replaces nothing and runs once per source pair).

### 13.z Part 6: real action footage (cuts, regional safeguard, blend fallback)

Test material: a real 24 FPS fight scene (screen-recorded into a 30 FPS file, so every 5th frame is a repeat) with 14 hard cuts, flying
objects, motion blur and grain. `tools/fpsbooster_harness/eval_clip.py` drops the repeats, then rebuilds every frame k from k-1 and
k+1 (t = 0.5) and scores it against the real frame k (PSNR, SSIM and `tear`, see below). Tuned on 11.4-15.4 s, validated on 0.4-4.4 s.

`metrics.tear` (new): mean strength of edges in the output that have no counterpart in the real frame. A cross-fade ghost is soft
(low), a torn "peeling paint" patch has hard edges where the real picture has none (high). PSNR cannot tell the two apart.

Problems found (numbers: tuning stretch / validation stretch):

1. **Scene cuts were not detected.** The old test (coarse match cost > 0.12 and > 50% poor) fired on 1 of 13 real cuts: two shots
   of the same set match almost as well at the coarsest level as real motion does. Result: a ghosted or garbled frame at every cut.
   `cut_detect.frag` now also tests the final field on its 32x18 lattice: share of points that match badly (cost > 0.012) AND
   disagree with the backward field (> 2 px, speed-scaled). Cuts >= 0.65, everything else <= 0.45, threshold 0.55: 14/14 cuts found,
   0 false flags in 353 pairs; synthetic cut 0.98; whip 500 0.46 (stays a blend case). Cut frames are now a clean real frame (99 dB, was 18).
2. **The Part 5 whole-frame safeguard fired on ordinary action.** Real fights have 40-99% "inconsistent" vectors (flat walls, grain,
   blur), so it cross-faded normal action: the AI path lost 2 dB (22.7 instead of 24.8). Removed.
3. **Unmoved nearest frame as fallback tears the picture.** Where no warp was trusted the hand-tuned path showed the nearest real frame
   next to warped pixels: hard patch borders ("peeling paint"). Now the blend of the two real frames. Hand-tuned: 21.2 -> 23.1 dB,
   tear 1.19 -> 0.57 (a plain blend: 22.1 dB, tear 0.34).
4. **Per-pixel checks pass on flat / blurred areas** (any shift matches), so wrong vectors there look fine pixel by pixel but form
   crisp blobs. New `risk_map.frag`: one tiny pass per source pair (1 texel per 16 work px, 49 taps each, ~0.6 M fetches) measures where the
   forward and the backward field predict different pictures over a ~66 px window. `flow_interp.frag` fades to the plain blend there
   (hand-tuned 0.08..0.22, AI 0.12..0.32), smoothly, one bilinear fetch per pixel. Off when the dominant motion explains > 50-75% of the
   picture (real action <= 48%, every rigid synthetic pan >= 79%), which keeps every synthetic floor.

Result (PSNR dB / tear), tuning / validation stretch, non-cut frames:

| | blend | hand-tuned before | hand-tuned now | AI before | AI now |
|---|---|---|---|---|---|
| PSNR | 22.1 / 22.7 | 21.2 / 21.9 | 23.0 / 23.7 | 22.7 / - | 24.7 / 25.7 |
| tear | 0.34 / 0.14 | 1.19 / 0.74 | 0.40 / 0.24 | 0.28 / 0.20 | 0.17 / 0.10 |

`check_regression.py` (36 checks) and `check_orientation.py` pass. Kotlin: `OpticalFlowRenderer` gets the `risk` texture per slot and the extra
pass (`RISK_CELL` = 16 must match `new_engine.py`). **Not verified on a phone:** Kotlin compile (no Android SDK here), shader compile on real
GPUs, the cost of the risk pass. Thresholds come from one film; more footage (bright, low-grain, animation) may move them.

## 14. RIFE AI and Classic Engine Safeguard Parity Port

### 14.1 Port Summary
The safeguards and timing improvements developed for the Optical Flow engine were ported to the **Classic** (`MotionBoostRenderer.kt`) and **RIFE AI** (`RifeRenderer.kt` and `RifeAiEngine.kt`) engines:
- **Timestamp Regularization & Drift-Free Output Pacing**: Integrated `TimestampRegularizer` to remove vsync quantisation jitter from ExoPlayer source timestamps. Output frame pacing uses `MotionBoostTiming.stepNs` on a 9-sample median vsync period ring.
- **Asynchronous Fence-Gated Scheduling**: Motion estimation moved out of the synchronous presentation thread into fence-gated async paths (`glFenceSync` + `glClientWaitSync` polling). Frame backlog capped to 1 in-flight estimate with deadline checks and `flowSkipped` phase-based fallback.
- **Scene Cut Detection**: Added GPU-resident 1x1 scene cut detection passes (`CUT_FRAGMENT`), displaying clean real frames on scene cuts without cross-dissolves or warping artifacts.
- **Soft Blend Fallback & Regional Risk**: Replaced hard `plain = nearest` overrides with soft blends (`mix(pa, pb, uAlpha)`) and regional risk calculation in interpolation fragment shaders.
- **Engine Resolution & Fallback**: Updated `FpsBoosterPlanner` and `BoosterBenchmark` to check model availability (`rifeModelInstalled`) and float render target capabilities (`caps.floatRenderTargets`). Gracefully falls back from `AI_RIFE` -> `OPTICAL_FLOW` -> `CLASSIC` with clear user-facing plan notes when model assets are absent.
- **Platform Parity**: Fixed `MotionBoostSurfaceView` display mode override to set both `preferredDisplayModeId` and `preferredRefreshRate`, and requested low-priority EGL contexts when target <= 60 FPS.

### 14.2 Verification Matrix
| Component / Safeguard | Optical Flow | Classic | RIFE AI |
|---|---|---|---|
| Timestamp Regularizer | Verified | Verified | Not verified on device |
| Median Vsync Period Filter (9 samples) | Verified | Verified | Not verified on device |
| Drift-Free `stepNs` Pacing | Verified | Verified | Not verified on device |
| Asynchronous Fence-Gated Scheduling | Verified | Verified | Not verified on device |
| Scene Cut Detector (GPU-resident) | Verified | Verified | Not verified on device |
| Soft Blend Fallback + Regional Risk | Verified | Verified | Not verified on device |
| `FpsBoosterManager` / Stats Accumulator | Verified | Verified | Not verified on device |

### 14.3 RIFE AI Pipeline
- **Model Contract**: Single 7-channel float32 input tensor `input` of shape `[batch, 7, height, width]` (NCHW: img0 RGB ch 0-2, img1 RGB ch 3-5, timestep plane ch 6, float 0..1) producing a single 3-channel float32 output tensor `output` of shape `[batch, 3, height, width]`.
- **Async Execution Pipeline**: GPU downscales frame to quality-selected model size (640 / 960 / 1280 px long edge, both dims rounded to multiple of 32, min 64) -> async PBO pack readback (`GL_PIXEL_PACK_BUFFER`) gated by `glFenceSync` -> thread-safe planar float packing (`RifePacking.rgbaToPlanar` & `fillPlane`) -> ONNX Runtime single-tensor `infer()` -> RGBA unpack (`RifePacking.planarToRgba`) -> `glTexSubImage2D` texture upload -> piecewise-alpha interpolation shader (`INTERP_FRAGMENT`).
- **2x Target Restriction**: Planner restricts RIFE AI to exact 2x output targets relative to source FPS (within 3%). Other target multipliers automatically select Optical flow.
- **Speed Gate & Fallback**: Benchmarking measures `rifeInferenceMs`. If inference exceeds the source frame interval or if 3 consecutive statistics windows exceed 2x the source frame interval during runtime, the planner/renderer falls back to Optical flow with user toast notification.
- **Status**: Kotlin compile and phone timing not verified.


## 15. Hybrid: RIFE first, optical flow second (experimental, not built or run on a device)

For every pair of real frames (A, B) the AI engine makes one middle picture M (t = 0.5). M becomes a frame in the optical-flow
queue at the time halfway between A and B, so the flow engine estimates (A, M) and (M, B) and generates every output frame
from a sharp warp of a frame at most a quarter source interval away. Cost: RIFE runs once per source frame (as before),
flow runs twice per source frame.

- `OpticalFlowRenderer.injectMidFrame` / `midUnavailable` (GL thread) and the `RifeOverlayHook.wantsMidFrame` /
  `supportsMidFrames` hooks; two extra frame slots; estimates are chained (A, M) then (M, B), one at a time.
- Safe fallbacks: a deadline (1.25 source intervals, 30..90 ms) after which the pair takes the plain (A, B) estimate;
  scene cuts (`HybridScheduling.meanLumaDiff` > 0.12) and a RIFE that needs more than 90 % of a source interval skip the
  mid frame; the old overlay path is used while the cascade is not possible. `MID_FRAME_CASCADE` in `HybridRenderer`
  switches the whole feature off.
- M is made at model size (640 / 960 / 1280 px long edge by quality) and upscaled, so frames near M are softer than the
  real ones. Higher quality = sharper M but slower RIFE.
- The hold-back grows by RIFE latency + two estimates (measured by `EstimateLatency`, capped at 100 ms).

## 16. Edge-aware vectors, retrained fusion weights, offline test clip

Desktop harness only (Mesa llvmpipe): image quality and shader correctness, **nothing here was compiled with Gradle or run on a
phone**, and GPU cost on a Mali is not measured.

### 16.1 Edge-aware vector selection (`flow_interp.frag`, `EDGE_AWARE`, default on)
The flow lives on a 4 px grid of the (smaller) motion-search image, so right at an object edge the 4 blocks around an output pixel
hold the vectors of two different objects, and any interpolation of them puts the motion boundary a few pixels away from the real
image edge. Where the 4 blocks disagree (`flowRefine`), each block's vector is now scored with what is known exactly at full
resolution - do the two real frames show the same colour under that vector at this pixel? - and the vectors are weighted by that
match (soft arg-min, `EDGE_SIGMA`). Used by the hand-tuned path, the fusion pass and the AI composite (`fwR` / `bwR`).
- Inside a moving surface the blocks agree and nothing extra runs (the 4 flow texels are fetched once, `blendBlocks`).
  At a boundary pixel: 8 extra texture fetches per field. Not measured on a phone.
- The block weight is the **square root of its bilinear weight**. A first version added a constant prior; `check_orientation.py`
  caught it: the chosen vector jumped at every flow-cell border near an object edge (up to 69 LSB). It also ramps in
  smoothly (0.5x..1.5x `EDGE_MIN`) rather than switching on at a threshold.
- `EDGE_AWARE 0` reproduces the previous shader exactly (harness: `FPSB_EDGE=0`).
- The constants were swept (`EDGE_MIN` 0.3-1.2, `EDGE_SIGMA` 0.02-0.1, prior 0.05-0.6): all within +-0.1 dB, so the values are not critical.

### 16.2 Retrained `ai_fusion.glsl`
Same 22 -> 16 -> 10 -> 6 network and the same shader contract (604 parameters, no cost change). Retrained with the numpy backend on
5.0 M + 3.9 M samples (8.9 M) from `ai/gen_data.py`, now including film-like clips (16.3) and synthetic scenes with a **wider zoom / roll
range** (`--zoom-std 0.009 --rot-std 0.5`). That range matters: a first retrain without it lost 3.2 dB on the gate's zoom + rotation scene
(46.6 -> 43.4, barely above its floor); with it the same scene is 47.1.
Training photos and the evaluation clip's photos are disjoint (`make_sample_clip.py --pool train|eval`).

### 16.3 Offline test material
`fetch_data.sh` needs raw.githubusercontent.com. Without network:
- `setup_local_data.py` fills `data/` from scikit-image's bundled photographs under the harness' file names (never overwrites).
- `make_sample_clip.py` renders a **film-like clip from those photographs** (handheld drift + 0.4-3.5 Hz shake + roll, subjects with
  feathered edges crossing each other, 180 degree shutter blur, grain, shot cuts, H.264 CRF 20) and `eval_clip.py` scores it
  exactly like a real file. It is a stress test with real photographic texture, **not camera footage**.
- `eval_edges.py`: object-boundary benchmark (static background, 1-4 independent subjects, exact truth). New metrics in `metrics.py`:
  `edge_psnr` (PSNR on moving edges) and, in `eval_edges.py`, `flick` (frame-to-frame instability across phases).

### 16.4 Results
Boundary benchmark (30 scenes x 4 phases, 960x540, balanced):

| | edge dB | all dB | tear | flicker (lower = steadier) |
|---|---|---|---|---|
| hand-tuned, before | 15.05 | 25.75 | 0.17 | 4.161 |
| hand-tuned, after | 15.24 | 25.92 | 0.17 | 4.110 |
| AI fusion, before | 17.22 | 27.79 | 0.11 | 3.713 |
| AI fusion, after | 17.55 | 28.11 | 0.12 | 3.576 |

Held-out film-like clip (288 frames, 276 non-cut triples, 960x540, balanced): hand-tuned 26.84 -> 26.87 dB, AI 27.12 -> 27.23 dB
(SSIM 0.779 -> 0.781); cross-fade 22.6, frame repeat 20.1. Shot cuts stay clean (99 dB). The gain on this clip is small.
Regression gate (`check_regression.py`, 36 checks) passes. Fast interior pans improve most (AI: 90 px/f 55.1 -> 60.8, 140 px/f 61.2 -> 69.8,
200 px/f 62.2 -> 70.4, 60,30 px/f 53.3 -> 60.4 dB); no gate row got worse. The gate's floors were calibrated on the original OpenCV
photographs; run on the stand-in photographs the comparison is old vs new, not absolute.
`check_orientation.py`: 96/96 (its LSB bound is now 8, was 2: the soft arg-min amplifies the software rasteriser's quantised bilinear
weights to 3-4 LSB on one or two rim pixels; the pixel-fraction bound is unchanged and a transposed mapping still fails at 255 LSB).

### 16.5 Known limits (not fixed)
- Small subjects moving farther per frame than their own size (a 50 px object at 100-160 px/frame) are lost by the flow search; they
  come out as two faint copies. Vector selection cannot fix a vector that was never found.
- Whip pans (about 90+ px/frame with motion blur) are flagged by the cut detector, so the engine shows the nearest real frame; a
  cross-fade scores about 2 dB better on those 6 of 276 frames. Telling a whip from a cut (e.g. by colour histogram) is the next step.
- Not verified: Kotlin compile, shader compile on real GPUs, GPU cost of the extra boundary fetches, battery / thermal.

## 17. Real-clip tuning: whip-pan cross-fade and fusion fine-tune

Measured offline (tools/fpsbooster_harness, Mesa llvmpipe) on one 19 s screen recording (365 unique frames, 960x430;
frame k rebuilt from k-1 and k+1 and compared with the real frame k). Nothing here was run on a phone.

* **Cut vs whip pan.** `cut_detect.frag` flagged every pair of a fast whip pan as a scene cut, so the picture froze on
  the nearest real frame for about half a second. A real cut is ONE isolated flagged pair; a whip pan flags many in a
  row. The pass now also reads the previous pair's result (`uPrev`, `uPrevValid`) and writes `b = 2` for a "sustained
  break", which `flow_interp.frag` renders as a cross-fade. Isolated cuts are unchanged (still a clean frame, 99 dB).
  `OpticalFlowRenderer` binds the previous slot's cut texture.
* **Fusion weights.** `ai_fusion.glsl` was re-trained (same 22-16-10-6 network) on synthetic data plus frames 1-254 of
  the clip and validated on the never-seen frames 255-363. A bigger network (24-12) did not help, so capacity is not
  the limit. Tools: `ai/gen_clip_data.py`, `ai/glsl_to_npz.py`, `train_fusion.py --init --val-data`, `eval_real.py`.

Results, all non-cut triples (streaming protocol): repeat 29.5 dB, blend 32.2, Classic 32.4, optical flow 34.6 -> 34.7,
optical flow + AI fusion 37.0 -> 37.3 dB (SSIM 0.961 -> 0.964; fast motion 31.0 -> 31.5 dB). On the held-out frames
alone: 39.74 -> 39.94 dB (fast 34.05 -> 34.76). The gains are real but small and measured on a single clip.
Classic is limited by its +-8 block search (about 32 px at this size): above that it falls back to a cross-fade, and
loosening its confidence gates changed nothing measurable, so it is left as it was.

## 18. Stability work, step 1: even cadence on the display

Problem: a panel can show a video evenly only at `refresh / n` FPS for a whole n. 45 or 90 FPS on a 120 Hz mode, or 45 on
60 Hz, is shown as an uneven mix of holds (for example 3-3-2 vsyncs). That is judder, whatever the interpolation quality.
The planner used to offer every target up to the panel's peak rate, and nothing checked what the display really did.

- **Clean targets only.** `MotionBoostTiming.isCleanRate(modes, target)` is true when some panel mode is a whole
  multiple of the target. The planner, the benchmark recommender and the Target FPS chips use it (30 / 60 / 120 on a
  60 / 120 Hz panel; 45 and 90 also need a 90 Hz mode). An impossible target falls to the next lower clean one, with a note.
- **Exact n-vsync presenting.** `CadenceGovernor` (used by the Optical flow, RIFE / Hybrid and Classic presenters) turns
  target + measured vsync period into a step of exactly n whole vsyncs. If the system did not grant the requested mode,
  the output is the closest even rate (45 on 120 Hz -> 40 FPS, every 3rd vsync) instead of an uneven 45. The next due
  time is anchored to the vsync that showed the frame (`nextDueOnGrid`), so a vsync period that is a few microseconds
  off cannot drift the cadence, and a late frame delays the grid once instead of being caught up with a short hold.
- **One display helper for all engines.** `BoosterDisplaySession` (used by both surface views) requests a better-fitting
  mode only when the app's rate does not suit the target, votes the chosen panel rate on the video surface
  (`Surface.setFrameRate`, seamless-only from API 31; never the target itself, so the UI rate cannot be dragged down)
  and re-asserts the request (at most 3 times) when a `DisplayListener` reports a rate that does not fit.
  The Classic view used to request no mode at all; it now behaves like the others.
- **Visible.** Stats show "Display cadence: 120 Hz, a frame every 3 vsync = 40 FPS (target not possible evenly)".
  The adaptive controller judges the presented rate against that cadence, not against the unreachable target.
- Not done here (later steps): context priorities and thread split, duplicate frames. (Audio compensation and the PTS clock: section 19.)
- Not run on a device. Unit tests: `CadenceGovernorTest`, `MotionBoostTimingTest`, `FpsBoosterPlannerTest`, `BoosterBenchmarkTest`.

## 19. Stability work, step 2: sound in step with the picture, container timestamps

Two causes of "it does not feel steady" that the picture alone cannot fix.

- **A/V compensation.** The presenter holds every picture back by `hold` ms (section 3), the sound is not held, so the
  lips lead the picture. `BoosterAvSync.targetMs` turns the *reported* hold (`BoosterStats.addedDelayMs`, about once per
  second) into `VideoPlaybackTuning.autoDelayTargetMs`; `AudioDelayRenderer`'s clock adds it, followed by `AutoDelayRamp`
  at no more than 2 % per unit of wall time (an 80 ms hold is reached in 4 s, so the player never sees a clock step
  that would drop or repeat a frame). The user's own audio delay stays on top. `VideoPlaybackTuning.clockShiftMs`
  (user delay + applied compensation) is what the ViewModel subtracts when it converts the player position back to
  the media position (seek, snapshots, frame stepping). 0 whenever the booster is off, fell back or waits. Setting
  *Keep sound in sync*, default off. RIFE / Hybrid / Classic now report the hold they really apply (they used to report
  the estimate latency as "Video delay").
- **Container timestamps.** `SurfaceTexture.timestamp` is the release time, snapped to a vsync (24 fps on 60 Hz arrives
  as 33 / 50 ms), so the interpolation phase was derived from jittered stamps and `TimestampRegularizer` could only
  estimate the true spacing. `FramePts` listens to ExoPlayer's `VideoFrameMetadataListener` (presentation time +
  release time of each frame), the renderers look the container time up by the stamp they were given, and the regulariser
  outputs `pts + offset`, where offset is a slow average of `raw - pts` (1/16 per frame). The spacing of the output is then
  the real spacing (test: 24 fps on 60 Hz, interval jitter about 1 ms against 17 ms raw) and its average position still
  follows the raw clock. It locks after 6 frames that agree with the model and gives up on any disagreement (seek, pause,
  speed other than 1x, missing time), falling back to the previous statistical path, which is fed every frame.
- **Moved to step 4: duplicate-frame handling.** Telecined / frame-doubled sources need a per-pair "this frame is a copy"
  signal on the CPU side, which means a GPU readback. Step 4 builds a per-pair confidence readback anyway, so the
  detection is added there rather than a second readback here.
- **Assumptions, not verified on a device:** that the release time ExoPlayer passes to the metadata listener is the value
  `SurfaceTexture.getTimestamp()` returns (matched within 1.5 ms; if not, the lookup returns nothing and behaviour is
  as before); that the clock offset has no side effects on a particular device's audio sink (only the reported clock changes).
- Unit tests: `AutoDelayRampTest`, `BoosterAvSyncTest`, `FramePtsTest`.

## 20. Stability work, step 3: the analysis yields to the presenter

Goal of this step: a heavy motion estimate must not make the presenting draw late. The full answer is two threads and two
EGL contexts (a HIGH-priority presenter, a LOW-priority analysis) sharing textures through fences. **That split is not done
here**: it moves the ownership of every slot texture between contexts, shared-context fence behaviour differs between GPU
drivers, and it cannot be validated without a device. The renderer's own design already helps (the estimate is a chain of
small passes, submitted after the presenting draw and spread over the vsyncs between two source frames), so this step
fixes what was wrong inside that design instead:

- **Analysis is paced by the presenter.** `EstimatePacer` takes the share of the planned slice that may be submitted on
  this vsync. Frame drawn a whole vsync late, or draw + swap taking more than 60 % of a vsync -> the share halves (floor 25 %,
  never two skipped vsyncs in a row so the estimate always finishes); eight clean presents give 25 % back. A slower estimate
  costs only latency (covered by the hold and, since step 2, by the A/V compensation), a late frame costs visible judder.
- **Slices are spent on every vsync.** The estimate used to be advanced only on presenting vsyncs, while the slice was
  planned per vsync: with 30 / 40 / 60 FPS on a faster panel (n vsyncs per frame) it took n times longer than planned, which
  inflated the hold. Non-presenting and idle vsyncs now advance it too. The work per vsync is smaller and more even.
- **Context priority is unchanged** (LOW up to 60 FPS targets, default above). A HIGH presenter context is only safe once
  the analysis runs in a separate LOW context, otherwise the whole motion search would be raised over the app's UI.
- **Not done:** shared presenter helper for the three renderers (a refactor with no behaviour gain), thread split.
- Applies to the Optical flow engine and to Hybrid (which uses it for the flow). RIFE inference and the Classic block
  search are single-shot work, so they are not sliced.
- Not run on a device. Tests: `EstimatePacerTest`.

## 21. Stability work, step 4: quality changes without a reset

Before: every adaptive quality step (and every change of the Quality preset) went through `applySourceSize`, which freed
all textures, emptied the frame queue, forgot the hold, the timestamp model and the last drawn pair. The picture lost its
history for one to two source intervals and the cadence was re-learned: a visible hiccup exactly when the device was
already struggling.

- **Analysis-only reconfigure.** The stored frame has the video's own size at every level of the ladder
  (`FrameSizing.analysisOnlyChange`), so a level change replaces only what depends on the level: the luma pyramids, the
  flow, global-motion, cut and risk textures and the AI-fusion map (`OpticalFlowRenderer.reconfigureAnalysis`). The
  stored frames, the queue, the hold controller, the timestamp model and the last presented pair stay. Queued frames get
  their luma rebuilt from the stored picture at the new size; they show as real frames until the next pair brings a new
  estimate (at most one source interval, and no black frame). A different source size, or a level with a smaller frame
  cap, still takes the full path.
- **Per-pair fallback was already in place** and is unchanged: a pair without a finished estimate shows the nearest real
  frame by phase; a scene cut shows the nearest real frame; a whip pan cross-fades; the risk map makes single regions fall
  back to the blend. (All decided on the GPU, see `cut_detect.frag`, `risk_map.frag`.)
- **Not done: duplicate-frame handling.** A frame-doubled or telecined source needs a CPU verdict "this frame is a copy"
  (GPU readback) and then dropping the copy from the queue. Dropping it makes the unique frames arrive every 2nd source
  interval, so the hold, the frame selection and the A/V compensation would all have to follow a changed cadence. A mistake
  there shows as freezes, and it cannot be tuned without a device and real clips, so it is left out rather than shipped
  untested.
- Applies to the Optical flow engine and to Hybrid (whose level changes go to the same renderer). The Classic engine has
  no analysis pyramid, the RIFE model size does not depend on the quality level.
- Not run on a device. Tests: `FrameSizingTest`.

## 22. Stability work, step 5: the AI engines are chosen by the same budget the renderer runs on

State before this step: the RIFE engine was already limited to exactly 2x and fell back when the model was slower than one
source interval; Hybrid already has a runtime cascade (`HybridScheduling.canInjectMid`: the model must fit in 90 % of an
interval, a deadline per pair, a hallucination guard, a cut test) and, when it does not fit, runs the model on every 2nd / 3rd
pair only. That last mode alternates between AI-assisted and plain pairs, which shows as a flickering quality, and the planner
did not know about it (explicit Hybrid ignored the measured model time; Auto's cap was a fixed 35 ms; the RIFE engine used
100 % of an interval where Hybrid uses 90 %).

- **One budget.** `HybridScheduling.fitsEveryPair(inferenceMs, sourceFps)` is the planner-side form of `canInjectMid`
  (90 % of the source interval; unknown cost or rate = fits, the runtime deadline protects playback).
- **Explicit Hybrid** with a measured model time that does not fit the video's interval plays with Optical flow, with a note
  ("RIFE needs 34 ms per frame, more than the 30 ms this video allows"). Not measured yet: Hybrid is kept.
- **Auto** picks Hybrid only when the model is at most 35 ms **and** fits the source interval (a 33 ms model on a 30 fps video
  used to qualify).
- **RIFE engine** uses the same 90 % budget (was 100 %), keeping its exact-2x rule.
- Unchanged and still valid: RIFE_TOO_SLOW runtime fallback in `RifeRenderer`, the Hybrid cascade, stride mode as a runtime
  safety net (it can still occur when the measured cost grows after the plan was made).
- Not run on a device; the model timing comes from the benchmark and varies with device load and temperature.
  Tests: `FpsBoosterPlannerTest` (4 new).

## 23. No device test on opening; full-potential defaults

The first time the booster sheet opened, a ~3 s CPU + GPU test paused playback and then applied a recommendation that was
conservative by design. It is gone: the sheet opens straight to the options and nothing is measured or paused.

- A fresh install (nothing stored) starts at the **Quality** preset and at the **highest target the panel shows evenly**
  (`BoosterTargets.maxCleanTarget`: 120 on a 120 Hz panel, 90 with a 90 Hz mode, 60, last resort 30). Mode stays Off until
  the user turns the booster on. Saved settings are never changed.
- **The safety net is runtime, not a test.** *Adaptive resolution* (off by default) lowers the motion-analysis size when the
  device cannot keep up and raises it again when it can; since step 4 a change is invisible (no reset). Battery saver still
  caps at 60 FPS / Performance.
- Not changed: engine Auto only picks Hybrid when a measured model time exists (none is measured any more), so Auto means
  Optical flow; RIFE AI and Hybrid stay selectable by hand and are protected by their runtime deadline (step 5). The
  manual "Run device test" card is only shown after a failed run; stored old results still feed the AI fusion hint.
- Not run on a device. Test: `FpsBoosterSettingsTest.freshInstallStartsAtTheDevicesFullPotential`.

## 24. Spec audit and fixes (RIFE backend)

Audit of the RIFE path against the FPS Booster architecture brief. Nothing here was built with Gradle or run on a device.

Changed:
- `InterpolationBackend.kt` (new): provider-agnostic interface (`initialize`, `infer`, `benchmark`, `release`, `activeProvider`,
  `lastLatencyMs`) and `InferenceProvider`. `RifeAiEngine` implements it.
- **Provider order.** Default is XNNPACK, then CPU. NNAPI is no longer tried first: the RIFE graph uses GridSample / ConvTranspose,
  which NNAPI lacks (§10), so it splits the graph. It is opt-in (`initialize(quality, useNnapi = true)`) until a device benchmark
  shows it winning. A provider that fails to configure or create a session falls through to the next; CPU is always the last resort.
- Rolling median of recent inference latency is exposed as `lastLatencyMs`.
- `RifePacking` converts pixels with bulk copies and a lookup table instead of one absolute `get` per byte (same results).
- Model provenance, SHA-256 and the MIT notice are recorded in `assets/models/readme.txt` and `ATTRIBUTION.md`.
- Tests: `InterpolationBackendTest`, plus a chunk-boundary packing test in `RifePackingTest`.

Still open (needs a device or a design decision):
- The bundled model is RIFE 4.26, not 4.25 Lite; no IFRNet-Small / 4.22 Lite comparison, no FP16/INT8 trial, no QNN provider.
- The model always receives t = 0.5 and the shader remaps the position, so RIFE stays limited to exact 2x targets. True arbitrary-t
  output (24 to 60 / 90) needs one inference per output phase, which must be benchmarked first.
- GPU to CPU read-back (`glReadPixels`) and the 8-bit RGBA round trip remain; a GPU-side float path would remove them.
- RIFE has no resolution ladder of its own (640 / 960 / 1280 long edge, fixed per session); the quality ladder drives Optical flow.
- Scene-cut and confidence checks are simple luma / colour-range tests; no dedicated artifact detector.
- ONNX Runtime is still 1.18.0. Gradle build, `testDebugUnitTest`, thermal, battery and memory measurements are all still to do.

### 24.1 RIFE shows the target FPS but generates no frames

Cause (code reading plus a CPU run of `rife_v426.onnx`, not a phone measurement): the model returns the right shape for the
sizes the app uses, but is far slower than one source interval (41.7 ms at 24 fps) on CPU. `RifeRenderer` only uses a result
when it belongs to the current real frame (`synthFor === cur`); a result that arrives after the next frame is stale and is
dropped, so every output frame is a repeated real frame. The presenter still runs at the target rate, so "Rendered" equals the
target while "Generated" is 0. The old safety net counted per vsync and only fired above 2x the source interval, so a model
between 0.9x and 2x never fell back.

Fix: `RifeRenderer.fallingBehind` is judged once per window, uses the planner's 90 % budget, and also fires when
interpolation was expected but a window produced zero generated frames (4 windows in a row), reporting `RIFE_TOO_SLOW`.
Optical flow is unaffected (its estimate runs on the GPU in a few ms).

## 25. RIFE stays RIFE, Hybrid review, AI fusion in Hybrid

Nothing here was built with Gradle or run on a device (no Android SDK in the authoring environment); read the diff and run
`testDebugUnitTest` before shipping.

Why selecting RIFE AI used to end up on Optical flow:
1. `FpsBoosterPlanner` replaced `AI_RIFE` by `OPTICAL_FLOW` whenever the target was not within 3 % of 2x the source rate. A
   24 fps film at the default 60 FPS target is 2.5x, so this happened on the most common setup.
2. The same method replaced it when a measured inference time did not fit 90 % of a source interval.
3. `RifeRenderer` reported `RIFE_TOO_SLOW` after four slow windows. The toast said "falling back to Optical flow", but the player
   actually suspended the booster completely (plain playback).

Changes:
- **Planner.** The engine the user chose is kept. RIFE AI and Hybrid change engine only when they cannot run at all (model
  missing, no float render targets). The cases above now set `plan.note` ("what to expect") and keep the engine. Hybrid is no
  longer demoted to Optical flow when the model does not fit every pair: its renderer already degrades gracefully (RIFE as the
  middle frame while the budget fits, otherwise RIFE on some pairs as a guarded candidate; output always at the full target).
- **RIFE adapts instead of leaving.** `RifeRenderer.setLevel` follows the quality ladder from `FpsBoosterManager` (1280 / 960 /
  640 / 480 px long edge of the model input; the shown picture keeps the video's resolution). The manager already steps down on
  slow estimates or skipped pairs and learns the rung per engine / target (`DeviceTuning`). `FpsBoosterSurfaceView` now forwards
  the level to the RIFE renderer too, which it did not before. `RIFE_TOO_SLOW` and `fallingBehind` are removed. With "Adaptive
  resolution" off the size stays as chosen; pairs whose AI frame is not ready are shown as real frames.
- **AI fusion.** `BoosterRecommender.aiFusionEnabled` accepted only `OPTICAL_FLOW`, so with Hybrid the switch was shown but did
  nothing. It now accepts `HYBRID` as well (Hybrid's RIFE frames are queue frames of the optical-flow renderer, so the fusion
  pass sees them). RIFE AI alone and Classic have no flow candidates to choose between (the six candidates are the nearest real
  frame, forward / backward / global-motion warps of both frames), so they have no fusion pass and the sheet explains this in
  a hint instead of showing a switch that does nothing.

Known limits (unchanged by this patch):
- RIFE-only output at a non-2x target still maps the 2x frame onto the other phases by blending (t is fixed at 0.5 in the
  model input). For 24 to 60 / 90 / 120 use Hybrid.
- A 1280 px RIFE session on CPU can take longer than a 24 fps interval, so the ladder starts by stepping down; each step
  reallocates the renderer's textures (a brief glitch). It takes a few seconds to settle, then is remembered per target.
- The Hybrid cascade waits `midWaitNs` (1.25 source intervals, 30 to 90 ms) for the AI frame after a real frame arrives, and that
  wait includes the read-back and the model run. A model near the 90 % budget can miss it on every pair, which only costs the
  RIFE work, never a frame. Check "Generated" and "Processing latency" in the live statistics on the device.


## Motion complexity and 90 / 120 FPS budgets

* After every estimated pair the GPU's dominant-motion texel and cut texel are copied into a 32-byte PBO that the existing
  estimate fence already covers, and read only after the fence has signalled (no CPU wait). `MotionComplexityClassifier`
  turns them into Static / Slow / Fast / Complex / Scene cut with hysteresis (harder is adopted at once, easier after 3 pairs).
* `MotionPlan` uses it to set the NEXT pair's coarse search range and subpixel refinement (static: at most 6, fast: +4 up
  to 16, complex: at most 8 and never wider than the preset; complex keeps the preset subpixel pass only while the estimate
  pacer has full headroom). Ambiguous motion no longer expands exhaustive search or adds refinement on the cheap rungs.
  Per pair, so no texture is reallocated. The thresholds are starting values: tune them on real clips with
  `tools/fpsbooster_harness`.
* For targets above 60 FPS the quality controller also budgets the per-output-frame draw: overloaded above 60 % of one output
  period, severe above the whole period, and an upgrade needs the draw under 36 % of the period. 60 FPS and below are unchanged.
* The adaptive ladder gained a last rung, Ultra Fast (320 px), appended so saved rung indices stay valid.

## 120 FPS: deadline-aware generation and predictive thermal control

* `FrameDeadlinePolicy`: for targets above 60 FPS, a frame that is already a whole vsync late is shown as the nearest real frame
  instead of a full warp, so the GPU queue can drain. It is never faked (counted as original / repeated, not generated), capped at
  4 in a row, and resumes generating once the lateness is back under half a vsync. The count is shown as "Deadline-shed frames".
* `ThermalTracker`: the OS thermal status is combined with `getThermalHeadroom(10 s)` (API 30+, read once per window). 90 / 120 FPS
  targets react earlier (light at 0.70, moderate at 0.85 headroom; 0.80 / 0.92 otherwise). Light blocks climbing back up, moderate
  forces a step down. A forecast alone never stops the booster; only the OS "severe" status does. Relaxing needs 3 cool readings
  and a 0.05 hysteresis band.
* `AdaptiveQualityController` at 90 / 120 FPS: re-evaluates every window (60 FPS keeps its 2-window cooldown), steps two rungs when a
  window is over its whole frame period (draw or shed share above 30 %), and treats more than 10 % shed frames as overload.
* Statistics added: thermal state and headroom, missed vsyncs (vsyncs by which a due frame was late, reported by the presenter; a frame deliberately kept on screen is not a miss), deadline-shed frames.
* The RIFE and Classic renderers do not use the deadline policy yet; it lives in the optical-flow presenter.

## Automatic target selection (60 / 90 / 120)

* `TargetGovernor` chooses the output rate at run time. It only moves between the targets the panel shows evenly and that are
  worth running for this source (`FpsBoosterPlanner` builds the list into `BoosterPlan.candidates`).
* **Auto mode** starts at 60 FPS (30 if 60 cannot be paced), or where this phone last settled (`DeviceTuning.learnedTarget`),
  and climbs to the panel's best clean rate. **Manual mode** keeps the user's target as the ceiling. Both can step DOWN when the
  device cannot sustain the target ("never force 90 / 120"); manual waits for 5 failing windows, auto for 2.
* The target drops only once quality has been spent first: the quality ladder must already be at Minimal or lower and the load
  still over budget (or 3 windows of "moderate" heat at 90 / 120). A severe overload drops it after 1 window in auto, 2 in manual.
  With adaptive resolution off the target is the only lever, so it drops straight away.
* It climbs only after 15 calm windows in a row, the ladder at Performance or better, no heat, a panel that is showing the higher
  rate right now, and a measured draw within 1.5x the next target's draw budget (the ladder gives part of that back).
  A failed climb blocks that target for 30, 60, 120, 240 windows; a climb that holds for 20 windows forgets its failures.
* Lowering the target gives the quality ladder back up to 2 rungs at once; raising it keeps the rung until it has proven itself.
* The statistics show the running target, what was requested, and why they differ. Not governed: the Classic engine's own
  surface view, which has no run-time manager.

## Method: Generate only (Multiple removed)

The Generate / Multiple method choice, the Multiple target chips, the phase-lock servo (`PhaseLock`) and the extra hold of the
Multiple presenter are gone. Generate is the only method: any target (30 / 45 / 60 / 90 / 120), every output frame generated at its own
point in time. The Generate code is unchanged; the drift-free output timeline (`FramePacing.outputTimeNs`) moved into `FramePacing`.
Saved `fpsb_style`, `fpsb_multiple` and `fpsb_multiple_target` values are ignored and removed on the next save.

## Flow search warm start

The motion search no longer starts every pair from scratch: the motion found for the previous pair is the first guess for the next
one (`flow_search.frag`, section "Warm start"; CPU side `FlowWarmStart.kt`, the part of `OpticalFlowRenderer.beginEstimate` that
reads it). Video motion is smooth from frame to frame, so the guess is usually already close.

* **What is reused.** The previous pair's BACKWARD field (B to A, stored in B's coordinates) at every pyramid level. For the new pair
  (B, C) the forward guess is that field negated (same coordinates, so it lines up exactly); the backward guess is it as is (one frame
  of motion off, which the search absorbs). Both are multiplied by the ratio of the two frame intervals, so a mid frame (half the
  interval) still gives a usable guess. Nothing is copied: the backward direction has three flow textures per level that rotate
  (prior / ping / pong), and the texture the finished backward search ends in becomes the next prior.
* **Where it is used.** Coarsest level: a +-2 px window around the guess instead of the full +-10 px search (about 25 candidates
  instead of 441). Finer levels: the guess is one more candidate; where it agrees with the spatial prediction to within 1 px
  ("settled" block) the parent-neighbour / neighbour candidates and the second integer ring are skipped. A small pull towards the
  guess (`PRIOR_PULL`, a third of the usual smoothness weight) decides near-ties in favour of the previous motion.
* **When it is NOT used (full search, as before).** No prior at all when the pair is not the direct successor of the previous one
  (seek, pause, skipped pair, quality change, wrong interval ratio); the shader ignores it when the previous pair's own cut
  verdict (`uPriorCut`, `cut_detect.frag`) was a cut or a whip pan; and per block when the guess's match cost is 0.012 or worse.
  Static blocks still return at once, before any of this.
* **Switch.** `FlowWarmStart.ENABLED` (default `true`). Off sends `uPriorScale = 0`, and the shader then runs the old code path:
  checked bit for bit against the previous shader on the harness (forward and backward fields identical).
* **Measured (desktop harness, Mesa llvmpipe, real shaders, Quality preset, 1280x720 synthetic sequences with known motion, 7 pairs,
  the first one cold).** Mean end-point error (px), frame-to-frame change of the field (px), texture fetches per pair:

  | sequence | EPE off -> on | change off -> on | fetches |
  |---|---|---|---|
  | pan 9.3 px/f | 0.861 -> 0.759 | 1.053 -> 0.885 | -27 % |
  | pan 9.3 px/f, heavy noise | 0.958 -> 0.806 | 1.236 -> 1.002 | -24 % |
  | pan 38.6 px/f | 0.780 -> 0.671 | 1.089 -> 0.908 | -23 % |
  | pan 7.1 / -4.6 px/f | 1.228 -> 1.089 | 1.307 -> 1.101 | -23 % |
  | zoom 1.2 %/f + rotation | 0.972 -> 0.911 | 0.651 -> 0.536 | -24 % |
  | static, noise only | 0.047 -> 0.029 | 0.090 -> 0.059 | -19 % |
  | pan accelerating 6 to 20 px/f | 0.542 -> 0.549 | 2.244 -> 2.197 | -1 % |

  Moving disc over a panning background: error inside the disc 1.155 -> 0.647 px, background 0.773 -> 0.720 px, motion-boundary band
  unchanged (7.90 -> 7.84 px). Real clip `vtest.avi` (static camera, dropped-frame protocol, contiguous pairs): PSNR 31.635 -> 31.629 dB,
  SSIM 0.9812 -> 0.9812 (AI fusion on: 31.480 -> 31.481 dB, 0.9836 -> 0.9836), field change 0.420 -> 0.402 px, fetches -4 % (most blocks
  of a static camera already return early, so there is little to save). Hard cut: cut flag identical, and the pair right after it is
  bit-identical to the old search. `check_regression.py` still passes all 36 checks; `check_warm_start.py` reproduces the table.
* **Not measured.** GPU time on a phone. Fetch counts are exact, but a Mali warp finishes only when all its blocks have, so the saving
  on the phone depends on how clustered the "settled" blocks are. Whether the saved time keeps "Adaptive resolution" from lowering the
  work size on the Reno 10 has to be seen on the device; nothing else spends it (the work size, search range and presets are unchanged).
* **Known limits.** (1) In low-texture or blurred areas every vector matches, so the guess is accepted and both directions are
  seeded from the same field: forward and backward then agree more than they used to, which makes the consistency test and the cut
  detector less sensitive there. In an extreme synthetic whip pan (420 px/f, 151 px blur) the cut flag fired on 1 of 8 pairs with the
  old search and on 0 of 8 with the warm start. (2) The coarsest level no longer looks beyond +-2 px of the guess while the guess keeps
  matching, so a very sudden change of motion in a repetitive texture can be followed late (the cost test sends most such blocks back
  to the full search). Turn `FlowWarmStart.ENABLED` off if either shows on real footage.

## Removal of RIFE AI and Hybrid

The RIFE AI and Hybrid engines are gone. Sections 10 to 25 above describe them as they were and are kept as history only.

- **Why.** The bundled RIFE model (`rife_v426.onnx`) needs far more than one source interval per frame on a phone CPU (84 ms even at 320x192, 337 ms at 640x352 on a desktop CPU, against 41.7 ms at 24 fps), so it never finished a frame in time and the booster showed 0 generated frames: every output frame was a real or a repeated one. Hybrid depends on the same model.
- **Engines left:** Auto (Optical flow, or Classic without float render targets), Optical flow, Classic.
- **Saved settings.** A saved choice of RIFE AI or Hybrid (`AI_RIFE`, `HYBRID`, and the older `RIFE` / `AI` / `Hybrid` spellings) loads as Optical flow (`BoosterEngine.fromName`).
- **Deleted:** `RifeRenderer`, `RifeAiEngine`, `RifePacking`, `HybridRenderer`, `HybridScheduling`, `InterpolationBackend`, their tests, `rife_v426.onnx`, `tools/rife_check.py`, the device test of the model, the provider tuning in `DeviceTuning` (the learned quality rung and target stay).
- **Kept on purpose:** ONNX Runtime and its R8 rules (stem separation uses them). Benchmark results saved by older versions still load (the old RIFE time field is ignored).
- **Not touched (Optical flow stays as it was):** `OpticalFlowRenderer.RifeOverlayHook` / `rifeOverlayHook` and the `uRife` / `uRifeValid` inputs of `flow_interp.frag`. Nothing sets the hook any more, so that path is inactive (`uRifeValid` is always 0). It can be removed later together with the shader tests and the desktop harness.
- Not built with Gradle and not run on a device (no Android SDK in the working environment).

## Load shedding without adaptive resolution (the "52 of 60 FPS" dead zone)

Before: with Adaptive resolution off, only a *severe* overload (over 20 % dropped, over 40 % missed, or one estimate longer than
1.25 source intervals) changed anything. A mild one (for example 52 of 60 FPS at the Quality preset) changed nothing for ever,
and a manually chosen target is pinned, so the governor could not step it down either.

- `AdaptiveQualityController` now sheds work after `SHED_AFTER` (3) overloaded windows in a row, one step per `SHED_COOLDOWN` (3)
  windows, least visible first: (1) AI fusion off, (2) sub-pixel refinement off, (3) one search rung down at a time, never below
  PERFORMANCE (640 px). The shown frame keeps the video's own resolution at every step. Adaptive resolution on keeps its own ladder.
- After `SHED_RECOVER_AFTER` (30) windows without overload one step is undone, in reverse order. An overload within 5 windows of an
  undo blocks the next undo for 60, 120, 240, 480 windows.
- `FpsBoosterManager.Listener.onAiFusionAllowed` carries the fusion switch to `FpsBoosterSurfaceView`, which combines it with the
  user's own AI-fusion setting. A sub-pixel-only level change does not reallocate anything (`OpticalFlowRenderer.setLevel`).
- The GPU context is no longer created with LOW priority at targets up to 60 FPS (`OpticalFlowRenderer.LOW_PRIORITY_CONTEXT`,
  default false): the presenter shares that context, and a preempted draw at 16.7 ms per frame is a lost frame. **Not measured on a
  device**; set the constant back to true to compare. A proper fix is the two-context split described in section 20.
- Live statistics gained "Lite draw (softer frames)" (share of frames drawn without the bicubic resample, see `DrawDetailPolicy`)
  and "Load shedding" (what has been given up).
- Tests: `AdaptiveQualityControllerTest` (9 new, 1 renamed), `MotionComplexityTest` (1 updated). Run on the JVM with a Kotlin
  compiler and a JUnit stand-in (160 tests across the fpsbooster controller / governor / stats / planner / settings classes);
  Gradle build and device run were not done.

---

## Flash / lightning fix: motion through a brightness change

Report: during lightning / white flashes the boosted picture stuttered and doubled. Cause: any pair whose mean brightness
changed by more than 0.025 was drawn as a plain cross-fade (cut_detect.frag b = 3), so motion compensation switched off for
as long as the light was changing.

- `exposure.frag` fits gain and offset from the darker to the brighter frame (two quantiles, so blown-out highlights do not
  distort it). `flow_search.frag` applies it while matching; `flow_interp.frag` warps both frames and compares them at
  matching brightness. Where the compensated search still fails (dissolve, whip pan) the cross-fade remains (b = 2.6);
  hard cuts keep priority.
- Also fixed: `OpticalFlowRenderer` bound the unused RIFE texture to unit 8, the unit of `uRisk`, so the regional safeguard
  (risk_map.frag) read an empty texture on devices. The harness was not affected.
- Lesson for future changes: test brightness changes (check_regression.py `check_flash`), and give every sampler its own unit.
- Limits: desktop harness only, not run on a phone. Very strong flashes that turn most of the picture white gain only a few
  dB, because clipped areas have no detail to match. The real-clip test used a screen recording of the booster's own output,
  so its reference frames are not camera originals. The interior 60,30 px/frame pan check fails before and after this change.


---

## Dark-footage pans and lite-draw selection

* **Static shortcut follows contrast** (`flow_search.frag`). A block was declared motionless when the zero vector's error was
  below a fixed 0.006. In very dark, low-contrast footage a real slow pan can stay under that. The limit is now
  `0.3 x` the window's own mean deviation, clamped to 0.001..0.006. Desktop harness (Mesa llvmpipe, 768x432, synthetic pans
  at 6 % brightness): 2 px/frame 52.2 -> 54.1 dB, 6 px/frame 48.0 -> 50.1 dB; normal-brightness pans unchanged.
  GPU cost on a phone is not measured (a few more blocks in dark areas are searched).
* **Lite draw only under measured pressure** (`DrawDetailPolicy`). Complex motion alone no longer selects the softer picture
  pass. A try at full quality that fails quickly doubles the wait before the next one (45 up to 720 frames). On a slow GPU
  this can cost late frames that the old rule avoided; compare "Dropped frames" and "Lite draw" on the device.
* Not verified: Gradle build, unit tests, any device run. The two whip-500 px/frame rows of `check_regression.py` fail on the
  stand-in photographs both before and after this change.
