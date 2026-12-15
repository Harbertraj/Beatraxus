<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->

### What's new in 3.4.2.5-beta

#### Playlists
- **Remove any playlist with a long press.** Long-press a playlist chip to show a delete icon, then tap it to remove that playlist. Tap the chip to cancel.
- **M3U / M3U8 files open straight in Beatraxus.** Open one from a file manager or browser and it is added automatically. A mostly-audio list becomes an audio playlist; anything else appears in the video Playlists screen.
- The video Playlists list is titled **All channels** only for live TV. A playlist of stored videos shows **All**, and counts "items" instead of "channels".
- Fixed the **Paste a playlist or stream link** and search boxes staying active after the keyboard is closed with Back.

#### AI 3D
- **AI 3D starts sooner.** The AI model now loads as soon as you switch AI 3D on, and the depth work no longer runs at background priority, which made it slow on many phones.
- The AI 3D sheet shows **which AI model and provider are in use**, and a **Starting AI 3D** message while the model loads before the effect appears.
- The AI 3D button in Picture tools now lights up while AI 3D is on.
- Without a speed test, the Full (fp32) model is now tried first when installed, then Standard, then Compact. Run the speed test under **Advanced settings** to pick the fastest for your phone.
