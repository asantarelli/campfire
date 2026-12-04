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
- A closed section takes no further chord; cutting it opens it again. A silence has no branches of its own.
- `ProgressionChordPro` writes a bar per bracket, so the song it makes plays and transposes like any other.
