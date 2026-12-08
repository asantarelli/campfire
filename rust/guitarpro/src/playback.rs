// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A track of a score in time, and the sound of it: the order the measures are played in with their repeats and endings written out,
//! the notes with their pitch and when they start and end, and a synthesizer of strings, a piano and drums that plays them as samples.
//!
//! Nothing here knows an audio device; whoever has one asks the [`Synth`] for blocks of samples. A note rings for its written length at
//! the tempo it starts in, changed by how it is played (see `ringing`); grace notes, harmonics, trills and tremolo are not played.

mod drums;
mod piano;
mod plucked;
mod ringing;
mod voice;

pub use drums::{Drum, DrumRhythm, PlayedHit};

use crate::model::{BeatStatus, MeasureHeader, Note, NoteKind, Score, TrackSound, QUARTER_TICKS};
use drums::DrumVoice;
use piano::PianoKey;
use plucked::{PitchCurve, PluckedString, StringTone};
use ringing::RingingNotes;
use voice::Voice;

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
    /// How hard it is struck, 1 being as usual.
    pub gain: f32,
    pub muting: Muting,
    /// Where its pitch goes while it rings, in time order; none for a note that stays where it was struck.
    pub slides: Vec<PitchPoint>,
    /// The stretches of it that waver.
    pub vibratos: Vec<TimeSpan>,
    /// The instrument it is played on.
    pub sound: TrackSound,
}

impl PlayedNote {
    /// A note struck as usual that stays at its pitch.
    pub fn plain(start_ms: f64, duration_ms: f64, pitch: i32, string: u8) -> PlayedNote {
        PlayedNote { start_ms, duration_ms, pitch, string, gain: 1.0, muting: Muting::None, slides: Vec::new(), vibratos: Vec::new(), sound: TrackSound::Steel }
    }
}

/// How much the hand holds a string while it sounds: not at all, with the palm on the bridge, or so much that it only clicks.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Muting {
    None,
    Palm,
    Dead,
}

/// Where the pitch of a sounding note is `ms` after it starts, in semitones over the one it was struck at.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct PitchPoint {
    pub ms: f64,
    pub semitones: f64,
}

/// A stretch of a sounding note, in milliseconds from its start.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct TimeSpan {
    pub from_ms: f64,
    pub to_ms: f64,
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
    /// The strokes of the drum tracks heard and of the drum machine, in time order.
    pub hits: Vec<PlayedHit>,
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
pub(crate) fn tempo_changes(score: &Score) -> Vec<Vec<(u32, u32)>> {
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
    timeline_with(score, track_index, heard, None)
}

/// As [`timeline_of`], with what the drum machine plays under every measure.
pub fn timeline_with(score: &Score, track_index: usize, heard: &[usize], rhythm: Option<DrumRhythm>) -> Playback {
    let mut hits: Vec<PlayedHit> = Vec::new();
    let changes = tempo_changes(score);
    let mut measures: Vec<PlayedMeasure> = Vec::new();
    let mut ringing = RingingNotes::default();
    let mut beats: Vec<PlayedBeat> = Vec::new();
    let mut clicks: Vec<PlayedClick> = Vec::new();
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
        for (tick, drum, gain) in rhythm.map(|rhythm| rhythm.strokes(length)).unwrap_or_default() {
            hits.push(PlayedHit { start_ms: clock + timing.ms_at(tick), drum, gain });
        }
        let written = score.tracks.get(track_index);
        for beat in written.and_then(|track| track.measures.get(index)).and_then(|measure| measure.voices.first()).into_iter().flatten() {
            let tick = beat.start.saturating_sub(header.start).min(length);
            beats.push(PlayedBeat { position, tick, start_ms: clock + timing.ms_at(tick) });
        }
        for &number in heard {
            let Some(track) = score.tracks.get(number) else { continue };
            let Some(measure) = track.measures.get(index) else { continue };
            for beat in measure.voices.iter().flatten().filter(|beat| beat.status == BeatStatus::Normal) {
                let tick = beat.start.saturating_sub(header.start).min(length);
                let start = clock + timing.ms_at(tick);
                let duration = beat.duration.ticks() as f64 * timing.ms_per_tick_at(tick);
                for note in &beat.notes {
                    if track.is_percussion {
                        hits.extend(hit_of(note, start));
                    } else {
                        ringing.play(number, track, note, start, duration);
                    }
                }
            }
        }
        clock = measures.last().map_or(clock, |measure| measure.end_ms);
        bpm = timing.bpm_at(length);
    }
    let notes = ringing.played();
    beats.sort_by_key(|beat| (beat.position, beat.tick));
    beats.dedup_by_key(|beat| (beat.position, beat.tick));
    hits.sort_by(|first, second| first.start_ms.total_cmp(&second.start_ms));
    Playback { notes, measures, beats, clicks, hits }
}

/// What a note of a drum track strikes: its fret is the General MIDI number of the drum.
fn hit_of(note: &Note, start_ms: f64) -> Option<PlayedHit> {
    if note.kind == NoteKind::Tie {
        return None;
    }
    let gain = if note.effects.accent || note.effects.heavy_accent {
        ACCENT_GAIN
    } else if note.effects.ghost {
        GHOST_GAIN
    } else {
        1.0
    };
    Some(PlayedHit { start_ms, drum: Drum::of_midi(note.fret), gain })
}

const ACCENT_GAIN: f32 = 1.4;
const GHOST_GAIN: f32 = 0.5;

const MAX_VOICES: usize = 48;
const MIN_SUSTAIN_FRAMES: u64 = 64;
const SEED_PRIME: u64 = 7919;
const A4_PITCH: i32 = 69;
const A4_HERTZ: f64 = 440.0;
/// The open note of the third string, under which the courses of twelve strings are in octaves.
const OCTAVE_PAIRS_UNDER: i32 = 59;
/// Some seven cents: two strings of a course are never quite in tune.
const PAIR_DETUNE: f64 = 1.004;
const VOICE_GAIN: f32 = 0.35;
const SOFT_LIMIT: f32 = 1.5;
const CLICK_SECONDS: f64 = 0.04;
const CLICK_DECAY_SECONDS: f64 = 0.008;
const CLICK_HERTZ: f64 = 1_000.0;
const ACCENT_HERTZ: f64 = 1_500.0;
const CLICK_GAIN: f32 = 0.5;
const MIN_SPEED: f64 = 0.1;
const MAX_SPEED: f64 = 4.0;

/// What starts on a frame: a note or a stroke of the playback, by its place in the list.
#[derive(Debug, Clone, Copy)]
enum Struck {
    Note(usize),
    Hit(usize),
}

/// Plays a [`Playback`] as mono samples, a block at a time, for whatever audio output there is. Every note is a voice of its instrument
/// and every stroke one of the kit, started on its exact frame, so the notes of a chord and the strings still ringing from the beat
/// before all sound together. A speed of 0.5 plays at half the tempo; the pitch does not change with it.
pub struct Synth {
    notes: Vec<PlayedNote>,
    hits: Vec<PlayedHit>,
    /// The notes and the strokes in the order they start.
    strikes: Vec<(u64, Struck)>,
    voices: Vec<Voice>,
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
        let frame_of = |ms: f64| (ms * frames_per_ms).round() as u64;
        let mut strikes: Vec<(u64, Struck)> = playback
            .notes
            .iter()
            .enumerate()
            .map(|(index, note)| (frame_of(note.start_ms), Struck::Note(index)))
            .chain(playback.hits.iter().enumerate().map(|(index, hit)| (frame_of(hit.start_ms), Struck::Hit(index))))
            .collect();
        strikes.sort_by_key(|strike| strike.0);
        Synth {
            strikes,
            hits: playback.hits.clone(),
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
        self.next = self.strikes.iter().position(|(start, _)| *start >= frame).unwrap_or(self.strikes.len());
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
            while self.next < self.strikes.len() && self.strikes[self.next].0 <= frame {
                self.start(self.strikes[self.next].1);
                self.next += 1;
            }
            let stop = match self.strikes.get(self.next) {
                Some((start, _)) => count.min((*start - self.position) as usize),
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

    fn start(&mut self, struck: Struck) {
        match struck {
            Struck::Note(index) => self.start_note(index),
            Struck::Hit(index) => {
                let hit = self.hits[index];
                let frames = (hit.drum.seconds() * self.sample_rate) as u64;
                self.add(Voice::new(DrumVoice::new(hit.drum, self.sample_rate, index as u64), frames, self.sample_rate, hit.gain));
            }
        }
    }

    /// The voices of a note: one, but for twelve strings, whose second is an octave up on the low courses and a little off on the rest.
    fn start_note(&mut self, index: usize) {
        let note = self.notes[index].clone();
        let sustain = ((note.duration_ms * self.frames_per_ms).round() as u64).max(MIN_SUSTAIN_FRAMES);
        let seed = (note.pitch as u64).wrapping_mul(SEED_PRIME).wrapping_add(index as u64);
        let frequency = A4_HERTZ * 2f64.powf((note.pitch - A4_PITCH) as f64 / 12.0);
        let (sample_rate, frames_per_ms) = (self.sample_rate, self.frames_per_ms);
        let curve = || PitchCurve::of(&note, sample_rate, frames_per_ms);
        if note.sound == TrackSound::Piano {
            self.add(Voice::new(PianoKey::new(frequency, note.pitch, sample_rate, note.muting, curve()), sustain, sample_rate, note.gain));
            return;
        }
        let tone = StringTone::of(note.sound);
        let string = |hertz: f64, seed: u64| Voice::new(PluckedString::new(hertz, sample_rate, note.muting, curve(), tone, seed), sustain, sample_rate, note.gain);
        self.add(string(frequency, seed));
        if note.sound == TrackSound::TwelveString {
            let pair = if note.pitch < OCTAVE_PAIRS_UNDER { frequency * 2.0 } else { frequency };
            self.add(string(pair * PAIR_DETUNE, seed.wrapping_add(SEED_PRIME)));
        }
    }

    fn add(&mut self, voice: Voice) {
        if self.voices.len() >= MAX_VOICES {
            self.voices.remove(0);
        }
        self.voices.push(voice);
    }
}

/// Keeps a loud chord inside the range of the output without cutting its peaks off flat.
fn soften(sample: f32) -> f32 {
    let clamped = sample.clamp(-SOFT_LIMIT, SOFT_LIMIT);
    clamped - clamped * clamped * clamped / (SOFT_LIMIT * SOFT_LIMIT * 3.0)
}
