<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# :presentation — ui/screens/progression

The progression tree, a tool screen of its own with a switch in Settings → Features. Its rules are `:chordpro`'s
`progression` package, **the condition on what it may show at first included**.

- The song map shows every section at once, each chord drawn on the player's instrument; the branches belong to the
  section looked at. The inspector (beside the map in a wide window, under it otherwise) draws the selected chord large
  and edits it.
- `ProgressionState` holds the song being built, its undo history, and the options of the last random song for the
  session. The random song is asked for in a sheet (`ui/dialogs/progression`); a random key is one of the seven
  natural notes. Whatever replaces the song can be undone, so nothing asks first.
- Nothing is written until **Create**, which opens the editor on the composed ChordPro, unsaved, as a pasted song is.
  It is not offered in read only mode or with the songs off.
- A change to the song stops what plays; a tempo change goes on from the bar reached. While the whole song plays the
  map follows the section heard.
- **What is shown is what sounds**: playback and auditions use the notes of the shape drawn for each chord (the keys of
  a keyboard diagram), through `ProgressionChords`.
- The section looked at shows its tablature under its chords, on instruments with strings, behind a chip that is on at
  first; while it plays, the eighth heard is marked in the tablature and its strings are lit on the chord's diagram.
  The bars wrap. **Create** writes the tablature into the song while the chip is on.
- **To tablature** hands the song to the tablature editor, with or without a bass track (`ui/screens/tabEditor`). It is
  offered where Create is, while the editor is switched on.
- The credit line at the foot of the page stays.
