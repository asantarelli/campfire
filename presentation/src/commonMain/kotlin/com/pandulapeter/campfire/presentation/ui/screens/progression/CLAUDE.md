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
- The credit line at the foot of the page stays.
