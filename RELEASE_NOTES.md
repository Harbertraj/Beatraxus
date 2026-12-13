<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->
### What's new in 3.4.1.8-beta

- Changed: every screen's Icon Style now has its own styles that no other screen has. Main: Soft Tile, Squircle Outline, Lifted Tile. Now Playing: Neon Glow, Glass Disc, Glow Capsule. Home: Round Badge, Corner Dot, Accent Bar. Settings: Ring, Underline, Orbit. Studio DSP (also covers Surround): Gradient, Brackets, Spectrum Bars. Default is still the plain icon. A style that a screen no longer offers goes back to Default.
- Improved: the Icon Style preview cards now show six icons that the screen really uses (library icons on Main, player controls on Now Playing, audio icons on Studio DSP, and so on), so you see what the style will look like there.
- Fixed: the audio / video switch and the mode icon in the side menu keep their normal icons whatever Icon Style a screen uses.
- Fixed: the side menu (the three-line button on the main screen) no longer stutters when opening or closing.
- Fixed: the Home screen now follows the Local / Cloud / Combined selector. Local shows only songs on your phone, Cloud shows only cloud songs, and Combined shows both. Before, Home sections such as Recently Played, Quick Picks, moods and favorites also showed cloud songs in Local mode.
