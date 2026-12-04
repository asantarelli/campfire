<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# :presentation — ui/practice

What the practice screens and sheets share (academy and progression tree, neck trainer).

- A practice sound is a `SequenceTimeline`: a `ScorePlayback` built from steps, played by the score's synthesizer, so
  there is one synthesizer in the app. `SequencePlayer` is null where there is no sound output (iOS, web); a sheet then
  offers no playing, only the rest.
- A player stops when its screen or sheet leaves and when the app goes out of sight.
- `PracticePage` is the frame of a practice screen: two columns from 840dp, one otherwise, moved rather than composed
  anew between them so that playing goes on.
- A chord is drawn with the Chords tab's cell (`PracticeChordCell`), which opens every shape of it where it is the
  chord looked at; a shape picked there applies everywhere.
