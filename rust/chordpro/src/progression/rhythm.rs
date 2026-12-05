// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The rhythms a section is played in, each bar of four beats.

/// The beats of a bar.
pub const BEATS: usize = 4;

/// How long after the string before it a strum reaches the next, in beats.
const ROLL: f64 = 0.025;

/// Notes struck together `beat` beats into a bar, ringing for `length` beats.
#[derive(Debug, Clone, PartialEq)]
pub struct RhythmStrike {
    pub beat: f64,
    pub length: f64,
    pub pitches: Vec<i32>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Rhythm {
    Strum,
    UpAndDown,
    Bolero,
    Arpeggio,
    Ballad,
    WalkingBass,
}

/// The notes of a strum, each a moment after the one before, as a hand crosses the strings.
pub(super) fn rolled(beat: f64, length: f64, pitches: &[i32]) -> impl Iterator<Item = RhythmStrike> + '_ {
    pitches.iter().enumerate().map(move |(index, &pitch)| RhythmStrike { beat: beat + index as f64 * ROLL, length: length - index as f64 * ROLL, pitches: vec![pitch] })
}

impl Rhythm {
    pub const ALL: [Rhythm; 6] = [Rhythm::Strum, Rhythm::UpAndDown, Rhythm::Bolero, Rhythm::Arpeggio, Rhythm::Ballad, Rhythm::WalkingBass];

    pub fn name(self) -> &'static str {
        match self {
            Rhythm::Strum => "Rasgueo",
            Rhythm::UpAndDown => "Abajo y arriba",
            Rhythm::Bolero => "Bolero",
            Rhythm::Arpeggio => "Arpegio",
            Rhythm::Ballad => "Balada",
            Rhythm::WalkingBass => "Bajo caminante",
        }
    }

    /// The strikes of one bar played on a bare list of notes, the lowest first, for what has no strings; on a fretted instrument
    /// [`super::bar_of`] plays it on the chord's shape.
    pub fn bar(self, voicing: &[i32]) -> Vec<RhythmStrike> {
        let Some(&bass) = voicing.first() else {
            return Vec::new();
        };
        let upper: Vec<i32> = if voicing.len() > 1 { voicing[1..].to_vec() } else { voicing.to_vec() };
        let strike = |beat: f64, length: f64, pitches: &[i32]| RhythmStrike { beat, length, pitches: pitches.to_vec() };
        match self {
            Rhythm::Strum => rolled(0.0, 2.0, voicing).chain(rolled(2.0, 2.0, voicing)).collect(),
            Rhythm::UpAndDown => {
                let reversed: Vec<i32> = upper.iter().rev().copied().collect();
                (0..BEATS).flat_map(|beat| rolled(beat as f64, 0.5, voicing).chain(rolled(beat as f64 + 0.5, 0.5, &reversed)).collect::<Vec<_>>()).collect()
            }
            Rhythm::Bolero => vec![
                strike(0.0, 1.0, &[bass]),
                strike(1.0, 0.5, &upper),
                strike(1.5, 0.5, &upper),
                strike(2.0, 1.0, &[bass + 7]),
                strike(3.0, 0.5, &upper),
                strike(3.5, 0.5, &upper),
            ],
            Rhythm::Arpeggio => {
                let climb: Vec<i32> = std::iter::once(bass).chain(upper.iter().copied()).collect();
                let mut wave = climb.clone();
                wave.extend(climb.iter().rev().skip(1).take(climb.len().saturating_sub(2)));
                (0..BEATS * 2).map(|eighth| strike(eighth as f64 * 0.5, (BEATS as f64 - eighth as f64 * 0.5).min(1.0), &[wave[eighth % wave.len()]])).collect()
            }
            Rhythm::Ballad => std::iter::once(strike(0.0, BEATS as f64, &[bass])).chain((0..BEATS).map(|beat| strike(beat as f64, 1.0, &upper))).collect(),
            Rhythm::WalkingBass => {
                // The root, the chord's second and third notes an octave down, and a step back towards the root.
                let second = upper.get(1).copied().unwrap_or(upper[0]) - 12;
                let third = upper.get(2).copied().unwrap_or(upper[upper.len() - 1]) - 12;
                [bass, second, third, bass + 11].iter().enumerate().map(|(beat, &pitch)| strike(beat as f64, 1.0, &[pitch])).collect()
            }
        }
    }
}
