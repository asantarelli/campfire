// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A score written as a Guitar Pro **5.10** file, byte for byte as the Kotlin writer writes it. What the model holds is read back as it
//! was, but for the direction of a strum, which the editor never writes; the rest of the format (the sound, the page, the mixer) is
//! written as a new file of Guitar Pro has it.

use crate::model::{Beat, BeatStatus, Bend, ChordShape, MeasureHeader, Note, NoteEffects, NoteKind, Score, Slide, Track};

const VERSION: &str = "FICHIER GUITAR PRO v5.10";
const VERSION_ROOM: usize = 30;
const MAX_STRINGS: usize = 7;
const VOICE_COUNT: usize = 2;
const LYRIC_LINES: usize = 5;
const DIRECTION_COUNT: usize = 19;
const CHANNEL_COUNT: usize = 64;
const CHANNELS_PER_PORT: usize = 16;
const PERCUSSION_INDEX: usize = 9;
const PERCUSSION_CHANNEL: i32 = 10;
const STEEL_GUITAR: i32 = 25;
const FINGERED_BASS: i32 = 33;
/// The open note of the highest string of a five or four string bass, up to which a track is heard as one.
const HIGHEST_BASS_STRING: i32 = 48;
const CHANNEL_VOLUME: i32 = 13;
const CHANNEL_CENTER: i32 = 8;
const COLOR: i32 = 0x0000FF;
const NAME_ROOM: usize = 40;
const FRET_COUNT: i32 = 24;
const SHOWS_TABLATURE_NOTATION_AND_DIAGRAMS: i32 = 0x43;
const LOW_STRING: i32 = 35;
const CHORD_NAME_ROOM: usize = 22;
const CHORD_STRINGS: usize = 7;
const MAX_LENGTH: usize = 255;

/// The score as a file; `None` where it has no measure or no track, a track has not one measure for each header, or a track has no
/// string or more than seven. A beat's start and a measure's are not written: they follow from the durations.
pub fn write(score: &Score) -> Option<Vec<u8>> {
    let is_whole = !score.headers.is_empty()
        && !score.tracks.is_empty()
        && score.tracks.iter().all(|track| track.measures.len() == score.headers.len() && (1..=MAX_STRINGS).contains(&track.strings.len()));
    if !is_whole {
        return None;
    }
    let mut sink = Sink(Vec::with_capacity(4096));
    sink.byte_size_string(VERSION, VERSION_ROOM);
    sink.info(score);
    sink.lyrics();
    sink.sound();
    sink.page();
    sink.int_byte_size_string(""); // The name of the tempo.
    sink.i32(score.tempo);
    sink.u8(0); // The tempo is shown.
    sink.u8(score.key);
    sink.i32(0); // The octave.
    sink.mixer(score);
    for _ in 0..DIRECTION_COUNT {
        sink.i16(-1); // No signs that say where to jump.
    }
    sink.i32(0); // The master reverb.
    sink.i32(score.headers.len() as i32);
    sink.i32(score.tracks.len() as i32);
    sink.headers(&score.headers);
    for (index, track) in score.tracks.iter().enumerate() {
        sink.track(track, index);
    }
    sink.zeros(1);
    sink.measures(score);
    Some(sink.0)
}

/// The bytes of a file being written, in the little-endian numbers and counted strings of Guitar Pro.
struct Sink(Vec<u8>);

impl Sink {
    fn u8(&mut self, value: i32) {
        self.0.push(value as u8);
    }

    fn i16(&mut self, value: i32) {
        self.0.extend_from_slice(&(value as i16).to_le_bytes());
    }

    fn i32(&mut self, value: i32) {
        self.0.extend_from_slice(&value.to_le_bytes());
    }

    fn zeros(&mut self, count: usize) {
        self.0.resize(self.0.len() + count, 0);
    }

    /// A length of one byte and then `room` bytes, the text first and zeros after it.
    fn byte_size_string(&mut self, text: &str, room: usize) {
        let bytes = bytes_of(text, room.min(MAX_LENGTH));
        self.u8(bytes.len() as i32);
        self.0.extend_from_slice(&bytes);
        self.zeros(room - bytes.len());
    }

    /// A length of four bytes, and then that many bytes of text.
    fn int_size_string(&mut self, text: &str) {
        let bytes = bytes_of(text, usize::MAX);
        self.i32(bytes.len() as i32);
        self.0.extend_from_slice(&bytes);
    }

    /// A number of four bytes that is one more than the length of the text, that length in one byte, and the text.
    fn int_byte_size_string(&mut self, text: &str) {
        let bytes = bytes_of(text, MAX_LENGTH);
        self.i32(bytes.len() as i32 + 1);
        self.u8(bytes.len() as i32);
        self.0.extend_from_slice(&bytes);
    }

    fn info(&mut self, score: &Score) {
        let instructions = String::new();
        for text in [&score.title, &score.subtitle, &score.artist, &score.album, &score.words, &score.music, &score.copyright, &score.tabbed_by, &instructions] {
            self.int_byte_size_string(text);
        }
        self.i32(score.notice.len() as i32);
        for notice in &score.notice {
            self.int_byte_size_string(notice);
        }
    }

    fn lyrics(&mut self) {
        self.i32(0); // The track they belong to.
        for _ in 0..LYRIC_LINES {
            self.i32(1);
            self.int_size_string("");
        }
    }

    /// The master volume and its flat equalizer.
    fn sound(&mut self) {
        self.i32(100);
        self.i32(0);
        self.zeros(11);
    }

    fn page(&mut self) {
        // An A4 sheet in millimetres, its four margins and the size of the score in hundredths.
        for value in [210, 297, 10, 10, 15, 10, 100] {
            self.i32(value);
        }
        self.u8(0xFF); // Everything of the header and the footer is shown.
        self.u8(1);
        for text in [
            "%title%",
            "%subtitle%",
            "%artist%",
            "%album%",
            "Words by %words%",
            "Music by %music%",
            "Words & Music by %WORDSMUSIC%",
            "Copyright %copyright%",
            "All Rights Reserved - International Copyright Secured",
            "Page %N%/%P%",
        ] {
            self.int_byte_size_string(text);
        }
    }

    /// The 64 channels of the mixer: a steel guitar on each but those of a bass track, and drums on the tenth of every sixteen.
    fn mixer(&mut self, score: &Score) {
        let bass: Vec<usize> = score
            .tracks
            .iter()
            .enumerate()
            .filter(|(_, track)| !track.is_percussion && track.strings.iter().max().is_some_and(|&highest| highest <= HIGHEST_BASS_STRING))
            .flat_map(|(index, _)| {
                let channel = channel_of(index) as usize;
                [channel - 1, channel]
            })
            .collect();
        for channel in 0..CHANNEL_COUNT {
            self.i32(if channel % CHANNELS_PER_PORT == PERCUSSION_INDEX {
                -1
            } else if bass.contains(&channel) {
                FINGERED_BASS
            } else {
                STEEL_GUITAR
            });
            self.u8(CHANNEL_VOLUME);
            self.u8(CHANNEL_CENTER);
            self.zeros(6); // No chorus, reverb, phaser nor tremolo, and two bytes no version uses.
        }
    }

    fn headers(&mut self, headers: &[MeasureHeader]) {
        for (index, header) in headers.iter().enumerate() {
            if index > 0 {
                self.zeros(1);
            }
            self.header(header, index.checked_sub(1).map(|previous| &headers[previous]));
        }
    }

    fn header(&mut self, header: &MeasureHeader, previous: Option<&MeasureHeader>) {
        let mut flags = 0;
        if previous.map_or(true, |previous| previous.numerator != header.numerator) {
            flags |= 0x01;
        }
        if previous.map_or(true, |previous| previous.denominator != header.denominator) {
            flags |= 0x02;
        }
        if header.is_repeat_open {
            flags |= 0x04;
        }
        if header.repeat_close > -1 {
            flags |= 0x08;
        }
        if header.repeat_alternative != 0 {
            flags |= 0x10;
        }
        if header.marker.is_some() {
            flags |= 0x20;
        }
        if header.key_change.is_some() {
            flags |= 0x40;
        }
        if header.has_double_bar {
            flags |= 0x80;
        }
        self.u8(flags);
        if flags & 0x01 != 0 {
            self.u8(header.numerator as i32);
        }
        if flags & 0x02 != 0 {
            self.u8(header.denominator as i32);
        }
        if flags & 0x08 != 0 {
            self.u8(header.repeat_close + 1);
        }
        if let Some(marker) = &header.marker {
            self.int_byte_size_string(marker);
            self.i32(COLOR);
        }
        if let Some((key, is_minor)) = header.key_change {
            self.u8(key);
            self.u8(is_minor as i32);
        }
        if flags & 0x10 != 0 {
            self.u8(header.repeat_alternative as i32);
        }
        if flags & 0x03 != 0 {
            for group in beaming(header) {
                self.u8(group);
            }
        }
        if flags & 0x10 == 0 {
            self.zeros(1);
        }
        self.u8(0); // No triplet feel.
    }

    fn track(&mut self, track: &Track, index: usize) {
        if index == 0 {
            self.zeros(1);
        }
        self.u8(if track.is_percussion { 0x09 } else { 0x08 }); // Visible, and whether it is drums.
        self.byte_size_string(&track.name, NAME_ROOM);
        self.i32(track.strings.len() as i32);
        // The tuning of seven strings is always written, whatever the instrument has.
        for string in 0..MAX_STRINGS {
            self.i32(track.strings.get(string).copied().unwrap_or(0));
        }
        self.i32(1); // The port.
        let channel = if track.is_percussion { PERCUSSION_CHANNEL } else { channel_of(index) };
        self.i32(channel);
        self.i32(if track.is_percussion { channel } else { channel + 1 }); // The channel of the effects.
        self.i32(FRET_COUNT);
        self.i32(track.capo);
        self.i32(COLOR);
        self.i16(SHOWS_TABLATURE_NOTATION_AND_DIAGRAMS);
        self.zeros(3); // No accentuation of its own, the first bank and no humanizing.
        let transposition = if track.strings.last().is_some_and(|&lowest| lowest < LOW_STRING) { 12 } else { 0 };
        self.i32(transposition);
        self.i32(transposition);
        self.i32(100);
        self.zeros(12);
        // No instrument of the sound engine, with its flat equalizer and no effect.
        for _ in 0..4 {
            self.i32(-1);
        }
        self.zeros(4);
        self.int_byte_size_string("");
        self.int_byte_size_string("");
    }

    /// The file writes the first measure of every track, then the second of every track... each with its two voices.
    fn measures(&mut self, score: &Score) {
        for index in 0..score.headers.len() {
            for track in &score.tracks {
                let voices = &track.measures[index].voices;
                for voice in 0..VOICE_COUNT {
                    let beats = voices.get(voice).map_or(&[][..], |beats| beats.as_slice());
                    self.i32(beats.len() as i32);
                    for beat in beats {
                        self.beat(beat);
                    }
                }
                self.u8(0); // The line does not break here.
            }
        }
    }

    fn beat(&mut self, beat: &Beat) {
        let duration = beat.duration;
        let has_chord = beat.chord.is_some() || beat.chord_shape.is_some();
        let mut flags = 0;
        if duration.is_dotted {
            flags |= 0x01;
        }
        if has_chord {
            flags |= 0x02;
        }
        if beat.text.is_some() {
            flags |= 0x04;
        }
        if beat.tempo.is_some() {
            flags |= 0x10;
        }
        if duration.enters != 1 {
            flags |= 0x20;
        }
        if beat.status != BeatStatus::Normal {
            flags |= 0x40;
        }
        self.u8(flags);
        if flags & 0x40 != 0 {
            self.u8(if beat.status == BeatStatus::Rest { 2 } else { 0 });
        }
        // A whole note is written as -2, and each half of it as one more.
        self.u8(duration.value.max(1).trailing_zeros() as i32 - 2);
        if duration.enters != 1 {
            self.i32(duration.enters as i32);
        }
        if has_chord {
            self.chord(beat.chord.as_deref().unwrap_or(""), beat.chord_shape.as_ref());
        }
        if let Some(text) = &beat.text {
            self.int_byte_size_string(text);
        }
        if let Some(tempo) = beat.tempo {
            self.tempo_change(tempo);
        }
        let mut notes: Vec<&Note> = beat.notes.iter().filter(|note| (1..=MAX_STRINGS as u8).contains(&note.string)).collect();
        notes.sort_by_key(|note| note.string);
        self.u8(notes.iter().fold(0, |flags, note| flags | (1 << (7 - note.string))));
        for note in notes {
            self.note(note);
        }
        self.i16(0); // Nothing of how the beat is drawn.
    }

    /// A chord diagram as Guitar Pro 4 and 5 write it, of which only the name and the frets say something.
    fn chord(&mut self, name: &str, shape: Option<&ChordShape>) {
        self.u8(1);
        self.zeros(16); // Its spelling: the root, the kind, the extension, the bass and the tonality.
        self.byte_size_string(name, CHORD_NAME_ROOM);
        self.zeros(3); // The alterations.
        self.i32(shape.map_or(0, |shape| shape.first_fret));
        for string in 0..CHORD_STRINGS {
            self.i32(shape.and_then(|shape| shape.frets.get(string).copied()).unwrap_or(-1));
        }
        self.zeros(16); // No barres.
        for _ in 0..CHORD_STRINGS {
            self.u8(1); // No interval is left out.
        }
        self.zeros(1);
        for _ in 0..CHORD_STRINGS {
            self.u8(-1); // No finger.
        }
        self.u8(0); // The fingering is not shown.
    }

    /// A change of the mixer in which only the tempo changes.
    fn tempo_change(&mut self, tempo: i32) {
        self.u8(-1); // The instrument.
        for _ in 0..4 {
            self.i32(-1); // The one of the sound engine.
        }
        for _ in 0..6 {
            self.u8(-1); // Volume, balance, chorus, reverb, phaser and tremolo.
        }
        self.int_byte_size_string("");
        self.i32(tempo);
        self.zeros(1); // At once.
        self.u8(0); // The tempo is shown.
        self.zeros(1); // No change is for every track.
        self.u8(-1); // No wah.
        self.int_byte_size_string("");
        self.int_byte_size_string("");
    }

    fn note(&mut self, note: &Note) {
        let effects = &note.effects;
        let mut bare = effects.clone();
        bare.ghost = false;
        bare.accent = false;
        bare.heavy_accent = false;
        let has_effects = bare != NoteEffects::default();
        let mut flags = 0x20; // It has a kind and a fret.
        if effects.heavy_accent {
            flags |= 0x02;
        }
        if effects.ghost {
            flags |= 0x04;
        }
        if has_effects {
            flags |= 0x08;
        }
        if effects.accent {
            flags |= 0x40;
        }
        self.u8(flags);
        self.u8(match note.kind {
            NoteKind::Normal => 1,
            NoteKind::Tie => 2,
            NoteKind::Dead => 3,
        });
        // A tied note has the fret of the one it holds, which is read from that one.
        self.u8(if note.kind == NoteKind::Tie { 0 } else { note.fret });
        self.zeros(1); // The accidental is not swapped.
        if has_effects {
            self.effects(effects);
        }
    }

    fn effects(&mut self, effects: &NoteEffects) {
        let mut first = 0;
        if effects.bend.is_some() {
            first |= 0x01;
        }
        if effects.hammer {
            first |= 0x02;
        }
        if effects.let_ring {
            first |= 0x08;
        }
        if effects.grace.is_some() {
            first |= 0x10;
        }
        let mut second = 0;
        if effects.staccato {
            second |= 0x01;
        }
        if effects.palm_mute {
            second |= 0x02;
        }
        if effects.tremolo_picking {
            second |= 0x04;
        }
        if effects.slide.is_some() {
            second |= 0x08;
        }
        if effects.harmonic {
            second |= 0x10;
        }
        if effects.trill {
            second |= 0x20;
        }
        if effects.vibrato {
            second |= 0x40;
        }
        self.u8(first);
        self.u8(second);
        if let Some(bend) = &effects.bend {
            self.bend(bend);
        }
        if let Some(fret) = effects.grace {
            self.u8(fret);
            self.u8(6); // How loud it is.
            self.u8(0); // No transition to the note.
            self.u8(3); // A thirty-second.
            self.u8(0); // Before the beat, and not dead.
        }
        if effects.tremolo_picking {
            self.u8(2); // In sixteenths.
        }
        if let Some(slide) = effects.slide {
            self.u8(match slide {
                Slide::Shift => 0x01,
                Slide::Legato => 0x02,
                Slide::OutDown => 0x04,
                Slide::OutUp => 0x08,
                Slide::InFromBelow => 0x10,
                Slide::InFromAbove => 0x20,
            });
        }
        if effects.harmonic {
            self.u8(1); // A natural one.
        }
        if effects.trill {
            self.u8(0); // The fret it trills with.
            self.u8(1); // In sixteenths.
        }
    }

    fn bend(&mut self, bend: &Bend) {
        self.u8(1); // A plain bend.
        self.i32(bend.points.iter().map(|&(_, height)| height * 25).max().unwrap_or(0));
        self.i32(bend.points.len() as i32);
        for &(position, height) in &bend.points {
            self.i32(position * 5);
            self.i32(height * 25);
            self.u8(0); // It does not vibrate.
        }
    }
}

/// Two channels for each track, counted from 1, leaving the drums theirs; this is the first of the two.
fn channel_of(index: usize) -> i32 {
    let first = index as i32 * 2;
    (if first + 1 >= PERCUSSION_CHANNEL - 1 { first + 2 } else { first }) + 1
}

/// How the eighths of a measure are beamed, in four groups: by threes where the measure counts them so, else by twos.
fn beaming(header: &MeasureHeader) -> [i32; 4] {
    let mut left = header.numerator as i32 * 8 / header.denominator.max(1) as i32;
    let size = if header.denominator >= 8 && header.numerator % 3 == 0 { 3 } else { 2 };
    let mut groups = [0; 4];
    for index in 0..4 {
        groups[index] = if index == 3 { left } else { size.min(left) };
        left -= groups[index];
    }
    groups
}

/// The text in Latin-1, which Guitar Pro reads, or in UTF-8 where it holds a character Latin-1 has not; no more than `limit` bytes of
/// it, cut between two characters.
fn bytes_of(text: &str, limit: usize) -> Vec<u8> {
    let is_latin = text.chars().all(|character| (character as u32) < 0x80 || (0xA0..=0xFF).contains(&(character as u32)));
    let mut bytes = Vec::new();
    for character in text.chars() {
        let mut buffer = [0u8; 4];
        let encoded: &[u8] = if is_latin {
            buffer[0] = character as u8;
            &buffer[..1]
        } else {
            character.encode_utf8(&mut buffer).as_bytes()
        };
        if bytes.len() + encoded.len() > limit {
            break;
        }
        bytes.extend_from_slice(encoded);
    }
    bytes
}
