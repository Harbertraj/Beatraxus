### What's new in 3.4.4.3-beta

#### FPS Booster
- Fixed torn, washed-out patches when a repeating background (such as a striped wall or fence) moves fast behind a still subject.
- Where motion tracking fails, that area now shows the real video frame. It stays sharp, but is not smoothed there.

#### Video playback
- Fixed the fallback from software (SW) to HW+ decoding showing its message but not switching, for example on 4K video. It now stays on HW+ for that video; your saved decoder choice is unchanged.
- The same fix applies to the HW to HW+ fallback.
- The player now restarts correctly when the software decoder fails with an error.
- If audio mode is connected during the SW to HW+ switch, it is disconnected for that video.

#### Sharpness, colour grading and upscaling
- Sharpness, gamma and upscaling now take effect when turned on during playback. The player reloads briefly at the same position.
- The picture is now scaled once, to your screen's size, then sharpened with contrast-adaptive sharpening.
- Changes are visible while the video is paused.
- A message now explains when these can't apply: HDR video, FPS Booster on, or FFmpeg software decoding.

#### 3D Soundstage lyrics
- Replaced the floor grid under the ball with a rolling dot wave that reacts to bass and kicks.
