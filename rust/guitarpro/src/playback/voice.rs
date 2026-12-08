// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! Something that sounds for a while: a string, a key of a piano, a drum.

const RELEASE_SECONDS: f64 = 0.04;

/// What makes the samples of a voice.
pub(super) trait Source: Send {
    /// The sample `age` frames after it started; called once for each, in order.
    fn next(&mut self, age: u64) -> f32;
}

/// A source that rings for `sustain` frames and is then let go over a short fade, so that its end does not click.
pub(super) struct Voice {
    source: Box<dyn Source>,
    age: u64,
    sustain: u64,
    release: u64,
    gain: f32,
}

impl Voice {
    pub(super) fn new(source: impl Source + 'static, sustain: u64, sample_rate: f64, gain: f32) -> Voice {
        Voice { source: Box::new(source), age: 0, sustain, release: ((sample_rate * RELEASE_SECONDS) as u64).max(1), gain }
    }

    pub(super) fn is_finished(&self) -> bool {
        self.age >= self.sustain + self.release
    }

    pub(super) fn mix_into(&mut self, out: &mut [f32]) {
        for slot in out.iter_mut() {
            if self.is_finished() {
                break;
            }
            let sound = self.source.next(self.age);
            let fade = if self.age < self.sustain { 1.0 } else { 1.0 - (self.age - self.sustain) as f32 / self.release as f32 };
            *slot += sound * fade * self.gain;
            self.age += 1;
        }
    }
}

/// A seeded source of noise, so that the same score sounds the same every time.
pub(super) struct Noise(u64);

impl Noise {
    pub(super) fn new(seed: u64) -> Noise {
        Noise(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15) | 1)
    }

    /// A number from 0 up to 1.
    pub(super) fn next(&mut self) -> f32 {
        self.0 ^= self.0 << 13;
        self.0 ^= self.0 >> 7;
        self.0 ^= self.0 << 17;
        (self.0 >> 40) as f32 / (1u64 << 24) as f32
    }
}
