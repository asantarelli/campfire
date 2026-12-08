// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

use super::*;
use chordpro::parser;

fn options() -> Options {
    Options { notation: ChordNotation::Standard, accidental_signs: false, show_chords: true }
}

fn sheet(title: &str, text: &str) -> Part {
    Part { title: title.to_string(), details: "Alguien".to_string(), body: Body::Sheet(parser::parse(text, ChordNotation::Standard)) }
}

/// The bytes read as the single byte encoding they are, to search them.
fn text_of(bytes: &[u8]) -> String {
    bytes.iter().map(|&byte| byte as char).collect()
}

fn pages_of(bytes: &[u8]) -> usize {
    text_of(bytes).matches("/Type /Page /Parent").count()
}

#[test]
fn a_chord_sheet_prints_its_title_its_chords_and_its_words_with_their_accents() {
    let file = text_of(&of(&[sheet("Canción (en vivo)", "{start_of_verse}\n[Am]Corazón [G]mío\n{end_of_verse}\n")], &options()));
    assert!(file.starts_with("%PDF-1.4"));
    assert!(file.contains("(Canci\u{f3}n \\(en vivo\\)) Tj"));
    assert!(file.contains("(Am) Tj"));
    assert!(file.contains("Coraz\u{f3}n"));
}

#[test]
fn every_song_starts_a_page_and_a_long_one_goes_on_to_more() {
    let long: String = (0..200).map(|line| format!("[C]Línea número {line}\n")).collect();
    assert_eq!(pages_of(&of(&[sheet("Una", "hola\n"), sheet("Dos", "chau\n")], &options())), 2);
    assert!(pages_of(&of(&[sheet("Larga", &long)], &options())) > 3);
}

#[test]
fn a_score_prints_as_drawn_lines() {
    let bytes = std::fs::read(concat!(env!("CARGO_MANIFEST_DIR"), "/../guitarpro/tests/fixtures/song.gp5")).unwrap();
    let score = guitarpro::read(&bytes).unwrap();
    let file = of(&[Part { title: "Partitura".to_string(), details: String::new(), body: Body::Score { score, track: 0, is_text_below: false } }], &options());
    assert!(text_of(&file).matches(" S\n").count() > 20);
}

#[test]
fn the_table_of_the_file_points_at_its_objects() {
    let file = of(&[sheet("Una", "hola\n")], &options());
    let text = text_of(&file);
    let table: usize = text.rsplit("startxref\n").next().unwrap().lines().next().unwrap().parse().unwrap();
    assert!(file[table..].starts_with(b"xref"));
    for (number, entry) in text_of(&file[table..]).lines().skip(3).take_while(|line| line.ends_with("n ")).enumerate() {
        let offset: usize = entry[..10].parse().unwrap();
        assert!(file[offset..].starts_with(format!("{} 0 obj", number + 1).as_bytes()));
    }
}
