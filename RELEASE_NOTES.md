### What's new in 3.4.3.10-beta

Includes all changes since 3.4.3.9-beta.

#### AI EQ
- **Smarter measurement**: the AI EQ now measures each song in 31 third-octave bands, from the body of the song instead of its intro, so bass and treble are judged where they really are.
- **Better corrections**: it compares the song with a well-balanced recording of the same kind of music and fixes only real imbalances. It never boosts the top end above a file's own cut-off, and it fits the ten bands so the combined sound matches what was intended.
- **Why this EQ**: the AI EQ card now lists what was found in the song, for example "Too much energy around 6.3 kHz".
- **Your taste**: new Bass, Vocal presence and Air nudges (up to 3 dB each, with reset) are kept on top of every song's EQ.
- Songs are re-analysed once to get the new curves.

#### FPS Booster
- **Multiple method removed**: the Generate / Multiple choice and the Multiple target chips are gone. Generate (any target FPS) is the only method and works as before.
- **New defaults**: AI fusion is on, Adaptive resolution is off and Keep sound in sync is off. Settings you have already saved are kept as they are.

#### Fixes
- **FPS Booster: RIFE AI and Hybrid removed**: on phones they could not make a frame in time, so they only repeated real frames (0 generated frames). The engines are now Auto, Optical flow and Classic. If you had RIFE AI or Hybrid selected, the booster now uses Optical flow. The app is also about 22 MB smaller.
