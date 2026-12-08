// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A score as a Standard MIDI File: format 1 with a quarter of [`QUARTER_TICKS`] ticks, a first track holding the tempo, the time and
//! key signatures and the section names, and one track per track of the score with its instrument. Repeats and endings are written
//! out, as the score is played; a drum track goes on the percussion channel. What is done to a note changes how hard it is struck or
//! how long it lasts, and nothing of how its pitch moves.

use std::collections::HashMap;

use super::*;
use crate::model::{BeatStatus, Note, NoteKind, Score, Track, QUARTER_TICKS};
use crate::playback::{play_order, tempo_changes};

/// At one tick the notes that end are let go first and the ones that start are struck last.
const LET_GO: u8 = 0;
const SETUP: u8 = 1;
const STRIKE: u8 = 2;

const DEFAULT_BPM: u32 = 120;
const MIN_BPM: u32 = 4;
const MICROS_PER_MINUTE: u32 = 60_000_000;
const DEAD_TICKS: u32 = 60;
const CHANNELS: u32 = 16;

struct Event {
    tick: u32,
    rank: u8,
    data: Vec<u8>,
}

pub fn write(score: &Score) -> Vec<u8> {
    let order = play_order(&score.headers);
    let mut starts = Vec::with_capacity(order.len());
    let mut length = 0;
    for &index in &order {
        starts.push(length);
        length += score.headers[index].length();
    }
    let mut channel = 0;
    let parts: Vec<Vec<Event>> = score
        .tracks
        .iter()
        .map(|track| {
            let own = if track.is_percussion {
                PERCUSSION_CHANNEL
            } else {
                let next = (channel % (CHANNELS - 1)) as u8;
                channel += 1;
                if next >= PERCUSSION_CHANNEL {
                    next + 1
                } else {
                    next
                }
            };
            part_events(track, own, score, &order, &starts)
        })
        .collect();
    let mut out = Vec::new();
    out.extend_from_slice(b"MThd");
    out.extend_from_slice(&6u32.to_be_bytes());
    out.extend_from_slice(&1u16.to_be_bytes());
    out.extend_from_slice(&(parts.len() as u16 + 1).to_be_bytes());
    out.extend_from_slice(&(QUARTER_TICKS as u16).to_be_bytes());
    for events in std::iter::once(conductor_events(score, &order, &starts)).chain(parts) {
        chunk(&mut out, events, length);
    }
    out
}

fn chunk(out: &mut Vec<u8>, mut events: Vec<Event>, length: u32) {
    events.sort_by_key(|event| (event.tick, event.rank));
    let mut body = Vec::new();
    let mut tick = 0;
    for event in events {
        variable(&mut body, event.tick - tick);
        body.extend_from_slice(&event.data);
        tick = event.tick;
    }
    variable(&mut body, length.saturating_sub(tick));
    body.extend_from_slice(&[META, END_OF_TRACK, 0]);
    out.extend_from_slice(b"MTrk");
    out.extend_from_slice(&(body.len() as u32).to_be_bytes());
    out.extend_from_slice(&body);
}

/// A number in the format's own form: seven bits a byte, the top bit set on all but the last.
fn variable(out: &mut Vec<u8>, value: u32) {
    let mut shift = 28;
    while shift > 0 && value >> shift == 0 {
        shift -= 7;
    }
    while shift > 0 {
        out.push((value >> shift) as u8 | 0x80);
        shift -= 7;
    }
    out.push(value as u8 & 0x7F);
}

fn meta(tick: u32, kind: u8, data: &[u8]) -> Event {
    let mut bytes = vec![META, kind];
    variable(&mut bytes, data.len() as u32);
    bytes.extend_from_slice(data);
    Event { tick, rank: SETUP, data: bytes }
}

/// The tempo, the signatures and the section names, which belong to the score and not to a track.
fn conductor_events(score: &Score, order: &[usize], starts: &[u32]) -> Vec<Event> {
    let mut events = Vec::new();
    if !score.title.trim().is_empty() {
        events.push(meta(0, TRACK_NAME, score.title.as_bytes()));
    }
    let mut key = score.key;
    let keys: Vec<i32> = score
        .headers
        .iter()
        .map(|header| {
            key = header.key_change.map_or(key, |change| change.0);
            key
        })
        .collect();
    let changes = tempo_changes(score);
    let mut bpm = u32::try_from(score.tempo).ok().filter(|tempo| *tempo > 0).unwrap_or(DEFAULT_BPM);
    let mut written_bpm = 0;
    let mut written_key = None;
    let mut written_signature = None;
    for (position, &index) in order.iter().enumerate() {
        let header = &score.headers[index];
        let start = starts[position];
        let signature = (header.numerator, header.denominator);
        if written_signature != Some(signature) {
            written_signature = Some(signature);
            let power = header.denominator.max(1).trailing_zeros() as u8;
            events.push(meta(start, TIME_SIGNATURE, &[header.numerator, power, 24, 8]));
        }
        if written_key != Some(keys[index]) {
            written_key = Some(keys[index]);
            events.push(meta(start, KEY_SIGNATURE, &[keys[index] as u8, 0]));
        }
        if let Some(marker) = header.marker.as_deref().filter(|marker| !marker.trim().is_empty()) {
            events.push(meta(start, MARKER, marker.as_bytes()));
        }
        let mut tempo = |tick: u32, bpm: u32| {
            if bpm != written_bpm {
                written_bpm = bpm;
                let micros = MICROS_PER_MINUTE / bpm.max(MIN_BPM);
                events.push(meta(tick, TEMPO, &micros.to_be_bytes()[1..]));
            }
        };
        let in_measure = changes.get(index).map_or(&[][..], Vec::as_slice);
        if in_measure.first().is_none_or(|&(tick, _)| tick != 0) {
            tempo(start, bpm);
        }
        for &(tick, to) in in_measure {
            bpm = to;
            tempo(start + tick, bpm);
        }
    }
    events
}

fn part_events(track: &Track, channel: u8, score: &Score, order: &[usize], starts: &[u32]) -> Vec<Event> {
    let mut events = vec![meta(0, TRACK_NAME, track.name.as_bytes())];
    if !track.is_percussion {
        let setup = |data: Vec<u8>| Event { tick: 0, rank: SETUP, data };
        events.push(setup(vec![PROGRAM_CHANGE | channel, track.sound.program() as u8]));
        // What tells twelve strings and a tremolo from the guitar they are made of.
        if track.sound.chorus() > 0 {
            events.push(setup(vec![CONTROL_CHANGE | channel, CHORUS_DEPTH, 127]));
        }
        if track.sound.tremolo() > 0 {
            events.push(setup(vec![CONTROL_CHANGE | channel, TREMOLO_DEPTH, 127]));
        }
    }
    for note in sounded_notes(track, score, order, starts) {
        events.push(Event { tick: note.start, rank: STRIKE, data: vec![ON | channel, note.key, note.velocity] });
        events.push(Event { tick: note.end, rank: LET_GO, data: vec![OFF | channel, note.key, 0] });
    }
    events
}

#[derive(Clone, Copy)]
struct Sounded {
    start: u32,
    end: u32,
    key: u8,
    velocity: u8,
}

fn sounded_notes(track: &Track, score: &Score, order: &[usize], starts: &[u32]) -> Vec<Sounded> {
    let mut notes: Vec<Sounded> = Vec::new();
    // The note each string of each voice last struck.
    let mut held: HashMap<(usize, u8), usize> = HashMap::new();
    for (position, &index) in order.iter().enumerate() {
        let header = &score.headers[index];
        let Some(measure) = track.measures.get(index) else { continue };
        for (voice, beats) in measure.voices.iter().enumerate() {
            for beat in beats.iter().filter(|beat| beat.status == BeatStatus::Normal) {
                let start = starts[position] + beat.start.saturating_sub(header.start).min(header.length());
                let ticks = beat.duration.ticks();
                for note in &beat.notes {
                    let string = (voice, note.string);
                    if note.kind == NoteKind::Tie {
                        if let Some(&before) = held.get(&string) {
                            if notes[before].end == start {
                                notes[before].end += ticks;
                            }
                        }
                        continue;
                    }
                    let key = if track.is_percussion {
                        note.fret
                    } else {
                        let Some(open) = usize::from(note.string).checked_sub(1).and_then(|at| track.strings.get(at)) else { continue };
                        open + track.capo + note.fret
                    };
                    let length = if note.kind == NoteKind::Dead { ticks.min(DEAD_TICKS) } else { ticks };
                    held.insert(string, notes.len());
                    notes.push(Sounded { start, end: start + length, key: key.clamp(0, 127) as u8, velocity: velocity_of(note) });
                }
            }
        }
    }
    apart(notes)
}

/// One key of a channel cannot sound twice at once: a unison is one note, and a note struck again ends the one before.
fn apart(notes: Vec<Sounded>) -> Vec<Sounded> {
    // In the order each key is first struck, which is the order of the events of one tick.
    let mut keys: Vec<u8> = Vec::new();
    let mut of_key: HashMap<u8, Vec<Sounded>> = HashMap::new();
    for note in notes {
        let list = of_key.entry(note.key).or_default();
        if list.is_empty() {
            keys.push(note.key);
        }
        list.push(note);
    }
    keys.into_iter()
        .flat_map(|key| {
            let mut sorted = of_key.remove(&key).unwrap_or_default();
            sorted.sort_by_key(|note| (note.start, std::cmp::Reverse(note.end)));
            sorted.dedup_by_key(|note| note.start);
            for index in 1..sorted.len() {
                let next = sorted[index].start;
                sorted[index - 1].end = sorted[index - 1].end.min(next);
            }
            sorted
        })
        .collect()
}

fn velocity_of(note: &Note) -> u8 {
    if note.kind == NoteKind::Dead {
        50
    } else if note.effects.heavy_accent {
        127
    } else if note.effects.accent {
        112
    } else if note.effects.ghost {
        56
    } else if note.effects.palm_mute {
        72
    } else {
        96
    }
}
