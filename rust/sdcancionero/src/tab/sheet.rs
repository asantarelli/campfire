// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The tablature being written, and the neck it is written on.

use eframe::egui::{self, Align2, FontId, Pos2, Rect, ScrollArea, Sense, Stroke, StrokeKind, Ui, Vec2};
use guitarpro::editing::{EditCursor, MAX_FRET};
use guitarpro::layout::{self, Options, System};

use super::TabEditor;
use crate::score_view;
use crate::settings::Settings;
use crate::theme::SongColors;
use crate::tools::{shown_note, ROOTS};

/// How many pixels a space between two lines of the tablature takes.
const SPACE: f32 = 11.0;
/// The width of a fret: as many as the neck's width allows between these, so that a window with room for the whole neck shows it.
const NARROWEST_FRET: f32 = 30.0;
const WIDEST_FRET: f32 = 36.0;
const STRING_GAP: f32 = 22.0;
const NUMBERS_HEIGHT: f32 = 18.0;
const MARKED_FRETS: [i32; 10] = [3, 5, 7, 9, 12, 15, 17, 19, 21, 24];

/// What a press on a line of the tablature means: the measure it is in or nearest to, the beat of it whose notes are nearest, and the
/// string nearest. `x` and `y` are in staff spaces from the top left of the page. `None` for a line with nothing to point at.
fn target_of(system: &System, x: f32, y: f32) -> Option<EditCursor> {
    let distance = |left: f32, right: f32| if x < left { left - x } else if x > right { x - right } else { 0.0 };
    let span = system.spans.iter().min_by(|a, b| distance(a.left, a.right).total_cmp(&distance(b.left, b.right)))?;
    let beat = (0..span.beats.len()).min_by(|&a, &b| (span.beats[a].x - x).abs().total_cmp(&(span.beats[b].x - x).abs()))?;
    let string = (0..system.string_ys.len()).min_by(|&a, &b| (system.string_ys[a] - y).abs().total_cmp(&(system.string_ys[b] - y).abs()))?;
    Some(EditCursor { measure: span.index, beat, string: string as u8 + 1 })
}

fn fret_width_for(available: f32) -> f32 {
    (available / (MAX_FRET + 1) as f32).clamp(NARROWEST_FRET, WIDEST_FRET)
}

/// The string, from 1, and the fret at `x`, `y` on a neck of `strings` with frets `fret_width` wide, the open string first.
fn neck_target(x: f32, y: f32, fret_width: f32, strings: usize) -> Option<(u8, i32)> {
    if x < 0.0 || y < 0.0 {
        return None;
    }
    let fret = (x / fret_width) as i32;
    let string = (y / STRING_GAP) as usize + 1;
    (fret <= MAX_FRET && string <= strings).then_some((string as u8, fret))
}

impl TabEditor {
    pub(super) fn sheet(&mut self, ui: &mut Ui, colors: &SongColors, max_height: f32) {
        if let Some(player) = &mut self.player {
            player.update();
        }
        let Some(shown) = self.controller.document() else { return };
        let (score, track, cursor) = (shown.editing.score(), shown.editing.track(), shown.editing.cursor());
        let beat_start = shown.editing.beat().start - score.headers[cursor.measure].start;
        let width = ((ui.available_width() - 24.0) / SPACE).max(30.0).round() as u32;
        if !self.laid_out.as_ref().is_some_and(|(known_width, known_track, known, _)| *known_width == width && *known_track == track && known == score) {
            let options = Options { width: width as f32, notation: false, tab: true, rhythm: true, note_names: None, text_below: true };
            self.laid_out = Some((width, track, score.clone(), layout::layout(score, track, &options)));
        }
        let Some((.., page)) = &self.laid_out else { return };
        let is_playing = self.player.as_ref().is_some_and(|player| player.is_playing());
        let sound = self.player.as_ref().and_then(|player| player.cursor()).map(|mut sound| {
            if self.controller.is_measure_looped {
                sound.measure = cursor.measure;
            }
            sound
        });
        let is_moved = self.followed_cursor != Some((cursor.measure, cursor.beat));
        let followed = self.followed_system;
        let panel = ui.visuals().panel_fill;
        let mut pressed = None;
        let mut heard_in = None;
        ScrollArea::vertical().id_salt("tab_sheet").max_height(max_height).auto_shrink([false, false]).show(ui, |ui| {
            let size = Vec2::new(page.width * SPACE + 12.0, page.height * SPACE + 24.0);
            let (rect, response) = ui.allocate_exact_size(size, Sense::click());
            let origin = Pos2::new(rect.left() + 6.0, rect.top() + 6.0);
            let painter = ui.painter_at(rect);
            let line_of = |system: &System| Rect::from_min_max(Pos2::new(rect.left(), origin.y + system.top * SPACE), Pos2::new(rect.right(), origin.y + (system.top + system.height) * SPACE));
            for (index, system) in page.systems.iter().enumerate() {
                let line = line_of(system);
                // The beat of the cursor is marked under the notes, and its string around the place of the fret.
                let here = system.spans.iter().find(|span| span.index == cursor.measure).and_then(|span| span.beats.iter().find(|mark| mark.tick == beat_start));
                if let (Some(mark), Some(&top), Some(&bottom)) = (here, system.string_ys.first(), system.string_ys.last()) {
                    let x = origin.x + mark.x * SPACE;
                    let column = Rect::from_min_max(Pos2::new(x - SPACE, origin.y + (top - 0.8) * SPACE), Pos2::new(x + SPACE, origin.y + (bottom + 0.8) * SPACE));
                    painter.rect_filled(column, 4.0, colors.chord.gamma_multiply(0.18));
                    if let Some(&y) = system.string_ys.get(cursor.string as usize - 1) {
                        let place = Rect::from_center_size(Pos2::new(x, origin.y + y * SPACE), Vec2::new(2.0 * SPACE, 1.2 * SPACE));
                        painter.rect_stroke(place, 3.0, Stroke::new(2.0, colors.chord), StrokeKind::Outside);
                    }
                    if is_moved && !is_playing {
                        ui.scroll_to_rect(line, None);
                    }
                }
                if line.intersects(ui.clip_rect()) {
                    for draw in &system.draws {
                        score_view::paint(&painter, draw, origin, SPACE, colors, panel);
                    }
                }
                if let Some(sound) = sound {
                    if let Some(span) = system.spans.iter().find(|span| span.index == sound.measure) {
                        let x = origin.x + span.x_at(sound.tick) * SPACE;
                        painter.line_segment([Pos2::new(x, origin.y + system.cursor_top * SPACE), Pos2::new(x, origin.y + system.cursor_bottom * SPACE)], Stroke::new(3.0, colors.chord.gamma_multiply(0.85)));
                        heard_in = Some(index);
                        if is_playing && followed != Some(index) {
                            ui.scroll_to_rect(line, Some(egui::Align::TOP));
                        }
                    }
                }
                if let Some(position) = response.interact_pointer_pos().filter(|position| response.clicked() && line.contains(*position)) {
                    pressed = target_of(system, (position.x - origin.x) / SPACE, (position.y - origin.y) / SPACE);
                }
            }
        });
        self.followed_cursor = Some((cursor.measure, cursor.beat));
        self.followed_system = if is_playing { heard_in } else { None };
        if is_playing {
            ui.ctx().request_repaint();
        }
        if let Some(target) = pressed {
            self.controller.edit(|editing| editing.at(target));
        }
    }

    /// The neck of the written track: a press writes the note on that string and fret, or takes away the one already there.
    pub(super) fn neck(&mut self, ui: &mut Ui, settings: &Settings, colors: &SongColors) {
        let Some(shown) = self.controller.document() else { return };
        let strings = shown.editing.written().strings.clone();
        let cursor = shown.editing.cursor();
        let notes: Vec<(u8, i32)> = shown.editing.beat().notes.iter().map(|note| (note.string, note.fret)).collect();
        let mut pressed = None;
        let fret_width = fret_width_for(ui.available_width());
        ScrollArea::horizontal().id_salt("tab_neck_scroll").show(ui, |ui| {
            let size = Vec2::new((MAX_FRET + 1) as f32 * fret_width, strings.len() as f32 * STRING_GAP + NUMBERS_HEIGHT);
            let (rect, response) = ui.allocate_exact_size(size, Sense::click());
            let painter = ui.painter_at(rect);
            let string_y = |string: u8| rect.top() + (string as f32 - 0.5) * STRING_GAP;
            let fret_x = |fret: i32| rect.left() + (fret as f32 + 0.5) * fret_width;
            let (top, bottom) = (string_y(1), string_y(strings.len() as u8));
            let written = Rect::from_x_y_ranges(rect.x_range(), string_y(cursor.string) - STRING_GAP / 2.0..=string_y(cursor.string) + STRING_GAP / 2.0);
            painter.rect_filled(written, 0.0, colors.chord.gamma_multiply(0.12));
            for fret in MARKED_FRETS {
                painter.circle_filled(Pos2::new(fret_x(fret), (top + bottom) / 2.0), 4.0, colors.muted.gamma_multiply(0.5));
                if fret % 12 == 0 {
                    painter.circle_filled(Pos2::new(fret_x(fret), (top + bottom) / 2.0 - STRING_GAP), 4.0, colors.muted.gamma_multiply(0.5));
                }
            }
            for fret in 0..=MAX_FRET {
                let x = rect.left() + (fret as f32 + 1.0) * fret_width;
                let stroke = if fret == 0 { Stroke::new(4.0, colors.text) } else { Stroke::new(1.0, colors.muted) };
                painter.line_segment([Pos2::new(x, top), Pos2::new(x, bottom)], stroke);
                painter.text(Pos2::new(fret_x(fret), rect.bottom()), Align2::CENTER_BOTTOM, fret.to_string(), FontId::proportional(12.0), colors.muted);
            }
            for (index, &open) in strings.iter().enumerate() {
                let y = string_y(index as u8 + 1);
                painter.line_segment([Pos2::new(rect.left() + fret_width, y), Pos2::new(rect.right(), y)], Stroke::new(1.0, colors.muted));
                let name = shown_note(ROOTS[open.rem_euclid(12) as usize], settings.notation, settings.accidental_signs);
                painter.text(Pos2::new(rect.left() + 3.0, y), Align2::LEFT_CENTER, name, FontId::proportional(12.0), colors.muted);
            }
            for &(string, fret) in &notes {
                let center = Pos2::new(fret_x(fret), string_y(string));
                painter.circle_filled(center, 9.5, colors.chord);
                painter.text(center, Align2::CENTER_CENTER, fret.to_string(), FontId::proportional(12.0), ui.visuals().panel_fill);
            }
            if let Some(position) = response.interact_pointer_pos().filter(|_| response.clicked()) {
                pressed = neck_target(position.x - rect.left(), position.y - rect.top(), fret_width, strings.len());
            }
        });
        if let Some((string, fret)) = pressed {
            self.controller.toggle_note(string, fret);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use guitarpro::editing::new_score;

    #[test]
    fn a_press_on_the_page_finds_the_beat_and_the_string_nearest_it() {
        let score = new_score("Guitarra", &[64, 59, 55, 50, 45, 40]);
        let page = layout::layout(&score, 0, &Options { width: 60.0, notation: false, tab: true, rhythm: true, note_names: None, text_below: true });
        let system = &page.systems[0];
        let mark = system.spans[0].beats[0];
        let target = target_of(system, mark.x + 0.4, system.string_ys[3] + 0.3).unwrap();
        assert_eq!(target, EditCursor { measure: 0, beat: 0, string: 4 });
    }

    #[test]
    fn a_press_on_the_neck_finds_the_string_and_the_fret() {
        assert_eq!(neck_target(1.0, 1.0, 30.0, 6), Some((1, 0)));
        assert_eq!(neck_target(30.0 * 3.5, STRING_GAP * 5.5, 30.0, 6), Some((6, 3)));
        assert_eq!(neck_target(30.0 * 3.5, STRING_GAP * 6.5, 30.0, 6), None);
        assert_eq!(neck_target(30.0 * 25.5, 1.0, 30.0, 6), None);
    }

    #[test]
    fn the_frets_narrow_to_fit_the_whole_neck_down_to_a_width_that_can_still_be_pressed() {
        assert_eq!(fret_width_for(800.0), 32.0);
        assert_eq!(fret_width_for(2000.0), WIDEST_FRET);
        assert_eq!(fret_width_for(300.0), NARROWEST_FRET);
    }
}
