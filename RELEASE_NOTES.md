<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->
### What's new in 3.4.1.9-beta

- Fixed: the Home screen now follows the Local / Cloud / Combined selector. Local shows only songs on your phone, Cloud shows only cloud songs, and Combined shows both. Before, Home sections such as Recently Played, Quick Picks, moods and favorites also showed cloud songs in Local mode.
- Fixed: the Add-ons "Add an add-on" list was cut off at the bottom (Jamendo Music and the items below it could not be reached). The list now scrolls all the way down.
- Fixed: opening the side menu now closes the keyboard if the search bar had it open.
- Improved: the Stem Mixer (Fast and Max) no longer makes the whole app lag. Moving a fader, mute or solo no longer re-checks the separation on every step, and separation now uses 3 CPU threads instead of 4, so one core stays free for the screen and the audio.
- Improved: switching from one screen to another is smoother (a short fade instead of fade plus zoom and a resizing page).
