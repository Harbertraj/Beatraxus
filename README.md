<h1 align="center">Beatraxus</h1>

<p align="center"><b>A high-fidelity music and video player for Android with its own native audio engine.</b></p>

<p align="center"><a href="https://github.com/Harbertraj/Beatraxus/releases"><b>Download</b></a> · <a href="#screenshots">Screenshots</a> · <a href="#features">Features</a> · <a href="#add-ons">Add-ons</a></p>

Beatraxus plays your local files, cloud drives, network shares and online sources through its own audio pipeline, so EQ, resampling, spatial effects and dithering are applied before the sound reaches your DAC or headphones.

---

## Screenshots

### Player

<table>
  <tr><th>Library</th><th>Now Playing</th><th>Queue</th></tr>
  <tr><td><img src="screenshots/main.png" alt="Library" width="240"></td><td><img src="screenshots/now_playing.png" alt="Now Playing" width="240"></td><td><img src="screenshots/queue.png" alt="Queue" width="240"></td></tr>
</table>

### DSP Studio

<table>
  <tr><th>Equalizer</th><th>Reverb</th><th>Mastering</th></tr>
  <tr><td><img src="screenshots/eq.png" alt="Equalizer" width="240"></td><td><img src="screenshots/reverb.png" alt="Reverb" width="240"></td><td><img src="screenshots/mastering.png" alt="Mastering" width="240"></td></tr>
</table>

### Settings

<table>
  <tr><th>Settings</th><th>DSP Enhancements</th></tr>
  <tr><td><img src="screenshots/settings.png" alt="Settings" width="240"></td><td><img src="screenshots/dsp.png" alt="DSP Enhancements" width="240"></td></tr>
</table>

---

## Features

### 🎧 Sound quality
- **Own playback engine** with gapless playback and crossfade.
- **Hi-Res output** up to 32-bit float and 192 kHz.
- **Bit-perfect and USB DAC modes** that keep the signal untouched.
- **Direct Volume Control** for DAC, Bluetooth or system volume.
- **Wide format support**, including FLAC, ALAC, WAV, DSD, AC3, E-AC3 and DTS.
- **SoXR resampling**, dithering, ReplayGain and a look-ahead limiter.

### 🎛️ DSP Studio
- **Parametric equalizer** with presets, preamp and headroom control.
- **AutoEQ headphone profiles** with search.
- **Tone and stereo tools:** bass, treble, air, balance, stereo width and crossfeed.
- **Reverb** with room presets and full controls.
- **3D sound stage** and a **5.1 / 7.1 surround upmixer**.
- **Signal path view** showing every stage your audio passes through.

### ✨ Smart tools
- **AI EQ** that suggests a curve for each song, on your device.
- **Describe the sound you want** and let the EQ assistant set it up.
- **Lossless audio check** to find fake lossless and fake Hi-Res files.
- **Spectrogram and inspector** for a detailed look at any song.
- **Smart playlists** and automatic library grouping.

### 📚 Library
- Songs, albums, artists, folders, years, genres, playlists, favorites and recently played.
- **Tag editor**, **ringtone cutter** and **sleep timer**.
- **Backup and restore** of your app data.

### ☁️ Cloud, network and online
- **Cloud drives:** Google Drive, Dropbox, OneDrive, Box and Nextcloud.
- **Network shares:** SMB, FTP and SFTP.
- **Telegram channels** as a music and video source.
- **Internet radio** and **Live TV** (M3U playlists).
- **Cast** to Google Cast and DLNA devices.

### 🎤 Lyrics
- Embedded lyrics, local `.lrc` files and online search.
- Karaoke-style word and line highlighting.

### 🎬 Video player
- Local, cloud and network videos, including HLS and DASH links.
- The same **DSP sound processing** for video audio.
- **Subtitles:** online search, auto-generation, delay and position controls.
- **FPS Booster** that interpolates frames for smoother motion, up to 120 FPS on supported devices.
- Color grading, audio delay adjustment and seek previews.

### 👥 Play Together
Listen in sync with friends. Each phone plays the song from its own library, and songs a friend doesn't have can be sent over directly.

### 🎨 Personalization
- Themes, 50+ fonts and several seekbar styles.
- Customizable home screen and mini player, with auto-hide on the left or right edge.
- Home-screen widgets.
- Last.fm scrobbling.

---

## Add-ons

Add streaming sources from **Add-ons → Add an add-on**:

| Add-on | What you need |
|---|---|
| Navidrome / Subsonic (also Airsonic, Gonic) | Server address, username and password |
| Jellyfin | Server address, username and password |
| Emby | Server address, username and password |
| Stremio catalog | A manifest URL (direct-link streams only) |
| Jamendo | A free Jamendo client ID |
| Internet Archive | Nothing |
| YTXTube launcher | The YTXTube app installed separately |

Ready-made ZIP packages and setup guides are in [`addons`](addons/README.md).

---

## Install

1. Open [**Releases**](https://github.com/Harbertraj/Beatraxus/releases) and download the APK for your phone:
   - `arm64-v8a`: most phones. Choose this if you are unsure.
   - `armeabi-v7a`: older 32-bit phones.
   - `universal`: works on any phone, but is larger.
2. Allow "Install unknown apps" if Android asks.
3. Install. Updating over an existing version keeps your library and settings.

Requires **Android 8.0 or newer**. Some features depend on your device, or need your own account or server.

---

## Permissions

| Permission | Used for |
|---|---|
| Music and videos | Building your library and playing files |
| Notifications and background playback | Player controls while the app is in the background |
| Bluetooth and nearby devices / Wi-Fi | Audio routing and Play Together transfers |
| Battery optimization exemption (optional) | Keeping playback from being stopped |
| Modify system settings (optional) | Setting a ringtone |

---

## Credits and attribution

Beatraxus bundles or uses [SoXR](https://sourceforge.net/projects/soxr/) (LGPL), FFmpeg Kit, Jetpack/Media3, TDLib, and many fonts under open licenses. Online data comes from LRCLIB and other lyrics providers, Deezer, Apple iTunes Search, Wikipedia (CC BY-SA 4.0), Jamendo, Internet Archive, OpenSubtitles, Last.fm and Radio Browser. Full attribution text is in [`ATTRIBUTION.md`](ATTRIBUTION.md).
