// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The progression tree: a song built branch by branch, chord after chord, or drawn up at random in a style. The idea of the tree and
//! its branches come from SkofGzz's "Wiki Musical", used with their permission.
//!
//! **The condition of that permission: its default progression, the one that opens on D minor, never appears.** A new progression holds
//! no chord, and no template draws that loop (i, i over its flat seventh, the diminished on the flat sixth, V7) in any key, which a
//! test holds them to.

mod rhythm;
mod tab;
mod templates;
mod text;

pub use rhythm::{Rhythm, RhythmStrike, BEATS};
pub use tab::{bar_of, columns, sounds, PluckingFinger, StrumDirection, TabColumn, TabNote, TabStrike, SLOTS};
pub use templates::{song, Form, Level, Style};
pub use text::song_text;

use crate::chord;
use crate::chord::{FLAT_NAMES, SHARP_NAMES};
use crate::notation::ChordNotation;

pub const MAX_STEPS: usize = 16;
pub const MAX_BARS: u8 = 4;
pub const MAX_REPEATS: u8 = 8;
pub const MAX_SECTIONS: usize = 12;

const FOURTH: i32 = 5;
const FIFTH: i32 = 7;
const FLAT_SEVENTH: i32 = 10;
const MAJOR_SEVENTH: i32 = 11;
/// A guitar's low E, from which a chord without strings is voiced.
const LOW_E: i32 = 40;

/// The qualities a major chord can be given by hand, the plain one first.
pub const MAJOR_QUALITIES: [&str; 13] = ["", "7", "maj7", "6", "9", "maj9", "add9", "sus4", "sus2", "7sus4", "aug", "7b9", "7b13"];

/// The qualities a minor chord can be given by hand, the plain one first.
pub const MINOR_QUALITIES: [&str; 8] = ["m", "m7", "m6", "m9", "madd9", "dim", "dim7", "m7b5"];

/// A chord of a progression.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Chord {
    /// A pitch class from 0 (C).
    pub root: i32,
    /// What a chart writes after the root: empty for major, `m7`, `dim7`.
    pub quality: &'static str,
    /// The pitch class of the bass of a slash chord.
    pub bass: Option<i32>,
}

impl Chord {
    pub fn new(root: i32, quality: &'static str) -> Chord {
        Chord { root, quality, bass: None }
    }

    /// The chord's name in the standard notation, its notes spelled with flats or sharps as `prefer_flats` says.
    pub fn name(&self, prefer_flats: bool) -> String {
        let names = if prefer_flats { &FLAT_NAMES } else { &SHARP_NAMES };
        let of = |class: i32| names[class.rem_euclid(12) as usize];
        let bass = self.bass.filter(|bass| bass.rem_euclid(12) != self.root.rem_euclid(12)).map(|bass| format!("/{}", of(bass))).unwrap_or_default();
        format!("{}{}{bass}", of(self.root), self.quality)
    }

    /// Whether it is heard as a minor chord, a diminished one included.
    pub fn is_minor(&self) -> bool {
        self.quality.starts_with('m') && !self.quality.starts_with("maj") || self.quality.starts_with("dim")
    }

    /// The notes of the chord in semitones above its root.
    pub(crate) fn intervals(&self) -> Vec<i32> {
        chord::parse(&self.name(false), ChordNotation::Standard).map_or_else(|| vec![0], |chord| chord.intervals)
    }

    /// The MIDI notes it is played with where there are no strings, the lowest first: the bass in the lowest octave of a guitar,
    /// and the chord's own notes in the octave above it.
    pub fn voicing(&self) -> Vec<i32> {
        let low_note = |class: i32| LOW_E + (class - LOW_E).rem_euclid(12);
        let first = low_note(self.root) + 12;
        std::iter::once(low_note(self.bass.unwrap_or(self.root))).chain(self.intervals().into_iter().map(|interval| first + interval)).collect()
    }
}

/// Why a chord is suggested after another.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Role {
    BassStep,
    Diminished,
    Dominant,
    Subdominant,
    Relative,
    SixthDegree,
    SecondDegree,
    Borrowed,
    Resolution,
}

/// A chord that could come next, a branch of the tree.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Suggestion {
    pub chord: Chord,
    pub role: Role,
}

/// What could follow `chord` in a section that began on `tonic`, six branches.
pub fn after(chord: Chord, tonic: Chord) -> Vec<Suggestion> {
    let root = chord.root;
    let branch = |role: Role, above: i32, quality: &'static str, bass: Option<i32>| Suggestion {
        chord: Chord { root: (root + above).rem_euclid(12), quality, bass: bass.map(|bass| (root + bass).rem_euclid(12)) },
        role,
    };
    let mut branches = if chord.is_minor() {
        vec![
            branch(Role::BassStep, 0, "m", Some(10)),
            branch(Role::Diminished, 8, "dim7", None),
            branch(Role::Dominant, 7, "7", None),
            branch(Role::Subdominant, 5, "m7", None),
            branch(Role::Relative, 3, "maj7", None),
            branch(Role::SixthDegree, 8, "maj7", None),
        ]
    } else {
        vec![
            branch(Role::Dominant, 7, "7", None),
            branch(Role::Subdominant, 5, "maj7", None),
            branch(Role::Relative, 9, "m7", None),
            branch(Role::BassStep, 0, "", Some(4)),
            branch(Role::SecondDegree, 2, "m7", None),
            branch(Role::Borrowed, 5, "m6", None),
        ]
    };
    // From the tonic's own dominant the way home is always one of the branches.
    let is_on_dominant = root == (tonic.root + FIFTH).rem_euclid(12);
    if is_on_dominant && !branches.iter().any(|branch| branch.chord.root == tonic.root && branch.chord.quality == tonic.quality) {
        branches.pop();
        branches.push(Suggestion { chord: tonic, role: Role::Resolution });
    }
    branches
}

/// What a section of a song is.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SectionKind {
    Intro,
    Verse,
    Chorus,
    Bridge,
}

/// A step of a section: a chord, or silence where it is `None`, held for some bars.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Step {
    pub chord: Option<Chord>,
    pub bars: u8,
}

/// A section of the song being built: the chain of chords chosen in the tree, how it is played, how many times, and whether it has
/// been closed into a loop, after which it takes no further chord.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Section {
    pub kind: SectionKind,
    pub steps: Vec<Step>,
    pub rhythm: Rhythm,
    pub repeats: u8,
    pub is_closed: bool,
}

impl Section {
    pub fn new(kind: SectionKind) -> Section {
        Section { kind, steps: Vec::new(), rhythm: Rhythm::Strum, repeats: 1, is_closed: false }
    }

    /// The chord the section began on, which its branches resolve to.
    pub fn tonic(&self) -> Option<Chord> {
        self.steps.first().and_then(|step| step.chord)
    }

    /// The branches after its last chord, none for a section that is empty, closed or full.
    pub fn suggestions(&self) -> Vec<Suggestion> {
        let Some(tonic) = self.tonic() else {
            return Vec::new();
        };
        if self.is_closed || self.steps.len() >= MAX_STEPS {
            return Vec::new();
        }
        // A silence has no branches of its own: the chord before it is the one that is followed.
        let last = self.steps.iter().rev().find_map(|step| step.chord).unwrap_or(tonic);
        after(last, tonic)
    }

    /// Whether the section can be closed into a loop: its last chord leads back to its first.
    pub fn can_close(&self) -> bool {
        let (Some(tonic), false) = (self.tonic(), self.is_closed) else {
            return false;
        };
        let Some(last) = self.steps.last().and_then(|step| step.chord).filter(|_| self.steps.len() > 1) else {
            return false;
        };
        if last.root == tonic.root && last.quality == tonic.quality {
            return true;
        }
        match (last.root - tonic.root).rem_euclid(12) {
            FIFTH => last.quality.is_empty() || last.quality.contains('7'),
            FOURTH => true,
            FLAT_SEVENTH | MAJOR_SEVENTH => last.quality.contains("dim"),
            _ => false,
        }
    }

    /// Adds `chord` after the last step; a closed or full section stays as it is, and none opens on a silence.
    pub fn add(&mut self, chord: Option<Chord>) {
        if !self.is_closed && self.steps.len() < MAX_STEPS && !(self.steps.is_empty() && chord.is_none()) {
            self.steps.push(Step { chord, bars: 1 });
        }
    }

    /// Makes the step at `index` play `chord`, or be silent where it is `None`; the first step is never silent.
    pub fn replace(&mut self, index: usize, chord: Option<Chord>) {
        if index == 0 && chord.is_none() {
            return;
        }
        if let Some(step) = self.steps.get_mut(index) {
            step.chord = chord;
        }
    }

    /// Cuts the section before the step at `index`, which opens the loop again.
    pub fn cut_at(&mut self, index: usize) {
        if index < self.steps.len() {
            self.steps.truncate(index);
            self.is_closed = false;
        }
    }

    /// Holds the step at `index` for `bars` bars.
    pub fn hold(&mut self, index: usize, bars: u8) {
        if let Some(step) = self.steps.get_mut(index) {
            step.bars = bars.clamp(1, MAX_BARS);
        }
    }
}

/// The song being built: its sections in the order they are played.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Progression {
    pub sections: Vec<Section>,
}

impl Default for Progression {
    /// A song with one verse and no chords yet.
    fn default() -> Self {
        Progression { sections: vec![Section::new(SectionKind::Verse)] }
    }
}

impl Progression {
    /// Which of the sections of its kind the one at `index` is, from 1: the second verse is 2.
    pub fn number_of(&self, index: usize) -> usize {
        self.sections.iter().take(index + 1).filter(|section| section.kind == self.sections[index].kind).count()
    }

    /// Whether no chord has been chosen anywhere.
    pub fn is_empty(&self) -> bool {
        self.sections.iter().all(|section| section.steps.is_empty())
    }

    /// Puts a copy of the section at `index` after it.
    pub fn duplicate(&mut self, index: usize) {
        if index < self.sections.len() && self.sections.len() < MAX_SECTIONS {
            let copy = self.sections[index].clone();
            self.sections.insert(index + 1, copy);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::model::Block;
    use crate::parser;
    use crate::training::Rng;

    fn d_minor() -> Chord {
        Chord::new(2, "m")
    }

    /// Enough songs of every style that every verse and chorus of its templates is among them.
    fn every_template_song(root: i32) -> Vec<Progression> {
        let styled = Style::ALL.iter().flat_map(|&style| Level::ALL.iter().map(move |&level| (style, level)));
        styled.flat_map(|(style, level)| (1..=60u64).map(move |seed| song(style, root, Form::Full, level, &mut Rng::new(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15))))).collect()
    }

    #[test]
    fn a_new_progression_holds_no_chords() {
        let progression = Progression::default();
        assert!(progression.is_empty());
        assert_eq!(progression.sections.len(), 1);
        assert!(progression.sections[0].tonic().is_none() && progression.sections[0].suggestions().is_empty());
    }

    #[test]
    fn a_slash_chord_is_named_with_its_bass() {
        assert_eq!(Chord { root: 2, quality: "m", bass: Some(0) }.name(false), "Dm/C");
        assert_eq!(Chord::new(10, "maj7").name(true), "Bbmaj7");
    }

    #[test]
    fn every_suggestion_and_template_chord_is_one_the_app_reads() {
        let mut chords: Vec<Chord> = (0..12).flat_map(|root| after(Chord::new(root, "m"), Chord::new(root, "m")).into_iter().chain(after(Chord::new(root, ""), Chord::new(root, "")))).map(|suggestion| suggestion.chord).collect();
        chords.extend(every_template_song(0).iter().flat_map(|progression| progression.sections.iter()).flat_map(|section| section.steps.iter().filter_map(|step| step.chord)));
        chords.extend(MAJOR_QUALITIES.iter().chain(MINOR_QUALITIES.iter()).map(|quality| Chord::new(0, quality)));
        for chord in chords {
            assert!(chord::parse(&chord.name(false), ChordNotation::Standard).is_some(), "{}", chord.name(false));
        }
    }

    #[test]
    fn the_way_home_is_offered_from_the_tonics_dominant() {
        let branches = after(Chord::new(9, "7"), d_minor());
        assert!(branches.iter().any(|branch| branch.chord == d_minor() && branch.role == Role::Resolution));
    }

    #[test]
    fn a_section_closes_once_its_last_chord_leads_back_and_then_takes_no_more() {
        let mut section = Section::new(SectionKind::Verse);
        section.add(Some(d_minor()));
        assert!(!section.can_close());
        section.add(Some(Chord::new(9, "7")));
        assert!(section.can_close());
        section.is_closed = true;
        let closed = section.clone();
        section.add(Some(d_minor()));
        assert_eq!(section, closed);
        assert!(section.suggestions().is_empty());
        section.cut_at(1);
        assert!(!section.is_closed);
    }

    #[test]
    fn no_template_draws_up_the_progression_its_author_asked_to_leave_out() {
        // A minor tonic, the same over its flat seventh, a diminished seventh on the flat sixth and the dominant, in any key.
        let left_out = [(0, "m"), (0, "m"), (8, "dim7"), (7, "7")];
        for progression in every_template_song(2) {
            for section in &progression.sections {
                let degrees: Vec<(i32, &str)> = section.steps.iter().filter_map(|step| step.chord).map(|chord| ((chord.root - 2).rem_euclid(12), chord.quality)).collect();
                assert_ne!(degrees, left_out);
            }
        }
    }

    #[test]
    fn a_full_song_has_two_different_verses_and_an_essential_one_a_verse_and_a_chorus() {
        for seed in 1..40 {
            let full = song(Style::Jazz, 0, Form::Full, Level::Intermediate, &mut Rng::new(seed));
            let kinds: Vec<SectionKind> = full.sections.iter().map(|section| section.kind).collect();
            assert_eq!(kinds, [SectionKind::Intro, SectionKind::Verse, SectionKind::Chorus, SectionKind::Verse]);
            assert_ne!(full.sections[1].steps, full.sections[3].steps);
        }
        let essential = song(Style::Jazz, 0, Form::Essential, Level::Intermediate, &mut Rng::new(1));
        assert_eq!(essential.sections.iter().map(|section| section.kind).collect::<Vec<_>>(), [SectionKind::Verse, SectionKind::Chorus]);
    }

    #[test]
    fn a_section_is_copied_after_itself_and_its_first_chord_is_never_silenced() {
        let mut progression = song(Style::Rock, 0, Form::Essential, Level::Intermediate, &mut Rng::new(1));
        progression.duplicate(0);
        assert_eq!(progression.sections[0], progression.sections[1]);
        let mut section = progression.sections[0].clone();
        section.replace(0, None);
        assert_eq!(section, progression.sections[0]);
        section.replace(1, None);
        assert!(section.steps[1].chord.is_none());
    }

    #[test]
    fn every_rhythm_fits_its_bar() {
        let voicing = d_minor().voicing();
        for rhythm in Rhythm::ALL {
            let strikes = rhythm.bar(&voicing);
            assert!(!strikes.is_empty() && strikes.iter().all(|strike| strike.beat >= 0.0 && strike.beat + strike.length <= BEATS as f64 + 0.001), "{rhythm:?}");
        }
    }

    #[test]
    fn the_song_it_makes_is_read_back_with_a_section_per_loop() {
        let progression = song(Style::Rock, 0, Form::Essential, Level::Intermediate, &mut Rng::new(1));
        let text = song_text(&progression, true, 90, None, &|_| None, &|index| format!("Parte {}", index + 1));
        let read = parser::parse(&text, ChordNotation::Standard);
        assert_eq!(read.blocks.iter().filter(|block| matches!(block, Block::Section(_))).count(), 2);
        assert_eq!(read.metadata.key, progression.sections[0].tonic().map(|tonic| tonic.name(true)));
        assert!(text.contains("{start_of_chorus: Parte 2 (x2)}"), "{text}");
    }

    #[test]
    fn a_beginners_song_has_only_major_minor_and_seventh_chords_with_no_bass_of_their_own() {
        for seed in 1..60u64 {
            for style in Style::ALL {
                let progression = song(style, 9, Form::Full, Level::Beginner, &mut Rng::new(seed));
                for chord in progression.sections.iter().flat_map(|section| section.steps.iter().filter_map(|step| step.chord)) {
                    assert!(["", "m", "7"].contains(&chord.quality) && chord.bass.is_none());
                }
            }
        }
    }
}
