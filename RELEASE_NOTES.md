### What's new in 3.4.3.10-beta

Includes all changes since 3.4.3.9-beta.

#### FPS Booster
- **New defaults**: AI fusion is on, Adaptive resolution is off and Keep sound in sync is off. Settings you have already saved are kept as they are.
- **Adaptive resolution off now really keeps your Quality**: it used to cut the motion-analysis size anyway when a frame took far too long. With Adaptive resolution on, the analysis size is still lowered a little when the phone struggles (Performance is already the lightest preset), and the picture keeps the video's own resolution.
- **Multiple is now a switch**: the Generate / Multiple choice is gone. Generate is always the method. With the new "Multiple" switch on, Multiple takes over only while your phone cannot render the target FPS: it lowers the output to a rate the phone can reach that is an even multiple of the video (24 FPS to 60 FPS is 2.5x), and Generate and your target come back once the phone has headroom again. If you had Multiple selected before, the switch is turned on for you.

#### Fixes
- **FPS Booster: RIFE AI and Hybrid removed**: on phones they could not make a frame in time, so they only repeated real frames (0 generated frames). The engines are now Auto, Optical flow and Classic. If you had RIFE AI or Hybrid selected, the booster now uses Optical flow. The app is also about 22 MB smaller.
