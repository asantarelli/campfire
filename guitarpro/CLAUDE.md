<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# :guitarpro

Guitar Pro files (`.gp3` to `.gp5`, `.gpx`, `.gp`) and MIDI files read into a score, set on a page as marks to paint, edited,
played, and written. **No dependencies at all**, explicit API mode, stateless `object`s called by `:presentation`. Pure and
tested; the Rust twin in `rust/guitarpro` is the same code in another language, so a change to one is made in the other.

## `reader/`

- A file is one long run of little-endian numbers, flags and strings with no index: the reader knows the layout of every
  piece to find where the next begins, so what a score has no use for (the page, most of the mixer) is skipped, never
  kept; of the mixer only each track's instrument is read (`TrackSound`, from its channel's program, chorus and tremolo). A
  layout it gets wrong shows as `UNEXPECTED_END` or a wrong count far from the mistake.
- **The extension says nothing about the version**: editors save a Guitar Pro 5 file as `.gp3`; the first string names the
  version. Guitar Pro 5 writes the strum's two speeds the other way round and keeps the key and the endings elsewhere;
  every such branch is `major`/`isAfter5Dot0`.
- **The last measure of a Guitar Pro 5 file may lack its closing byte** (`ByteCursor.skipIfAny`), which Guitar Pro reads
  past; a stricter reader refuses real files.
- Text is UTF-8 where it reads as that, else Windows-1252.
- Every count is bounded (`MAX_COUNT`), so a damaged file is refused rather than allocated. Everything that goes wrong is a
  `GuitarProException` with a `Reason`, never a message: the screen words it.
- Fixtures are written by PyGuitarPro (`pip install pyguitarpro`, used only to write them and as the oracle the Rust
  tests compare against; no code of it is here). Only the desktop source set reads files.

## `gpif/`

- Guitar Pro 6 (`.gpx`, a packed container) and 7 and 8 (`.gp`, a zip archive whose `Content/score.gpif` the caller takes
  out) hold the same XML, read by `GpifReader` with an XML reader and an unpacker of its own, since the module has no
  dependency.
- **Such a score is never kept as it came**: `ScoreSongText.of` writes it as a Guitar Pro 5 file, so everything after the
  import reads one format. What that format and the model have no room for is left out: the third and fourth voice, the
  second staff, strings past the seventh, jumps, double dots, sound and page.
- Drums and instruments with no strings (a piano) are set on six strings, see `GpifNotes`.
- Tested against hand-written XML; real files are not committed.

## `writer/` and `editing/`

- `GuitarProWriter` writes a score as Guitar Pro **5.10 only**, whatever it was read from. What the model holds is read back
  as it was; everything the reader skips is written as a new file of the editor has it, so **writing over an imported file
  loses its sound, mixer, page and lyrics**: an edit of one is made on a copy.
- Text is written in Latin-1, or in UTF-8 where it holds what Latin-1 has not, which other programs show garbled.
- `ScoreEditing` is the score being written, immutable, with its cursor and its undo history. **Every measure of what it
  writes stays full** of figures and rests, and a new measure has two voices, as the file will read back.
- It writes one track of up to `MAX_TRACKS`, with the cursor on it (`onTrack`); measures are the score's, so adding,
  doubling and removing them goes through every track. A score built by hand is timed with `withTiming`.
- The instrument of each track (`Track.sound`) is written on its two channels. A track tuned as a bass (highest string at or
  under C3) is a bass unless it says otherwise, and follows a retune that stops being one.
- `right()` gives the figure of the written beat it leaves to a longer silence with nothing written after it.
- `insert` (`BeatInsertion.kt`) moves only the written track: a beat pushed across a bar line is cut and tied, the silence the
  score ends in is taken before a measure is added, and the other tracks and the headers (markers, repeats) stay put.
- `repeatClose` of a header is how many times in all the repeat is played.
- How a note is played (`NoteTechnique`) is switched on the note under the cursor, and writing another fret keeps it. A tie
  holds the fret of the note just before on its string and follows it; with nothing there any more it is a note of its own.
- The words written from a beat are its text (`text`). The lyrics block of the format is neither read nor written.
- `measureLoop` is one measure repeated as a score of its own, which practicing a bar plays.
- Their Rust twins are `rust/guitarpro`'s `writer.rs` and `editing.rs`. The two writers answer the same bytes for a score, which
  the Rust tests check against files the Kotlin one wrote (`rust/guitarpro/tests/fixtures`).

## `midi/`

- `MidiWriter` writes format 1 at the score's own 960 ticks a quarter: tempo, signatures and section names in the first
  track, then one track each, repeats written out as played. Twelve strings and a tremolo are told by a full chorus or
  tremolo controller, which `MidiReader` reads only when deep, since most files send a little of both.
- **`MidiReader` is a transcription, not a conversion**: a MIDI file holds what was played. Times are rounded per quarter
  to thirty-seconds or triplets (`MidiGrid`), a note let go a little early lasts to the next one, longer silences are
  rests, notes are put on the strings of a guitar or a bass (`MidiStrings`, moved by octaves if out of reach), channel 10
  is a drum track, and a note across a beat boundary is tied. What nothing of a score holds (velocity, pitch bend, pedals)
  is dropped. Like a `.gpx`, the file is kept as the `.gp5` written from it.
- The Rust twin (`rust/guitarpro/src/midi`) answers the same bytes both ways, which its tests check against files this one
  wrote (`rust/guitarpro/tests/midi.rs`).

## `song/`

- **A score is kept as a ChordPro song** (`ScoreSongText`): the file in Base64 in `{meta: score-data …}` lines, a marker
  `{meta: score guitarpro}`, and the `{title}` and `{artist}` of the score. Every other ChordPro program keeps custom
  metadata and ignores it, and the library's parser, prettifier and header edits keep it (a test in `:presentation` holds
  that), so nothing of the library knows about scores but the import and the screen that opens one.
- The title and the artist are the song's, which the player changes in About the song; the file inside an imported song is
  never changed.
- `{meta: score-editor 1}` marks a score the editor wrote, the only kind it opens and writes over (`replacingScore`, which
  keeps every other line of the song).

## `playback/`

- `PlaybackTimeline.build(score, track)` is one track in time (or the `heard` ones mixed, the cursor following `track`),
  repeats and endings written out (`PlayOrder`): notes at the pitch of the string, the capo and the fret; a note of a drum
  track is a stroke of the drum its fret names (General MIDI). `DrumRhythm` adds the drum machine's bar under every measure,
  which is heard and never saved. Tempo belongs to the score, so a change on any track applies, inside the measure it is
  in and to every measure after it.
- **A written note is not always a struck one** (`RingingNotes`): a tie, a hammer-on and a legato slide go on with the
  string already ringing, only from the beat right before. A shift slide glides and is struck again; bends, vibrato and
  slides in or out move the pitch (`PitchCurve`); palm mute and a dead note damp the string; ghost notes and accents
  change how hard it is struck; let ring lets it sound on. Grace notes, harmonics, trills and tremolo are not played.
- `ScoreSynth` plays it as mono samples a block at a time: plucked strings (`PluckedString`, Karplus-Strong, one `StringTone`
  per instrument; twelve strings are two), a piano of a few harmonics (`PianoKey`) and the kit (`DrumVoice`). All are
  synthesized, so there is no sample to bundle or license, and the noise is seeded, so every platform gets the same samples
  however the blocks are cut. Speed changes time, never pitch. Platform outputs (`ScoreSoundOutput` in `:presentation`)
  only move the samples to the device.
- The synthesizer can count the score with a click of its own (`ScoreSynth.isClickEnabled`, from `ScorePlayback.clicks`: every
  beat of every measure, the first accented), placed by frame so that it follows the tempo changes and the speed. A cursor is
  in ticks (`PlaybackCursor.tick`, between the beats of the pass), and the layout says where each beat's notes are
  (`MeasureSpan.beats`), so it moves from note to note.

## `layout/` and `draw/`

- `ScoreLayouter` answers a list of `Draw`s in **staff spaces** (the distance between two lines), one `ScoreSystem` per line
  of the page; nothing names a color, a font or a size, so a window and a page of paper paint the same layout. A `Tone`
  says how much a mark matters.
- A section marker and a tempo share a line, so at the start of a marked measure the tempo is set after the marker.
- Signs are strokes and ellipses (`Glyphs`), not a font: nothing to bundle and no license. The staff is always a treble
  clef with an 8 under it, since a guitar sounds an octave below what it is written.
- **A chord is its diagram, which a file may hold without a name** (an editor writes the diagram and leaves the name
  empty): the reader keeps both (`Beat.chordShape`), and a system that has a diagram takes a band more above its staff
  (`DIAGRAM_BAND`). Frets are kept as the neck counts them, or from the diagram's first fret; `chordDiagram` tells which.
- A tie, a slur and a slide join notes of different measures, so one `TabPainter` lives for the whole track.
- A tablature set with no staff draws the rests across its strings.
- A measure wider than the page is squeezed into it, to half at most (`MIN_STRETCH`).
- Measures are stretched alike to the width of the system; the last system is stretched by 1.4 at most, so a short last line
  does not spread across the page.
- The text of a beat is over the staff, where a file's own notes are read, unless `LayoutOptions.isTextBelow`: the words the
  editor writes go on a line of their own under the system, running on under the beats after theirs.
