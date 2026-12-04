<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# :presentation — ui/screens/academy

The practice academy, a tool screen of its own with a switch in Settings → Features: finger exercises, scales, and
arpeggios a note at a time on the player's instrument and tuning (instruments with a neck of frets only), an
arpeggio's chord drawn beside it. The exercises are `:chordpro`'s `training/PracticeExercises`; `AcademyState` keeps
the pick for the session.

- **Playing and listening never run together**: the microphone would hear the speaker.
- Listening goes through the tuner (`TunerController.setListeningForNotes`, no tuning) under the tuner's rules: the
  microphone is asked for only on a tap, heard only while shown, nothing kept. The note asked for must be the exact
  octave, and the same note twice needs a release between (`NoteFollower`).
