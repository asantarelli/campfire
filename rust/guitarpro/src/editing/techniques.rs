// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! What can be done to a written note, each on or off.

use std::collections::HashMap;

use super::ScoreEditing;
use crate::model::{BeatStatus, Note, NoteEffects, NoteKind, Score, Slide};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum NoteTechnique {
    /// Held from the note before it rather than struck again.
    Tie,
    /// Hammer-on or pull-off to the next note.
    Hammer,
    /// Slide to the next note.
    Slide,
    Vibrato,
    PalmMute,
    LetRing,
    Dead,
    Ghost,
    Accent,
}

impl NoteTechnique {
    pub const ALL: [NoteTechnique; 9] = [
        NoteTechnique::Tie,
        NoteTechnique::Hammer,
        NoteTechnique::Slide,
        NoteTechnique::Vibrato,
        NoteTechnique::PalmMute,
        NoteTechnique::LetRing,
        NoteTechnique::Dead,
        NoteTechnique::Ghost,
        NoteTechnique::Accent,
    ];
}

impl ScoreEditing {
    /// The note on the cursor's string of the cursor's beat.
    pub fn note(&self) -> Option<&Note> {
        self.beat().notes.iter().find(|note| note.string == self.cursor.string)
    }

    pub fn has(&self, technique: NoteTechnique) -> bool {
        let Some(note) = self.note() else { return false };
        match technique {
            NoteTechnique::Tie => note.kind == NoteKind::Tie,
            NoteTechnique::Hammer => note.effects.hammer,
            NoteTechnique::Slide => matches!(note.effects.slide, Some(Slide::Shift | Slide::Legato)),
            NoteTechnique::Vibrato => note.effects.vibrato,
            NoteTechnique::PalmMute => note.effects.palm_mute,
            NoteTechnique::LetRing => note.effects.let_ring,
            NoteTechnique::Dead => note.kind == NoteKind::Dead,
            NoteTechnique::Ghost => note.effects.ghost,
            NoteTechnique::Accent => note.effects.accent || note.effects.heavy_accent,
        }
    }

    /// Whether `technique` can be switched where the cursor is: it takes a note, but for a tie, which takes one just before to hold.
    pub fn can_apply(&self, technique: NoteTechnique) -> bool {
        if technique == NoteTechnique::Tie {
            self.has(technique) || self.fret_before().is_some()
        } else {
            self.note().is_some()
        }
    }

    /// `technique` switched on or off for the note of the cursor. A tie also writes its note where the string has none, with the fret it
    /// holds; what excludes it (a slide for a hammer-on, let ring for a palm mute) is switched off.
    pub fn toggle(&mut self, technique: NoteTechnique) {
        if !self.can_apply(technique) {
            return;
        }
        let is_on = !self.has(technique);
        let tied = if technique == NoteTechnique::Tie && is_on { self.fret_before() } else { None };
        let string = self.cursor.string;
        self.change_beat(|beat| {
            let mut note = beat.notes.iter().find(|note| note.string == string).cloned().unwrap_or_else(|| Note { string, fret: 0, kind: NoteKind::Normal, effects: NoteEffects::default() });
            match technique {
                NoteTechnique::Tie => {
                    note.kind = if is_on { NoteKind::Tie } else { NoteKind::Normal };
                    note.fret = tied.unwrap_or(note.fret);
                }
                NoteTechnique::Dead => note.kind = if is_on { NoteKind::Dead } else { NoteKind::Normal },
                NoteTechnique::Hammer => {
                    note.effects.hammer = is_on;
                    if is_on {
                        note.effects.slide = None;
                    }
                }
                NoteTechnique::Slide => {
                    note.effects.slide = is_on.then_some(Slide::Shift);
                    note.effects.hammer &= !is_on;
                }
                NoteTechnique::Vibrato => note.effects.vibrato = is_on,
                NoteTechnique::PalmMute => {
                    note.effects.palm_mute = is_on;
                    note.effects.let_ring &= !is_on;
                }
                NoteTechnique::LetRing => {
                    note.effects.let_ring = is_on;
                    note.effects.palm_mute &= !is_on;
                }
                NoteTechnique::Ghost => note.effects.ghost = is_on,
                NoteTechnique::Accent => {
                    note.effects.accent = is_on;
                    note.effects.heavy_accent = false;
                }
            }
            beat.status = BeatStatus::Normal;
            beat.notes.retain(|held| held.string != string);
            beat.notes.push(note);
            beat.notes.sort_by_key(|held| held.string);
        });
    }

    /// The fret of the note on the cursor's string in the beat right before, which a tie there would hold.
    fn fret_before(&self) -> Option<i32> {
        let before = match self.cursor.beat.checked_sub(1) {
            Some(beat) => self.beats_of(self.cursor.measure).get(beat),
            None => self.cursor.measure.checked_sub(1).and_then(|measure| self.beats_of(measure).last()),
        }?;
        before.notes.iter().find(|note| note.string == self.cursor.string && note.kind != NoteKind::Dead).map(|note| note.fret)
    }
}

/// Every tie of the track at `track` made to hold the fret of the note before it on its string, which is all a file says of it, and a
/// tie with nothing before it struck as a note of its own.
pub(super) fn hold_ties(score: &mut Score, track: usize) {
    let Some(held) = score.tracks.get_mut(track) else { return };
    let mut frets: HashMap<u8, i32> = HashMap::new();
    for beat in held.measures.iter_mut().filter_map(|measure| measure.voices.first_mut()).flatten() {
        for note in &mut beat.notes {
            if note.kind == NoteKind::Tie {
                match frets.get(&note.string) {
                    Some(&fret) => note.fret = fret,
                    None => note.kind = NoteKind::Normal,
                }
            }
            frets.insert(note.string, note.fret);
        }
    }
}
