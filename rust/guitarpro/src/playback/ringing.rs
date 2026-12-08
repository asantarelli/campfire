// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! What the written notes sound like, in the order they are played. A written note is not always a struck one: a tie, a hammer-on and
//! a legato slide go on with the string already ringing, so what is done to a note changes the sound before it too.

use std::collections::HashMap;

use super::{Muting, PitchPoint, PlayedNote, TimeSpan};
use crate::model::{Bend, Note, NoteKind, Slide, Track};

const ADJACENT_MS: f64 = 1.0;
const DEAD_MS: f64 = 80.0;
const HAMMER_MS: f64 = 8.0;
const SLIDE_MS: f64 = 120.0;
const SLIDE_REACH: f64 = 4.0;
const LET_RING_MS: f64 = 2000.0;
const BEND_LENGTH: f64 = 12.0;
const GHOST_GAIN: f32 = 0.5;
const ACCENT_GAIN: f32 = 1.4;
const HEAVY_ACCENT_GAIN: f32 = 1.8;

/// What the note written last on a string does with the next one.
#[derive(Debug, Clone, Copy, PartialEq)]
enum Join {
    Hammer,
    Legato,
    Shift,
}

fn join_of(note: &Note) -> Option<Join> {
    if note.effects.hammer {
        Some(Join::Hammer)
    } else {
        match note.effects.slide {
            Some(Slide::Legato) => Some(Join::Legato),
            Some(Slide::Shift) => Some(Join::Shift),
            _ => None,
        }
    }
}

/// A note while the ones after it can still change how it sounds.
struct Ringing {
    sound: PlayedNote,
    let_ring: bool,
    /// The semitones over the struck pitch the string is at where what is written of it ends.
    offset: f64,
    join: Option<Join>,
}

impl Ringing {
    fn new(start_ms: f64, duration_ms: f64, pitch: i32, note: &Note, muting: Muting) -> Ringing {
        let mut sound = PlayedNote::plain(start_ms, duration_ms, pitch, note.string);
        sound.muting = muting;
        sound.gain = if note.effects.heavy_accent {
            HEAVY_ACCENT_GAIN
        } else if note.effects.accent {
            ACCENT_GAIN
        } else if note.effects.ghost {
            GHOST_GAIN
        } else {
            1.0
        };
        Ringing { sound, let_ring: note.effects.let_ring, offset: 0.0, join: join_of(note) }
    }

    /// What the note it is struck with does within its own length.
    fn shape(&mut self, note: &Note, duration: f64) {
        if note.effects.vibrato {
            self.sound.vibratos.push(TimeSpan { from_ms: 0.0, to_ms: duration });
        }
        if let Some(bend) = &note.effects.bend {
            self.bend(bend, duration);
        }
        let glide = SLIDE_MS.min(duration / 2.0);
        match note.effects.slide {
            Some(Slide::InFromBelow) => {
                self.point(0.0, -SLIDE_REACH);
                self.point(glide, 0.0);
            }
            Some(Slide::InFromAbove) => {
                self.point(0.0, SLIDE_REACH);
                self.point(glide, 0.0);
            }
            Some(Slide::OutDown) => {
                self.point(duration - glide, self.offset);
                self.point(duration, self.offset - SLIDE_REACH);
            }
            Some(Slide::OutUp) => {
                self.point(duration - glide, self.offset);
                self.point(duration, self.offset + SLIDE_REACH);
            }
            _ => {}
        }
    }

    /// `duration` more of the same string, as a tie writes it.
    fn go_on(&mut self, note: &Note, duration: f64) {
        if note.effects.vibrato {
            self.sound.vibratos.push(TimeSpan { from_ms: self.sound.duration_ms, to_ms: self.sound.duration_ms + duration });
        }
        self.sound.duration_ms += duration;
        self.let_ring = self.let_ring || note.effects.let_ring;
        self.join = join_of(note);
    }

    /// The string taken to `next` without striking it again: `is_after` its beat starts as a finger lands, or before it as one slides.
    fn move_to(&mut self, next: i32, note: &Note, duration: f64, glide: f64, is_after: bool) {
        let at = self.sound.duration_ms;
        let reach = glide.min(if is_after { duration / 2.0 } else { at / 2.0 });
        let target = (next - self.sound.pitch) as f64;
        self.point(if is_after { at } else { at - reach }, self.offset);
        self.point(if is_after { at + reach } else { at }, target);
        self.offset = target;
        self.go_on(note, duration);
    }

    /// The end of the note sliding to `next`, which is then struck on its own.
    fn slide_away(&mut self, next: i32) {
        let target = (next - self.sound.pitch) as f64;
        let end = self.sound.duration_ms;
        self.point(end - SLIDE_MS.min(end / 2.0), self.offset);
        self.point(end, target);
        self.offset = target;
    }

    fn bend(&mut self, bend: &Bend, duration: f64) {
        // A height is in quarters of a tone, and a position in twelfths of the note.
        for &(position, height) in &bend.points {
            self.point(duration * position as f64 / BEND_LENGTH, height as f64 / 2.0);
        }
        if let Some(&(_, height)) = bend.points.last() {
            self.offset = height as f64 / 2.0;
        }
    }

    /// Points are kept in time order, which a note shorter than a glide would otherwise break.
    fn point(&mut self, ms: f64, semitones: f64) {
        let ms = ms.max(self.sound.slides.last().map_or(0.0, |point| point.ms));
        self.sound.slides.push(PitchPoint { ms, semitones });
    }
}

#[derive(Default)]
pub(super) struct RingingNotes {
    notes: Vec<Ringing>,
    /// What is ringing on each string of each track.
    held: HashMap<(usize, u8), usize>,
}

impl RingingNotes {
    /// `note` of the track `number`, written to start at `start` and last `duration` milliseconds.
    pub(super) fn play(&mut self, number: usize, track: &Track, note: &Note, start: f64, duration: f64) {
        let key = (number, note.string);
        let ringing = self.held.get(&key).copied();
        if let (NoteKind::Tie, Some(index)) = (note.kind, ringing) {
            self.notes[index].go_on(note, duration);
            return;
        }
        let Some(open) = track.strings.get((note.string as usize).wrapping_sub(1)) else { return };
        let pitch = open + track.capo + note.fret;
        if note.kind == NoteKind::Dead {
            self.held.remove(&key);
            let mut dead = Ringing::new(start, duration.min(DEAD_MS), pitch, note, Muting::Dead);
            dead.sound.sound = track.sound;
            self.notes.push(dead);
            return;
        }
        // Only the beat right before joins this one: a rest between them is a string let go.
        let before = ringing.filter(|&index| {
            let sound = &self.notes[index].sound;
            (sound.start_ms + sound.duration_ms - start).abs() < ADJACENT_MS
        });
        match before.and_then(|index| self.notes[index].join.map(|join| (index, join))) {
            Some((index, Join::Hammer)) => self.notes[index].move_to(pitch, note, duration, HAMMER_MS, true),
            Some((index, Join::Legato)) => self.notes[index].move_to(pitch, note, duration, SLIDE_MS, false),
            shifted => {
                if let Some((index, _)) = shifted {
                    self.notes[index].slide_away(pitch);
                }
                let muting = if note.effects.palm_mute { Muting::Palm } else { Muting::None };
                let mut struck = Ringing::new(start, duration, pitch, note, muting);
                struck.sound.sound = track.sound;
                struck.shape(note, duration);
                self.held.insert(key, self.notes.len());
                self.notes.push(struck);
            }
        }
    }

    pub(super) fn played(self) -> Vec<PlayedNote> {
        let mut played: Vec<PlayedNote> = self
            .notes
            .into_iter()
            .map(|ringing| {
                let mut sound = ringing.sound;
                if ringing.let_ring {
                    sound.duration_ms += LET_RING_MS;
                }
                sound
            })
            .collect();
        played.sort_by(|a, b| a.start_ms.total_cmp(&b.start_ms));
        played
    }
}
