<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->

### What's new in 3.4.2.2-beta

- Fixed: stem separation could crash the app on Android 15 and newer when the system time limit for background data work ran out. The separation now stops cleanly and can be started again.
- Fixed: silent playback with the 5.1/7.1 Surround Simulator when the output accepts the surround stream but never plays it. After a few seconds the sound now falls back to stereo, and 5.1/7.1 is tried again after the output device changes.
