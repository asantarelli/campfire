// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! Whole songs drawn up at random in a style: an intro, and verses and choruses picked from the style's own, with chords as hard as the level asked for.
//! The idea and many of the progressions are those of the random song generator of "Wiki Musical" by SkofGzz, used with their permission, without the one
//! they asked to leave out.

use super::{Chord, Progression, Rhythm, Section, SectionKind, Step};
use crate::training::Rng;

/// The styles a whole song can be drawn up in.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Style {
    Bolero,
    Theatre,
    Pop,
    Jazz,
    Rock,
}

impl Style {
    pub const ALL: [Style; 5] = [Style::Bolero, Style::Theatre, Style::Pop, Style::Jazz, Style::Rock];

    pub fn name(self) -> &'static str {
        match self {
            Style::Bolero => "Bolero",
            Style::Theatre => "Teatro musical",
            Style::Pop => "Pop",
            Style::Jazz => "Jazz",
            Style::Rock => "Rock",
        }
    }

    /// The tempo suggested for it.
    pub fn tempo(self) -> u32 {
        match self {
            Style::Bolero => 84,
            Style::Theatre => 80,
            Style::Pop => 96,
            Style::Jazz => 76,
            Style::Rock => 112,
        }
    }

    /// Whether its key is a minor one.
    pub fn is_minor(self) -> bool {
        self != Style::Pop
    }
}

/// How hard the chords of a drawn up song are.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Level {
    /// Major, minor and seventh chords, with no bass of their own.
    Beginner,
    /// Sevenths of every kind, suspensions and added notes.
    Intermediate,
    /// Extensions and alterations.
    Advanced,
}

impl Level {
    pub const ALL: [Level; 3] = [Level::Beginner, Level::Intermediate, Level::Advanced];

    pub fn name(self) -> &'static str {
        match self {
            Level::Beginner => "Principiante",
            Level::Intermediate => "Intermedio",
            Level::Advanced => "Avanzado",
        }
    }
}

/// The sections a drawn up song is made of.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Form {
    /// An intro, a verse, a chorus and a second verse.
    Full,
    /// A verse and a chorus.
    Essential,
}

/// A chord of a template: how far above the key's root it is, its quality, and how far above the root its bass is.
#[derive(Clone, Copy)]
struct Degree(i32, &'static str, Option<i32>);

const fn d(above: i32, quality: &'static str) -> Degree {
    Degree(above, quality, None)
}

const fn over(above: i32, quality: &'static str, bass: i32) -> Degree {
    Degree(above, quality, Some(bass))
}

type Loop = [Degree; 4];

struct Template {
    rhythm: Rhythm,
    chorus_rhythm: Rhythm,
    intros: [Loop; 3],
    verses: [Loop; 4],
    choruses: [Loop; 4],
}

const BOLERO: Template = Template {
    rhythm: Rhythm::Bolero,
    chorus_rhythm: Rhythm::Arpeggio,
    intros: [
        [d(5, "m7"), d(10, "7"), d(3, "maj7"), d(7, "7b9")],
        [d(0, "m"), d(8, ""), d(7, "7"), d(0, "m")],
        [d(5, "m7"), d(7, "7"), d(0, "m9"), d(0, "m6")],
    ],
    verses: [
        [d(0, "m9"), d(5, "m7"), d(2, "m7b5"), d(7, "7b13")],
        [d(0, "m"), d(5, "m"), d(7, "7"), d(0, "m")],
        [d(0, "m"), d(10, "7"), d(8, "maj7"), d(7, "7")],
        [d(0, "m7"), d(2, "m7b5"), d(7, "7b9"), d(0, "m6")],
    ],
    choruses: [
        [d(3, "maj7"), d(8, "maj7"), d(5, "m6"), d(7, "7")],
        [d(5, "m9"), d(10, "7"), d(3, "maj7"), d(7, "7b9")],
        [d(5, "m7"), d(0, "m"), d(7, "7"), d(0, "m")],
        [d(3, ""), d(10, "7"), d(8, "maj7"), d(7, "7")],
    ],
};

const THEATRE: Template = Template {
    rhythm: Rhythm::Arpeggio,
    chorus_rhythm: Rhythm::UpAndDown,
    intros: [
        [d(0, "m"), d(8, "maj7"), d(1, "maj7"), d(7, "7")],
        [d(0, "m"), d(5, "m6"), d(0, "m"), d(7, "7sus4")],
        [d(8, "maj7"), d(10, ""), d(7, "7"), d(0, "m")],
    ],
    verses: [
        [d(0, "m"), d(8, "maj7"), d(5, "m9"), d(7, "7b13")],
        [d(0, "m"), over(7, "m", 10), d(8, "maj7"), d(7, "7")],
        [d(0, "m"), d(3, "maj7"), d(8, "maj7"), d(7, "7")],
        [d(5, "m"), d(0, "m"), d(2, "m7b5"), d(7, "7")],
    ],
    choruses: [
        [d(8, "maj7"), d(10, ""), d(0, "m"), d(4, "7")],
        [d(3, "maj7"), d(7, "7"), d(5, "m6"), d(7, "7sus4")],
        [d(0, "m"), d(10, ""), d(8, ""), d(7, "7")],
        [d(5, "m9"), d(10, ""), d(3, "maj7"), d(7, "7b9")],
    ],
};

const POP: Template = Template {
    rhythm: Rhythm::Arpeggio,
    chorus_rhythm: Rhythm::UpAndDown,
    intros: [
        [d(0, "maj7"), d(5, "maj7"), d(9, "m7"), d(7, "sus4")],
        [d(0, ""), d(7, ""), d(9, "m"), d(5, "")],
        [d(0, "add9"), d(5, "add9"), d(0, "add9"), d(7, "sus4")],
    ],
    verses: [
        [d(0, "add9"), over(7, "", 11), d(9, "m7"), d(5, "maj7")],
        [d(9, "m7"), d(5, "maj7"), d(0, ""), d(7, "")],
        [d(0, ""), d(9, "m7"), d(5, "maj7"), d(7, "")],
        [d(0, ""), d(4, "m"), d(5, ""), d(7, "")],
    ],
    choruses: [
        [d(5, "maj7"), d(0, ""), d(7, ""), d(9, "m7")],
        [d(5, "maj7"), d(5, "m6"), d(0, "maj7"), d(7, "7")],
        [d(0, ""), d(7, ""), d(9, "m"), d(5, "")],
        [d(2, "m7"), d(7, "7"), d(0, "maj7"), d(9, "m7")],
    ],
};

const JAZZ: Template = Template {
    rhythm: Rhythm::Ballad,
    chorus_rhythm: Rhythm::WalkingBass,
    intros: [
        [d(2, "m7b5"), d(7, "7b9"), d(0, "m9"), d(0, "m6")],
        [d(0, "m9"), d(8, "maj7"), d(2, "m7b5"), d(7, "7b9")],
        [d(5, "m7"), d(10, "7"), d(3, "maj7"), d(7, "7b13")],
    ],
    verses: [
        [d(0, "m9"), d(5, "m7"), d(10, "9"), d(3, "maj9")],
        [d(2, "m7b5"), d(7, "7b13"), d(0, "m9"), d(9, "m7b5")],
        [d(0, "m6"), d(2, "m7b5"), d(7, "7b9"), d(0, "m6")],
        [d(5, "m9"), d(10, "9"), d(3, "maj9"), d(7, "7b13")],
    ],
    choruses: [
        [d(5, "m9"), d(10, "7"), d(3, "maj7"), d(8, "maj7")],
        [d(2, "m7b5"), d(7, "7b9"), d(0, "m9"), d(7, "7b13")],
        [d(8, "maj7"), d(2, "m7b5"), d(7, "7b13"), d(0, "m9")],
        [d(0, "m7"), d(5, "9"), d(10, "m7"), d(3, "13")],
    ],
};

const ROCK: Template = Template {
    rhythm: Rhythm::Strum,
    chorus_rhythm: Rhythm::UpAndDown,
    intros: [
        [d(0, "m"), d(10, ""), d(8, ""), d(7, "sus4")],
        [d(0, "m"), d(8, ""), d(10, ""), d(0, "m")],
        [d(0, "m"), d(3, ""), d(5, ""), d(8, "")],
    ],
    verses: [
        [d(0, "m"), d(3, ""), d(10, ""), d(5, "m")],
        [d(0, "m"), d(10, ""), d(5, ""), d(8, "maj7")],
        [d(0, "m"), d(8, ""), d(3, ""), d(10, "")],
        [d(0, "m"), d(5, ""), d(0, "m"), d(10, "")],
    ],
    choruses: [
        [d(8, ""), d(10, ""), d(0, "m"), d(3, "")],
        [d(5, "m"), d(8, ""), d(10, ""), d(7, "7")],
        [d(0, "m"), d(8, ""), d(10, ""), d(7, "sus4")],
        [d(3, ""), d(10, ""), d(0, "m"), d(8, "")],
    ],
};

fn chord_of(Degree(above, quality, bass): Degree, root: i32, level: Level) -> Chord {
    let chord_root = root + above;
    let bass = bass.map(|bass| (root + bass).rem_euclid(12));
    let (chord_root, quality, bass) = match level {
        // The half diminished chord becomes the minor one a minor third above it, which holds its three upper notes.
        Level::Beginner if quality == "m7b5" => (chord_root + 3, "m", None),
        Level::Beginner => (chord_root, match quality {
            "m" | "m6" | "m7" | "m9" => "m",
            "7" | "9" | "13" | "7b9" | "7b13" | "7sus4" => "7",
            _ => "",
        }, None),
        Level::Intermediate => (chord_root, match quality {
            "m9" => "m7",
            "maj9" => "maj7",
            "9" | "13" | "7b9" | "7b13" => "7",
            "m6" => "m",
            other => other,
        }, bass),
        Level::Advanced => (chord_root, match quality {
            "" if bass.is_none() => "add9",
            "m" if bass.is_none() => "m7",
            "7" if bass.is_none() => "9",
            "sus4" if bass.is_none() => "7sus4",
            other => other,
        }, bass),
    };
    Chord { root: chord_root.rem_euclid(12), quality, bass }
}

fn section(kind: SectionKind, chords: &Loop, root: i32, level: Level, rhythm: Rhythm, repeats: u8) -> Section {
    let steps = chords.iter().map(|&degree| Step { chord: Some(chord_of(degree, root, level)), bars: 1 }).collect();
    Section { kind, steps, rhythm, repeats, is_closed: true }
}

/// A song of `style`, `form` and `level` in the key whose root is the pitch class `root`, as `rng` picks its parts.
pub fn song(style: Style, root: i32, form: Form, level: Level, rng: &mut Rng) -> Progression {
    let template = match style {
        Style::Bolero => &BOLERO,
        Style::Theatre => &THEATRE,
        Style::Pop => &POP,
        Style::Jazz => &JAZZ,
        Style::Rock => &ROCK,
    };
    let first = rng.below(template.verses.len());
    // The second verse is another one than the first.
    let second = (first + 1 + rng.below(template.verses.len() - 1)) % template.verses.len();
    let verse = section(SectionKind::Verse, &template.verses[first], root, level, template.rhythm, 2);
    let chorus = section(SectionKind::Chorus, &template.choruses[rng.below(template.choruses.len())], root, level, template.chorus_rhythm, 2);
    let intro = rng.below(template.intros.len());
    let sections = match form {
        Form::Essential => vec![verse, chorus],
        Form::Full => vec![
            section(SectionKind::Intro, &template.intros[intro], root, level, template.rhythm, 1),
            verse,
            chorus,
            section(SectionKind::Verse, &template.verses[second], root, level, template.rhythm, 2),
        ],
    };
    Progression { sections }
}
