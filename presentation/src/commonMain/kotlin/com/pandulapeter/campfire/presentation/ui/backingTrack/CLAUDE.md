<!--
 This file is part of Campfire.
 Copyright (c) Pandula Péter 2017-2026.
 https://github.com/pandulapeter/campfire

 This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 If a copy of the MPL was not distributed with this file, You can obtain one at
 https://mozilla.org/MPL/2.0/.
-->

# :presentation — ui/backingTrack

The audio file a song is played along with: its bar under the song's pages, and the sheet that picks another file (in
`ui/dialogs/pickers`). The Rust variant has the same rules in `rust/sdcancionero/src/backing`; keep the two in step.

- **The folder is a device's own** (`UserPreferences.audioFolder`, a path or a tree address): never synced or exported.
  The files are the user's, listed with the folders in them and never written, copied into the library, or synced; each
  device needs its own copy.
- **One file per song** (`findBackingTrack`): `{meta: audio name.mp3}` first, a file name and never a path, so that it
  holds on every device; else `Artist - Title`, the song file's own name, or the title alone, compared as
  `LibraryFiles.normalizedName` compares. A declared file that is missing is said, never replaced by another.
- With no folder, or nothing for the song, there is no bar and no trace of it. With a bar, the floating buttons of the
  device's music player leave: two play buttons for two players would be a guess.
- **Nothing plays by itself, and nothing outlives the song**: turning the page, leaving the screen, or (on Android)
  leaving the app stops or pauses it. Speed and the repeated stretch start over with each song and are kept nowhere.
- A track is loaded by its first play, so its length, the slider, and A–B are not there before it.

## The desktop's VLC

`VlcConnection` (desktopMain) starts one VLC without a window, by the first play, and speaks to its HTTP interface on
the loopback address, behind a password of the run. Not its `rc` interface, which cannot change the speed and ignores a
jump while paused. Three things the player covers for it: the speed goes back to 1 when a track ends, a jump in an ended
track is ignored (it is kept for the next play), and a place finer than a whole second is asked for by percentage. The
process is ended by a shutdown hook (the Rust variant: by `Drop`), or it would go on playing.
