<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# :chordpro — progression

The pure side of the progression tree (`:presentation`'s `ui/screens/progression`). The idea of the tree and its
branches come from SkofGzz's Wiki Musical, used with their permission.

- **The condition of that permission: its default progression, the one that opens on D minor, never appears.**
  `Progression.EMPTY` holds no chord, no template draws that loop (i, i over its flat seventh, the diminished on the flat
  sixth, V7) in any key (a test holds them to it), and none of the file's demo song or phrases is copied.
- A random song's level (`ProgressionLevel`) rewrites the chords of the same templates, it picks no other ones. A beginner's has
  major, minor and seventh chords only. The level touches the random song alone, never the tree's branches.
- A closed section takes no further chord; cutting it opens it again. A silence has no branches of its own.
- `ProgressionChordPro` writes a bar per bracket, so the song it makes plays and transposes like any other.
- **On a fretted instrument a rhythm is played on the chord's shape** (`ProgressionTab`): what is drawn, written and
  heard are the same notes, and a muted string never sounds. Only a walking or alternating bass leaves the shape, for the
  nearest fret. The thumb takes the lowest pitch, which on a re-entrant instrument is not the first string; index, middle
  and ring take the last three of the others.
- The tablature a song is made with has one bar per chord of a section, inside the section, and none where an earlier
  section already shows the same one. The lines under the staff (`p i m a`, `↓ ↑`) must stay unread as chord names, so
  that a transposition leaves them (a test holds it to that).
