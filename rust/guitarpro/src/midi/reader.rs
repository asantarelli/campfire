// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A Standard MIDI File as a score. A MIDI file says what was played and not how it is written, so this is a transcription: times are
//! rounded to figures, notes are put on strings, and a channel of a track is a track of the score.

use std::collections::BTreeMap;

use super::grid::Grid;
use super::measures::measures_of;
use super::parser::{self, MidiNote, Part, Song};
use super::strings::{place, tuning_of};
use crate::editing::writable;
use crate::model::{MeasureHeader, Score, Track, TrackSound, QUARTER_TICKS};
use crate::Error;

const MAX_TRACKS: usize = 16;
const DEFAULT_BPM: i32 = 120;

struct Written {
    part: Part,
    grid: Grid,
    strings: Vec<i32>,
}

/// Whether the bytes are a MIDI file.
pub fn reads(bytes: &[u8]) -> bool {
    bytes.starts_with(b"MThd")
}

pub fn read(bytes: &[u8]) -> Result<Score, Error> {
    let mut song = parser::parse(bytes)?;
    let mut parts = std::mem::take(&mut song.parts);
    parts.retain(|part| !part.notes.is_empty());
    parts.truncate(MAX_TRACKS);
    if parts.is_empty() {
        return Err(Error::Corrupt("MIDI with no notes"));
    }
    let written: Vec<Written> = parts
        .into_iter()
        .map(|mut part| {
            let grid = Grid::new(part.notes.iter().map(|note| note.start));
            let strings = tuning_of(&part);
            let is_percussion = part.is_percussion();
            fit(&mut part.notes, is_percussion, &grid);
            part.notes = place(std::mem::take(&mut part.notes), &strings, is_percussion);
            Written { part, grid, strings }
        })
        .collect();
    let last = written.iter().flat_map(|written| &written.part.notes).map(|note| note.end).max().unwrap_or(0);
    let headers = headers_of(&song, last);
    let length: u32 = headers.iter().map(MeasureHeader::length).sum();
    // What a file says before its second quarter is the tempo it starts in; what it says later is a change.
    let first_tempo = song.tempos.range(..QUARTER_TICKS).next_back().map(|(_, &tempo)| tempo);
    let grid = &written[0].grid;
    let tempos: BTreeMap<u32, i32> =
        song.tempos.range(QUARTER_TICKS..).filter(|(&tick, _)| tick < length).map(|(&tick, &tempo)| (grid.snapped(tick), tempo)).collect();
    let none = BTreeMap::new();
    let tracks = written
        .iter()
        .enumerate()
        .map(|(index, written)| {
            let part = &written.part;
            let name = if !part.name.is_empty() {
                part.name.clone()
            } else if part.is_percussion() {
                "Drums".to_string()
            } else {
                format!("Track {}", index + 1)
            };
            Track {
                name,
                strings: written.strings.clone(),
                capo: 0,
                is_percussion: part.is_percussion(),
                measures: measures_of(&part.notes, &headers, &written.grid, if index == 0 { &tempos } else { &none }),
                sound: sound_of(part, &written.strings),
            }
        })
        .collect();
    let key = song.keys.values().next().copied().unwrap_or(0);
    Ok(writable(Score { title: song.title, tempo: first_tempo.unwrap_or(DEFAULT_BPM), key, headers, tracks, ..Score::default() }))
}

/// Moves the notes of a part onto the `grid`. A note let go a little early, or held a little over, lasts up to the next one, while a
/// silence of more than a quarter of the way there is a rest; a drum is only struck, so it lasts up to the next stroke whatever the
/// file says.
fn fit(notes: &mut [MidiNote], is_percussion: bool, grid: &Grid) {
    for note in notes.iter_mut() {
        let end = grid.snapped(note.end);
        note.start = grid.snapped(note.start);
        note.end = if end > note.start { end } else { note.start + grid.step(note.start) };
    }
    let mut next = u32::MAX;
    let mut later = u32::MAX;
    for note in notes.iter_mut().rev() {
        if note.start < later {
            next = later;
            later = note.start;
        }
        if is_percussion {
            note.end = next.min(note.start + QUARTER_TICKS);
        } else if next != u32::MAX {
            if note.end < next && next - note.end <= (QUARTER_TICKS / 8).max(next.saturating_sub(note.start) / 4) {
                note.end = next;
            }
            if note.end > next && note.end - next < QUARTER_TICKS / 4 {
                note.end = next;
            }
        }
    }
}

fn headers_of(song: &Song, last: u32) -> Vec<MeasureHeader> {
    let mut headers: Vec<MeasureHeader> = Vec::new();
    let mut at = 0;
    let mut key = song.keys.values().next().copied().unwrap_or(0);
    while at < last || headers.is_empty() {
        let (numerator, denominator) = song.signatures.range(..=at).next_back().map_or((4, 4), |(_, &signature)| signature);
        let mut header = MeasureHeader {
            numerator,
            denominator,
            is_repeat_open: false,
            repeat_close: -1,
            repeat_alternative: 0,
            marker: None,
            key_change: None,
            has_double_bar: false,
            start: 0,
        };
        let end = at + header.length();
        let change = song.keys.range(..end).next_back().map(|(_, &sharps)| sharps).filter(|&sharps| sharps != key);
        key = change.unwrap_or(key);
        header.key_change = change.map(|sharps| (sharps, false));
        header.marker = song.markers.range(at..end).next().map(|(_, marker)| marker.clone());
        headers.push(header);
        at = end;
    }
    headers
}

fn sound_of(part: &Part, strings: &[i32]) -> TrackSound {
    let as_strung = TrackSound::of(strings);
    match part.program {
        Some(program) if as_strung != TrackSound::Bass => TrackSound::of_midi(i32::from(program), part.has_chorus, part.has_tremolo),
        _ => as_strung,
    }
}
