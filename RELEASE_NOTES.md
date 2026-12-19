### What's new in 3.4.3.8-beta

Includes all changes since 3.4.3.7-beta.

#### Fixes
- **Letters fill strictly left to right** (Spectral Ink, Waveform Ribbon, Shockwave and Sustain Stretch): a letter now stays plain until every letter before it is completely filled, so only one letter is part-filled at a time and nothing after it shows any colour or glow. A repeated word, for example "பரவசமாக-பரவசமாக", no longer starts to colour while the first copy is still being sung, even when the lyric timings overlap.
- **Repeated letters pre-filled in the playing lyric line** (Spectral Ink, Waveform Ribbon and the other letter-by-letter designs): when a line repeated the same word, the second copy lit up before it was sung. Timed words are now matched to the right place in the line, and any letter no timed word covers fills together with its neighbouring word instead of lighting early. The same fix applies to the normal whole-line fill.
