// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The beats of one part, a measure at a time: a beat starts wherever a note starts or ends, a note that goes on is tied, and what no
//! single figure lasts is written as several tied together.

use std::collections::{BTreeMap, BTreeSet};

use super::grid::Grid;
use super::parser::MidiNote;
use crate::editing::rest_of;
use crate::model::{Beat, BeatStatus, Duration, Measure, MeasureHeader, Note, NoteEffects, NoteKind, QUARTER_TICKS};

/// The figures a beat is written with, the longest first, as `(value, dotted)`.
const STRAIGHT_FIGURES: [(u8, bool); 11] =
    [(1, false), (2, true), (2, false), (4, true), (4, false), (8, true), (8, false), (16, true), (16, false), (32, true), (32, false)];
const TRIPLET_FIGURES: [u8; 3] = [4, 8, 16];

/// `notes` are in the order they start, each already on its string and on the `grid`; `tempos` are the tempo changes this part is to
/// say, by the tick of the file they are at.
pub(super) fn measures_of(notes: &[MidiNote], headers: &[MeasureHeader], grid: &Grid, tempos: &BTreeMap<u32, i32>) -> Vec<Measure> {
    let mut next = 0;
    let mut sounding: Vec<MidiNote> = Vec::new();
    let mut from = 0;
    headers
        .iter()
        .map(|header| {
            let to = from + header.length();
            while next < notes.len() && notes[next].start < to {
                sounding.push(notes[next]);
                next += 1;
            }
            let mut cuts: BTreeSet<u32> = [from, to].into_iter().collect();
            cuts.extend(sounding.iter().flat_map(|note| [note.start, note.end]));
            cuts.extend(tempos.range(from..=to).map(|(&tick, _)| tick));
            cuts.extend(grid.bounds(from, to));
            let cuts: Vec<u32> = cuts.range(from..=to).copied().collect();
            let beats = cuts.windows(2).flat_map(|pair| beats_of(pair[0], pair[1], &sounding, grid, tempos.get(&pair[0]).copied())).collect();
            sounding.retain(|note| note.end > to);
            from = to;
            Measure { voices: vec![beats, Vec::new()] }
        })
        .collect()
}

fn beats_of(start: u32, end: u32, sounding: &[MidiNote], grid: &Grid, tempo: Option<i32>) -> Vec<Beat> {
    let figures: Vec<Duration> = if grid.is_triplet(start) && (end - start) % QUARTER_TICKS != 0 {
        TRIPLET_FIGURES.iter().map(|&value| Duration { enters: 3, times: 2, ..Duration::new(value) }).collect()
    } else {
        STRAIGHT_FIGURES.iter().map(|&(value, is_dotted)| Duration { is_dotted, ..Duration::new(value) }).collect()
    };
    let mut held: Vec<&MidiNote> = sounding.iter().filter(|note| note.start <= start && note.end > start).collect();
    held.sort_by_key(|note| note.string);
    let mut beats = Vec::new();
    let mut at = start;
    while at < end {
        let Some(&figure) = figures.iter().find(|figure| figure.ticks() <= end - at) else { break };
        let notes = held
            .iter()
            .map(|note| {
                let kind = if note.start == at { NoteKind::Normal } else { NoteKind::Tie };
                Note { string: note.string, fret: note.fret, kind, effects: NoteEffects::default() }
            })
            .collect();
        let status = if held.is_empty() { BeatStatus::Rest } else { BeatStatus::Normal };
        beats.push(Beat { status, notes, tempo: tempo.filter(|_| at == start), ..rest_of(figure) });
        at += figure.ticks();
    }
    beats
}
