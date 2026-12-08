// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The song of the progression tree as a score for the tablature editor.

use chordpro::chord;
use chordpro::notation::ChordNotation;
use chordpro::progression::{columns, Chord, Progression, Rhythm, TabColumn, TabStrike};
use chordpro::voicings::Tuning;
use guitarpro::editing::{rest_of, with_timing, MAX_FRET, STRING_COUNTS, TEMPOS};
use guitarpro::model::{Beat, BeatStatus, Duration, Measure, MeasureHeader, Note, NoteEffects, NoteKind, Score, Track, TrackSound};

use super::controller::BASS_STRINGS;

const BEATS: u8 = 4;
const OCTAVE: i32 = 12;
const FIFTH: i32 = 7;

/// One bar of the song the tree built, before it is written as a measure of each track.
struct Bar {
    chord: Option<Chord>,
    rhythm: Rhythm,
    /// The chord's name, on the first bar of its step.
    name: Option<String>,
    /// The section's name, on its first bar.
    marker: Option<String>,
    opens_repeat: bool,
    /// How many times the section that closes here is played, or -1 where none does.
    closes_repeat: i32,
}

/// The song of `progression` as a score of four beats to the measure: a track strung as `tuning` that plays every chord as its rhythm
/// does on the shape drawn for it, and, where `bass_name` names one, a four string bass that gives each bar its root and its fifth.
/// Sections are marked, and repeated as the tree repeats them. `None` for a song with no chord.
#[allow(clippy::too_many_arguments)]
pub fn progression_score(
    progression: &Progression,
    tempo: u32,
    tuning: &Tuning,
    track_name: &str,
    bass_name: Option<&str>,
    strikes_of: &mut dyn FnMut(Rhythm, Chord) -> Vec<TabStrike>,
    chord_name: &dyn Fn(Chord) -> String,
    section_name: &dyn Fn(usize) -> String,
) -> Option<Score> {
    let mut bars: Vec<Bar> = Vec::new();
    for (index, section) in progression.sections.iter().enumerate() {
        let played: Vec<_> = section.steps.iter().flat_map(|step| (0..step.bars).map(move |bar| (step, bar))).collect();
        for (at, (step, bar)) in played.iter().enumerate() {
            bars.push(Bar {
                chord: step.chord,
                rhythm: section.rhythm,
                name: step.chord.filter(|_| *bar == 0).map(chord_name),
                marker: (at == 0).then(|| section_name(index)),
                opens_repeat: at == 0 && section.repeats > 1,
                closes_repeat: if at + 1 == played.len() && section.repeats > 1 { section.repeats as i32 } else { -1 },
            });
        }
    }
    if bars.is_empty() {
        return None;
    }
    // A score string is numbered from the highest, a chord's from the other end of its tuning.
    let strings: Vec<i32> = tuning.strings.iter().rev().copied().take(*STRING_COUNTS.end()).collect();
    let chords = bars
        .iter()
        .map(|bar| {
            let strikes = bar.chord.map(|chord| strikes_of(bar.rhythm, chord)).unwrap_or_default();
            measure_of(&columns(&strikes), bar.name.clone(), |column| {
                let mut notes: Vec<Note> = column
                    .notes
                    .iter()
                    .map(|note| note_of((tuning.strings.len() - note.string) as u8, note.fret as i32))
                    .filter(|note| note.string as usize <= strings.len() && note.fret <= MAX_FRET)
                    .collect();
                notes.sort_by_key(|note| note.string);
                notes
            })
        })
        .collect();
    let sound = TrackSound::of(&strings);
    let mut tracks = vec![Track { name: track_name.to_string(), strings, capo: 0, is_percussion: false, measures: chords, sound }];
    if let Some(name) = bass_name {
        tracks.push(Track { name: name.to_string(), strings: BASS_STRINGS.to_vec(), capo: 0, is_percussion: false, measures: bars.iter().map(|bar| bass_measure(bar.chord)).collect(), sound: TrackSound::Bass });
    }
    let headers = bars
        .into_iter()
        .map(|bar| MeasureHeader {
            numerator: BEATS,
            denominator: BEATS,
            is_repeat_open: bar.opens_repeat,
            repeat_close: bar.closes_repeat,
            repeat_alternative: 0,
            marker: bar.marker,
            key_change: None,
            has_double_bar: false,
            start: 0,
        })
        .collect();
    Some(with_timing(Score { tempo: (tempo as i32).clamp(*TEMPOS.start(), *TEMPOS.end()), headers, tracks, ..Score::default() }))
}

/// A measure of the eighths of `slots`: each one holding something lasts up to the next that does, written as one figure or as two
/// tied, and a measure with none is a rest.
fn measure_of(slots: &[Option<TabColumn>], chord: Option<String>, notes_of: impl Fn(&TabColumn) -> Vec<Note>) -> Measure {
    let starts: Vec<usize> = (0..slots.len()).filter(|&slot| slots[slot].is_some()).collect();
    let Some(&first) = starts.first() else { return silence() };
    let mut beats: Vec<Beat> = figures_of(first).into_iter().map(rest_of).collect();
    for (index, &start) in starts.iter().enumerate() {
        let length = starts.get(index + 1).copied().unwrap_or(slots.len()) - start;
        let Some(column) = &slots[start] else { continue };
        let notes = notes_of(column);
        for (part, figure) in figures_of(length).into_iter().enumerate() {
            beats.push(if notes.is_empty() {
                rest_of(figure)
            } else if part == 0 {
                played(figure, notes.clone())
            } else {
                played(figure, notes.iter().map(|note| Note { kind: NoteKind::Tie, ..note.clone() }).collect())
            });
        }
    }
    if let Some(beat) = beats.first_mut() {
        beat.chord = chord;
    }
    Measure { voices: vec![beats, Vec::new()] }
}

/// The root of the chord, or the bass of a slash chord, for half the measure and its fifth for the other.
fn bass_measure(chord: Option<Chord>) -> Measure {
    let Some(chord) = chord else { return silence() };
    let intervals = chord::parse(&chord.name(false), ChordNotation::Standard).map(|parsed| parsed.intervals).unwrap_or_default();
    let fifth = chord.root + intervals.into_iter().find(|interval| (6..=8).contains(&interval.rem_euclid(OCTAVE))).unwrap_or(FIFTH);
    let lowest = BASS_STRINGS[BASS_STRINGS.len() - 1];
    let low = lowest + (chord.bass.unwrap_or(chord.root) - lowest).rem_euclid(OCTAVE);
    let high = low + (fifth - low).rem_euclid(OCTAVE);
    let halves = [low, high].iter().map(|&pitch| played(Duration::new(2), bass_note(pitch).into_iter().collect())).collect();
    Measure { voices: vec![halves, Vec::new()] }
}

/// `pitch` on the bass at the lowest fret a string has it.
fn bass_note(pitch: i32) -> Option<Note> {
    BASS_STRINGS
        .iter()
        .enumerate()
        .filter(|(_, &open)| (0..=MAX_FRET).contains(&(pitch - open)))
        .map(|(index, &open)| note_of(index as u8 + 1, pitch - open))
        .min_by_key(|note| note.fret)
}

/// The figures that last `eighths` of a measure, the longer first.
fn figures_of(eighths: usize) -> Vec<Duration> {
    let dotted = |value| Duration { is_dotted: true, ..Duration::new(value) };
    match eighths {
        0 => Vec::new(),
        1 => vec![Duration::new(8)],
        2 => vec![Duration::new(4)],
        3 => vec![dotted(4)],
        4 => vec![Duration::new(2)],
        5 => vec![Duration::new(2), Duration::new(8)],
        6 => vec![dotted(2)],
        7 => vec![dotted(2), Duration::new(8)],
        _ => vec![Duration::new(1)],
    }
}

fn silence() -> Measure {
    Measure { voices: vec![vec![rest_of(Duration::new(1))], Vec::new()] }
}

fn played(duration: Duration, notes: Vec<Note>) -> Beat {
    Beat { status: BeatStatus::Normal, notes, ..rest_of(duration) }
}

fn note_of(string: u8, fret: i32) -> Note {
    Note { string, fret, kind: NoteKind::Normal, effects: NoteEffects::default() }
}

#[cfg(test)]
mod tests {
    use super::*;
    use chordpro::progression::bar_of;
    use chordpro::voicings;

    fn built(bass: Option<&str>, progression: &Progression) -> Option<Score> {
        let tuning = Tuning::guitar();
        progression_score(
            progression,
            84,
            &tuning,
            "Guitarra",
            bass,
            &mut |rhythm, chord| {
                let parsed = chord::parse(&chord.name(false), ChordNotation::Standard).unwrap();
                let shape = voicings::voicings(&parsed, &tuning, 1).remove(0);
                bar_of(rhythm, chord, &shape.frets, &tuning)
            },
            &|chord| chord.name(false),
            &|index| format!("Sección {}", index + 1),
        )
    }

    #[test]
    fn every_bar_is_a_full_measure_of_each_track_and_sections_are_marked_and_repeated() {
        let mut progression = Progression::default();
        let section = &mut progression.sections[0];
        section.rhythm = Rhythm::Bolero;
        section.repeats = 2;
        section.add(Some(Chord::new(9, "m")));
        section.add(None);
        section.hold(0, 2);
        let score = built(Some("Bajo"), &progression).unwrap();
        assert_eq!(score.headers.len(), 3);
        assert_eq!(score.headers[0].marker.as_deref(), Some("Sección 1"));
        assert!(score.headers[0].is_repeat_open);
        assert_eq!(score.headers[2].repeat_close, 2);
        for track in &score.tracks {
            for measure in &track.measures {
                assert_eq!(measure.voices[0].iter().map(|beat| beat.duration.ticks()).sum::<u32>(), 3840);
            }
        }
        assert_eq!(score.tracks[0].measures[0].voices[0][0].chord.as_deref(), Some("Am"));
        assert_eq!(score.tracks[0].measures[1].voices[0][0].chord, None);
        let bass: Vec<i32> = score.tracks[1].measures[0].voices[0].iter().map(|beat| score.tracks[1].strings[beat.notes[0].string as usize - 1] + beat.notes[0].fret).collect();
        assert_eq!(bass, vec![33, 40]);
        assert!(guitarpro::writer::write(&score).is_some());
    }

    #[test]
    fn a_song_with_no_chord_makes_no_score() {
        assert!(built(None, &Progression::default()).is_none());
    }
}
