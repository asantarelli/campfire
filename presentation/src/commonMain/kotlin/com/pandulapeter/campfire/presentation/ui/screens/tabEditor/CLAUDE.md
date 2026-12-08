<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# :presentation — ui/screens/tabEditor

The tablature editor, a tool screen of its own with a switch in Settings → Features: up to eight tracks, written on a neck
one at a time, heard together, and saved as a song. The editing itself is `:guitarpro`'s `editing` package; its plan and later stages are in
`documentation/plans/editor-de-tablatura.md`.

## What it opens and writes

- **Only a score it wrote is written over** (`tabDocumentOf`). Any other opens as a copy (`tabCopyOf`) saved nowhere yet,
  said in a message: the writer keeps less than an imported file holds, so writing over one would lose its sound, mixer,
  page and lyrics. Its measures are filled first (`writable`).
- Save needs a title and asks for it first. The first save creates a song; later ones rewrite its title, artist and
  score lines and keep the rest (tags, links, cover).
- What is not saved is kept as a draft (`preferences/tab-draft.json`) a moment after each change and as the app stops,
  and put back on the next start. A draft never writes a song.
- New and Open ask before dropping unsaved changes; a score nobody touched is replaced without asking, which is also how a
  new score follows the instrument and tuning picked.

## Tracks

- The cursor, the sheet, the neck and the track's settings follow one written track; every track has the same measures,
  so adding, doubling or removing a measure does it in all of them.
- **Mute and solo are for listening only**: they are never saved nor kept in the draft, and a score brought or opened
  starts with every track heard (`heardTracks`: a solo wins over a mute).
- The tracks are listed beside the page or in the track sheet; only a score of two or more, on a page without that side
  panel, also takes a row above the tools to pick one.
- A new track is a guitar or a four-string bass, named apart from the others (`freeTrackName`). The last one stays.

## From the progression tree

`progressionScore` writes the tree's song as a score (its tablature as a guitar track, a bass of roots and fifths if
asked, the sections marked) and the editor takes it as a new, unsaved score, asking first if that would drop changes.

## The screen

- `TabEditorController` holds the document and lives in the view model, so leaving the tool loses nothing.
- How the note under the cursor is played is one **Technique** menu (`TabTechniqueMenu`). On a narrow page erasing, the
  chord and the lyrics are in it too, since buttons of their own would make a third row of tools.
- The lyrics are the words from the beat of the cursor, shown under the tablature. Wherever an editor's score is read or
  printed they stay under it; an imported score keeps its texts over the staff.
- A new score is written in quarters. A press on the neck writes the note on that string and fret, or takes away the one
  already there; a press on the tablature moves the cursor.
- A page without the height to leave the tablature a line between the header, tools, neck and play bar scrolls whole
  (the smallest phone, a phone on its side). A narrow one keeps two rows of tools, the rest in menus; the play bar keeps
  every control in sight on as many rows as it takes. A wide window keeps the track's settings beside the page; otherwise they are a sheet.
- The keyboard writes while no sheet is up (`TabEditorKeys`): arrows, digits (two quick ones make one fret), `+`/`-` for
  the figure, `.` dot, `R` rest, Insert, Delete, Space, Ctrl+Z/Y, the save shortcut, and a letter for each technique:
  `L` tie, `H` hammer-on or pull-off, `S` slide, `V` vibrato, `P` palm mute, `I` let ring, `X` dead, `O` ghost, `A` accent.
- Repeats have a button of their own, never inside the measure menu where they were not found: a chip beside it, and the
  repeat sign in the header of a narrow page, where a third row of tools would push the neck down. A narrow sheet takes a smaller staff (`NARROW_TAB_SPACE`), so that it fits a phone.
- Playing is `ui/score`'s player; a bar practiced over and over is `measureLoop`. The drum machine, like the speed and the
  click, is how one listens: kept by the controller, never saved. A track's instrument is part of the score and is saved.
- **Export as MIDI** saves the score on the screen, saved or not, through the platform's file picker.

## Not to be copied

Nothing of the file the idea comes from is taken: no demo tab, no preset chord list, no name (see
`ui/screens/progression` for the same condition).
