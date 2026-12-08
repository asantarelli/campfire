// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The drum kit, synthesized, and the rhythms of the drum machine.

use std::f64::consts::TAU;

use super::voice::{Noise, Source};
use crate::model::QUARTER_TICKS;

/// A piece of the drum kit.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum Drum {
    Kick,
    Snare,
    Rim,
    ClosedHat,
    OpenHat,
    LowTom,
    HighTom,
    Crash,
    Ride,
}

impl Drum {
    pub const ALL: [Drum; 9] = [Drum::Kick, Drum::Snare, Drum::Rim, Drum::ClosedHat, Drum::OpenHat, Drum::LowTom, Drum::HighTom, Drum::Crash, Drum::Ride];

    /// The piece nearest to the drum a General MIDI percussion key names; a click on the rim for the small percussion.
    pub fn of_midi(key: i32) -> Drum {
        match key {
            35 | 36 => Drum::Kick,
            38..=40 => Drum::Snare,
            41 | 43 | 45 => Drum::LowTom,
            47 | 48 | 50 => Drum::HighTom,
            42 | 44 => Drum::ClosedHat,
            46 => Drum::OpenHat,
            49 | 52 | 55 | 57 => Drum::Crash,
            51 | 53 | 59 => Drum::Ride,
            _ => Drum::Rim,
        }
    }

    /// How long a stroke on it is heard for.
    pub(super) fn seconds(self) -> f64 {
        match self {
            Drum::Rim | Drum::ClosedHat => 0.1,
            Drum::Snare => 0.3,
            Drum::Kick | Drum::OpenHat => 0.45,
            Drum::LowTom | Drum::HighTom => 0.6,
            Drum::Ride => 1.0,
            Drum::Crash => 1.6,
        }
    }
}

/// A stroke to sound, `start_ms` into the score.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct PlayedHit {
    pub start_ms: f64,
    pub drum: Drum,
    pub gain: f32,
}

/// A stroke on a piece of the kit: tones that fall in pitch for the skins, and noise with the low end taken off for the metals.
pub(super) struct DrumVoice {
    drum: Drum,
    sample_rate: f64,
    noise: Noise,
    turn: f64,
    before: f32,
}

impl DrumVoice {
    pub(super) fn new(drum: Drum, sample_rate: f64, seed: u64) -> DrumVoice {
        DrumVoice { drum, sample_rate, noise: Noise::new(seed), turn: 0.0, before: 0.0 }
    }

    /// A tone that starts at `from` hertz and settles on `to`, as a struck skin does.
    fn skin(&mut self, seconds: f64, from: f64, to: f64, fall: f64) -> f32 {
        self.turn += TAU * (to + (from - to) * (-seconds / fall).exp()) / self.sample_rate;
        self.turn.sin() as f32
    }

    fn noise(&mut self) -> f32 {
        let noise = self.noise.next() * 2.0 - 1.0;
        let high = (noise - self.before) * 0.7;
        self.before = noise;
        high
    }
}

impl Source for DrumVoice {
    fn next(&mut self, age: u64) -> f32 {
        let seconds = age as f64 / self.sample_rate;
        let fade = |over: f64| (-seconds / over).exp() as f32;
        let tone = |hertz: f64| (TAU * hertz * seconds).sin() as f32;
        match self.drum {
            Drum::Kick => self.skin(seconds, 138.0, 48.0, 0.03) * fade(0.12) * 1.8,
            Drum::Snare => self.noise() * fade(0.07) * 0.6 + tone(190.0) * fade(0.05) * 0.6,
            Drum::Rim => tone(820.0) * fade(0.012) * 0.9 + self.noise() * fade(0.006) * 0.4,
            Drum::ClosedHat => self.noise() * fade(0.018) * 0.45,
            Drum::OpenHat => self.noise() * fade(0.12) * 0.35,
            Drum::LowTom => self.skin(seconds, 125.0, 88.0, 0.05) * fade(0.18) * 1.3,
            Drum::HighTom => self.skin(seconds, 205.0, 150.0, 0.05) * fade(0.14) * 1.1,
            Drum::Crash => self.noise() * fade(0.45) * 0.35,
            Drum::Ride => self.noise() * fade(0.2) * 0.15 + (tone(3100.0) + tone(4300.0)) * fade(0.3) * 0.08,
        }
    }
}

/// A rhythm of the drum machine: a bar of strokes played under every measure of a score, at its tempo. A measure longer than the bar
/// goes round it again, and a shorter one cuts it short.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DrumRhythm {
    Rock,
    Ballad,
    Pop,
    Shuffle,
    Funk,
    Reggae,
    Bossa,
    Cumbia,
    Waltz,
    SixEight,
}

/// How hard the strokes of a rhythm are struck: the accented and the soft ones.
const STRONG: f32 = 1.0;
const SOFT: f32 = 0.5;

impl DrumRhythm {
    pub const ALL: [DrumRhythm; 10] = [
        DrumRhythm::Rock,
        DrumRhythm::Ballad,
        DrumRhythm::Pop,
        DrumRhythm::Shuffle,
        DrumRhythm::Funk,
        DrumRhythm::Reggae,
        DrumRhythm::Bossa,
        DrumRhythm::Cumbia,
        DrumRhythm::Waltz,
        DrumRhythm::SixEight,
    ];

    /// How many quarters its bar lasts, and for each piece a mark for every step of it: `x` a stroke, `o` a soft one, a point none.
    fn bar(self) -> (u32, [(Drum, &'static str); 3]) {
        use Drum::{ClosedHat, Kick, LowTom, OpenHat, Rim, Snare};
        match self {
            DrumRhythm::Rock => (4, [(Kick, "x.......x.x....."), (Snare, "....x.......x..."), (ClosedHat, "x.o.x.o.x.o.x.o.")]),
            DrumRhythm::Ballad => (4, [(Kick, "x.........o....."), (Rim, "....x.......x..."), (ClosedHat, "o.o.o.o.o.o.o.o.")]),
            DrumRhythm::Pop => (4, [(Kick, "x...x...x...x..."), (Snare, "....x.......x..."), (OpenHat, "..o...o...o...o.")]),
            // Twelve steps: each beat in three, the middle one left out.
            DrumRhythm::Shuffle => (4, [(Kick, "x.....x....."), (Snare, "...x.....x.."), (ClosedHat, "x.ox.ox.ox.o")]),
            DrumRhythm::Funk => (4, [(Kick, "x..o......x..o.."), (Snare, "....x..o.o..x..."), (ClosedHat, "xoooxoooxoooxooo")]),
            DrumRhythm::Reggae => (4, [(Kick, "........x......."), (Rim, "........x......."), (ClosedHat, "..x...x...x...x.")]),
            DrumRhythm::Bossa => (4, [(Kick, "x..ox..ox..ox..o"), (Rim, "x..x..x...x..x.."), (ClosedHat, "oooooooooooooooo")]),
            DrumRhythm::Cumbia => (4, [(Kick, "x.......x......."), (Rim, "....x.......x..."), (ClosedHat, "x.ooo.ooo.ooo.oo")]),
            DrumRhythm::Waltz => (3, [(Kick, "x..........."), (Snare, "....o...o..."), (ClosedHat, "x...o...o...")]),
            // Six eighths against three quarters, as the dances of the north of Argentina count them.
            DrumRhythm::SixEight => (3, [(LowTom, "....x...x..."), (Rim, "x.....x....."), (ClosedHat, "x.o.o.x.o.o.")]),
        }
    }

    /// The strokes of a measure of `length` ticks, in time order: where each is, on what, and how hard.
    pub fn strokes(self, length: u32) -> Vec<(u32, Drum, f32)> {
        let (quarters, parts) = self.bar();
        let bar = quarters * QUARTER_TICKS;
        let mut strokes = Vec::new();
        for from in (0..length).step_by(bar as usize) {
            for (drum, pattern) in parts {
                let step = bar / pattern.len() as u32;
                for (index, mark) in pattern.chars().enumerate() {
                    let tick = from + index as u32 * step;
                    if mark != '.' && tick < length {
                        strokes.push((tick, drum, if mark == 'x' { STRONG } else { SOFT }));
                    }
                }
            }
        }
        strokes.sort_by_key(|stroke| stroke.0);
        strokes
    }
}
