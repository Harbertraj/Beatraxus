<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->

### What's new in 3.4.2.4-beta

- **AI 3D now works in the video player.** Open AI 3D (Picture tools, beside the Upscaler), install the AI depth model, and switch it on.
- Five modes: **Cinema 3D** and **Motion Parallax** are for your normal phone screen. **Side-by-Side**, **Top-and-Bottom** and **Anaglyph** are stereoscopic and need a 3D display or viewer, or red/cyan glasses.
- **Motion Parallax** follows how you tilt the phone. It has a motion-tracking switch and a Motion Sensitivity slider.
- Sliders for Depth Strength, Foreground Separation, Background Depth and Edge Protection, plus Performance, Balanced and Quality. Settings are remembered, and **Reset** restores the defaults.
- The sheet shows the AI model, the provider in use and the processing speed. Model download and the speed test are under **Advanced settings**.
- HDR and Dolby Vision videos are never changed: AI 3D stays off for them and the sheet says why.
- AI 3D and the FPS Booster cannot draw together yet. The sheet explains this and offers to pause the booster, which returns when you switch AI 3D off. Open the video again after pausing.
- If the AI cannot run or keep up, the video plays normally. AI 3D can use more battery and warm the phone.

#### Playlists
- **Remove any playlist with a long press.** Long-press a playlist chip to show a delete icon, then tap it to remove that playlist. Tap the chip to cancel.
- **M3U / M3U8 files open straight in Beatraxus.** Open one from a file manager or browser and it is added automatically. A mostly-audio list becomes an audio playlist; anything else appears in the video Playlists screen.
- The video Playlists list is titled **All channels** only for live TV. A playlist of stored videos shows **All**, and counts "items" instead of "channels".
- Fixed the **Paste a playlist or stream link** and search boxes staying active after the keyboard is closed with Back.

#### AI 3D
- **AI 3D starts sooner.** The AI model now loads as soon as you switch AI 3D on, and the depth work no longer runs at background priority, which made it slow on many phones.
- The AI 3D button in Picture tools lights up while AI 3D is on.
- Without a speed test, the Full (fp32) model is now tried first when installed, then Standard, then Compact. Run the speed test under **Advanced settings** to pick the fastest for your phone.
- The AI 3D sheet now shows **which AI model and provider are in use**, and a **Starting AI 3D** message while the model loads before the effect appears.
