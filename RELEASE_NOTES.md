### What's new in 3.4.4.2-beta

#### Video playback and decoder improvements
- Added automatic fallback from a starving or failing software (SW) video decoder to hardware-first (HW+) decoding for the current video.
- Added software-decoder dropped-frame monitoring even when FPS Booster is turned off.
- The saved decoder preference is preserved; the next video retries the user's selected mode.
- Improved decoder retry handling and reset starvation monitoring when the decoder or video changes.
- Prefer Android's software MediaCodec over the slower FFmpeg software renderer when an Android SW codec is available.

#### Video display and picture controls
- Improved Fill to Screen behaviour to preserve the source aspect ratio and crop excess edges instead of stretching the picture.
- Improved GPU sharpness processing with higher fragment precision where supported and an expanded neighbourhood unsharp mask for HD and 4K content.
- Ensure enabling sharpness activates the video effects presentation path when the standard Media3 effects pipeline is in use.

#### Audio stability
- Fixed video-player audio-effect session lifecycle handling.
- Safely recreate and release the Equalizer and Loudness Enhancer when the audio session changes.
- Prevent applying EQ gains to an uninitialized or previously released AudioEffect instance.


#### Additional video improvements
- Made GPU sharpening resolution-aware: the sharpening radius and detail response scale with source resolution so the effect remains more visible on HD and 4K video.
- Added a one-tap **Cam Print Cleanup** preset for soft, washed-out theatre and camcorder recordings, combining clean upscaling, light sharpening, deinterlacing, and colour/contrast correction.
- Added a per-video recovery path for HW+ playback when a hardware decoder initializes but produces no picture: the failing hardware decoder is blocked for that video and software decoding is attempted, while the saved decoder preference remains unchanged.

#### FPS Booster
- Improved software-decoder starvation handling so the booster can step aside when decoding cannot keep up.
- Kept the existing optical-flow and interpolation paths intact.
