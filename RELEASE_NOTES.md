### What's new in 3.4.3.9-beta

Includes all changes since 3.4.3.8-beta.

#### Lyrics Subtitle
- **Spectral Ink now fills like real ink**: the front of the fill is a soft, gently wobbling edge instead of a straight cut, and the part that has just soaked in is a little deeper and dries to the soft ink colour a moment later. Nothing is coloured ahead of the edge.
- **Spectral Ink and Waveform Ribbon fill left to right**: the letters no longer fill like rising liquid; each letter fills sideways as it is sung, one after the other along the line.
- **Softer ink colour, matching the album art**: Spectral Ink uses a lighter, less saturated version of the album art's own colour, so a blue or purple is no longer dark and harsh on the screen. The music only shimmers its brightness a little.
- **No colour or glow before the fill**: unsung letters stay plain and dim in both designs. The glow now appears only after a letter is completely filled. In Waveform Ribbon the wave line is plain too and takes its colour only as the fill reaches it.
- **3D Soundstage matches the album art**: the ball, floor, ripples, echoes and the lyric itself take the colour of the album art (amber when a song has no cover).

#### Update card
- **A rebuilt release of the same version is now offered**: when a release is replaced with a new build of the same version, phones that run the older build see the update card ("A new build of this version is ready") with the small patch when there is one for their build, and the full APK as the second choice. The app compares its installed APK with the published one, so the version number does not have to change. Needs this version installed once to start working.

#### FPS Booster
- **Multiple is now a switch**: the Generate / Multiple choice is gone. Generate is always the method. With the new "Multiple" switch on, Multiple takes over only while your phone cannot render the target FPS: it lowers the output to a rate the phone can reach that is an even multiple of the video (24 FPS to 60 FPS is 2.5x), and Generate and your target come back once the phone has headroom again. If you had Multiple selected before, the switch is turned on for you.

#### Fixes
- **FPS Booster: RIFE AI and Hybrid removed**: on phones they could not make a frame in time, so they only repeated real frames (0 generated frames). The engines are now Auto, Optical flow and Classic. If you had RIFE AI or Hybrid selected, the booster now uses Optical flow. The app is also about 22 MB smaller.
- **FPS Booster: sharper picture**: an output frame that falls right on a real video frame now shows that real frame untouched, and AI fusion keeps more fine detail instead of averaging it away.
- **FPS Booster: steadier motion, less GPU work on pans**: the motion search now starts from the motion it found for the previous pair of frames instead of from scratch, and only searches widely again after a scene cut, a fast pan, or where the old motion no longer fits. Vectors flicker less from one frame to the next and panning shots cost the GPU less, which should leave more room before Adaptive resolution lowers the picture size.
- **FPS Booster: steadier 60 FPS**: a new motion estimate is no longer started on the same vsync, ahead of the frame that is being shown. The GPU used to run that work first, so the output frame was sometimes finished a vsync late; the counter still read 60, but the motion was uneven. The next estimate now starts right after the frame has been handed to the display.
