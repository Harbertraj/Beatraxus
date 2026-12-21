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

#### FPS Booster
- Improved software-decoder starvation handling so the booster can step aside when decoding cannot keep up.
- Kept the existing optical-flow and interpolation paths intact.
