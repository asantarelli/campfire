// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! MIDI against the Kotlin app: `fixtures/song-kotlin.mid` is `fixtures/song.gp5` written as MIDI by it, and `fixtures/played.mid`,
//! a file made to look played by hand, is read by it and written as `fixtures/played-kotlin.gp5` and `fixtures/played-kotlin.mid`.

use guitarpro::editing::{new_score, ScoreEditing};
use guitarpro::midi::{read, reads, write};
use guitarpro::model::{Duration, NoteKind, TrackSound};

fn fixture(name: &str) -> Vec<u8> {
    std::fs::read(format!("{}/tests/fixtures/{name}", env!("CARGO_MANIFEST_DIR"))).unwrap()
}

#[test]
fn a_score_is_written_as_midi_as_the_kotlin_app_writes_it() {
    let score = guitarpro::read(&fixture("song.gp5")).unwrap();
    assert_eq!(write(&score), fixture("song-kotlin.mid"));
}

#[test]
fn a_played_file_is_read_as_the_kotlin_app_reads_it() {
    let score = read(&fixture("played.mid")).unwrap();
    assert_eq!(guitarpro::writer::write(&score).unwrap(), fixture("played-kotlin.gp5"));
    assert_eq!(write(&score), fixture("played-kotlin.mid"));
}

#[test]
fn what_is_exported_is_imported_as_it_was_written() {
    let mut editing = ScoreEditing::new(new_score("Guitarra", &[64, 59, 55, 50, 45, 40]));
    editing.lasting(Duration::new(4));
    editing.write(3);
    editing.right();
    editing.write(5);
    editing.sound(TrackSound::TwelveString);
    editing.tempo(90);
    let mut score = editing.score().clone();
    score.title = "Práctica".to_string();
    let bytes = write(&score);
    assert!(reads(&bytes));
    let back = read(&bytes).unwrap();
    assert_eq!((back.title.as_str(), back.tempo), ("Práctica", 90));
    assert_eq!(back.tracks[0].sound, TrackSound::TwelveString);
    let notes: Vec<(i32, NoteKind)> = back.tracks[0].measures[0].voices[0].iter().flat_map(|beat| &beat.notes).map(|note| (note.fret, note.kind)).collect();
    assert_eq!(notes, vec![(3, NoteKind::Normal), (5, NoteKind::Normal)]);
}

#[test]
fn a_file_that_is_cut_or_is_no_midi_is_refused() {
    assert!(!reads(b"FICHIER GUITAR PRO"));
    assert!(read(b"MThd").is_err());
    let bytes = fixture("played.mid");
    for length in 0..bytes.len().min(400) {
        // Nothing is answered but a score or a reason: no length makes it panic.
        let _ = read(&bytes[..length]);
    }
}

#[test]
fn a_midi_file_is_kept_in_the_library_as_a_score() {
    let text = guitarpro::song::of(&fixture("played.mid"), "fallback").unwrap();
    assert!(text.starts_with("{title: Zamba de prueba}\n{meta: score guitarpro}\n"), "{}", &text[..80]);
}
