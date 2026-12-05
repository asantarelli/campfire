// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The writer against the Kotlin one: `fixtures/editor-kotlin.gp5` is the score of `edited` as the Kotlin editor writes it, and
//! `fixtures/rewritten-kotlin.gp5` is `fixtures/song.gp5` read and written again by it. Both must come out byte for byte.

use guitarpro::editing::{new_score, ScoreEditing};
use guitarpro::model::{Duration, Score};
use guitarpro::writer::write;

fn fixture(name: &str) -> Vec<u8> {
    std::fs::read(format!("{}/tests/fixtures/{name}", env!("CARGO_MANIFEST_DIR"))).unwrap()
}

fn edited() -> Score {
    let mut editing = ScoreEditing::new(new_score("Guitarra", &[64, 59, 55, 50, 45, 40]));
    editing.lasting(Duration::new(4));
    editing.write(3);
    editing.down();
    editing.write(2);
    editing.right();
    editing.write(0);
    editing.right();
    editing.lasting(Duration { is_dotted: true, ..Duration::new(8) });
    editing.write(12);
    editing.chord("Am7");
    editing.tempo(100);
    editing.capo(2);
    editing.add_track("Bajo", &[43, 38, 33, 28]);
    editing.lasting(Duration::new(2));
    editing.down();
    editing.down();
    editing.write(5);
    editing.add_measure();
    editing.signature(3, 4);
    editing.write(7);
    editing.rename_track("Bajo eléctrico");
    editing.duplicate_measure();
    let mut score = editing.score().clone();
    score.title = "Práctica ♭".to_string();
    score.artist = "Yo".to_string();
    score.headers[0].marker = Some("Intro 1".to_string());
    score.headers[0].is_repeat_open = true;
    score.headers[1].repeat_close = 2;
    score
}

#[test]
fn an_edited_score_is_written_as_the_kotlin_editor_writes_it() {
    assert_eq!(write(&edited()).unwrap(), fixture("editor-kotlin.gp5"));
}

#[test]
fn a_file_read_and_written_again_comes_out_as_the_kotlin_writer_writes_it() {
    let score = guitarpro::read(&fixture("song.gp5")).unwrap();
    assert_eq!(write(&score).unwrap(), fixture("rewritten-kotlin.gp5"));
}

#[test]
fn what_is_written_is_read_back() {
    let score = edited();
    let read = guitarpro::read(&write(&score).unwrap()).unwrap();
    assert_eq!(read, score);
}

#[test]
fn every_fixture_written_again_keeps_its_headers_tracks_and_notes() {
    for name in ["song.gp3", "song.gp4", "song.gp5", "song51.gp5"] {
        let score = guitarpro::read(&fixture(name)).unwrap();
        let read = guitarpro::read(&write(&score).unwrap()).unwrap();
        assert_eq!(read.headers, score.headers, "{name}");
        assert_eq!(read.tracks.len(), score.tracks.len(), "{name}");
        for (read, track) in read.tracks.iter().zip(&score.tracks) {
            for (read, measure) in read.measures.iter().zip(&track.measures) {
                for (read, beat) in read.voices[0].iter().zip(&measure.voices[0]) {
                    assert_eq!((read.start, read.duration, read.status), (beat.start, beat.duration, beat.status), "{name}");
                    assert_eq!(read.notes, beat.notes, "{name}");
                }
            }
        }
    }
}

#[test]
fn a_score_with_nothing_to_write_is_refused() {
    assert_eq!(write(&Score::default()), None);
}
