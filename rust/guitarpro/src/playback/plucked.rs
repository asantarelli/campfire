// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! One plucked string and the way its pitch moves while it rings.

use super::{Muting, PlayedNote};

const A4_PITCH: i32 = 69;
const HALF_LIFE_SECONDS: f64 = 1.5;
const PALM_HALF_LIFE_SECONDS: f64 = 0.12;
const DEAD_HALF_LIFE_SECONDS: f64 = 0.02;
const SMOOTHING: f32 = 0.5;
const MUTED_SMOOTHING: f32 = 0.7;
const RELEASE_SECONDS: f64 = 0.04;
/// The half sample the averaging filter holds each trip round the line.
const AVERAGING_DELAY: f64 = 0.5;
const MIN_DELAY: f64 = 2.0;
const PLUCK_GAIN: f32 = 0.9;
const MIN_SUSTAIN_FRAMES: u64 = 64;
const VIBRATO_DEPTH: f64 = 0.35;
const VIBRATO_HERTZ: f64 = 5.5;

/// The pitch of a note that moves while it rings, in frames of the output: its slides and bends follow the speed the score is played
/// at, and its vibrato wavers as fast as a hand does whatever the speed.
struct PitchCurve {
    points: Vec<(u64, f64)>,
    vibratos: Vec<(u64, u64)>,
    sample_rate: f64,
    next: usize,
}

impl PitchCurve {
    /// The curve of `note`, none for one whose pitch stays where it was struck.
    fn of(note: &PlayedNote, sample_rate: f64, frames_per_ms: f64) -> Option<PitchCurve> {
        if note.slides.is_empty() && note.vibratos.is_empty() {
            return None;
        }
        Some(PitchCurve {
            points: note.slides.iter().map(|point| ((point.ms * frames_per_ms) as u64, point.semitones)).collect(),
            vibratos: note.vibratos.iter().map(|span| ((span.from_ms * frames_per_ms) as u64, (span.to_ms * frames_per_ms) as u64)).collect(),
            sample_rate,
            next: 0,
        })
    }

    /// The semitones over the struck pitch at `frame`, which must not go back from one call to the next.
    fn semitones_at(&mut self, frame: u64) -> f64 {
        while self.next < self.points.len() && self.points[self.next].0 <= frame {
            self.next += 1;
        }
        let base = if self.points.is_empty() {
            0.0
        } else if self.next == 0 {
            self.points[0].1
        } else if self.next == self.points.len() {
            self.points[self.next - 1].1
        } else {
            let ((from, low), (to, high)) = (self.points[self.next - 1], self.points[self.next]);
            low + (high - low) * ((frame - from) as f64 / (to - from) as f64)
        };
        if self.vibratos.iter().any(|&(from, to)| frame >= from && frame < to) {
            base + VIBRATO_DEPTH * (std::f64::consts::TAU * VIBRATO_HERTZ * frame as f64 / self.sample_rate).sin()
        } else {
            base
        }
    }
}

/// One plucked string, by the Karplus-Strong method: a burst of noise goes round a delay line as long as one period of the note, and an
/// averaging filter takes a little of the high end off each time round. The line is a whole number of samples and an all-pass filter makes
/// up the fraction, so that a high note is not out of tune.
///
/// A muted string starts duller and dies sooner. One whose pitch moves is read faster or slower than it vibrates.
pub(super) struct PluckedString {
    line: Vec<f32>,
    index: usize,
    decay: f32,
    tuning: f32,
    previous: f32,
    all_pass_in: f32,
    all_pass_out: f32,
    age: u64,
    sustain: u64,
    release: u64,
    gain: f32,
    curve: Option<PitchCurve>,
    /// The two samples of the string a moving pitch is read between, and how far from the first.
    current: f32,
    following: f32,
    phase: f64,
}

impl PluckedString {
    pub(super) fn new(note: &PlayedNote, sample_rate: f64, frames_per_ms: f64, seed: u64) -> PluckedString {
        let frequency = 440.0 * 2f64.powf((note.pitch - A4_PITCH) as f64 / 12.0);
        let delay = (sample_rate / frequency - AVERAGING_DELAY).max(MIN_DELAY);
        let length = delay.floor() as usize;
        let fraction = delay - length as f64;
        let half_life = match note.muting {
            Muting::None => HALF_LIFE_SECONDS,
            Muting::Palm => PALM_HALF_LIFE_SECONDS,
            Muting::Dead => DEAD_HALF_LIFE_SECONDS,
        };
        // The hand on a muted string takes the brightness of the pluck, and the noise kept is what is left of it.
        let kept = if note.muting == Muting::None { SMOOTHING } else { MUTED_SMOOTHING };
        let mut random = Noise(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15) | 1);
        let mut last = 0.0f32;
        // Smoothed, so that the pluck is a soft one rather than a hiss.
        let line = (0..length)
            .map(|_| {
                last = kept * last + (1.0 - kept) * (random.next() * 2.0 - 1.0);
                last * PLUCK_GAIN
            })
            .collect();
        let mut string = PluckedString {
            line,
            index: 0,
            decay: 0.5f64.powf(1.0 / (frequency * half_life)) as f32,
            tuning: ((1.0 - fraction) / (1.0 + fraction)) as f32,
            previous: 0.0,
            all_pass_in: 0.0,
            all_pass_out: 0.0,
            age: 0,
            sustain: ((note.duration_ms * frames_per_ms).round() as u64).max(MIN_SUSTAIN_FRAMES),
            release: ((sample_rate * RELEASE_SECONDS) as u64).max(1),
            gain: note.gain,
            curve: PitchCurve::of(note, sample_rate, frames_per_ms),
            current: 0.0,
            following: 0.0,
            phase: 0.0,
        };
        if string.curve.is_some() {
            string.current = string.vibrate();
            string.following = string.vibrate();
        }
        string
    }

    pub(super) fn is_finished(&self) -> bool {
        self.age >= self.sustain + self.release
    }

    pub(super) fn mix_into(&mut self, out: &mut [f32]) {
        for slot in out.iter_mut() {
            if self.is_finished() {
                break;
            }
            let sound = if self.curve.is_some() { self.bent() } else { self.vibrate() };
            // Let go of the string over a short fade so that the end of a note does not click.
            let fade = if self.age < self.sustain { 1.0 } else { 1.0 - (self.age - self.sustain) as f32 / self.release as f32 };
            *slot += sound * fade * self.gain;
            self.age += 1;
        }
    }

    /// The next sample of the string as it was struck.
    fn vibrate(&mut self) -> f32 {
        let sound = self.line[self.index];
        let averaged = (sound + self.previous) * 0.5 * self.decay;
        self.previous = sound;
        let tuned = self.tuning * averaged + self.all_pass_in - self.tuning * self.all_pass_out;
        self.all_pass_in = averaged;
        self.all_pass_out = tuned;
        self.line[self.index] = tuned;
        self.index = if self.index + 1 == self.line.len() { 0 } else { self.index + 1 };
        sound
    }

    /// The next sample of the string taken where its curve has its pitch: read faster it is higher.
    fn bent(&mut self) -> f32 {
        let sound = self.current + (self.following - self.current) * self.phase as f32;
        let age = self.age;
        let semitones = self.curve.as_mut().map_or(0.0, |curve| curve.semitones_at(age));
        self.phase += 2f64.powf(semitones / 12.0);
        while self.phase >= 1.0 {
            self.current = self.following;
            self.following = self.vibrate();
            self.phase -= 1.0;
        }
        sound
    }
}

/// A seeded source of noise, so that the same score sounds the same every time.
struct Noise(u64);

impl Noise {
    fn next(&mut self) -> f32 {
        self.0 ^= self.0 << 13;
        self.0 ^= self.0 >> 7;
        self.0 ^= self.0 << 17;
        (self.0 >> 40) as f32 / (1u64 << 24) as f32
    }
}
