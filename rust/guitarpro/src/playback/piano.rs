// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A key of a piano: its fundamental and a few harmonics, the higher the softer and the shorter lived, struck at once and left to
//! fade, the low keys more slowly than the high ones.

use std::f64::consts::TAU;

use super::plucked::PitchCurve;
use super::voice::Source;
use super::Muting;

const LOUDNESS: [f64; 5] = [1.0, 0.45, 0.22, 0.12, 0.06];
const MIDDLE_C: f64 = 60.0;
const MIDDLE_HALF_LIFE_SECONDS: f64 = 1.1;
const MUTED_HALF_LIFE_SECONDS: f64 = 0.1;
const ATTACK_SECONDS: f64 = 0.004;
const LEVEL: f64 = 0.55;

pub(super) struct PianoKey {
    frequency: f64,
    sample_rate: f64,
    /// The harmonics the output can hold, each with how loud it is now and what is left of it a frame later.
    harmonics: Vec<(f64, f64)>,
    attack: u64,
    turn: f64,
    curve: Option<PitchCurve>,
}

impl PianoKey {
    pub(super) fn new(frequency: f64, pitch: i32, sample_rate: f64, muting: Muting, curve: Option<PitchCurve>) -> PianoKey {
        let half_life = if muting == Muting::None { MIDDLE_HALF_LIFE_SECONDS * 2f64.powf((MIDDLE_C - pitch as f64) / 24.0) } else { MUTED_HALF_LIFE_SECONDS };
        let harmonics = LOUDNESS
            .iter()
            .enumerate()
            .filter(|(index, _)| frequency * ((index + 1) as f64) < sample_rate / 2.0)
            .map(|(index, &loudness)| (loudness, 0.5f64.powf((index + 1) as f64 / (half_life * sample_rate))))
            .collect();
        PianoKey { frequency, sample_rate, harmonics, attack: ((sample_rate * ATTACK_SECONDS) as u64).max(1), turn: 0.0, curve }
    }
}

impl Source for PianoKey {
    fn next(&mut self, age: u64) -> f32 {
        let mut sum = 0.0;
        for (index, (loudness, decay)) in self.harmonics.iter_mut().enumerate() {
            sum += (self.turn * (index + 1) as f64).sin() * *loudness;
            *loudness *= *decay;
        }
        let bend = self.curve.as_mut().map_or(1.0, |curve| 2f64.powf(curve.semitones_at(age) / 12.0));
        self.turn += TAU * self.frequency * bend / self.sample_rate;
        let attack = if age < self.attack { age as f64 / self.attack as f64 } else { 1.0 };
        (sum * attack * LEVEL) as f32
    }
}
