// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The PDF files the Kotlin version is tested with, read here too.

use library::pdf;

fn sample(name: &str) -> Vec<u8> {
    std::fs::read(format!("{}/../../data/source/local/implementation/src/desktopTest/resources/document/{name}.pdf", env!("CARGO_MANIFEST_DIR"))).unwrap()
}

fn song(name: &str) -> String {
    let text = pdf::text_of(&sample(name)).unwrap();
    chordpro::convert::convert_song(&text).unwrap_or(text)
}

const VERSE: &str = "[G]Amazing grace [C]how sweet the [G]sound";

#[test]
fn the_chords_stay_over_their_words_whatever_wrote_the_file() {
    for name in ["reportlab", "chrome", "libreoffice", "protected"] {
        assert!(song(name).contains(VERSE), "{name}: {}", song(name));
    }
}

#[test]
fn two_columns_are_read_one_after_the_other() {
    let song = song("two-column");
    assert_eq!(song.matches(VERSE).count(), 2, "{song}");
    assert!(song.find("Verse 1").unwrap() < song.find("Verse 2").unwrap());
}

#[test]
fn several_columns_keep_the_order_of_their_lines() {
    let text = pdf::text_of(&sample("campfire-columns-4")).unwrap();
    let numbers: Vec<u32> = text.lines().filter_map(|line| line.strip_prefix("Line ")?.split(' ').next()?.parse().ok()).collect();
    assert_eq!(numbers, (1..=68).collect::<Vec<_>>());
}

#[test]
fn what_is_no_pdf_gives_nothing() {
    assert_eq!(pdf::text_of(b"%PDF-1.4 and nothing else"), None);
    assert_eq!(pdf::text_of(&[]), None);
}
