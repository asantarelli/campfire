// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A bar of a rhythm as the hands play it on a chord's shape: which strings, at which frets, with which finger or in which
//! direction. The notes are the shape's own, so what is drawn, what is written and what sounds are the same; only a bass line that
//! walks or alternates reaches for notes outside it, as near to the shape as the neck allows.

use super::rhythm::{rolled, Rhythm, RhythmStrike, BEATS};
use super::Chord;
use crate::voicings::{Fret, Tuning};

/// The eighths of a bar, which every rhythm falls on.
pub const SLOTS: usize = BEATS * 2;

const MAX_FRET: i32 = 12;
const TREBLE_STRINGS: usize = 3;
const ARPEGGIO_STRINGS: usize = 4;
const HAND_SPAN: i32 = 3;
const FIFTH: i32 = 7;

/// Which way a hand strums across the strings: down, from the string at the top of the neck, or back up.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum StrumDirection {
    Down,
    Up,
}

/// A finger of the plucking hand: thumb, index, middle and ring.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
pub enum PluckingFinger {
    Thumb,
    Index,
    Middle,
    Ring,
}

impl PluckingFinger {
    /// The letter a score names the finger with.
    pub fn letter(self) -> char {
        match self {
            PluckingFinger::Thumb => 'p',
            PluckingFinger::Index => 'i',
            PluckingFinger::Middle => 'm',
            PluckingFinger::Ring => 'a',
        }
    }
}

/// A string played at a fret.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct TabNote {
    /// An index into the strings of the tuning.
    pub string: usize,
    pub fret: u8,
    /// The MIDI note it sounds.
    pub pitch: i32,
    /// The finger that plucks it, `None` where the whole hand strums it.
    pub finger: Option<PluckingFinger>,
}

/// Notes played together `beat` beats into a bar, ringing for `length` beats; where there is a stroke they are strummed, one after
/// the other in the order of `notes`.
#[derive(Debug, Clone, PartialEq)]
pub struct TabStrike {
    pub beat: f64,
    pub length: f64,
    pub notes: Vec<TabNote>,
    pub stroke: Option<StrumDirection>,
}

/// What a bar's tablature holds at one of its eighths.
#[derive(Debug, Clone, PartialEq)]
pub struct TabColumn {
    pub notes: Vec<TabNote>,
    pub stroke: Option<StrumDirection>,
}

/// One bar of `chord` played with `rhythm` on the shape `frets` (one per string of `tuning`, `None` for a muted one), or nothing for
/// a shape that sounds no string.
pub fn bar_of(rhythm: Rhythm, chord: Chord, frets: &[Fret], tuning: &Tuning) -> Vec<TabStrike> {
    let sounding: Vec<TabNote> = frets
        .iter()
        .zip(&tuning.strings)
        .enumerate()
        .filter_map(|(string, (fret, open))| fret.map(|fret| TabNote { string, fret, pitch: open + i32::from(fret), finger: None }))
        .collect();
    let Some(bass) = sounding.iter().copied().min_by_key(|note| note.pitch) else {
        return Vec::new();
    };
    // The rest in the order the strings lie, which a re-entrant instrument's pitches do not follow.
    let mut others: Vec<TabNote> = sounding.iter().copied().filter(|note| note.string != bass.string).collect();
    if others.is_empty() {
        others.push(bass);
    }
    let thumb = TabNote { finger: Some(PluckingFinger::Thumb), ..bass };
    let plucked = fingered(&others[others.len().saturating_sub(TREBLE_STRINGS)..]);
    let strike = |beat: f64, length: f64, notes: &[TabNote]| TabStrike { beat, length, notes: notes.to_vec(), stroke: None };
    match rhythm {
        Rhythm::Strum => [0.0, 2.0].iter().map(|&beat| TabStrike { beat, length: 2.0, notes: sounding.clone(), stroke: Some(StrumDirection::Down) }).collect(),
        Rhythm::UpAndDown => (0..BEATS)
            .flat_map(|beat| {
                [
                    TabStrike { beat: beat as f64, length: 0.5, notes: sounding.clone(), stroke: Some(StrumDirection::Down) },
                    TabStrike { beat: beat as f64 + 0.5, length: 0.5, notes: others.iter().rev().copied().collect(), stroke: Some(StrumDirection::Up) },
                ]
            })
            .collect(),
        Rhythm::Bolero => {
            let alternate = alternate_bass(chord, bass, &plucked, frets, tuning);
            vec![
                strike(0.0, 1.0, &[thumb]),
                strike(1.0, 0.5, &plucked),
                strike(1.5, 0.5, &plucked),
                strike(2.0, 1.0, &[alternate]),
                strike(3.0, 0.5, &plucked),
                strike(3.5, 0.5, &plucked),
            ]
        }
        Rhythm::Arpeggio => {
            let upper = &others[others.len().saturating_sub(ARPEGGIO_STRINGS)..];
            let before_fingers = upper.len().saturating_sub(TREBLE_STRINGS);
            let mut climb = vec![thumb];
            climb.extend(upper[..before_fingers].iter().map(|note| TabNote { finger: Some(PluckingFinger::Thumb), ..*note }));
            climb.extend(fingered(&upper[before_fingers..]));
            let mut wave = climb.clone();
            wave.extend(climb.iter().rev().skip(1).take(climb.len().saturating_sub(2)));
            (0..SLOTS).map(|eighth| strike(eighth as f64 * 0.5, (BEATS as f64 - eighth as f64 * 0.5).min(1.0), &[wave[eighth % wave.len()]])).collect()
        }
        Rhythm::Ballad => std::iter::once(strike(0.0, BEATS as f64, &[thumb])).chain((0..BEATS).map(|beat| strike(beat as f64, 1.0, &plucked))).collect(),
        Rhythm::WalkingBass => {
            let intervals = chord.intervals();
            let mut walked: Vec<i32> = [1, 2].iter().map(|&index| bass.pitch + (chord.root + intervals.get(index).copied().unwrap_or(FIFTH) - bass.pitch).rem_euclid(12)).collect();
            walked.push(bass.pitch + 11);
            std::iter::once(thumb)
                .chain(walked.into_iter().map(|pitch| placed(pitch, frets, tuning).map_or(thumb, |note| TabNote { finger: Some(PluckingFinger::Thumb), ..note })))
                .enumerate()
                .map(|(beat, note)| strike(beat as f64, 1.0, &[note]))
                .collect()
        }
    }
}

/// What each of the [`SLOTS`] eighths of a bar of `strikes` holds, `None` for one nothing new is played on.
pub fn columns(strikes: &[TabStrike]) -> Vec<Option<TabColumn>> {
    (0..SLOTS)
        .map(|slot| {
            let here: Vec<&TabStrike> = strikes.iter().filter(|strike| (strike.beat * 2.0) as usize == slot).collect();
            if here.is_empty() {
                return None;
            }
            let mut notes: Vec<TabNote> = Vec::new();
            for note in here.iter().flat_map(|strike| &strike.notes) {
                if !notes.iter().any(|known| known.string == note.string) {
                    notes.push(*note);
                }
            }
            Some(TabColumn { notes, stroke: here.iter().find_map(|strike| strike.stroke) })
        })
        .collect()
}

/// What is heard of `strikes`: a strum's notes a moment apart, as a hand crosses the strings, and plucked ones at once.
pub fn sounds(strikes: &[TabStrike]) -> Vec<RhythmStrike> {
    strikes
        .iter()
        .flat_map(|strike| {
            let pitches: Vec<i32> = strike.notes.iter().map(|note| note.pitch).collect();
            if strike.stroke.is_none() {
                vec![RhythmStrike { beat: strike.beat, length: strike.length, pitches }]
            } else {
                rolled(strike.beat, strike.length, &pitches).collect()
            }
        })
        .collect()
}

/// `notes` plucked with the index, middle and ring fingers, from the first of them on.
fn fingered(notes: &[TabNote]) -> Vec<TabNote> {
    const FINGERS: [PluckingFinger; 3] = [PluckingFinger::Index, PluckingFinger::Middle, PluckingFinger::Ring];
    notes.iter().enumerate().map(|(index, note)| TabNote { finger: Some(FINGERS.get(index).copied().unwrap_or(PluckingFinger::Ring)), ..*note }).collect()
}

/// The other bass of an alternating bass: the chord's fifth (the root where the bass is the fifth already), taken from the shape
/// where one of the strings the fingers leave free holds it, and otherwise from the nearest fret.
fn alternate_bass(chord: Chord, bass: TabNote, plucked: &[TabNote], frets: &[Fret], tuning: &Tuning) -> TabNote {
    let fifth = chord.root + chord.intervals().into_iter().find(|interval| (6..=8).contains(&interval.rem_euclid(12))).unwrap_or(FIFTH);
    let wanted = if (fifth - bass.pitch).rem_euclid(12) == 0 { chord.root } else { fifth };
    let position = position_of(frets);
    let found = (bass.pitch - FIFTH..=bass.pitch + 12)
        .filter(|&pitch| pitch != bass.pitch && (wanted - pitch).rem_euclid(12) == 0)
        .flat_map(|pitch| placements(pitch, tuning))
        .filter(|note| !plucked.iter().any(|taken| taken.string == note.string) && reach(note.fret, position) <= 1)
        .min_by_key(|note| (reach(note.fret, position), frets.get(note.string).copied().flatten() != Some(note.fret), (note.pitch - (bass.pitch + FIFTH)).abs()));
    TabNote { finger: Some(PluckingFinger::Thumb), ..found.unwrap_or(bass) }
}

/// Where to play `pitch` with the hand on the shape `frets`, or `None` for a note no string reaches.
fn placed(pitch: i32, frets: &[Fret], tuning: &Tuning) -> Option<TabNote> {
    let position = position_of(frets);
    placements(pitch, tuning).into_iter().min_by_key(|note| (reach(note.fret, position), (i32::from(note.fret) - position).abs(), note.string))
}

/// Every string `pitch` can be played on.
fn placements(pitch: i32, tuning: &Tuning) -> Vec<TabNote> {
    tuning
        .strings
        .iter()
        .enumerate()
        .filter_map(|(string, open)| {
            let fret = pitch - open;
            (0..=MAX_FRET).contains(&fret).then(|| TabNote { string, fret: fret as u8, pitch, finger: None })
        })
        .collect()
}

/// The lowest fret the hand holding `frets` covers.
fn position_of(frets: &[Fret]) -> i32 {
    frets.iter().flatten().copied().filter(|&fret| fret > 0).min().map_or(1, i32::from)
}

/// How many frets `fret` lies outside what a hand at `position` covers, an open string costing nothing.
fn reach(fret: u8, position: i32) -> i32 {
    let fret = i32::from(fret);
    if fret == 0 || (position..=position + HAND_SPAN).contains(&fret) {
        0
    } else if fret < position {
        position - fret
    } else {
        fret - position - HAND_SPAN
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const OPEN_C: [Fret; 6] = [None, Some(3), Some(2), Some(0), Some(1), Some(0)];

    fn bar(rhythm: Rhythm) -> Vec<TabStrike> {
        bar_of(rhythm, Chord::new(0, ""), &OPEN_C, &Tuning::guitar())
    }

    fn fingers(notes: &[TabNote]) -> String {
        notes.iter().filter_map(|note| note.finger).map(PluckingFinger::letter).collect()
    }

    #[test]
    fn an_arpeggio_climbs_from_the_thumb_through_the_fingers_and_back() {
        let played: Vec<TabNote> = bar(Rhythm::Arpeggio).iter().map(|strike| strike.notes[0]).collect();
        assert_eq!(played.iter().map(|note| note.string).collect::<Vec<_>>(), [1, 2, 3, 4, 5, 4, 3, 2]);
        assert_eq!(fingers(&played), "ppimamip");
    }

    #[test]
    fn a_muted_string_is_never_played() {
        for rhythm in [Rhythm::Strum, Rhythm::UpAndDown, Rhythm::Arpeggio, Rhythm::Ballad] {
            assert!(bar(rhythm).iter().flat_map(|strike| &strike.notes).all(|note| note.string != 0), "{rhythm:?}");
        }
    }

    #[test]
    fn a_strum_crosses_the_strings_down_and_up_again_without_the_bass() {
        let strikes = bar(Rhythm::UpAndDown);
        assert_eq!(strikes[0].stroke, Some(StrumDirection::Down));
        assert_eq!(strikes[0].notes.iter().map(|note| note.string).collect::<Vec<_>>(), [1, 2, 3, 4, 5]);
        assert_eq!(strikes[1].stroke, Some(StrumDirection::Up));
        assert_eq!(strikes[1].notes.iter().map(|note| note.string).collect::<Vec<_>>(), [5, 4, 3, 2]);
    }

    #[test]
    fn the_bolero_alternates_the_bass_with_the_fifth_below_it() {
        let strikes = bar(Rhythm::Bolero);
        let (bass, alternate) = (strikes[0].notes[0], strikes[3].notes[0]);
        assert_eq!((bass.pitch, alternate.pitch), (48, 43));
        assert_eq!((alternate.string, alternate.fret), (0, 3));
        assert_eq!(fingers(&strikes[1].notes), "ima");
    }

    #[test]
    fn a_walking_bass_goes_through_the_third_and_the_fifth_to_the_note_under_the_octave() {
        let notes: Vec<TabNote> = bar(Rhythm::WalkingBass).iter().map(|strike| strike.notes[0]).collect();
        assert_eq!(notes.iter().map(|note| note.pitch).collect::<Vec<_>>(), [48, 52, 55, 59]);
        assert!(notes.iter().all(|note| Tuning::guitar().strings[note.string] + i32::from(note.fret) == note.pitch && note.fret <= 4), "{notes:?}");
    }

    #[test]
    fn the_thumb_takes_the_lowest_note_of_a_re_entrant_instrument() {
        let frets = [Some(0), Some(0), Some(0), Some(3)];
        let first = bar_of(Rhythm::Arpeggio, Chord::new(0, ""), &frets, &Tuning::ukulele())[0].notes[0];
        assert_eq!((first.string, first.pitch), (1, 60));
    }

    #[test]
    fn what_is_heard_is_what_is_drawn() {
        let strikes = bar(Rhythm::Ballad);
        let drawn: Vec<i32> = strikes.iter().flat_map(|strike| strike.notes.iter().map(|note| note.pitch)).collect();
        assert_eq!(sounds(&strikes).iter().flat_map(|strike| strike.pitches.clone()).collect::<Vec<_>>(), drawn);
    }

    #[test]
    fn plucked_notes_of_one_moment_share_a_column() {
        let columns = columns(&bar(Rhythm::Ballad));
        assert_eq!(columns.len(), SLOTS);
        assert_eq!(columns[0].as_ref().map(|column| column.notes.len()), Some(4));
        assert!(columns[1].is_none());
    }

    #[test]
    fn a_shape_that_sounds_nothing_has_no_tablature() {
        assert!(bar_of(Rhythm::Strum, Chord::new(0, ""), &[None; 6], &Tuning::guitar()).is_empty());
    }
}
