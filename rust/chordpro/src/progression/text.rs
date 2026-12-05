// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The song a progression makes, as the text of a ChordPro file with no header, the tablature of its rhythms included.

use super::tab::{bar_of, columns, PluckingFinger, StrumDirection, TabColumn, TabStrike, SLOTS};
use super::{Chord, Progression, Section, SectionKind};
use crate::voicings::{Fret, Tuning};

const NO_CHORD: &str = "N.C.";
const BARS_PER_LINE: usize = 4;
const BARS_PER_SYSTEM: usize = 2;
/// A bar narrow enough to fit a phone whole.
const SLOT_WIDTH: usize = 3;
const BAR_WIDTH: usize = SLOTS * SLOT_WIDTH + 2;

/// A bar of tablature to be written: the chord named over it and what it plays.
struct WrittenBar {
    chord: String,
    strikes: Vec<TabStrike>,
}

/// Each section of `progression` that has chords as a ChordPro section named by `label`, a bar per bracket and four bars a line. A
/// section played more than once says how many times after its name; a silent bar is `N.C.`. The key is that of the first chord
/// chosen.
///
/// With a fretted `tuning` and the shapes `shape_of` gives (`None` for a chord without one), a section also gets the tablature of
/// its rhythm inside it: one bar for each chord it plays, in the order they first come. A section whose tablature an earlier one
/// already shows gets none.
pub fn song_text(
    progression: &Progression,
    prefer_flats: bool,
    tempo: u32,
    tuning: Option<&Tuning>,
    shape_of: &dyn Fn(Chord) -> Option<Vec<Fret>>,
    label: &dyn Fn(usize) -> String,
) -> String {
    let mut written: Vec<String> = Vec::new();
    let mut sections: Vec<String> = Vec::new();
    for (index, section) in progression.sections.iter().enumerate().filter(|(_, section)| !section.steps.is_empty()) {
        let environment = match section.kind {
            SectionKind::Chorus => "chorus",
            SectionKind::Bridge => "bridge",
            SectionKind::Intro | SectionKind::Verse => "verse",
        };
        let times = if section.repeats > 1 { format!(" (x{})", section.repeats) } else { String::new() };
        let bars: Vec<String> = section
            .steps
            .iter()
            .flat_map(|step| std::iter::repeat_n(format!("[{}]", step.chord.map_or_else(|| NO_CHORD.to_string(), |chord| chord.name(prefer_flats))), usize::from(step.bars)))
            .collect();
        let lines: Vec<String> = bars.chunks(BARS_PER_LINE).map(|line| line.join(" ")).collect();
        let mut body = lines.join("\n");
        if let Some(tab) = tuning.and_then(|tuning| tab_of(section, prefer_flats, tuning, shape_of)) {
            if !written.contains(&tab) {
                body = format!("{body}\n{tab}");
                written.push(tab);
            }
        }
        sections.push(format!("{{start_of_{environment}: {}{times}}}\n{body}\n{{end_of_{environment}}}", label(index)));
    }
    let key = progression
        .sections
        .iter()
        .find_map(Section::tonic)
        .map(|tonic| format!("{{key: {}}}\n", Chord::new(tonic.root, if tonic.is_minor() { "m" } else { "" }).name(prefer_flats)))
        .unwrap_or_default();
    format!("{key}{{tempo: {tempo}}}\n\n{}\n", sections.join("\n\n"))
}

/// The tablature environment of `section`, or `None` where none of its chords has a shape to play.
fn tab_of(section: &Section, prefer_flats: bool, tuning: &Tuning, shape_of: &dyn Fn(Chord) -> Option<Vec<Fret>>) -> Option<String> {
    let mut chords: Vec<Chord> = Vec::new();
    for chord in section.steps.iter().filter_map(|step| step.chord) {
        if !chords.contains(&chord) {
            chords.push(chord);
        }
    }
    let bars: Vec<WrittenBar> = chords
        .into_iter()
        .filter_map(|chord| {
            let strikes = bar_of(section.rhythm, chord, &shape_of(chord)?, tuning);
            (!strikes.is_empty()).then(|| WrittenBar { chord: chord.name(prefer_flats), strikes })
        })
        .collect();
    if bars.is_empty() {
        return None;
    }
    let instrument = if tuning.strings.len() == 4 { "ukulele" } else { "guitar" };
    Some(format!("{{start_of_tab-{instrument}}}\n{}\n{{end_of_tab}}", tab_lines(&bars, tuning).join("\n")))
}

/// The names of the strings as a staff writes them, the top line's first: the highest of those that share a name in lowercase.
fn string_names(tuning: &Tuning) -> Vec<String> {
    const NAMES: [&str; 12] = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
    let notes: Vec<i32> = tuning.strings.iter().rev().copied().collect();
    let names: Vec<&str> = notes.iter().map(|note| NAMES[note.rem_euclid(12) as usize]).collect();
    let width = names.iter().map(|name| name.len()).max().unwrap_or(0);
    names
        .iter()
        .zip(&notes)
        .map(|(name, &note)| {
            let sharing = names.iter().zip(&notes).filter(|(other, _)| *other == name);
            let is_highest_of_shared = sharing.clone().count() > 1 && sharing.map(|(_, &other)| other).max() == Some(note);
            let name = if is_highest_of_shared { name.to_lowercase() } else { (*name).to_string() };
            format!("{name:>width$}")
        })
        .collect()
}

/// The lines of a tablature holding `bars`: the chord names over the staff, and under it the plucking finger or the strum's direction
/// of every moment. Where strings are plucked together, each finger gets a line of its own, so that their letters stand one under
/// the other. Two bars to a system, with a blank line between systems.
fn tab_lines(bars: &[WrittenBar], tuning: &Tuning) -> Vec<String> {
    let names = string_names(tuning);
    let margin = " ".repeat(names[0].len() + 1);
    let mut lines: Vec<String> = Vec::new();
    for (index, system) in bars.chunks(BARS_PER_SYSTEM).enumerate() {
        if index > 0 {
            lines.push(String::new());
        }
        let shown: Vec<Vec<Option<TabColumn>>> = system.iter().map(|bar| columns(&bar.strikes)).collect();
        let chords: String = system.iter().map(|bar| format!("{:<BAR_WIDTH$}", bar.chord)).collect();
        lines.push(format!("{margin} {chords}"));
        for (row, name) in names.iter().enumerate() {
            // The top line of a tab is the last of the tuning's strings.
            let string = tuning.strings.len() - 1 - row;
            let staff: String = shown
                .iter()
                .map(|bar| {
                    let slots: String = bar
                        .iter()
                        .map(|column| {
                            let fret = column.as_ref().and_then(|column| column.notes.iter().find(|note| note.string == string)).map(|note| note.fret.to_string()).unwrap_or_default();
                            format!("{fret:-<SLOT_WIDTH$}")
                        })
                        .collect();
                    format!("-{slots}|")
                })
                .collect();
            lines.push(format!("{name}|{staff}"));
        }
        for hand in hand_rows(&shown) {
            let line: String = shown.iter().map(|bar| format!(" {} ", bar.iter().map(|column| format!("{:<SLOT_WIDTH$}", hand.of(column.as_ref()))).collect::<String>())).collect();
            lines.push(format!("{margin}{line}"));
        }
    }
    lines.iter().map(|line| line.trim_end().to_string()).collect()
}

/// What a line under the staff says: the whole hand, or one finger of it.
enum HandRow {
    Whole,
    Finger(PluckingFinger),
}

impl HandRow {
    fn of(&self, column: Option<&TabColumn>) -> String {
        match self {
            HandRow::Whole => match column.and_then(|column| column.stroke) {
                Some(StrumDirection::Down) => "↓".to_string(),
                Some(StrumDirection::Up) => "↑".to_string(),
                None => fingers_of(column).into_iter().map(PluckingFinger::letter).collect(),
            },
            HandRow::Finger(finger) => {
                if fingers_of(column).contains(finger) {
                    finger.letter().to_string()
                } else {
                    String::new()
                }
            }
        }
    }
}

/// One line naming the strum's arrow or the finger that plucks, or, where any moment takes several fingers, a line for each finger
/// used.
fn hand_rows(bars: &[Vec<Option<TabColumn>>]) -> Vec<HandRow> {
    let held = || bars.iter().flatten().flatten();
    if held().all(|column| column.stroke.is_some() || fingers_of(Some(column)).len() <= 1) {
        return vec![HandRow::Whole];
    }
    let mut fingers: Vec<PluckingFinger> = held().flat_map(|column| fingers_of(Some(column))).collect();
    fingers.sort();
    fingers.dedup();
    fingers.into_iter().map(HandRow::Finger).collect()
}

fn fingers_of(column: Option<&TabColumn>) -> Vec<PluckingFinger> {
    let mut fingers: Vec<PluckingFinger> = Vec::new();
    for finger in column.into_iter().flat_map(|column| column.notes.iter().filter_map(|note| note.finger)) {
        if !fingers.contains(&finger) {
            fingers.push(finger);
        }
    }
    fingers
}

#[cfg(test)]
mod tests {
    use super::super::Rhythm;
    use super::*;
    use crate::{parser, transposer};
    use crate::notation::ChordNotation;

    const OPEN_C: [Fret; 6] = [None, Some(3), Some(2), Some(0), Some(1), Some(0)];

    fn written(rhythm: Rhythm, sections: usize) -> String {
        let mut section = Section::new(SectionKind::Verse);
        section.rhythm = rhythm;
        section.add(Some(Chord::new(0, "")));
        section.add(Some(Chord::new(0, "")));
        let progression = Progression { sections: vec![section; sections] };
        song_text(&progression, false, 90, Some(&Tuning::guitar()), &|_| Some(OPEN_C.to_vec()), &|_| "Verso".to_string())
    }

    #[test]
    fn the_song_made_of_a_progression_writes_a_bar_of_tablature_for_each_chord() {
        let text = written(Rhythm::Arpeggio, 2);
        assert_eq!(text.matches("{start_of_tab-guitar}").count(), 1, "{text}");
        let expected = [
            "    C",
            "e|-------------0-----------|",
            "B|----------1-----1--------|",
            "G|-------0-----------0-----|",
            "D|----2-----------------2--|",
            "A|-3-----------------------|",
            "E|-------------------------|",
            "    p  p  i  m  a  m  i  p",
        ];
        let expected = expected.join("\n").replace("    C", "   C").replace("    p", "   p");
        assert!(text.contains(&expected), "{text}");
    }

    #[test]
    fn strings_plucked_together_have_their_fingers_one_under_the_other() {
        let text = written(Rhythm::Ballad, 1);
        let fingers = "   p\n   i     i     i     i\n   m     m     m     m\n   a     a     a     a";
        assert!(text.contains(fingers), "{text}");
        let moved = transposer::transpose_text(&text, 2, None);
        assert!(moved.contains(fingers), "{moved}");
    }

    #[test]
    fn transposing_the_song_leaves_the_fingers_alone() {
        let moved = transposer::transpose_text(&written(Rhythm::Arpeggio, 1), 2, None);
        assert!(moved.contains("   p  p  i  m  a  m  i  p"), "{moved}");
        assert!(moved.contains("[D] [D]"), "{moved}");
        assert!(!parser::parse(&moved, ChordNotation::Standard).blocks.is_empty());
    }
}
