// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A track of a score in time, and the sound of it: the order the measures are played in with their repeats and endings written out,
//! the notes with their pitch and when they start and end, and a synthesizer of plucked strings that plays them as samples.
//!
//! Nothing here knows an audio device; whoever has one asks the [`Synth`] for blocks of samples. Bends, slides, vibrato and the other
//! effects are not played, a dead note is silent, a tied note lengthens the note it is tied to, and a note rings for its written length at
//! the tempo it starts in.

use std::collections::HashMap;

use crate::model::{BeatStatus, MeasureHeader, NoteKind, Score, QUARTER_TICKS};

/// A damaged file cannot make the order endless.
const MAX_MEASURES: usize = 20_000;
const DEFAULT_BPM: u32 = 120;

/// The index of each measure played, in turn. A repeat that opens at a measure and closes at a later one is played as many times as the
/// closing measure says; a measure that belongs to some of the endings is skipped on the passes it does not belong to, and a repeat with
/// no opening goes back to the start of the score, or to where the one before it ended.
pub fn play_order(headers: &[MeasureHeader]) -> Vec<usize> {
    let mut order = Vec::with_capacity(headers.len());
    let (mut index, mut start, mut pass) = (0usize, 0usize, 1i32);
    while index < headers.len() && order.len() < MAX_MEASURES {
        let header = &headers[index];
        if header.is_repeat_open {
            start = index;
        }
        let endings = header.repeat_alternative as u32;
        if endings != 0 && endings & (1u32 << (pass - 1).clamp(0, 30)) == 0 {
            index += 1;
            continue;
        }
        order.push(index);
        if header.repeat_close > pass {
            pass += 1;
            index = start;
            continue;
        }
        if header.repeat_close > -1 {
            pass = 1;
            start = index + 1;
        }
        index += 1;
    }
    order
}

/// A note to sound: when it starts and how long it rings, in milliseconds at the score's own tempo, and the MIDI pitch it has.
#[derive(Debug, Clone, PartialEq)]
pub struct PlayedNote {
    pub start_ms: f64,
    pub duration_ms: f64,
    pub pitch: i32,
    /// The string it is played on, 1 being the highest.
    pub string: u8,
}

/// One pass over a measure: a measure inside a repeat is played more than once, and each pass has its own times.
#[derive(Debug, Clone, PartialEq)]
pub struct PlayedMeasure {
    /// The measure of the score, from 0.
    pub index: usize,
    pub start_ms: f64,
    pub end_ms: f64,
    /// The tempo it starts at, in beats a minute.
    pub bpm: u32,
    /// How long the measure lasts, in ticks.
    pub length_ticks: u32,
}

/// A place in the score: a measure, from 0, and how far through it, from 0 to 1.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Cursor {
    pub measure: usize,
    pub fraction: f64,
    /// The same in ticks, which follows the beats.
    pub tick: f64,
}

/// A beat of the track, for a cursor to stop on: how far into the pass over its measure it is, in ticks, and when it sounds.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct PlayedBeat {
    pub position: usize,
    pub tick: u32,
    pub start_ms: f64,
}

/// A click of the metronome that counts the score, `start_ms` into it.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct PlayedClick {
    pub start_ms: f64,
    pub is_accent: bool,
}

/// A track of a score laid out in time, repeats written out.
#[derive(Debug, Clone, PartialEq, Default)]
pub struct Playback {
    pub notes: Vec<PlayedNote>,
    pub measures: Vec<PlayedMeasure>,
    /// The beats of the track, by pass over a measure and tick.
    pub beats: Vec<PlayedBeat>,
    /// The clicks of a metronome that counts the score: every beat of every measure, the first of each accented.
    pub clicks: Vec<PlayedClick>,
}

impl Playback {
    pub fn duration_ms(&self) -> f64 {
        self.measures.last().map_or(0.0, |measure| measure.end_ms)
    }

    /// When the beat `tick` ticks into the measure `index` of the score is first heard; the start of the score where it never is.
    pub fn millis_of(&self, index: usize, tick: u32) -> f64 {
        let Some(position) = self.measures.iter().position(|measure| measure.index == index) else { return 0.0 };
        self.beats.iter().find(|beat| beat.position == position && beat.tick == tick).map_or(self.measures[position].start_ms, |beat| beat.start_ms)
    }

    /// The pass over a measure that `ms` falls in: the last one when it is past the end, the first when it is before it.
    pub fn position_at(&self, ms: f64) -> usize {
        self.measures.partition_point(|measure| measure.start_ms <= ms).saturating_sub(1)
    }

    /// Where on the page `ms` is, or `None` for a track with no measures.
    pub fn cursor_at(&self, ms: f64) -> Option<Cursor> {
        let position = self.position_at(ms);
        let measure = self.measures.get(position)?;
        let length = measure.end_ms - measure.start_ms;
        let fraction = if length <= 0.0 { 0.0 } else { ((ms - measure.start_ms) / length).clamp(0.0, 1.0) };
        Some(Cursor { measure: measure.index, fraction, tick: self.tick_at(position, measure, ms) })
    }

    /// The ticks into a pass over a measure that `ms` is, between the beats it is between.
    fn tick_at(&self, position: usize, measure: &PlayedMeasure, ms: f64) -> f64 {
        let length = measure.length_ticks as f64;
        let first = self.beats.partition_point(|beat| beat.position < position);
        let mut anchors: Vec<(f64, f64)> = vec![(0.0, measure.start_ms)];
        anchors.extend(self.beats[first..].iter().take_while(|beat| beat.position == position).filter(|beat| beat.tick > 0 && (beat.tick as f64) < length).map(|beat| (beat.tick as f64, beat.start_ms)));
        anchors.push((length, measure.end_ms));
        let next = anchors.iter().position(|(_, at)| *at > ms).map_or(anchors.len() - 1, |index| index.max(1));
        let ((from_tick, from_ms), (to_tick, to_ms)) = (anchors[next - 1], anchors[next]);
        if to_ms <= from_ms {
            from_tick
        } else {
            from_tick + (to_tick - from_tick) * ((ms - from_ms) / (to_ms - from_ms)).clamp(0.0, 1.0)
        }
    }
}

/// The tempo through one measure, which starts at `start_bpm` and moves to each change as the ticks reach it.
struct MeasureTiming<'a> {
    start_bpm: u32,
    changes: &'a [(u32, u32)],
}

impl MeasureTiming<'_> {
    fn bpm_at(&self, tick: u32) -> u32 {
        self.changes.iter().rev().find(|(at, _)| *at <= tick).map_or(self.start_bpm, |(_, bpm)| *bpm)
    }

    fn ms_per_tick_at(&self, tick: u32) -> f64 {
        ms_per_tick(self.bpm_at(tick))
    }

    fn ms_at(&self, tick: u32) -> f64 {
        let (mut ms, mut from, mut bpm) = (0.0, 0u32, self.start_bpm);
        for &(at, to) in self.changes {
            if at >= tick {
                break;
            }
            ms += (at - from) as f64 * ms_per_tick(bpm);
            from = at;
            bpm = to;
        }
        ms + (tick - from) as f64 * ms_per_tick(bpm)
    }
}

fn ms_per_tick(bpm: u32) -> f64 {
    60_000.0 / (bpm.max(1) as f64 * QUARTER_TICKS as f64)
}

/// The tempo each measure changes to and where, from whichever track says it: the tempo belongs to the score, not to a track.
fn tempo_changes(score: &Score) -> Vec<Vec<(u32, u32)>> {
    let mut result: Vec<Vec<(u32, u32)>> = vec![Vec::new(); score.headers.len()];
    for track in &score.tracks {
        for (index, measure) in track.measures.iter().enumerate() {
            let Some(header) = score.headers.get(index) else { continue };
            for beat in measure.voices.iter().flatten() {
                if let Some(tempo) = beat.tempo.filter(|tempo| *tempo > 0) {
                    result[index].push((beat.start.saturating_sub(header.start), tempo as u32));
                }
            }
        }
    }
    for list in &mut result {
        list.sort_by_key(|(tick, _)| *tick);
        list.dedup_by_key(|(tick, _)| *tick);
    }
    result
}

/// Turns one track of a score into notes in time.
pub fn timeline(score: &Score, track_index: usize) -> Playback {
    timeline_of(score, track_index, &[track_index])
}

/// Turns the `heard` tracks of a score into notes in time that sound together; the beats a cursor stops on are those of the track at
/// `track_index`.
pub fn timeline_of(score: &Score, track_index: usize, heard: &[usize]) -> Playback {
    let changes = tempo_changes(score);
    let mut measures: Vec<PlayedMeasure> = Vec::new();
    let mut notes: Vec<PlayedNote> = Vec::new();
    let mut beats: Vec<PlayedBeat> = Vec::new();
    let mut clicks: Vec<PlayedClick> = Vec::new();
    // The note still ringing on each string of each track, which a tie lengthens.
    let mut held: HashMap<(usize, u8), usize> = HashMap::new();
    let mut bpm = u32::try_from(score.tempo).ok().filter(|tempo| *tempo > 0).unwrap_or(DEFAULT_BPM);
    let mut clock = 0.0;
    for index in play_order(&score.headers) {
        let header = &score.headers[index];
        let timing = MeasureTiming { start_bpm: bpm, changes: &changes[index] };
        let length = header.length();
        let position = measures.len();
        measures.push(PlayedMeasure { index, start_ms: clock, end_ms: clock + timing.ms_at(length), bpm: timing.bpm_at(0), length_ticks: length });
        let beat_ticks = QUARTER_TICKS * 4 / header.denominator.max(1) as u32;
        for count in 0..header.numerator as u32 {
            clicks.push(PlayedClick { start_ms: clock + timing.ms_at(count * beat_ticks), is_accent: count == 0 });
        }
        let written = score.tracks.get(track_index).filter(|track| !track.is_percussion);
        for beat in written.and_then(|track| track.measures.get(index)).and_then(|measure| measure.voices.first()).into_iter().flatten() {
            let tick = beat.start.saturating_sub(header.start).min(length);
            beats.push(PlayedBeat { position, tick, start_ms: clock + timing.ms_at(tick) });
        }
        for &number in heard {
            let Some(track) = score.tracks.get(number).filter(|track| !track.is_percussion) else { continue };
            let Some(measure) = track.measures.get(index) else { continue };
            for beat in measure.voices.iter().flatten().filter(|beat| beat.status == BeatStatus::Normal) {
                let tick = beat.start.saturating_sub(header.start).min(length);
                let start = clock + timing.ms_at(tick);
                let duration = beat.duration.ticks() as f64 * timing.ms_per_tick_at(tick);
                for note in &beat.notes {
                    let key = (number, note.string);
                    match (note.kind, held.get(&key).copied()) {
                        (NoteKind::Dead, _) => {
                            held.remove(&key);
                        }
                        (NoteKind::Tie, Some(ringing)) => notes[ringing].duration_ms += duration,
                        _ => {
                            let Some(open) = track.strings.get((note.string as usize).wrapping_sub(1)) else { continue };
                            notes.push(PlayedNote { start_ms: start, duration_ms: duration, pitch: open + track.capo + note.fret, string: note.string });
                            held.insert(key, notes.len() - 1);
                        }
                    }
                }
            }
        }
        clock = measures.last().map_or(clock, |measure| measure.end_ms);
        bpm = timing.bpm_at(length);
    }
    notes.sort_by(|a, b| a.start_ms.total_cmp(&b.start_ms));
    beats.sort_by_key(|beat| (beat.position, beat.tick));
    beats.dedup_by_key(|beat| (beat.position, beat.tick));
    Playback { notes, measures, beats, clicks }
}

const A4_PITCH: i32 = 69;
const HALF_LIFE_SECONDS: f64 = 1.5;
const RELEASE_SECONDS: f64 = 0.04;
/// The half sample the averaging filter holds each trip round the line.
const AVERAGING_DELAY: f64 = 0.5;
const MIN_DELAY: f64 = 2.0;
const PLUCK_GAIN: f32 = 0.9;
const MAX_VOICES: usize = 48;
const MIN_SUSTAIN_FRAMES: u64 = 64;
const VOICE_GAIN: f32 = 0.35;
const SOFT_LIMIT: f32 = 1.5;
const CLICK_SECONDS: f64 = 0.04;
const CLICK_DECAY_SECONDS: f64 = 0.008;
const CLICK_HERTZ: f64 = 1_000.0;
const ACCENT_HERTZ: f64 = 1_500.0;
const CLICK_GAIN: f32 = 0.5;
const MIN_SPEED: f64 = 0.1;
const MAX_SPEED: f64 = 4.0;

/// One plucked string, by the Karplus-Strong method: a burst of noise goes round a delay line as long as one period of the note, and an
/// averaging filter takes a little of the high end off each time round. The line is a whole number of samples and an all-pass filter makes
/// up the fraction, so that a high note is not out of tune.
struct PluckedString {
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
}

impl PluckedString {
    fn new(pitch: i32, sample_rate: f64, sustain: u64, seed: u64) -> PluckedString {
        let frequency = 440.0 * 2f64.powf((pitch - A4_PITCH) as f64 / 12.0);
        let delay = (sample_rate / frequency - AVERAGING_DELAY).max(MIN_DELAY);
        let length = delay.floor() as usize;
        let fraction = delay - length as f64;
        let mut random = Noise(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15) | 1);
        let mut last = 0.0f32;
        // Smoothed, so that the pluck is a soft one rather than a hiss.
        let line = (0..length)
            .map(|_| {
                last = 0.5 * (last + (random.next() * 2.0 - 1.0));
                last * PLUCK_GAIN
            })
            .collect();
        PluckedString {
            line,
            index: 0,
            decay: 0.5f64.powf(1.0 / (frequency * HALF_LIFE_SECONDS)) as f32,
            tuning: ((1.0 - fraction) / (1.0 + fraction)) as f32,
            previous: 0.0,
            all_pass_in: 0.0,
            all_pass_out: 0.0,
            age: 0,
            sustain,
            release: ((sample_rate * RELEASE_SECONDS) as u64).max(1),
        }
    }

    fn is_finished(&self) -> bool {
        self.age >= self.sustain + self.release
    }

    fn mix_into(&mut self, out: &mut [f32]) {
        for slot in out.iter_mut() {
            if self.is_finished() {
                break;
            }
            let sound = self.line[self.index];
            let averaged = (sound + self.previous) * 0.5 * self.decay;
            self.previous = sound;
            let tuned = self.tuning * averaged + self.all_pass_in - self.tuning * self.all_pass_out;
            self.all_pass_in = averaged;
            self.all_pass_out = tuned;
            self.line[self.index] = tuned;
            self.index = if self.index + 1 == self.line.len() { 0 } else { self.index + 1 };
            // Let go of the string over a short fade so that the end of a note does not click.
            let gain = if self.age < self.sustain { 1.0 } else { 1.0 - (self.age - self.sustain) as f32 / self.release as f32 };
            *slot += sound * gain;
            self.age += 1;
        }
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

/// Plays a [`Playback`] as mono samples, a block at a time, for whatever audio output there is. Every note is a plucked string started on
/// its exact frame, so the notes of a chord and the strings still ringing from the beat before all sound together. A speed of 0.5 plays at
/// half the tempo; the pitch does not change with it.
pub struct Synth {
    notes: Vec<PlayedNote>,
    starts: Vec<u64>,
    voices: Vec<PluckedString>,
    next: usize,
    position: u64,
    total_frames: u64,
    sample_rate: f64,
    frames_per_ms: f64,
    clicks: Vec<(u64, bool)>,
    next_click: usize,
    click_frames: u64,
    /// Whether a metronome counts the score along with it: a click on every beat, the first of each measure higher. Can change while it plays.
    pub click: bool,
}

impl Synth {
    pub fn new(playback: &Playback, sample_rate: u32, speed: f64) -> Synth {
        let frames_per_ms = sample_rate as f64 / 1000.0 / speed.clamp(MIN_SPEED, MAX_SPEED);
        Synth {
            starts: playback.notes.iter().map(|note| (note.start_ms * frames_per_ms).round() as u64).collect(),
            notes: playback.notes.clone(),
            voices: Vec::new(),
            next: 0,
            position: 0,
            total_frames: (playback.duration_ms() * frames_per_ms).round() as u64,
            sample_rate: sample_rate as f64,
            frames_per_ms,
            clicks: playback.clicks.iter().map(|click| ((click.start_ms * frames_per_ms).round() as u64, click.is_accent)).collect(),
            next_click: 0,
            click_frames: ((sample_rate as f64 * CLICK_SECONDS) as u64).max(1),
            click: false,
        }
    }

    /// Where the next block starts, in frames.
    pub fn position(&self) -> u64 {
        self.position
    }

    /// The length of the score, in frames, the strings still ringing at its end not counted.
    pub fn total_frames(&self) -> u64 {
        self.total_frames
    }

    /// How many milliseconds of the score's own time a number of frames is.
    pub fn ms_of(&self, frames: u64) -> f64 {
        frames as f64 / self.frames_per_ms
    }

    /// Whether the score has played out and the last string has gone quiet.
    pub fn is_finished(&self) -> bool {
        self.position >= self.total_frames && self.voices.is_empty()
    }

    /// Moves to `frame`; the notes already started are not played, and the ones still to start are.
    pub fn seek(&mut self, frame: u64) {
        self.voices.clear();
        self.position = frame;
        self.next = self.starts.iter().position(|start| *start >= frame).unwrap_or(self.starts.len());
        let click_frames = self.click_frames;
        self.next_click = self.clicks.iter().position(|(start, _)| *start + click_frames > frame).unwrap_or(self.clicks.len());
    }

    /// Fills `out` with the next of the score.
    pub fn render(&mut self, out: &mut [f32]) {
        out.iter_mut().for_each(|sample| *sample = 0.0);
        let count = out.len();
        let mut done = 0usize;
        while done < count {
            let frame = self.position + done as u64;
            while self.next < self.starts.len() && self.starts[self.next] <= frame {
                self.start(self.next);
                self.next += 1;
            }
            let stop = match self.starts.get(self.next) {
                Some(start) => count.min((*start - self.position) as usize),
                None => count,
            };
            for voice in &mut self.voices {
                voice.mix_into(&mut out[done..stop]);
            }
            self.voices.retain(|voice| !voice.is_finished());
            done = stop;
        }
        let with_click = self.click;
        for (offset, sample) in out.iter_mut().enumerate() {
            let click = if with_click { self.click_at(self.position + offset as u64) } else { 0.0 };
            *sample = soften(*sample * VOICE_GAIN + click);
        }
        self.position += count as u64;
    }

    /// The sound of the clicks that are ringing at `frame`: a short burst of a sine wave, fading at once.
    fn click_at(&mut self, frame: u64) -> f32 {
        let mut sum = 0.0f32;
        let mut index = self.next_click;
        while index < self.clicks.len() && self.clicks[index].0 <= frame {
            let (start, is_accent) = self.clicks[index];
            let age = frame - start;
            if age < self.click_frames {
                let pitch = if is_accent { ACCENT_HERTZ } else { CLICK_HERTZ };
                let seconds = age as f64 / self.sample_rate;
                sum += ((std::f64::consts::TAU * pitch * seconds).sin() * (-seconds / CLICK_DECAY_SECONDS).exp()) as f32 * CLICK_GAIN;
            }
            index += 1;
        }
        while self.next_click < self.clicks.len() && self.clicks[self.next_click].0 + self.click_frames <= frame {
            self.next_click += 1;
        }
        sum
    }

    fn start(&mut self, index: usize) {
        let note = &self.notes[index];
        if self.voices.len() >= MAX_VOICES {
            self.voices.remove(0);
        }
        let sustain = ((note.duration_ms * self.frames_per_ms).round() as u64).max(MIN_SUSTAIN_FRAMES);
        self.voices.push(PluckedString::new(note.pitch, self.sample_rate, sustain, (note.pitch as u64).wrapping_mul(7919).wrapping_add(index as u64)));
    }
}

/// Keeps a loud chord inside the range of the output without cutting its peaks off flat.
fn soften(sample: f32) -> f32 {
    let clamped = sample.clamp(-SOFT_LIMIT, SOFT_LIMIT);
    clamped - clamped * clamped * clamped / (SOFT_LIMIT * SOFT_LIMIT * 3.0)
}
