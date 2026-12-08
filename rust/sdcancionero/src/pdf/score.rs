// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A score on pages: the systems of one of its tracks, one under the other, none of them cut.

use super::writer::{width_of, Font, Page, Rgb};
use super::{Pages, ACCENT, CONTENT_WIDTH, INK, MARGIN, MUTED};
use guitarpro::draw::{Anchor, Draw, TextStyle, Tone};
use guitarpro::layout::{self, Options};
use guitarpro::model::Score;

/// How many points a space between two lines of a staff takes.
const SPACE: f32 = 5.5;
const PAPER: Rgb = (0xFF, 0xFF, 0xFF);

pub(super) fn write(pages: &mut Pages, score: &Score, track: usize, is_text_below: bool) {
    if track >= score.tracks.len() {
        return;
    }
    let laid_out = layout::layout(score, track, &Options { width: CONTENT_WIDTH / SPACE, text_below: is_text_below, ..Options::default() });
    for system in &laid_out.systems {
        pages.make_room(system.height * SPACE);
        let top = pages.y - system.top * SPACE;
        let page = pages.page();
        for mark in &system.draws {
            draw(page, mark, top);
        }
        pages.y += system.height * SPACE;
    }
}

fn color_of(tone: Tone) -> Rgb {
    match tone {
        Tone::Ink => INK,
        Tone::Muted => MUTED,
        Tone::Accent => ACCENT,
        Tone::Paper => PAPER,
    }
}

/// One mark of a system, `top` being where the top of the score would be on this page.
fn draw(page: &mut Page, mark: &Draw, top: f32) {
    let at = |x: f32, y: f32| (MARGIN + x * SPACE, top + y * SPACE);
    match mark {
        Draw::Line { x1, y1, x2, y2, width, tone } => page.polyline(&[at(*x1, *y1), at(*x2, *y2)], width * SPACE, color_of(*tone)),
        Draw::Polyline { points, width, tone } => {
            let points: Vec<(f32, f32)> = points.iter().map(|&(x, y)| at(x, y)).collect();
            page.polyline(&points, width * SPACE, color_of(*tone));
        }
        Draw::Polygon { points, tone } => {
            let points: Vec<(f32, f32)> = points.iter().map(|&(x, y)| at(x, y)).collect();
            page.polygon(&points, color_of(*tone));
        }
        Draw::Ellipse { x, y, rx, ry, angle, filled, width, tone } => {
            let (sin, cos) = angle.sin_cos();
            let mut points: Vec<(f32, f32)> = (0..28)
                .map(|step| {
                    let turn = step as f32 / 28.0 * std::f32::consts::TAU;
                    let (px, py) = (rx * turn.cos(), ry * turn.sin());
                    at(x + px * cos - py * sin, y + px * sin + py * cos)
                })
                .collect();
            if *filled {
                page.polygon(&points, color_of(*tone));
            } else {
                points.push(points[0]);
                page.polyline(&points, width * SPACE, color_of(*tone));
            }
        }
        Draw::Text { x, y, text, size, anchor, style, masks, tone } => {
            let font = match style {
                TextStyle::Bold => Font::SansBold,
                TextStyle::Italic => Font::SansItalic,
                TextStyle::Normal => Font::Sans,
            };
            let size = size * SPACE;
            let width = width_of(text, font, size);
            let (anchor_x, middle) = at(*x, *y);
            let left = match anchor {
                Anchor::Left => anchor_x,
                Anchor::Center => anchor_x - width / 2.0,
                Anchor::Right => anchor_x - width,
            };
            if *masks {
                page.rectangle(left - 0.8, middle - size / 2.0, width + 1.6, size, PAPER);
            }
            page.text(left, middle + size * 0.36, text, font, size, color_of(*tone));
        }
    }
}
