### What's new in 3.4.3.7-beta

Includes all changes since 3.4.3.6-beta.

#### Lyrics Subtitle
- **Spectral Ink uses the album art**: the ink is now the exact opposite colour of the album art (the same colour turned 180 degrees round the colour wheel) instead of a rainbow, so the lyrics always contrast with the cover behind them. The liquid, its glow and the bright surface line all use that one colour, and the letters still fill with the live spectrum.
- **White ink**: a song with no album art gets plain white ink, drawn as bright white rather than grey.
- **New setting "Ink from album art"**: under the Spectral Ink design, on by default. Turn it off and the ink is white for every song.
- **Whole-line and flat fills follow the same colour**: right-to-left scripts, past lines and the flat fill used when "React to the music" is off now use the album-art colour (or white) too.

#### Lyrics Subtitle settings screen
- Redesigned: the designs are cards in a grid, the selected design has a description panel, and its options sit together in one card.
- **Better live preview**: now a small Now Playing card with a pulsing LIVE badge, a sample song and cover, and the lyric line drawn by the real renderer.
- **Try a cover**: for Spectral Ink, tap sample covers (including "no cover") to see the ink colour change, with a line saying why it is that colour (opposite of the cover, white with no cover, or white because the setting is off).

#### Fixes
- **Repeated letters pre-filled in the playing lyric line** (Spectral Ink, Waveform Ribbon and the other letter-by-letter designs): when a line repeated the same word, for example "பரவசமாக-பரவசமாக", the second copy lit up before it was sung. Timed words are now matched to the right place in the line, and any letter no timed word covers fills together with its neighbouring word instead of lighting early. The same fix applies to the normal whole-line fill.
