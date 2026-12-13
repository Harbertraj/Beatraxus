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
- Fixed: seeking in a cloud song (for example jumping to 2:00 in a Google Drive song) no longer freezes playback. A cancelled download could still write old data into the new position and corrupt the stream; this is fixed, and seeks to a nearby position reuse the download that is already running.
- Fixed: Google Drive playback no longer fails after about an hour because of an expired sign-in token.
- Fixed: seeking in a Google Drive song no longer pauses for 2 seconds or more, and no longer gets stuck. The song being played is now downloaded to a temporary cache in the background, so seeks are read from the phone; a position that has not arrived yet is fetched first. The cache is deleted when playback moves on.
- Fixed: preloading the next song on song change. Picking a song used to throw away the already prepared version of it and start from scratch; the next song is now preloaded right after the picked one starts, and a failed preload of the next 5 cloud songs is retried.
- Changed: when playback moves to the next song, the cache of the songs before it is deleted automatically. Telegram no longer keeps the previous song, so pressing Back downloads it again.
