<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# :presentation — ui/screens/songEditor/toolbar

The editor's Shortcuts toolbar and its control row.

### The Shortcuts

- **One wrapping group of buttons** (`EditorToolbar.kt`), a way to every directive `ChordProParser` understands and the
  app shows: Details (header directives, then Tag, Language, Link), Chord shape, Chord, Annotation, Sections (with the
  chorus recall and Grid), Tab, Symbols, and More (comments, then Key change, Tempo, and Time signature). Only what is
  written in the middle of a line is a button of its own. Nothing scrolls sideways: a button past the edge is one nobody
  knows is there.
- **The Symbols menu** (strums first) writes characters a keyboard has no key for. A stroke is an annotation (`[*↓]`), not a line of a
  grid: the specification's strum lines (`s` in a `{start_of_grid}`) are not read by the viewer. Every character is in
  both bundled fonts but the natural sign in the editor's JetBrains Mono, which the system's font stands in for.

### Shortcut rules

- Toolbar buttons and the Tab and Chord shape menus (`EditorToolbarMenuButton`) **take no focus**, or the keyboard
  closes on every tap and the insertion lands where the caret used to be. Their menus take none either.
- Everything in braces goes on a line of its own (the only way ChordPro reads a directive).
- Deliberately absent: `{new_song}` (one song per editor) and `{new_page}` / `{column_break}` (Campfire flows sections
  into columns itself). `{transpose}` is offered only as **Key change**, written at the caret, never in the header: one
  at the top would silently shift every chord away from what the file spells.
- Header directives don't write at the caret: `ChordProHeader` picks the line (in the row's order, not moving the user's
  own arrangement) and the caret follows. **No button is ever disabled**: one for a directive the song may hold once
  that the file already carries (in any spelling, anywhere) selects that line's value instead (`ChordProHeader.write`);
  Tag, Language, and Link add another. A selection is *copied* in as the value (a line of lyrics or a pasted heading
  stays part of the song), one line, no braces. Tempo and Time signature go into the header while it has none of their
  kind, otherwise at the caret's line as a change (`ChordProHeader.insertChangeable`).
- Tab asks what the tab is for (Any instrument, or one with frets → `{start_of_tab-<id>}`, closed by plain
  `{end_of_tab}`) and writes one empty bar named by `emptyTabStaffFor`: that instrument's strings in standard tuning
  (Any: the player's instrument's, a guitar's for a fretless one), whatever the player's own tuning. With a selection
  it only wraps it (likely a pasted tab).
- Chord shape (`chordShapeInsertion`) stands after Details and asks which instrument (`chordShapeInstruments`:
  every one with shapes, no Any, the twelve-string a guitar). It writes a `{define}` for the chord at the caret into the
  header, **always the standard-tuning shape** (ChordPro gives a definition no tuning): the player's choice for that
  instrument, else the app's first, frets selected; or it moves the caret to an existing line's frets. With the caret in
  no chord it writes a blank template (`{define: Name base-fret 1 frets 0 0 0 0 0 0 fingers 0 0 0 0 0 0}`, the strings of
  that instrument, name selected) for a shape of the song's own, or selects the one already defined under that name (the
  keyboard, with no frets, gets a C). The preview's Chords section shows every definition, each on its own instrument, whatever the
  switches.

### Folding

- Windows whose shorter side is under 600dp open with the Shortcuts folded (shorter side, not width class: a phone on
  its side is "wide" but has the least height). On small screens and short windows they fold once when the keyboard
  appears; closing the keyboard does not restore them. The chevron stays reachable while typing.
- Over a preview the chevron is disabled, not hidden, so the segments keep their width. Above compact width it is
  labelled "Shortcuts" (a noun, so the width doesn't change as it turns).
