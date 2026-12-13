<!--
  Release description used by the GitHub Action for the next release.
  Edit this file, push to main, then create the tag / run the workflow.
  Order of use: "release_notes" typed in a manual run, then this file, then the commit list.
  Start the text with your own heading (below). If the text does not start with a "#" heading,
  the heading "What's new" is added automatically.
  Comments like this one are removed. Leave the file empty to use the commit list instead.
-->
### What's new in 3.4.1.8-beta

- Fixed: cloud WAV songs (Google Drive, Dropbox, Box, Nextcloud, Telegram) that have album art inside the file now show it, like local WAV songs and other cloud formats do. The WAV cover reader no longer gets skipped on partly downloaded files, reads ID3v2.2, v2.3 and v2.4 tags correctly (including large covers), and cloud WAV songs that had no art are checked again once after updating.
