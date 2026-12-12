<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->
### What's new in 3.4.1.1-beta

- Fixed: ALAC (.m4a) songs opened from a file manager were wrongly reported as "LOSSY FORMAT" in Inspect Spectrum. The app now reads the real codec (ALAC or AAC), so ALAC shows as lossless.
- Fixed: a wrong "lossy" result saved earlier for an opened file is cleared, so it is checked again.
- Improved: an `.m4a` or `.mp4` file with no clear codec label is now judged by size and bitrate, so AAC stays "lossy" and ALAC stays "lossless".
- Version: 3.4.1.1-beta.

**Which APK to download**
- `arm64-v8a`: most phones from about 2017 onwards. Choose this one if you are unsure.
- `armeabi-v7a`: older 32-bit phones.
- `universal`: works on any phone, but it is larger.

**Install**
- Install over your current version. Your library and settings are kept.
- Allow "Install unknown apps" for your browser or file manager if Android asks.
- Android 8.0 or newer is required.

**Beta notice**
- This is a beta build. Please report bugs through GitHub Issues, with your phone model, Android version and the steps to repeat the problem.
