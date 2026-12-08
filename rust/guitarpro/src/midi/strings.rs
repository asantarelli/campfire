// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! Puts the notes of a part on the strings of the instrument they fit, a note keeping its string while it is held. Of the places a note
//! can be played at, the one nearest the hand is taken; a note out of the instrument's reach is moved by octaves into it, and where no
//! string is free the one held longest is let go.

use super::parser::{MidiNote, Part};

const GUITAR: [i32; 6] = [64, 59, 55, 50, 45, 40];
const SEVEN_STRINGS: [i32; 7] = [64, 59, 55, 50, 45, 40, 35];
const BASS: [i32; 4] = [43, 38, 33, 28];
const FIVE_STRING_BASS: [i32; 5] = [43, 38, 33, 28, 23];

/// The open notes of the strings of a drum track, which count for nothing: a fret is the number of the drum.
const DRUMS: [i32; 6] = [0; 6];

const HIGHEST_BASS_NOTE: i32 = 55;
const FRETS: i32 = 24;

pub(super) fn tuning_of(part: &Part) -> Vec<i32> {
    if part.is_percussion() {
        return DRUMS.to_vec();
    }
    let keys = || part.notes.iter().map(|note| note.key);
    let (Some(lowest), Some(highest)) = (keys().min(), keys().max()) else { return GUITAR.to_vec() };
    let is_bass = part.program.is_some_and(|program| (32..=39).contains(&program))
        || !part.program.is_some_and(|program| (24..=31).contains(&program)) && highest <= HIGHEST_BASS_NOTE && lowest < GUITAR[5];
    if is_bass {
        if (FIVE_STRING_BASS[4]..BASS[3]).contains(&lowest) {
            FIVE_STRING_BASS.to_vec()
        } else {
            BASS.to_vec()
        }
    } else if (SEVEN_STRINGS[6]..GUITAR[5]).contains(&lowest) {
        SEVEN_STRINGS.to_vec()
    } else {
        GUITAR.to_vec()
    }
}

/// Gives every note its string and fret, and answers those that could be given one.
///
/// `notes` are in the order they start, the highest first of those that start together.
pub(super) fn place(mut notes: Vec<MidiNote>, strings: &[i32], is_percussion: bool) -> Vec<MidiNote> {
    // The note each string holds.
    let mut held: Vec<Option<usize>> = vec![None; strings.len()];
    let mut placed = Vec::with_capacity(notes.len());
    let mut hand = 0;
    for index in 0..notes.len() {
        if !is_percussion {
            notes[index].key = within_reach(notes[index].key, strings);
        }
        let note = notes[index];
        let fret_on = |string: usize| if is_percussion { note.key } else { note.key - strings[string] };
        let reaching: Vec<usize> = (0..strings.len()).filter(|&string| is_percussion || (0..=FRETS).contains(&fret_on(string))).collect();
        let free = reaching
            .iter()
            .copied()
            .filter(|&string| held[string].is_none_or(|before| notes[before].end <= note.start))
            .min_by(|&one, &other| if is_percussion { one.cmp(&other) } else { cost(fret_on(one), hand).total_cmp(&cost(fret_on(other), hand)) });
        let string = match free {
            Some(string) => string,
            None => {
                let longest = reaching
                    .iter()
                    .filter_map(|&string| held[string].map(|before| (string, before)))
                    .filter(|&(_, before)| notes[before].start < note.start)
                    .min_by_key(|&(_, before)| notes[before].start);
                let Some((string, before)) = longest else { continue };
                notes[before].end = note.start;
                string
            }
        };
        notes[index].string = string as u8 + 1;
        notes[index].fret = fret_on(string);
        if !is_percussion && notes[index].fret > 0 {
            hand = notes[index].fret;
        }
        held[string] = Some(index);
        placed.push(index);
    }
    placed.into_iter().map(|index| notes[index]).filter(|note| note.end > note.start).collect()
}

fn cost(fret: i32, hand: i32) -> f64 {
    if fret == 0 {
        1.0
    } else {
        f64::from((fret - hand).abs()) + f64::from(fret) / 8.0
    }
}

fn within_reach(key: i32, strings: &[i32]) -> i32 {
    let mut moved = key;
    while strings.iter().min().is_some_and(|&lowest| moved < lowest) {
        moved += 12;
    }
    while strings.iter().max().is_some_and(|&highest| moved > highest + FRETS) {
        moved -= 12;
    }
    moved
}
