# Attribution

Add a line like this to your app's "Open Source Licenses" / credits screen:

- BiniLyrics API: https://github.com/binimum/am-lyrics
- YouTube Captions API: YouTube InnerTube API
- Artist photos & album covers (album/artist detail screens): Deezer public API (https://developers.deezer.com) and Apple iTunes Search API (https://developer.apple.com/library/archive/documentation/AudioVideo/Conceptual/iTuneSearchAPI/)
- Artist biographies & album descriptions: Wikipedia (https://www.wikipedia.org), text available under CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/). The detail screens show a "Source: Wikipedia" link to the original article.
- Fonts used by Settings > Appearance > Fonts (a few are in app/src/main/res/font; the rest are downloaded on demand from the fonts/ folder of the Beatraxus-themes branch): Lexend (home header), Roboto, Roboto Mono, Open Sans, Lato, Montserrat, Poppins, Inter, Nunito, Raleway, Rubik, Work Sans, Fira Sans, Fira Code, Quicksand, PT Sans, PT Serif, Kanit, Noto Sans, Noto Serif, Titillium Web, Outfit, Plus Jakarta Sans, Syne, Bebas Neue, Oswald, Righteous, Bungee, Audiowide, Orbitron, Space Grotesk, Space Mono, Abril Fatface, Cinzel, Playfair Display, Merriweather, Lora, Cormorant Garamond, Lobster, Pacifico, Dancing Script, Caveat, Great Vibes, Comfortaa, Amatic SC, Shadows Into Light, JetBrains Mono, Source Code Pro, Inconsolata, Press Start 2P and Silkscreen are licensed under the SIL Open Font License 1.1 (https://openfontlicense.org); Permanent Marker and Satisfy are licensed under the Apache License 2.0; Ubuntu is licensed under the Ubuntu Font Licence 1.0 (https://ubuntu.com/legal/font-licence). Font files were taken from the @expo-google-fonts npm packages, which redistribute the Google Fonts library (https://fonts.google.com).
- Jamendo Music add-on (Add-ons > Jamendo Music): music and metadata from the official Jamendo API (https://developer.jamendo.com/v3.0). Each track is credited to its artist, shows "Provided by Jamendo Music", and links to its Jamendo page and Creative Commons licence from the info (ⓘ) button. Tracks are streamed only; Beatraxus does not download or cache Jamendo music for offline use. Jamendo is a trademark of its owner; this app is not affiliated with or endorsed by Jamendo.
- Internet Archive add-on: items are streamed from https://archive.org and each shows a link to its Archive page; licences are set per item by the uploader.
- YTXTube (launched by the YTXTube add-on, not bundled; GPL-3.0): https://github.com/Koustubh12345/YTXTube

## Icon sets (app/src/main/assets/iconpacks)

Material Symbols (Apache 2.0), Framework7 Icons, Ionicons, Phosphor Icons, Tabler Icons, Fluent UI System Icons,
Iconoir and Bootstrap Icons (MIT), Lucide (ISC) and MingCute (Apache 2.0). Full license texts: app/src/main/assets/iconpacks/LICENSES.txt.

Radio globe: coastlines, land dots and country positions derived from Natural Earth (public domain).

## AMD FidelityFX Super Resolution 1.0 (video upscaler, app/src/main/java/com/beatraxus/app/upscale/UpscaleShaders.kt)

Copyright (c) 2021 Advanced Micro Devices, Inc. All rights reserved.

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit
persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## Anime4K v4 (AI upscale mode, app/src/main/assets/anime4k)

https://github.com/bloc97/Anime4K

MIT License

Copyright (c) 2019 bloc97

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## FSRCNNX (live-action AI upscale mode, app/src/main/assets/fsrcnnx)

https://github.com/igv/FSRCNN-TensorFlow (release 1.1, FSRCNNX_x2_8-0-4-1.glsl, unmodified)

Copyright (C) 2017-2021 igv. GNU Lesser General Public License, version 3 or later. The licence text shipped beside
the shader is `app/src/main/assets/fsrcnnx/LICENSE.txt` (GPL 3, which the LGPL 3 builds on:
https://www.gnu.org/licenses/lgpl-3.0.html).

## Offline auto subtitles

- [whisper.cpp](https://github.com/ggml-org/whisper.cpp) and OpenAI Whisper models (MIT licence).
- On-device translation by Google Translate, through ML Kit.

## Silero VAD

`app/src/main/assets/whisper/ggml-silero-v6.2.0.bin` is the Silero voice activity detection model (MIT License, https://github.com/snakers4/silero-vad) in ggml format, taken from the whisper.cpp repository (MIT License).
