<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->
### What's new in 3.4.1.2-beta

- Fixed: a 24-bit song opened from a file manager or another app was shown as 16-bit. The real bit depth and sample rate are now read from the file, so 24-bit shows as 24-bit.
- Fixed: the app-open animation was missing when a song was played from a file manager or another app. It now plays first, and then the player opens.
- Improved: the update card now shows the release type with each version, for example 3.4.1.1 Beta to 3.4.1.2 Beta.
