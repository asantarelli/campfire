// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A score being written, the twin of the Kotlin `editing` package: the score as it stands, the track written in, where the next change
//! goes, and what it was before each one.
//!
//! What a measure is (how many there are, their signatures) is every track's; its beats, strings and capo are the written track's alone.
//!
//! **Every measure stays full**: a figure made shorter leaves rests after it, one made longer takes the place of the beats that follow,
//! and one the measure has no room for is refused. Only the first voice is written in.

mod techniques;

use std::ops::RangeInclusive;

use crate::model::{Beat, BeatStatus, Duration, Measure, MeasureHeader, Note, NoteEffects, NoteKind, Score, Track, TrackSound, QUARTER_TICKS};
pub use techniques::NoteTechnique;

pub const MAX_FRET: i32 = 24;
pub const MAX_NUMERATOR: u8 = 16;
pub const MAX_TRACKS: usize = 8;
pub const DENOMINATORS: [u8; 4] = [2, 4, 8, 16];
pub const TEMPOS: RangeInclusive<i32> = 30..=300;
pub const CAPOS: RangeInclusive<i32> = 0..=12;
pub const REPEAT_TIMES: std::ops::RangeInclusive<i32> = 2..=8;
pub const STRING_COUNTS: RangeInclusive<usize> = 1..=7;
pub const DEFAULT_TEMPO: i32 = 90;
const HISTORY_SIZE: usize = 100;

/// The figures a rest is made of, the longest first.
const FIGURES: [u8; 7] = [1, 2, 4, 8, 16, 32, 64];

/// Where the next change is made: a measure, a beat of it, both from 0, and a string, 1 being the highest.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct EditCursor {
    pub measure: usize,
    pub beat: usize,
    pub string: u8,
}

impl Default for EditCursor {
    fn default() -> EditCursor {
        EditCursor { measure: 0, beat: 0, string: 1 }
    }
}

/// A beat of a figure with nothing played.
pub fn rest_of(duration: Duration) -> Beat {
    Beat { start: 0, duration, status: BeatStatus::Rest, notes: Vec::new(), text: None, chord: None, chord_shape: None, tempo: None, stroke: None }
}

/// The rests that last `ticks`, as few and as long as there are; what no figure is short enough for is left out.
fn rests_of(ticks: u32) -> Vec<Beat> {
    let mut left = ticks;
    let mut rests = Vec::new();
    for value in FIGURES {
        let figure = Duration::new(value);
        while figure.ticks() <= left {
            rests.push(rest_of(figure));
            left -= figure.ticks();
        }
    }
    rests
}

/// A measure of `length` ticks with nothing played, and the second voice a file of Guitar Pro 5 always has, empty.
pub fn silent_measure(length: u32) -> Measure {
    Measure { voices: vec![rests_of(length), Vec::new()] }
}

/// The beats that fit a measure of `length` ticks, cut after the last that does and filled with rests up to the end of it.
fn fitted(beats: &[Beat], length: u32) -> Vec<Beat> {
    let mut filled = 0;
    let mut kept: Vec<Beat> = Vec::new();
    for beat in beats {
        if filled + beat.duration.ticks() > length {
            break;
        }
        filled += beat.duration.ticks();
        kept.push(beat.clone());
    }
    kept.extend(rests_of(length - filled));
    kept
}

/// `beats` with the one at `index` lasting `duration`: what it frees becomes rests after it, and what it needs is taken from the beats
/// that follow. `None` where the measure has not that much left from there on.
fn resized(beats: &[Beat], index: usize, duration: Duration) -> Option<Vec<Beat>> {
    let mut beat = beats.get(index)?.clone();
    let mut spare = beat.duration.ticks() as i64 - duration.ticks() as i64;
    let mut next = index + 1;
    while spare < 0 {
        spare += beats.get(next)?.duration.ticks() as i64;
        next += 1;
    }
    beat.duration = duration;
    let mut result = beats[..index].to_vec();
    result.push(beat);
    result.extend(rests_of(spare as u32));
    result.extend_from_slice(&beats[next.min(beats.len())..]);
    Some(result)
}

/// `score` with a rest as long as the beat at `cursor` put before it in the track at `track`, and what that track plays from there on
/// moved later by as much. A beat that comes to lie across a bar line is cut there, its notes tied over it, and measures are added to
/// the score where the last one has no room. The other tracks stay as they are. `None` where a beat cannot be cut in figures.
fn inserted_rest(score: &Score, track: usize, cursor: EditCursor) -> Option<Score> {
    let mut changed = score.clone();
    let here = &changed.tracks[track].measures[cursor.measure].voices[0];
    let mut moving = vec![rest_of(here[cursor.beat].duration)];
    moving.extend_from_slice(&here[cursor.beat..]);
    let mut kept = here[..cursor.beat].to_vec();
    for measure in &changed.tracks[track].measures[cursor.measure + 1..] {
        moving.extend_from_slice(&measure.voices[0]);
    }
    // The silence the score ends in is room, not something to move: without this every insertion would lengthen the score.
    while moving.len() > 1 && moving.last().is_some_and(is_silence) {
        moving.pop();
    }
    let mut queue: std::collections::VecDeque<Beat> = moving.into();
    let mut measure = cursor.measure;
    while !queue.is_empty() || measure < changed.headers.len() {
        if measure == changed.headers.len() {
            let mut added = changed.headers[measure - 1].clone();
            added.is_repeat_open = false;
            added.repeat_close = -1;
            added.repeat_alternative = 0;
            added.marker = None;
            added.key_change = None;
            added.has_double_bar = false;
            for held in &mut changed.tracks {
                held.measures.push(silent_measure(added.length()));
            }
            changed.headers.push(added);
        }
        let length = changed.headers[measure].length();
        let mut filled: u32 = kept.iter().map(|beat| beat.duration.ticks()).sum();
        let mut beats = std::mem::take(&mut kept);
        while filled < length {
            let Some(beat) = queue.pop_front() else { break };
            let room = length - filled;
            if beat.duration.ticks() <= room {
                filled += beat.duration.ticks();
                beats.push(beat);
            } else {
                let head = cut(&beat, room, false)?;
                let tail = cut(&beat, beat.duration.ticks() - room, true)?;
                beats.extend(head);
                for part in tail.into_iter().rev() {
                    queue.push_front(part);
                }
                filled = length;
            }
        }
        beats.extend(rests_of(length - filled));
        changed.tracks[track].measures[measure].voices[0] = beats;
        measure += 1;
    }
    Some(changed)
}

fn is_silence(beat: &Beat) -> bool {
    beat.status != BeatStatus::Normal && beat.chord.is_none() && beat.text.is_none() && beat.tempo.is_none()
}

/// The beats that last `ticks` of `beat`: its first part, or with `is_tail` what follows it, whose notes are tied to what came before
/// and which names no chord again. `None` where no figures add up to that.
fn cut(beat: &Beat, ticks: u32, is_tail: bool) -> Option<Vec<Beat>> {
    let figures: Vec<_> = rests_of(ticks).into_iter().map(|rest| rest.duration).collect();
    if figures.iter().map(|duration| duration.ticks()).sum::<u32>() != ticks {
        return None;
    }
    let parts = figures.into_iter().enumerate().map(|(index, duration)| {
        if !is_tail && index == 0 {
            return Beat { duration, ..beat.clone() };
        }
        let notes = beat.notes.iter().map(|note| Note { kind: if note.kind == NoteKind::Dead { note.kind } else { NoteKind::Tie }, effects: NoteEffects::default(), ..note.clone() }).collect();
        Beat { status: beat.status, notes, ..rest_of(duration) }
    });
    Some(parts.collect())
}

/// A score made elsewhere as the editor writes in one: the first voice of every measure full, cut after the last beat that fits it
/// and filled with rests, and a second voice beside it. A file may hold a pickup shorter than its measure, or a measure its first
/// voice says nothing in.
pub fn writable(mut score: Score) -> Score {
    for track in &mut score.tracks {
        for (measure, header) in track.measures.iter_mut().zip(&score.headers) {
            if measure.voices.is_empty() {
                measure.voices.push(Vec::new());
            }
            let written: Vec<Beat> = measure.voices[0].iter().filter(|beat| beat.status != BeatStatus::Empty).cloned().collect();
            measure.voices[0] = fitted(&written, header.length());
            if measure.voices.len() < 2 {
                measure.voices.push(Vec::new());
            }
        }
    }
    with_timing(score)
}

/// The score with every measure and every beat starting where the durations before it end, as one that is read.
pub fn with_timing(mut score: Score) -> Score {
    let mut start = QUARTER_TICKS;
    for header in &mut score.headers {
        header.start = start;
        start += header.length();
    }
    for track in &mut score.tracks {
        for (measure, header) in track.measures.iter_mut().zip(&score.headers) {
            for voice in &mut measure.voices {
                let mut at = header.start;
                for beat in voice {
                    beat.start = at;
                    at += beat.duration.ticks();
                }
            }
        }
    }
    score
}

/// A score of one track with one silent measure of four quarters, to be written in.
///
/// `strings` is the tuning, one MIDI note per string from the highest to the lowest.
pub fn new_score(track_name: &str, strings: &[i32]) -> Score {
    let header = MeasureHeader {
        numerator: 4,
        denominator: 4,
        is_repeat_open: false,
        repeat_close: -1,
        repeat_alternative: 0,
        marker: None,
        key_change: None,
        has_double_bar: false,
        start: 0,
    };
    let length = header.length();
    with_timing(Score {
        tempo: DEFAULT_TEMPO,
        headers: vec![header],
        tracks: vec![Track { name: track_name.to_string(), strings: strings.to_vec(), capo: 0, is_percussion: false, measures: vec![silent_measure(length)], sound: TrackSound::of(strings) }],
        ..Score::default()
    })
}

/// A score of the measure `index` alone, played `times` over with no gap: what a measure being practiced is heard as. It starts at the
/// tempo the whole score has reached there.
pub fn measure_loop(score: &Score, index: usize, times: i32) -> Score {
    let Some(header) = score.headers.get(index) else { return score.clone() };
    let reached = score
        .tracks
        .iter()
        .flat_map(|track| track.measures.iter().take(index))
        .flat_map(|measure| measure.voices.iter().flatten())
        .filter_map(|beat| beat.tempo.map(|tempo| (beat.start, tempo)))
        .max_by_key(|&(start, _)| start)
        .map_or(score.tempo, |(_, tempo)| tempo);
    let mut looped = score.clone();
    looped.tempo = reached;
    looped.headers = vec![MeasureHeader { is_repeat_open: true, repeat_close: times, repeat_alternative: 0, ..header.clone() }];
    for track in &mut looped.tracks {
        track.measures = vec![track.measures.get(index).cloned().unwrap_or_default()];
    }
    with_timing(looped)
}

/// The score, the cursor and the track written in as they were at one moment, which an undo goes back to.
#[derive(Debug, Clone)]
struct Step {
    score: Score,
    cursor: EditCursor,
    track: usize,
}

/// A score being written. Every change that has something to change can be undone.
#[derive(Debug, Clone)]
pub struct ScoreEditing {
    score: Score,
    cursor: EditCursor,
    track: usize,
    past: Vec<Step>,
    future: Vec<Step>,
}

impl ScoreEditing {
    /// `score` must have a measure and a track, and every track a first voice with beats in each measure.
    pub fn new(score: Score) -> ScoreEditing {
        ScoreEditing { score, cursor: EditCursor::default(), track: 0, past: Vec::new(), future: Vec::new() }
    }

    pub fn score(&self) -> &Score {
        &self.score
    }

    pub fn cursor(&self) -> EditCursor {
        self.cursor
    }

    /// The track written in, from 0.
    pub fn track(&self) -> usize {
        self.track
    }

    /// The written track.
    pub fn written(&self) -> &Track {
        &self.score.tracks[self.track]
    }

    /// The beat the cursor is on.
    pub fn beat(&self) -> &Beat {
        &self.beats_of(self.cursor.measure)[self.cursor.beat]
    }

    pub fn can_undo(&self) -> bool {
        !self.past.is_empty()
    }

    pub fn can_redo(&self) -> bool {
        !self.future.is_empty()
    }

    fn beats_of(&self, measure: usize) -> &[Beat] {
        &self.score.tracks[self.track].measures[measure].voices[0]
    }

    /// The cursor on `target`, or on the nearest place the score has.
    pub fn at(&mut self, target: EditCursor) {
        self.cursor = within(&self.score, target, self.track);
    }

    /// The track at `index` written in from now on, with the cursor on its beat that is sounding where it was.
    pub fn on_track(&mut self, index: usize) {
        if index == self.track || index >= self.score.tracks.len() {
            return;
        }
        let start = self.beat().start;
        let sounding = self.score.tracks[index].measures[self.cursor.measure].voices[0].iter().rposition(|beat| beat.start <= start).unwrap_or(0);
        self.track = index;
        self.cursor = within(&self.score, EditCursor { beat: sounding, ..self.cursor }, index);
    }

    /// A silent track strung as `strings` (MIDI notes from the first string) after the others, written in from now on.
    pub fn add_track(&mut self, name: &str, strings: &[i32]) {
        if self.score.tracks.len() >= MAX_TRACKS || !STRING_COUNTS.contains(&strings.len()) {
            return;
        }
        let measures = self.score.headers.iter().map(|header| silent_measure(header.length())).collect();
        let mut changed = self.score.clone();
        changed.tracks.push(Track { name: name.to_string(), strings: strings.to_vec(), capo: 0, is_percussion: false, measures, sound: TrackSound::of(strings) });
        let added = changed.tracks.len() - 1;
        self.change_to(changed, EditCursor { beat: 0, ..self.cursor }, added);
    }

    /// Takes the written track out; the only one of a score stays.
    pub fn remove_track(&mut self) {
        if self.score.tracks.len() == 1 {
            return;
        }
        let mut changed = self.score.clone();
        changed.tracks.remove(self.track);
        let next = self.track.min(changed.tracks.len() - 1);
        self.change_to(changed, EditCursor { beat: 0, ..self.cursor }, next);
    }

    pub fn rename_track(&mut self, name: &str) {
        if !name.trim().is_empty() {
            self.change_track(|track| track.name = name.trim().to_string());
        }
    }

    pub fn up(&mut self) {
        self.at(EditCursor { string: self.cursor.string.saturating_sub(1).max(1), ..self.cursor });
    }

    pub fn down(&mut self) {
        self.at(EditCursor { string: self.cursor.string.saturating_add(1), ..self.cursor });
    }

    pub fn left(&mut self) {
        if self.cursor.beat > 0 {
            self.at(EditCursor { beat: self.cursor.beat - 1, ..self.cursor });
        } else if self.cursor.measure > 0 {
            self.at(EditCursor { measure: self.cursor.measure - 1, beat: usize::MAX, ..self.cursor });
        }
    }

    /// The next beat; past the last of the score, a new measure is added, unless the last one is still silent. A longer silence with
    /// nothing written after it in its measure takes the figure of the written beat left behind, so that a run of notes of one figure
    /// is written without picking it again.
    pub fn right(&mut self) {
        let before = self.cursor;
        let (status, figure) = (self.beat().status, self.beat().duration);
        self.step_right();
        if self.cursor == before || status != BeatStatus::Normal {
            return;
        }
        let is_open = self.beats_of(self.cursor.measure)[self.cursor.beat..].iter().all(|beat| beat.status == BeatStatus::Rest && beat.chord.is_none());
        if is_open && self.beat().duration.ticks() > figure.ticks() {
            self.lasting(figure);
        }
    }

    fn step_right(&mut self) {
        if self.cursor.beat + 1 < self.beats_of(self.cursor.measure).len() {
            self.at(EditCursor { beat: self.cursor.beat + 1, ..self.cursor });
        } else if self.cursor.measure + 1 < self.score.headers.len() {
            self.at(EditCursor { measure: self.cursor.measure + 1, beat: 0, ..self.cursor });
        } else if self.beats_of(self.cursor.measure).iter().any(|beat| beat.status == BeatStatus::Normal) {
            self.add_measure();
        }
    }

    /// Puts `fret` on the string of the cursor, in the place of what is there.
    pub fn write(&mut self, fret: i32) {
        if !(0..=MAX_FRET).contains(&fret) {
            return;
        }
        let string = self.cursor.string;
        self.change_beat(|beat| {
            let effects = beat.notes.iter().find(|note| note.string == string).map(|note| note.effects.clone()).unwrap_or_default();
            beat.status = BeatStatus::Normal;
            beat.notes.retain(|note| note.string != string);
            beat.notes.push(Note { string, fret, kind: NoteKind::Normal, effects });
            beat.notes.sort_by_key(|note| note.string);
        });
    }

    /// Takes the note of the cursor's string away; a beat left with none is a rest.
    pub fn erase(&mut self) {
        let string = self.cursor.string;
        self.change_beat(|beat| {
            beat.notes.retain(|note| note.string != string);
            if beat.notes.is_empty() {
                beat.status = BeatStatus::Rest;
            }
        });
    }

    pub fn rest(&mut self) {
        self.change_beat(|beat| {
            beat.status = BeatStatus::Rest;
            beat.notes.clear();
        });
    }

    /// `name` is the chord written over the beat, none where it is blank.
    pub fn chord(&mut self, name: &str) {
        let name = Some(name.trim().to_string()).filter(|name| !name.is_empty());
        self.change_beat(|beat| {
            beat.chord = name;
            beat.chord_shape = None;
        });
    }

    /// `text` is what is written from the beat on, as the words of a song; none where it is blank.
    pub fn text(&mut self, text: &str) {
        let text = Some(text.trim().to_string()).filter(|text| !text.is_empty());
        self.change_beat(|beat| beat.text = text);
    }

    /// The beat as long as `duration`, where the measure has room for it.
    pub fn lasting(&mut self, duration: Duration) {
        let Some(beats) = resized(self.beats_of(self.cursor.measure), self.cursor.beat, duration) else { return };
        let measure = self.cursor.measure;
        self.change_track(|track| track.measures[measure].voices[0] = beats);
    }

    /// A silent measure after the cursor's, in its signature, with the cursor on it.
    /// A rest as long as the cursor's beat before it, with the cursor on it, and what follows moved later (`inserted_rest`).
    pub fn insert(&mut self) {
        if let Some(changed) = inserted_rest(&self.score, self.track, self.cursor) {
            self.change_to(changed, self.cursor, self.track);
        }
    }

    /// A repeat that starts at the cursor's measure, or none where one did.
    pub fn toggle_repeat_open(&mut self) {
        self.change_header(|header| header.is_repeat_open = !header.is_repeat_open);
    }

    /// A repeat that ends with the cursor's measure and is played `times` in all, or none under two.
    pub fn repeat_close(&mut self, times: i32) {
        self.change_header(|header| header.repeat_close = if times < *REPEAT_TIMES.start() { -1 } else { times.min(*REPEAT_TIMES.end()) } as _);
    }

    pub fn add_measure(&mut self) {
        let length = self.score.headers[self.cursor.measure].length();
        self.insert_measure(|_| silent_measure(length));
    }

    /// The cursor's measure again after itself, with the cursor on the copy.
    pub fn duplicate_measure(&mut self) {
        let index = self.cursor.measure;
        self.insert_measure(|track| track.measures[index].clone());
    }

    /// Takes the cursor's measure out; the only one of a score is emptied instead.
    pub fn remove_measure(&mut self) {
        let index = self.cursor.measure;
        let mut changed = self.score.clone();
        if changed.headers.len() == 1 {
            let silent = silent_measure(changed.headers[index].length());
            for track in &mut changed.tracks {
                track.measures = vec![silent.clone()];
            }
            self.change_to(changed, self.cursor, self.track);
            return;
        }
        changed.headers.remove(index);
        for track in &mut changed.tracks {
            track.measures.remove(index);
        }
        self.change_to(changed, EditCursor { beat: 0, ..self.cursor }, self.track);
    }

    /// The time signature from the cursor's measure up to the next change of it. What no longer fits a measure is lost, and what a
    /// longer one has room for is rest.
    pub fn signature(&mut self, numerator: u8, denominator: u8) {
        if !(1..=MAX_NUMERATOR).contains(&numerator) || !DENOMINATORS.contains(&denominator) {
            return;
        }
        let from = self.cursor.measure;
        let old = (self.score.headers[from].numerator, self.score.headers[from].denominator);
        let end = (from + 1..self.score.headers.len())
            .find(|&index| (self.score.headers[index].numerator, self.score.headers[index].denominator) != old)
            .unwrap_or(self.score.headers.len());
        let mut changed = self.score.clone();
        for header in &mut changed.headers[from..end] {
            header.numerator = numerator;
            header.denominator = denominator;
        }
        for track in &mut changed.tracks {
            for index in from..end {
                let length = changed.headers[index].length();
                for voice in &mut track.measures[index].voices {
                    *voice = fitted(voice, length);
                }
            }
        }
        self.change_to(changed, self.cursor, self.track);
    }

    pub fn tempo(&mut self, beats_per_minute: i32) {
        let mut changed = self.score.clone();
        changed.tempo = beats_per_minute.clamp(*TEMPOS.start(), *TEMPOS.end());
        self.change_to(changed, self.cursor, self.track);
    }

    /// The fret the track's capo is on, 0 for none.
    pub fn capo(&mut self, fret: i32) {
        self.change_track(|track| track.capo = fret.clamp(*CAPOS.start(), *CAPOS.end()));
    }

    /// The track strung as `strings` (MIDI notes from the first string): every note stays on its string at its fret, and those of a
    /// string the new tuning has not are lost.
    pub fn retune(&mut self, strings: &[i32]) {
        if !STRING_COUNTS.contains(&strings.len()) {
            return;
        }
        self.change_track(|track| {
            // A sound the player picked is kept; the one that came with the strings follows them.
            if track.sound == TrackSound::of(&track.strings) {
                track.sound = TrackSound::of(strings);
            }
            track.strings = strings.to_vec();
            for beat in track.measures.iter_mut().flat_map(|measure| measure.voices.iter_mut().flatten()) {
                let held = beat.notes.len();
                beat.notes.retain(|note| note.string as usize <= strings.len());
                if beat.notes.len() != held && beat.notes.is_empty() {
                    beat.status = BeatStatus::Rest;
                }
            }
        });
    }

    /// What the written track sounds like.
    pub fn sound(&mut self, sound: TrackSound) {
        self.change_track(|track| track.sound = sound);
    }

    pub fn undo(&mut self) {
        if let Some(step) = self.past.pop() {
            let now = self.swap(step);
            self.future.push(now);
        }
    }

    pub fn redo(&mut self) {
        if let Some(step) = self.future.pop() {
            let now = self.swap(step);
            self.past.push(now);
        }
    }

    fn swap(&mut self, step: Step) -> Step {
        Step {
            score: std::mem::replace(&mut self.score, step.score),
            cursor: std::mem::replace(&mut self.cursor, step.cursor),
            track: std::mem::replace(&mut self.track, step.track),
        }
    }

    /// A measure after the cursor's in every track, each holding what `measure_of` answers for it.
    fn insert_measure(&mut self, measure_of: impl Fn(&Track) -> Measure) {
        let at = self.cursor.measure + 1;
        let mut changed = self.score.clone();
        // A copy has the signature and the key of its original, never its repeats nor its marker.
        let header = MeasureHeader {
            is_repeat_open: false,
            repeat_close: -1,
            repeat_alternative: 0,
            marker: None,
            key_change: None,
            has_double_bar: false,
            ..changed.headers[self.cursor.measure].clone()
        };
        changed.headers.insert(at, header);
        for track in &mut changed.tracks {
            let measure = measure_of(track);
            track.measures.insert(at, measure);
        }
        self.change_to(changed, EditCursor { measure: at, beat: 0, ..self.cursor }, self.track);
    }

    fn change_header(&mut self, change: impl FnOnce(&mut MeasureHeader)) {
        let mut changed = self.score.clone();
        change(&mut changed.headers[self.cursor.measure]);
        self.change_to(changed, self.cursor, self.track);
    }

    fn change_beat(&mut self, change: impl FnOnce(&mut Beat)) {
        let cursor = self.cursor;
        self.change_track(|track| change(&mut track.measures[cursor.measure].voices[0][cursor.beat]));
    }

    /// The score with the track being written changed.
    fn change_track(&mut self, change: impl FnOnce(&mut Track)) {
        let mut changed = self.score.clone();
        change(&mut changed.tracks[self.track]);
        self.change_to(changed, self.cursor, self.track);
    }

    fn change_to(&mut self, mut changed: Score, target: EditCursor, track: usize) {
        techniques::hold_ties(&mut changed, track);
        let timed = with_timing(changed);
        if timed == self.score {
            return;
        }
        self.past.push(Step { score: std::mem::replace(&mut self.score, timed), cursor: self.cursor, track: self.track });
        if self.past.len() > HISTORY_SIZE {
            self.past.remove(0);
        }
        self.future.clear();
        self.track = track;
        self.cursor = within(&self.score, target, track);
    }
}

fn within(score: &Score, target: EditCursor, track: usize) -> EditCursor {
    let measure = target.measure.min(score.headers.len() - 1);
    let written = &score.tracks[track];
    let beats = written.measures[measure].voices[0].len();
    EditCursor { measure, beat: target.beat.min(beats.saturating_sub(1)), string: target.string.clamp(1, written.strings.len() as u8) }
}
