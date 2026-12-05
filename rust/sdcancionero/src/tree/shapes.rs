// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The shape each chord of the tree is drawn with on the player's instrument, which is also what it sounds like and what its
//! tablature writes.

use std::collections::HashMap;

use chordpro::chord;
use chordpro::notation::ChordNotation;
use chordpro::progression::{bar_of, sounds, Chord, Rhythm, RhythmStrike, TabStrike};
use chordpro::voicings::{self, Tuning, Voicing};

/// The shapes looked up so far, since a shape is searched for and a song asks for each many times.
#[derive(Default)]
pub struct Shapes {
    tuning: Vec<i32>,
    found: HashMap<String, Option<Voicing>>,
}

impl Shapes {
    /// The shape `chord` is drawn with on `tuning`, the most comfortable one.
    pub fn of(&mut self, chord: Chord, tuning: &Tuning) -> Option<Voicing> {
        if self.tuning != tuning.strings {
            self.tuning = tuning.strings.clone();
            self.found.clear();
        }
        self.found
            .entry(chord.name(false))
            .or_insert_with_key(|name| chord::parse(name, ChordNotation::Standard).and_then(|chord| voicings::voicings(&chord, tuning, 1).into_iter().next()))
            .clone()
    }

    /// What the hands do in a bar of `chord` played with `rhythm`, nothing where there is no shape.
    pub fn strikes(&mut self, rhythm: Rhythm, chord: Chord, tuning: &Tuning) -> Vec<TabStrike> {
        self.of(chord, tuning).map(|voicing| bar_of(rhythm, chord, &voicing.frets, tuning)).unwrap_or_default()
    }

    /// What is heard in a bar of `chord` played with `rhythm`.
    pub fn sound(&mut self, rhythm: Rhythm, chord: Chord, tuning: &Tuning) -> Vec<RhythmStrike> {
        let strikes = self.strikes(rhythm, chord, tuning);
        if strikes.is_empty() {
            rhythm.bar(&chord.voicing())
        } else {
            sounds(&strikes)
        }
    }

    /// The MIDI notes of the shape `chord` is drawn with, the lowest first, or of its bare notes without one.
    pub fn pitches(&mut self, chord: Chord, tuning: &Tuning) -> Vec<i32> {
        let mut drawn: Vec<i32> = self.of(chord, tuning).map(|voicing| voicing.frets.iter().zip(&tuning.strings).filter_map(|(fret, open)| fret.map(|fret| open + i32::from(fret))).collect()).unwrap_or_default();
        drawn.sort_unstable();
        if drawn.is_empty() {
            chord.voicing()
        } else {
            drawn
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_chord_sounds_the_notes_of_the_shape_drawn_for_it() {
        let mut shapes = Shapes::default();
        let tuning = Tuning::guitar();
        let chord = Chord::new(0, "");
        let pitches = shapes.pitches(chord, &tuning);
        let strummed: Vec<i32> = shapes.sound(Rhythm::Strum, chord, &tuning).iter().take(pitches.len()).flat_map(|strike| strike.pitches.clone()).collect();
        let mut strummed_sorted = strummed;
        strummed_sorted.sort_unstable();
        assert_eq!(strummed_sorted, pitches);
    }
}
