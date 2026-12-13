<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->
### What's new in 3.4.1.6-beta

- New: Album Art Animation now shows a live preview card for every style, in Settings > Appearance > Now Playing Interface. Tap a card to select it and play the animation.
- New: Quality Badge Style now shows a live preview of each badge style in Settings > Appearance > Now Playing Interface.
- Changed: Power Rocker is now the default toggle style, and Ruler is the default slider style. Your own choice is kept if you already picked one.
- Improved: "Reset layout" is now "Default layout" and "Reset order" is now "Default order". Both buttons use the same look as the Surround reset button.
- Improved: in Lyrics Database the "Default order" button now sits at the end of the provider list instead of being fixed at the bottom of the screen.
- Improved: Surround Screen room themes. The room theme now really changes the walls, ceiling, floor and seats, and there are 9 new presets (Red Cinema, Midnight, Forest, Ocean, Sunset, Concert Hall, Neon Club, Graphite and Arctic) next to Dark, Studio and Living Room, in Settings > Appearance > Surround Screen.
- Fixed: Google Drive songs that have album art inside the file but showed no art. The app now reads the real cover from the file (also when it is stored at the end of the file or in a large tag), and keeps Drive's own thumbnail only as a fallback. Other song details are not changed.
- Fixed: the Inspector screen stuttered while scrolling past the Spectrogram section. The spectrogram is now drawn as one image, so scrolling is as smooth as the other sections.
- Improved: Stem Mixer (both Fast and Max). Each stem is now a two-line card with a full-width, longer fader, a level pill, and a -12 / 0 dB / +12 scale, so the level is easier to set.
