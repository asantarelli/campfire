<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# :presentation — ui/dialogs/score

- **A Guitar Pro score is a song like any other in the library.** The import turns a `.gp3`/`.gp4`/`.gp5` into a `.cho`
  that holds the file in `{meta}` lines under a title and an artist (`ScoreSongText`, in
  `PrepareImportUseCaseImpl`), so naming, collisions, tags, export and sync need nothing of their own. `Song.isScore`
  says it, and the song list marks every song with a letter in front of its title: G for a score, C for a chord sheet
  (`SongKindBadge`).
- **Opening a score song shows this sheet instead of a page** (`Navigator.openSongDetails` and `openImportedSong`: the list,
  an import's snackbar or screen), except in a setlist, where it is a page of the pager (`ScoreSongPage`, over the same
  `ScoreContent`) so that the songs beside it are a step away. A page beside the one being read is silent and still.
  `ScoreOpener` reads the file out of the song's text; a song
  that says it is a score but holds none that reads is a snackbar (`Message.ScoreUnreadable`), never an empty page. The
  sheet is read-only, and it is titled with the song's own title and artist. A score the tablature editor wrote
  (`Song.isEditableScore`) has an edit button there, which opens it in the editor (see `ui/screens/tabEditor`).
- A score has no text to type into, so its menu entry is About the song instead of Edit song file: the title and the artist
  are what the player changes, written into the file's lines like any song's. An imported score is edited in a score
  editor and imported again.
- **A score song prints as a staff and a tablature** (`PrintSong.score`, `PrintLayouter.scoreSong`): its systems run across
  the whole page whatever the columns and are never split, a system that does not fit starts a page of its own, and a page
  of nothing but systems is a page like the others. They are painted by the sheet's own `drawScoreSystem` in black, in
  points (`ScorePaintMetrics`), and are no selectable text: the fret numbers would be read back as a song.
- **A score is played along with, not played**: a bar over the page (`ScorePlaybackBar`) scrolls it by itself at the speed a
  song's auto scroll keeps (`ScoreAutoScrollEffect`, which lets go the moment a finger or the wheel takes the list) and starts
  a click at the score's tempo and opening time signature, steppable to practice slower (`toggleMetronomeForScore`; only
  while the Metronome is switched on). The click is the sheet's: it stops as the sheet goes.
- **A score is also played, with sound of its own** (`ScorePlayer`, `ScorePlayControls`): play, pause and a speed from 25 to
  150 percent, through the platform's `ScoreSoundOutput` (`ui/platform`; none on iOS and the web, and the controls are then
  not offered). `positionMs` is the score's own time, taken from what the device has played, not from what was queued. A
  cursor runs along the staves (`drawScoreCursor`, read while drawing so a frame recomposes nothing) and the page follows it
  a line at a time (`ScoreFollowEffect`); it moves from the notes of one beat to the next (`MeasureSpan.xAt`), not evenly
  through the measure. Auto scroll is off while the score plays.
- **Two clicks, never together.** The bar's own click is a fixed tempo for practicing along with the scroll; while the score
  plays, the synthesizer counts the beats itself (`ScorePlayer.isClickEnabled`, its metronome button), so it follows every
  tempo and time signature change and the speed, and the bar's click is switched off and unavailable.
- The name of each note can be written inside its head (`LayoutOptions.noteNames`, a preference), in the player's notation;
  the score grows to `ScoreSizes.NOTE_NAMES_MIN` so that the letters read. A filled head carries it in the page's color.
- The score is read when the sheet composes (`readScore`, which never throws: a failure is a reason, worded from strings).
  No `SavedDialog`: a process Android restores does not reopen it.
- The track is picked from a `ChoiceMenu`; a sheet narrower than 600 dp keeps what is shown and the size in
  `ScoreViewMenu`, and the playback bar's groups wrap. Nothing here scrolls sideways.
- The page is one canvas to a line (`ScorePage`), so a long score draws only what is in sight; the layout is set again
  when the sheet's width or what is shown changes, and a change of what is shown crossfades (a resize does not: it
  happens on every frame).
- The size is whole dp steps (`ScoreSizes`), each a new layout. One of the staff and the tablature is always shown; the
  rhythm under the tablature goes with it.
- Colors follow `ScorePalette`: ink, muted and the theme's primary for markers, chords and tempo; the text on a string of
  the tablature masks the line behind it with the sheet's own color.
