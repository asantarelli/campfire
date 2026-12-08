// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A chord sheet on pages, laid out by the same pieces the window shows it with.

use super::writer::{width_of, Font, MONO_ADVANCE};
use super::{Options, Pages, ACCENT, CONTENT_WIDTH, INK, MARGIN, MUTED};
use crate::layout::Item;
use crate::theme::SongColors;
use crate::viewer::{self, Drawable, Metrics, ViewOptions};
use chordpro::model::{CommentStyle, Song};

const TEXT_SIZE: f32 = 11.0;
const CHORD_SIZE: f32 = TEXT_SIZE * 0.92;
const MONO_SIZE: f32 = TEXT_SIZE * 0.85;
const METRICS: Metrics = Metrics { lyrics: 13.5, chords: 11.5, heading: 13.0, monospace: 11.0 };

pub(super) fn write(pages: &mut Pages, song: &Song, options: &Options) {
    let colors = SongColors::of(false);
    let view = ViewOptions { columns: 1, text_size: TEXT_SIZE, notation: options.notation, accidental_signs: options.accidental_signs, show_chords: options.show_chords, colors: &colors };
    let measure = |text: &str, is_chord: bool| text.chars().count() as f32 * MONO_ADVANCE * if is_chord { CHORD_SIZE } else { TEXT_SIZE };
    let items = viewer::build_items(song, &view, METRICS, CONTENT_WIDTH, &measure);
    for (index, item) in items.iter().enumerate() {
        if item.must_break_before && index > 0 {
            pages.turn();
        } else if item.can_break_before {
            // Everything up to the next place a page may be cut at is kept together.
            let together: f32 = std::iter::once(item).chain(items[index + 1..].iter().take_while(|next| !next.can_break_before)).map(|next| next.height).sum();
            pages.make_room(together);
        }
        pages.make_room(item.height);
        draw(pages, item);
        pages.y += item.height;
    }
}

fn draw(pages: &mut Pages, item: &Item<Drawable>) {
    let top = pages.y;
    let page = pages.page();
    match &item.content {
        Drawable::Heading(text) => page.text(MARGIN, top + item.height - 3.0, text, Font::SansBold, 11.0, ACCENT),
        Drawable::Lyrics { placed, chords } => {
            for (chord, name, x, _) in chords {
                page.text(MARGIN + x, top + CHORD_SIZE, name, Font::MonoBold, CHORD_SIZE, if chord.is_annotation { MUTED } else { ACCENT });
            }
            let baseline = top + if chords.is_empty() { 0.0 } else { METRICS.chords } + TEXT_SIZE;
            for (x, piece) in &placed.segments {
                page.text(MARGIN + x, baseline, piece, Font::Mono, TEXT_SIZE, INK);
            }
        }
        Drawable::Monospace(text) => {
            // A line of tablature wider than the page is set smaller rather than cut.
            let size = MONO_SIZE.min(CONTENT_WIDTH / width_of(text, Font::Mono, 1.0).max(1.0));
            page.text(MARGIN, top + size, text, Font::Mono, size, INK);
        }
        Drawable::Comment { text, style } => {
            let (font, color) = match style {
                CommentStyle::Box => (Font::SansBold, INK),
                CommentStyle::Italic => (Font::SansItalic, MUTED),
                _ => (Font::Sans, MUTED),
            };
            if *style == CommentStyle::Box {
                page.rectangle(MARGIN, top, CONTENT_WIDTH, item.height - 2.0, (0xEC, 0xEA, 0xF2));
            }
            page.text(MARGIN + if *style == CommentStyle::Box { 6.0 } else { 0.0 }, top + 12.0, text, font, TEXT_SIZE, color);
        }
        Drawable::Spacer => {}
    }
}
