// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! One plucked string, the tone of each instrument that has them, and the way a pitch moves while a note rings.

use std::f64::consts::TAU;

use super::voice::{Noise, Source};
use super::{Muting, PlayedNote};
use crate::model::TrackSound;

const PALM_HALF_LIFE_SECONDS: f64 = 0.12;
const DEAD_HALF_LIFE_SECONDS: f64 = 0.02;
const MUTED_SMOOTHING: f32 = 0.7;
const TREMOLO_HERTZ: f64 = 6.0;
/// The half sample the averaging filter holds each trip round the line.
const AVERAGING_DELAY: f64 = 0.5;
const MIN_DELAY: f64 = 2.0;
const PLUCK_GAIN: f32 = 0.9;
const VIBRATO_DEPTH: f64 = 0.35;
const VIBRATO_HERTZ: f64 = 5.5;

/// The pitch of a note that moves while it rings, in frames of the output: its slides and bends follow the speed the score is played
/// at, and its vibrato wavers as fast as a hand does whatever the speed.
pub(super) struct PitchCurve {
    points: Vec<(u64, f64)>,
    vibratos: Vec<(u64, u64)>,
    sample_rate: f64,
    next: usize,
}

impl PitchCurve {
    /// The curve of `note`, none for one whose pitch stays where it was struck.
    pub(super) fn of(note: &PlayedNote, sample_rate: f64, frames_per_ms: f64) -> Option<PitchCurve> {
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
    pub(super) fn semitones_at(&mut self, frame: u64) -> f64 {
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
            base + VIBRATO_DEPTH * (TAU * VIBRATO_HERTZ * frame as f64 / self.sample_rate).sin()
        } else {
            base
        }
    }
}

/// What tells the strings of one instrument from those of another: how much of the pluck's noise is smoothed away, how long it takes
/// to fade to half, how much of the high end is taken off what is heard (`warmth`), how hard it drives an amplifier, how deep its
/// loudness trembles, and how loud it is.
#[derive(Debug, Clone, Copy)]
pub(super) struct StringTone {
    smoothing: f32,
    half_life: f64,
    level: f32,
    warmth: f32,
    drive: f32,
    tremolo: f32,
}

impl StringTone {
    /// A piano has no strings plucked; asked for, it is answered as a steel guitar.
    pub(super) fn of(sound: TrackSound) -> StringTone {
        let steel = StringTone { smoothing: 0.5, half_life: 1.5, level: 1.0, warmth: 0.0, drive: 0.0, tremolo: 0.0 };
        let clean = StringTone { smoothing: 0.6, half_life: 2.4, level: 1.1, warmth: 0.35, ..steel };
        match sound {
            TrackSound::Nylon => StringTone { smoothing: 0.72, half_life: 1.0, level: 1.25, ..steel },
            TrackSound::Steel | TrackSound::Piano => steel,
            TrackSound::Clean => clean,
            TrackSound::TwelveString => StringTone { level: 0.7, ..steel },
            TrackSound::Tremolo => StringTone { tremolo: 0.7, level: 1.3, ..clean },
            TrackSound::Overdrive => StringTone { smoothing: 0.55, half_life: 3.0, level: 0.42, warmth: 0.3, drive: 7.0, ..steel },
            TrackSound::Bass => StringTone { smoothing: 0.85, half_life: 2.2, level: 1.8, ..steel },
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
    sample_rate: f64,
    tone: StringTone,
    warmed: f32,
    curve: Option<PitchCurve>,
    /// The two samples of the string a moving pitch is read between, and how far from the first.
    current: f32,
    following: f32,
    phase: f64,
}

impl PluckedString {
    pub(super) fn new(frequency: f64, sample_rate: f64, muting: Muting, curve: Option<PitchCurve>, tone: StringTone, seed: u64) -> PluckedString {
        let delay = (sample_rate / frequency - AVERAGING_DELAY).max(MIN_DELAY);
        let length = delay.floor() as usize;
        let fraction = delay - length as f64;
        let half_life = match muting {
            Muting::None => tone.half_life,
            Muting::Palm => PALM_HALF_LIFE_SECONDS,
            Muting::Dead => DEAD_HALF_LIFE_SECONDS,
        };
        // The hand on a muted string takes the brightness of the pluck, and the noise kept is what is left of it.
        let kept = if muting == Muting::None { tone.smoothing } else { tone.smoothing.max(MUTED_SMOOTHING) };
        let mut random = Noise::new(seed);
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
            sample_rate,
            tone,
            warmed: 0.0,
            curve,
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
    fn bent(&mut self, age: u64) -> f32 {
        let sound = self.current + (self.following - self.current) * self.phase as f32;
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

impl Source for PluckedString {
    fn next(&mut self, age: u64) -> f32 {
        let mut sound = if self.curve.is_some() { self.bent(age) } else { self.vibrate() };
        let tone = self.tone;
        if tone.warmth > 0.0 {
            self.warmed += (sound - self.warmed) * (1.0 - tone.warmth);
            sound = self.warmed;
        }
        if tone.drive > 0.0 {
            sound = (sound * tone.drive).tanh();
        }
        if tone.tremolo > 0.0 {
            sound *= 1.0 - tone.tremolo * (0.5 - 0.5 * (TAU * TREMOLO_HERTZ * age as f64 / self.sample_rate).cos() as f32);
        }
        sound * tone.level
    }
}
