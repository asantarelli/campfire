// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The events of a Standard MIDI File of format 0 or 1, as the notes of each channel of each track, with the ticks counted as a score
//! counts them ([`QUARTER_TICKS`] a quarter).

use std::collections::{BTreeMap, HashMap, HashSet};

use super::*;
use crate::model::QUARTER_TICKS;
use crate::Error;

/// A controller of an effect at least this deep says the effect is the instrument's own sound; most files send a little of either.
const DEEP: u8 = 100;
const MICROS_PER_MINUTE: f64 = 60_000_000.0;
const MIN_BPM: u32 = 20;
const MAX_BPM: u32 = 500;
const MAX_NUMERATOR: u8 = 32;
const MAX_POWER: u8 = 5;
const MAX_TICKS: u32 = 2000 * 4 * QUARTER_TICKS;
const MAX_NOTES: usize = 100_000;

#[derive(Default)]
pub(super) struct Song {
    pub(super) title: String,
    pub(super) parts: Vec<Part>,
    pub(super) tempos: BTreeMap<u32, i32>,
    pub(super) signatures: BTreeMap<u32, (u8, u8)>,
    pub(super) keys: BTreeMap<u32, i32>,
    pub(super) markers: BTreeMap<u32, String>,
}

/// A channel of a track.
pub(super) struct Part {
    pub(super) channel: u8,
    pub(super) name: String,
    pub(super) program: Option<u8>,
    pub(super) has_chorus: bool,
    pub(super) has_tremolo: bool,
    /// In the order they start, the highest first of those that start together.
    pub(super) notes: Vec<MidiNote>,
}

impl Part {
    pub(super) fn is_percussion(&self) -> bool {
        self.channel == PERCUSSION_CHANNEL
    }
}

#[derive(Clone, Copy)]
pub(super) struct MidiNote {
    pub(super) start: u32,
    pub(super) end: u32,
    pub(super) key: i32,
    pub(super) string: u8,
    pub(super) fret: i32,
}

#[derive(Default)]
struct Channels {
    programs: HashMap<u8, u8>,
    chorus: HashSet<u8>,
    tremolo: HashSet<u8>,
    note_count: usize,
}

/// A channel of the track being read, with the notes of it that are still held, by their key.
struct Open {
    channel: u8,
    part: usize,
    sounding: HashMap<u8, usize>,
}

struct Parser<'a> {
    bytes: &'a [u8],
    at: usize,
    division: u32,
    song: Song,
    channels: Channels,
}

pub(super) fn parse(bytes: &[u8]) -> Result<Song, Error> {
    Parser { bytes, at: 0, division: QUARTER_TICKS, song: Song::default(), channels: Channels::default() }.parse()
}

impl<'a> Parser<'a> {
    fn parse(mut self) -> Result<Song, Error> {
        if self.data(4)? != b"MThd" {
            return Err(Error::NotGuitarPro);
        }
        let header_length = self.number(4)? as usize;
        let header_end = self.at.saturating_add(header_length);
        let format = self.number(2)?;
        self.number(2)?;
        self.division = self.number(2)?;
        if format > 1 || self.division & 0x8000 != 0 {
            return Err(Error::Unsupported("MIDI".to_string()));
        }
        if self.division == 0 || header_length < 6 {
            return Err(Error::Corrupt("MIDI header"));
        }
        self.at = header_end;
        let mut track = 0;
        while self.at.saturating_add(8) <= self.bytes.len() {
            let is_track = self.data(4)? == b"MTrk";
            let length = self.number(4)? as usize;
            let end = self.at + length.min(self.bytes.len() - self.at);
            if is_track {
                self.track(track, end)?;
                track += 1;
            }
            self.at = end;
        }
        for part in &mut self.song.parts {
            part.program = part.program.or_else(|| self.channels.programs.get(&part.channel).copied());
            part.has_chorus = self.channels.chorus.contains(&part.channel);
            part.has_tremolo = self.channels.tremolo.contains(&part.channel);
            part.notes.sort_by_key(|note| (note.start, -note.key));
        }
        Ok(self.song)
    }

    fn track(&mut self, index: usize, end: usize) -> Result<(), Error> {
        let mut own: Vec<Open> = Vec::new();
        let mut name = String::new();
        let mut time: u64 = 0;
        let mut status = 0u8;
        while self.at < end {
            time += u64::from(self.variable()?);
            let tick = (time.saturating_mul(u64::from(QUARTER_TICKS)) / u64::from(self.division)).min(u64::from(MAX_TICKS)) as u32;
            let first = self.byte()?;
            if first >= 0x80 {
                status = first;
            } else {
                self.at -= 1;
            }
            if status == META {
                let kind = self.byte()?;
                let length = self.variable()? as usize;
                let data = self.data(length)?;
                if kind == TRACK_NAME {
                    name = decoded(data);
                } else {
                    self.meta(kind, data, tick);
                }
                status = 0;
            } else if status == SYSTEM_EXCLUSIVE || status == ESCAPE {
                let length = self.variable()? as usize;
                self.data(length)?;
                status = 0;
            } else if status >= 0x80 {
                self.channel_event(status, tick, &mut own)?;
            } else {
                return Err(Error::Corrupt("MIDI event"));
            }
        }
        for open in &own {
            let part = &mut self.song.parts[open.part];
            // A note never let go lasts a quarter.
            for &note in open.sounding.values() {
                part.notes[note].end = part.notes[note].start + QUARTER_TICKS;
            }
            if own.len() == 1 {
                part.name = name.clone();
            }
        }
        // The name of a first track with no notes of its own, or with several instruments, is the title of the piece.
        if self.song.title.is_empty() && index == 0 && own.len() != 1 {
            self.song.title = name;
        }
        Ok(())
    }

    fn channel_event(&mut self, status: u8, tick: u32, own: &mut Vec<Open>) -> Result<(), Error> {
        let channel = status & 0x0F;
        let first = self.byte()?;
        match status & 0xF0 {
            kind @ (ON | OFF) => {
                let velocity = self.byte()?;
                let index = own.iter().position(|open| open.channel == channel).unwrap_or_else(|| {
                    own.push(Open { channel, part: self.song.parts.len(), sounding: HashMap::new() });
                    self.song.parts.push(Part { channel, name: String::new(), program: None, has_chorus: false, has_tremolo: false, notes: Vec::new() });
                    own.len() - 1
                });
                let open = &mut own[index];
                let part = &mut self.song.parts[open.part];
                if let Some(note) = open.sounding.remove(&first) {
                    part.notes[note].end = tick;
                }
                if kind == ON && velocity > 0 && tick < MAX_TICKS && self.channels.note_count < MAX_NOTES {
                    part.program = part.program.or_else(|| self.channels.programs.get(&channel).copied());
                    open.sounding.insert(first, part.notes.len());
                    part.notes.push(MidiNote { start: tick, end: tick, key: i32::from(first & 0x7F), string: 0, fret: 0 });
                    self.channels.note_count += 1;
                }
            }
            CONTROL_CHANGE => {
                let value = self.byte()?;
                if first == CHORUS_DEPTH && value >= DEEP {
                    self.channels.chorus.insert(channel);
                }
                if first == TREMOLO_DEPTH && value >= DEEP {
                    self.channels.tremolo.insert(channel);
                }
            }
            PROGRAM_CHANGE => {
                self.channels.programs.insert(channel, first & 0x7F);
            }
            CHANNEL_PRESSURE => {}
            _ => {
                self.byte()?;
            }
        }
        Ok(())
    }

    fn meta(&mut self, kind: u8, data: &[u8], tick: u32) {
        match (kind, data) {
            (TEMPO, &[high, middle, low, ..]) => {
                let micros = u32::from(high) << 16 | u32::from(middle) << 8 | u32::from(low);
                if micros > 0 {
                    let bpm = ((MICROS_PER_MINUTE / f64::from(micros)).round() as u32).clamp(MIN_BPM, MAX_BPM);
                    self.song.tempos.insert(tick, bpm as i32);
                }
            }
            (TIME_SIGNATURE, &[numerator, power, ..]) if (1..=MAX_NUMERATOR).contains(&numerator) && power <= MAX_POWER => {
                self.song.signatures.insert(tick, (numerator, 1 << power));
            }
            (KEY_SIGNATURE, &[sharps, ..]) => {
                self.song.keys.insert(tick, i32::from(sharps as i8).clamp(-7, 7));
            }
            (MARKER, [_, ..]) => {
                self.song.markers.insert(tick, decoded(data));
            }
            _ => {}
        }
    }

    fn byte(&mut self) -> Result<u8, Error> {
        let byte = *self.bytes.get(self.at).ok_or(Error::UnexpectedEnd)?;
        self.at += 1;
        Ok(byte)
    }

    fn data(&mut self, length: usize) -> Result<&'a [u8], Error> {
        let bytes: &'a [u8] = self.bytes;
        let data = bytes.get(self.at..self.at.saturating_add(length)).ok_or(Error::UnexpectedEnd)?;
        self.at += length;
        Ok(data)
    }

    fn number(&mut self, length: usize) -> Result<u32, Error> {
        let mut value = 0;
        for _ in 0..length {
            value = value << 8 | u32::from(self.byte()?);
        }
        Ok(value)
    }

    fn variable(&mut self) -> Result<u32, Error> {
        let mut value = 0;
        for _ in 0..4 {
            let byte = self.byte()?;
            value = value << 7 | u32::from(byte & 0x7F);
            if byte < 0x80 {
                return Ok(value);
            }
        }
        Err(Error::Corrupt("MIDI number"))
    }
}

/// UTF-8 where it reads as that, else Latin-1, with nothing that is not for reading.
fn decoded(data: &[u8]) -> String {
    let read = std::str::from_utf8(data).map(str::to_string).unwrap_or_else(|_| data.iter().map(|&byte| char::from(byte)).collect());
    read.chars().filter(|character| !character.is_control()).collect::<String>().trim().to_string()
}
