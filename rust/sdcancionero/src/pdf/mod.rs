// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The PDF of songs: chord sheets set in a monospaced face, so that every chord is exactly over its word, and Guitar Pro scores as the
//! staff and tablature the window draws. Every song starts a page of its own, which is how it is played from paper.

mod score;
mod sheet;
mod writer;

use chordpro::model::Song;
use chordpro::notation::ChordNotation;
use guitarpro::model::Score;
use writer::{Font, Page, Rgb, PAGE_HEIGHT, PAGE_WIDTH};

/// A song as it is printed: what heads its first page, and what is under that.
pub struct Part {
    pub title: String,
    /// The line under the title: the artist, the key, the capo.
    pub details: String,
    pub body: Body,
}

pub enum Body {
    /// A chord sheet, already transposed to the key it is to be printed in.
    Sheet(Song),
    /// A score, the track of it that is printed, and whether its texts are words under the staves.
    Score { score: Score, track: usize, is_text_below: bool },
}

/// How chords are named, and whether they are printed at all.
#[derive(Debug, Clone, Copy)]
pub struct Options {
    pub notation: ChordNotation,
    pub accidental_signs: bool,
    pub show_chords: bool,
}

const MARGIN: f32 = 42.0;
const CONTENT_WIDTH: f32 = PAGE_WIDTH - 2.0 * MARGIN;
const BOTTOM: f32 = PAGE_HEIGHT - MARGIN;

const INK: Rgb = (0x15, 0x15, 0x18);
const MUTED: Rgb = (0x66, 0x66, 0x70);
const ACCENT: Rgb = (0x4A, 0x2F, 0xA8);

/// The first track that has strings to play: a drum track is not read from a staff.
pub fn readable_track(score: &Score) -> usize {
    score.tracks.iter().position(|track| !track.is_percussion).unwrap_or(0)
}

/// The pages written so far, and how far down the last one is taken.
struct Pages {
    pages: Vec<Page>,
    y: f32,
}

impl Pages {
    fn turn(&mut self) {
        self.pages.push(Page::default());
        self.y = MARGIN;
    }

    /// Makes room for `height`, on a new page where the one being written has not got it.
    fn make_room(&mut self, height: f32) {
        if self.y + height > BOTTOM && self.y > MARGIN {
            self.turn();
        }
    }

    fn page(&mut self) -> &mut Page {
        self.pages.last_mut().expect("a page is turned before anything is written")
    }

    fn heading(&mut self, part: &Part) {
        self.turn();
        self.page().text(MARGIN, MARGIN + 16.0, &part.title, Font::SansBold, 18.0, INK);
        self.y += 24.0;
        if !part.details.is_empty() {
            let baseline = self.y + 9.0;
            self.page().text(MARGIN, baseline, &part.details, Font::Sans, 10.0, MUTED);
            self.y += 14.0;
        }
        self.y += 12.0;
    }
}

/// The file that holds `parts` in their order.
pub fn of(parts: &[Part], options: &Options) -> Vec<u8> {
    let mut pages = Pages { pages: Vec::new(), y: 0.0 };
    for part in parts {
        pages.heading(part);
        match &part.body {
            Body::Sheet(song) => sheet::write(&mut pages, song, options),
            Body::Score { score, track, is_text_below } => score::write(&mut pages, score, *track, *is_text_below),
        }
    }
    if pages.pages.is_empty() {
        pages.turn();
    }
    writer::file(&pages.pages)
}

#[cfg(test)]
mod tests;
