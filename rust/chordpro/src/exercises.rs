// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The exercises of the practice academy, worked out for whatever strings the player's instrument has: the finger patterns, a
//! scale or an arpeggio in one position of the neck, and the follower that says when the note asked for has been played.
//!
//! Every list of open strings here is in the order of a neck diagram's rows, the highest string first.

use crate::scales::Scale;

/// The frets every exercise stays within: those a neck diagram draws.
pub const MAX_FRET: u8 = 12;

const POSITION_REACH: i32 = 4;
const FOUR_FINGERS: [i32; 4] = [0, 1, 2, 3];
const ALTERNATE_FINGERS: [i32; 4] = [0, 2, 1, 3];
const PEDAL_FINGERS: [i32; 4] = [0, 1, 3, 1];

/// A note of an exercise, one at a time.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct ExerciseNote {
    /// The row of its string counted from the top of a neck diagram.
    pub row: usize,
    pub fret: u8,
    /// The fretting finger, from 1 (index) to 4 (little), 0 for an open string.
    pub finger: u8,
    /// The MIDI note it sounds.
    pub pitch: i32,
}

/// The exercises that train the fretting hand, each at most four frets wide from the fret it starts at.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum FingerPattern {
    /// Fingers 1 2 3 4 on every string from the lowest, then back down the strings one fret higher.
    Spider,
    /// Fingers 1 3 2 4 on every string from the lowest.
    Alternate,
    /// Fingers 4 3 2 1 on every string from the highest, which works the little finger.
    LittleFinger,
    /// Fingers 1 2 3 4, a fret further up on every higher string.
    Diagonal,
    /// Fingers 1 2 3 4 on strings that are skipped over: the first, the third, the second, the fourth and so on.
    Skipping,
    /// A pedal note on the second string between fingers 1, 2 and 4 on the first, up and back, as neoclassical runs go.
    Pedal,
}

impl FingerPattern {
    pub const ALL: [FingerPattern; 6] = [FingerPattern::Spider, FingerPattern::Alternate, FingerPattern::LittleFinger, FingerPattern::Diagonal, FingerPattern::Skipping, FingerPattern::Pedal];

    pub fn name(self) -> &'static str {
        match self {
            FingerPattern::Spider => "Araña",
            FingerPattern::Alternate => "Alternado",
            FingerPattern::LittleFinger => "Meñique",
            FingerPattern::Diagonal => "Diagonal",
            FingerPattern::Skipping => "Salto de cuerdas",
            FingerPattern::Pedal => "Nota pedal",
        }
    }
}

/// The arpeggios the academy walks.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Arpeggio {
    pub name: &'static str,
    pub intervals: &'static [i32],
    /// What a chord's name carries after its root, `m7`.
    pub suffix: &'static str,
}

pub const ARPEGGIOS: [Arpeggio; 6] = [
    Arpeggio { name: "Mayor", intervals: &[0, 4, 7], suffix: "" },
    Arpeggio { name: "Menor", intervals: &[0, 3, 7], suffix: "m" },
    Arpeggio { name: "Séptima", intervals: &[0, 4, 7, 10], suffix: "7" },
    Arpeggio { name: "Séptima mayor", intervals: &[0, 4, 7, 11], suffix: "maj7" },
    Arpeggio { name: "Menor séptima", intervals: &[0, 3, 7, 10], suffix: "m7" },
    Arpeggio { name: "Disminuido", intervals: &[0, 3, 6, 9], suffix: "dim7" },
];

/// The scales the academy walks: those a player reaches for first, and the Phrygian of flamenco.
pub const ACADEMY_SCALES: [Scale; 12] = [
    Scale { name: "Mayor", intervals: &[0, 2, 4, 5, 7, 9, 11] },
    Scale { name: "Menor natural", intervals: &[0, 2, 3, 5, 7, 8, 10] },
    Scale { name: "Pentatónica menor", intervals: &[0, 3, 5, 7, 10] },
    Scale { name: "Pentatónica mayor", intervals: &[0, 2, 4, 7, 9] },
    Scale { name: "Blues", intervals: &[0, 3, 5, 6, 7, 10] },
    Scale { name: "Dórica", intervals: &[0, 2, 3, 5, 7, 9, 10] },
    Scale { name: "Mixolidia", intervals: &[0, 2, 4, 5, 7, 9, 10] },
    Scale { name: "Menor armónica", intervals: &[0, 2, 3, 5, 7, 8, 11] },
    Scale { name: "Menor melódica", intervals: &[0, 2, 3, 5, 7, 9, 11] },
    Scale { name: "Blues mayor", intervals: &[0, 2, 3, 4, 7, 9] },
    Scale { name: "Cromática", intervals: &[0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11] },
    Scale { name: "Frigia", intervals: &[0, 1, 3, 5, 7, 8, 10] },
];

/// The notes of `pattern` on `open_strings`, its first finger at `base_fret`, which is held inside the frets the exercise fits in.
pub fn finger_exercise(pattern: FingerPattern, open_strings: &[i32], base_fret: u8) -> Vec<ExerciseNote> {
    if open_strings.is_empty() {
        return Vec::new();
    }
    let base = i32::from(base_fret.clamp(1, highest_base_fret(pattern, open_strings.len())));
    let low_to_high: Vec<usize> = (0..open_strings.len()).rev().collect();
    let run = |row: usize, first_fret: i32, offsets: &[i32]| -> Vec<ExerciseNote> {
        offsets
            .iter()
            .map(|offset| ExerciseNote { row, fret: (first_fret + offset) as u8, finger: (offset + 1) as u8, pitch: open_strings[row] + first_fret + offset })
            .collect()
    };
    match pattern {
        FingerPattern::Spider => {
            let up = low_to_high.iter().flat_map(|&row| run(row, base, &FOUR_FINGERS));
            let down = low_to_high.iter().rev().flat_map(|&row| run(row, base + 1, &FOUR_FINGERS));
            up.chain(down).collect()
        }
        FingerPattern::Alternate => low_to_high.iter().flat_map(|&row| run(row, base, &ALTERNATE_FINGERS)).collect(),
        FingerPattern::LittleFinger => {
            let backwards = [3, 2, 1, 0];
            low_to_high.iter().rev().flat_map(|&row| run(row, base, &backwards)).collect()
        }
        FingerPattern::Diagonal => low_to_high.iter().enumerate().flat_map(|(string, &row)| run(row, base + string as i32, &FOUR_FINGERS)).collect(),
        FingerPattern::Skipping => skipped_strings(open_strings.len()).into_iter().flat_map(|string| run(low_to_high[string], base, &FOUR_FINGERS)).collect(),
        FingerPattern::Pedal => {
            let pedal = run(1.min(open_strings.len() - 1), base, &[0])[0];
            run(0, base, &PEDAL_FINGERS).into_iter().flat_map(|note| [pedal, note]).collect()
        }
    }
}

/// The highest fret `pattern` can start at on `strings` strings without running past [`MAX_FRET`].
pub fn highest_base_fret(pattern: FingerPattern, strings: usize) -> u8 {
    let reach = match pattern {
        FingerPattern::Spider => FOUR_FINGERS.len() as i32,
        FingerPattern::Diagonal => FOUR_FINGERS.len() as i32 - 1 + (strings as i32 - 1).max(0),
        _ => FOUR_FINGERS.len() as i32 - 1,
    };
    (i32::from(MAX_FRET) - reach).max(1) as u8
}

/// The notes of `intervals` (semitones above `root`, a pitch class: a scale's or a chord's) that lie in the position at
/// `base_fret`, five frets wide, played up from the lowest and back down without repeating the top. A pitch found on two strings
/// is played once, where it is nearer the nut.
pub fn position_exercise(intervals: &[i32], root: i32, open_strings: &[i32], base_fret: u8) -> Vec<ExerciseNote> {
    let base = i32::from(base_fret.min(highest_position()));
    let classes: Vec<i32> = intervals.iter().map(|interval| (root + interval).rem_euclid(12)).collect();
    let mut up = Vec::new();
    for (row, open) in open_strings.iter().enumerate() {
        for fret in base..=base + POSITION_REACH {
            let pitch = open + fret;
            if classes.contains(&pitch.rem_euclid(12)) {
                up.push(ExerciseNote { row, fret: fret as u8, finger: finger_at(fret, base), pitch });
            }
        }
    }
    up.sort_by_key(|note| (note.pitch, note.fret));
    up.dedup_by_key(|note| note.pitch);
    let down: Vec<ExerciseNote> = up.iter().rev().skip(1).copied().collect();
    up.extend(down);
    up
}

/// The highest fret a position can start at without running past [`MAX_FRET`].
pub fn highest_position() -> u8 {
    MAX_FRET - POSITION_REACH as u8
}

fn finger_at(fret: i32, base: i32) -> u8 {
    if fret == 0 {
        0
    } else {
        (fret - base.max(1) + 1).clamp(1, FOUR_FINGERS.len() as i32) as u8
    }
}

/// The strings the skipping exercise visits, counted from the lowest: two up, one back.
fn skipped_strings(strings: usize) -> Vec<usize> {
    if strings < 3 {
        (0..strings).collect()
    } else {
        (0..strings - 2).flat_map(|string| [string, string + 2]).chain([strings - 2, strings - 1]).collect()
    }
}

/// Follows a player through an exercise by what is heard: it says when the note asked for has been played. Notes are MIDI
/// numbers, so the right name in the wrong octave is not the note.
#[derive(Debug, Default)]
pub struct NoteFollower {
    /// The note that was last taken, until something else (or silence) is heard: a string still ringing is not played again.
    ringing: Option<i32>,
}

impl NoteFollower {
    /// Takes what is heard now, `None` for no clear note, and says whether `target` has just been played.
    pub fn hear(&mut self, note: Option<i32>, target: i32) -> bool {
        if note != self.ringing {
            self.ringing = None;
        }
        if note != Some(target) || self.ringing.is_some() {
            return false;
        }
        self.ringing = note;
        true
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// A guitar's strings as a neck diagram draws them, the high E first.
    const GUITAR: [i32; 6] = [64, 59, 55, 50, 45, 40];

    fn pitches(notes: &[ExerciseNote]) -> Vec<i32> {
        notes.iter().map(|note| note.pitch).collect()
    }

    #[test]
    fn the_pedal_exercise_returns_to_the_second_string_between_every_note_of_the_first() {
        let notes = finger_exercise(FingerPattern::Pedal, &GUITAR, 5);
        assert_eq!(notes.iter().map(|note| note.row).collect::<Vec<_>>(), [1, 0, 1, 0, 1, 0, 1, 0]);
        assert_eq!(notes.iter().map(|note| note.fret).collect::<Vec<_>>(), [5, 5, 5, 6, 5, 8, 5, 6]);
        assert_eq!(notes.iter().map(|note| note.finger).collect::<Vec<_>>(), [1, 1, 1, 2, 1, 4, 1, 2]);
    }

    #[test]
    fn the_spider_starts_on_the_lowest_string_with_one_finger_per_fret() {
        let notes = finger_exercise(FingerPattern::Spider, &GUITAR, 1);
        assert_eq!(notes[..4].iter().map(|note| note.finger).collect::<Vec<_>>(), [1, 2, 3, 4]);
        assert_eq!(pitches(&notes[..4]), [41, 42, 43, 44]);
        assert!(notes[..4].iter().all(|note| note.row == GUITAR.len() - 1));
        assert_eq!(notes.len(), GUITAR.len() * 8);
    }

    #[test]
    fn no_exercise_runs_past_the_frets_a_neck_draws() {
        for pattern in FingerPattern::ALL {
            let notes = finger_exercise(pattern, &GUITAR, 30);
            assert!(notes.iter().all(|note| (1..=MAX_FRET).contains(&note.fret)), "{pattern:?}");
        }
    }

    #[test]
    fn every_pattern_works_on_four_strings() {
        let ukulele = [69, 64, 60, 67];
        for pattern in FingerPattern::ALL {
            let notes = finger_exercise(pattern, &ukulele, 2);
            assert!(!notes.is_empty() && notes.iter().all(|note| note.row < ukulele.len()), "{pattern:?}");
        }
    }

    #[test]
    fn a_scale_in_a_position_climbs_and_comes_back_without_repeating_a_pitch_on_the_way_up() {
        let notes = position_exercise(&[0, 2, 4, 5, 7, 9, 11], 0, &GUITAR, 0);
        let up = pitches(&notes[..notes.len() / 2 + 1]);
        assert!(up.windows(2).all(|pair| pair[0] < pair[1]));
        let mut back = pitches(&notes[notes.len() - up.len()..]);
        back.reverse();
        assert_eq!(back, up);
        assert_eq!(up[0], 40);
        assert!(notes.iter().all(|note| note.fret <= 4));
        assert!(notes.iter().filter(|note| note.fret == 0).all(|note| note.finger == 0));
    }

    #[test]
    fn a_note_is_taken_once_and_only_again_after_something_else_is_heard() {
        let mut follower = NoteFollower::default();
        assert!(!follower.hear(Some(41), 40));
        assert!(follower.hear(Some(40), 40));
        assert!(!follower.hear(Some(40), 40));
        assert!(!follower.hear(None, 40));
        assert!(follower.hear(Some(40), 40));
    }

    #[test]
    fn the_same_name_an_octave_away_is_not_the_note() {
        assert!(!NoteFollower::default().hear(Some(52), 40));
    }
}
