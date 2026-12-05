// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! What the tree draws: a chord on a card, and a bar of tablature with the hand under it.

use chordpro::progression::{PluckingFinger, StrumDirection, TabColumn};
use chordpro::voicings::{Tuning, Voicing};
use eframe::egui::{self, Align2, Color32, CursorIcon, FontId, Pos2, Rect, Response, Sense, Stroke, StrokeKind, Ui, Vec2};

use crate::diagram::{self, Look};
use crate::settings::Settings;
use crate::theme::{self, SongColors};

/// A card of a chord: a caption, the diagram of its shape (a line saying so for a silence or a chord without one), framed in orange
/// where it is the one looked at. The strings in `lit` are marked as sounding.
#[allow(clippy::too_many_arguments)]
pub fn chord_card(ui: &mut Ui, caption: &str, name: &str, voicing: Option<&Voicing>, settings: &Settings, colors: &SongColors, tuning: &Tuning, scale: f32, is_selected: bool, lit: &[usize]) -> Response {
    let scale = scale * settings.diagram_size;
    let size = diagram::diagram_size(scale);
    let caption_height = if caption.is_empty() { 0.0 } else { 16.0 };
    let (rect, response) = ui.allocate_exact_size(size + Vec2::new(12.0, 12.0 + caption_height), Sense::click());
    let painter = ui.painter();
    painter.rect_filled(rect, 8.0, diagram::card_color(settings.is_dark));
    if is_selected || response.hovered() {
        let color = if is_selected { theme::ORANGE } else { theme::PURPLE };
        painter.rect_stroke(rect, 8.0, Stroke::new(2.0, color), StrokeKind::Inside);
    }
    if !caption.is_empty() {
        painter.text(Pos2::new(rect.center().x, rect.top() + 5.0), Align2::CENTER_TOP, caption, FontId::proportional(11.0), colors.muted);
    }
    let drawn = Rect::from_min_size(rect.min + Vec2::new(6.0, 6.0 + caption_height), size);
    match voicing {
        Some(voicing) => {
            let look = Look { labels: settings.dot_labels, is_colored: settings.dots_colored_by_function, strings: &tuning.strings, root: None, study: None };
            diagram::draw(ui, drawn, name, voicing, colors, scale, &look);
            let (left, right) = (drawn.left() + 16.0 * scale, drawn.right() - 12.0 * scale);
            let gap = (right - left) / voicing.frets.len().saturating_sub(1).max(1) as f32;
            for &string in lit {
                let x = left + string as f32 * gap;
                ui.painter().line_segment([Pos2::new(x, drawn.top() + 38.0 * scale), Pos2::new(x, drawn.bottom() - 4.0)], Stroke::new(4.0, theme::ORANGE.gamma_multiply(0.55)));
            }
        }
        None => {
            painter.text(drawn.center(), Align2::CENTER_CENTER, name, FontId::new(18.0 * scale, theme::bold()), colors.chord);
        }
    }
    response.on_hover_cursor(CursorIcon::PointingHand)
}

const SLOT: f32 = 22.0;
const ROW: f32 = 15.0;
const NAME: f32 = 20.0;
const TITLE: f32 = 18.0;

/// One bar of tablature: its chord over the strings (named in `string_names`, the top line's first), the fret of every note at its
/// eighth, and under each the finger that plucks it or the direction of the strum. `cursor` is the eighth being heard.
pub fn tab_bar(ui: &mut Ui, title: &str, string_names: &[String], columns: &[Option<TabColumn>], cursor: Option<usize>, colors: &SongColors) {
    let strings = string_names.len();
    let size = Vec2::new(NAME + columns.len() as f32 * SLOT + 6.0, TITLE + (strings + 1) as f32 * ROW);
    let (rect, _) = ui.allocate_exact_size(size, Sense::hover());
    let painter = ui.painter();
    let (left, top) = (rect.left() + NAME, rect.top() + TITLE);
    let right = left + columns.len() as f32 * SLOT;
    let x = |column: usize| left + (column as f32 + 0.5) * SLOT;
    let y = |line: usize| top + (line as f32 + 0.5) * ROW;
    painter.text(Pos2::new(left, rect.top()), Align2::LEFT_TOP, title, FontId::new(14.0, theme::bold()), colors.chord);
    if let Some(cursor) = cursor {
        let area = Rect::from_min_size(Pos2::new(left + cursor as f32 * SLOT, top), Vec2::new(SLOT, rect.bottom() - top));
        painter.rect_filled(area, 5.0, theme::PURPLE.gamma_multiply(0.3));
    }
    for (line, name) in string_names.iter().enumerate() {
        painter.line_segment([Pos2::new(left, y(line)), Pos2::new(right, y(line))], Stroke::new(1.0, colors.muted));
        painter.text(Pos2::new(rect.left() + NAME / 2.0, y(line)), Align2::CENTER_CENTER, name, FontId::proportional(11.0), colors.muted);
    }
    for edge in [left, right] {
        painter.line_segment([Pos2::new(edge, y(0)), Pos2::new(edge, y(strings - 1))], Stroke::new(2.0, colors.muted));
    }
    let background = ui.visuals().panel_fill;
    for (at, column) in columns.iter().enumerate() {
        let Some(column) = column else {
            continue;
        };
        let is_heard = cursor == Some(at);
        for note in &column.notes {
            let center = Pos2::new(x(at), y(strings - 1 - note.string));
            painter.rect_filled(Rect::from_center_size(center, Vec2::new(SLOT * 0.8, ROW - 1.0)), 6.0, if is_heard { theme::ORANGE } else { background });
            painter.text(center, Align2::CENTER_CENTER, note.fret.to_string(), FontId::new(12.0, theme::bold()), if is_heard { Color32::WHITE } else { colors.text });
        }
        let hand = match column.stroke {
            Some(StrumDirection::Down) => "↓".to_string(),
            Some(StrumDirection::Up) => "↑".to_string(),
            None => {
                let mut fingers: Vec<PluckingFinger> = column.notes.iter().filter_map(|note| note.finger).collect();
                fingers.sort();
                fingers.dedup();
                fingers.into_iter().map(PluckingFinger::letter).collect()
            }
        };
        let size = if column.stroke.is_some() { 15.0 } else { 11.0 };
        painter.text(Pos2::new(x(at), y(strings)), Align2::CENTER_CENTER, hand, egui::FontId::proportional(size), if is_heard { theme::ORANGE } else { colors.muted });
    }
}
