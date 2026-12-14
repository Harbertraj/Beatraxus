<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->
### What's new in 3.4.2.2-beta

- Fixed: HD Cover on the normal Now Playing art now shows at full screen sharpness. It was being shrunk to 600 px before display.
- Fixed: HD Cover now also works for songs whose embedded picture could not be read directly (such as some WAV and ALAC files), using the library cover.
- Fixed: the HD cover is rebuilt when a rescan finds that a song's album art has changed.
