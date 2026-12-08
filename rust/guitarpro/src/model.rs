// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! What a Guitar Pro file says, as much of it as a score is read from: the tracks, their measures and the beats of each, with
//! the notes on strings and frets and what is done to them.

/// How many ticks a quarter note lasts, the unit every duration is counted in.
pub const QUARTER_TICKS: u32 = 960;

#[derive(Debug, Clone, PartialEq, Default)]
pub struct Score {
    pub title: String,
    pub subtitle: String,
    pub artist: String,
    pub album: String,
    pub words: String,
    pub music: String,
    pub copyright: String,
    /// Who wrote the tablature.
    pub tabbed_by: String,
    pub notice: Vec<String>,
    /// Beats a minute.
    pub tempo: i32,
    /// The key as the number of sharps (positive) or flats (negative).
    pub key: i32,
    /// What each measure is, which every track shares.
    pub headers: Vec<MeasureHeader>,
    pub tracks: Vec<Track>,
}

#[derive(Debug, Clone, PartialEq)]
pub struct MeasureHeader {
    pub numerator: u8,
    pub denominator: u8,
    pub is_repeat_open: bool,
    /// The number of times the repeat that closes here is played, or -1 where no repeat closes.
    pub repeat_close: i32,
    /// The endings this measure is one of, as bits: 1 the first, 2 the second.
    pub repeat_alternative: u8,
    pub marker: Option<String>,
    /// The key this measure changes to, as sharps (positive) or flats (negative), and whether it is minor.
    pub key_change: Option<(i32, bool)>,
    pub has_double_bar: bool,
    /// Where the measure starts, in ticks from the start of the song.
    pub start: u32,
}

impl MeasureHeader {
    /// How long the measure lasts, in ticks.
    pub fn length(&self) -> u32 {
        self.numerator as u32 * (QUARTER_TICKS * 4 / (self.denominator.max(1) as u32))
    }
}

#[derive(Debug, Clone, PartialEq)]
pub struct Track {
    pub name: String,
    /// The tuning, one MIDI note per string from the highest (the first string) to the lowest.
    pub strings: Vec<i32>,
    /// The fret a capo is set at, 0 for none.
    pub capo: i32,
    pub is_percussion: bool,
    /// One per measure of the score.
    pub measures: Vec<Measure>,
    /// Nothing a drum track is heard with.
    pub sound: TrackSound,
}

/// The open note of the highest string of a five or four string bass, up to which a track is taken for one.
const HIGHEST_BASS_STRING: i32 = 48;

/// What a track sounds like, as far as the synthesizer tells instruments apart. A file says it as a General MIDI program on the
/// track's channel, with the channel's chorus and tremolo, which is what sets twelve strings and a tremolo apart from the guitar they
/// are made of.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TrackSound {
    Nylon,
    Steel,
    Clean,
    TwelveString,
    Tremolo,
    Overdrive,
    Piano,
    Bass,
}

impl TrackSound {
    pub const ALL: [TrackSound; 8] = [
        TrackSound::Nylon,
        TrackSound::Steel,
        TrackSound::Clean,
        TrackSound::TwelveString,
        TrackSound::Tremolo,
        TrackSound::Overdrive,
        TrackSound::Piano,
        TrackSound::Bass,
    ];

    pub fn program(self) -> i32 {
        match self {
            TrackSound::Nylon => 24,
            TrackSound::Steel | TrackSound::TwelveString => 25,
            TrackSound::Clean | TrackSound::Tremolo => 27,
            TrackSound::Overdrive => 29,
            TrackSound::Piano => 0,
            TrackSound::Bass => 33,
        }
    }

    pub fn chorus(self) -> u8 {
        if self == TrackSound::TwelveString {
            8
        } else {
            0
        }
    }

    pub fn tremolo(self) -> u8 {
        if self == TrackSound::Tremolo {
            8
        } else {
            0
        }
    }

    /// What a track of a new score strung as `strings` (MIDI notes) sounds like.
    pub fn of(strings: &[i32]) -> TrackSound {
        if strings.iter().max().is_some_and(|&highest| highest > 0 && highest <= HIGHEST_BASS_STRING) {
            TrackSound::Bass
        } else {
            TrackSound::Steel
        }
    }

    /// The nearest sound to a program of General MIDI with its effects; a steel guitar for an instrument there is none for.
    pub fn of_midi(program: i32, has_chorus: bool, has_tremolo: bool) -> TrackSound {
        match program {
            0..=7 => TrackSound::Piano,
            24 => TrackSound::Nylon,
            25 if has_chorus => TrackSound::TwelveString,
            26 | 27 | 28 | 31 if has_tremolo => TrackSound::Tremolo,
            26 | 27 | 28 | 31 => TrackSound::Clean,
            29 | 30 => TrackSound::Overdrive,
            32..=39 | 43 => TrackSound::Bass,
            _ => TrackSound::Steel,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Default)]
pub struct Measure {
    /// The beats of each voice, the first being the one a score is read from; the second, where the file has one, holds what is
    /// played with it.
    pub voices: Vec<Vec<Beat>>,
}

#[derive(Debug, Clone, PartialEq)]
pub struct Beat {
    /// Where it starts, in ticks from the start of the song.
    pub start: u32,
    pub duration: Duration,
    pub status: BeatStatus,
    pub notes: Vec<Note>,
    pub text: Option<String>,
    /// The name of the chord written over it.
    pub chord: Option<String>,
    /// The diagram of the chord written over it, which a file may hold without a name.
    pub chord_shape: Option<ChordShape>,
    /// The tempo it changes to, beats a minute.
    pub tempo: Option<i32>,
    pub stroke: Option<Stroke>,
}

/// A chord diagram: the fret it starts at and the fret of each string from the highest, -1 for a string that is not played and 0 for one that
/// is played open.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ChordShape {
    pub first_fret: i32,
    pub frets: Vec<i32>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BeatStatus {
    Empty,
    Normal,
    Rest,
}

/// The direction of a strum.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Stroke {
    Down,
    Up,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Duration {
    /// 1 a whole note, 2 a half, 4 a quarter, 8 an eighth...
    pub value: u8,
    pub is_dotted: bool,
    /// A tuplet is `enters` notes in the time of `times`: a triplet is 3 in the time of 2.
    pub enters: u8,
    pub times: u8,
}

impl Duration {
    pub fn new(value: u8) -> Duration {
        Duration { value, is_dotted: false, enters: 1, times: 1 }
    }

    /// How long it lasts, in ticks.
    pub fn ticks(&self) -> u32 {
        let mut ticks = QUARTER_TICKS * 4 / (self.value.max(1) as u32);
        if self.is_dotted {
            ticks += ticks / 2;
        }
        ticks * self.times.max(1) as u32 / self.enters.max(1) as u32
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum NoteKind {
    Normal,
    /// Held from the note before it, on the same string.
    Tie,
    Dead,
}

#[derive(Debug, Clone, PartialEq)]
pub struct Note {
    /// The string, 1 being the highest.
    pub string: u8,
    pub fret: i32,
    pub kind: NoteKind,
    pub effects: NoteEffects,
}

#[derive(Debug, Clone, PartialEq, Default)]
pub struct NoteEffects {
    /// Hammer-on or pull-off to the next note.
    pub hammer: bool,
    pub slide: Option<Slide>,
    pub bend: Option<Bend>,
    pub harmonic: bool,
    pub vibrato: bool,
    pub palm_mute: bool,
    pub let_ring: bool,
    pub staccato: bool,
    pub ghost: bool,
    pub accent: bool,
    pub heavy_accent: bool,
    /// The fret of the grace note played just before it.
    pub grace: Option<i32>,
    pub trill: bool,
    pub tremolo_picking: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Slide {
    /// To the next note, which is played again.
    Shift,
    /// To the next note, which is not.
    Legato,
    OutDown,
    OutUp,
    InFromBelow,
    InFromAbove,
}

/// A bend: the points of the string's rise and fall, each a place along the note (0 to 12) and a height in quarters of a tone.
#[derive(Debug, Clone, PartialEq)]
pub struct Bend {
    pub points: Vec<(i32, i32)>,
}
