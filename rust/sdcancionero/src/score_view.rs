// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A Guitar Pro score on the screen: its title, the track to read, and the staff and the tablature of it, set to the width of the window.

use eframe::egui::{self, Align2, Color32, FontId, Pos2, RichText, ScrollArea, Shape, Stroke, Ui, Vec2};
use guitarpro::draw::{Anchor, Draw, TextStyle, Tone};
use guitarpro::layout::{self, Layout};
use guitarpro::model::Score;

use crate::score_player::ScorePlayer;
use crate::settings::Settings;
use crate::theme::{self, SongColors};
use crate::tools::{shown_note, SongMetronome, SongTiming};

/// What a score asks of the window around it.
#[derive(Debug, PartialEq, Eq)]
pub enum ScoreAction {
    None,
    Close,
    /// The score is one the tablature editor wrote, and was asked to be changed there.
    Edit(String),
    /// The song this many places on in the repertoire the score was opened from.
    Step(i32),
    /// The track on the screen was asked for as a PDF.
    ExportPdf,
}

/// How big a staff space is on the screen, in pixels.
const MIN_SPACE: f32 = 6.0;
const MAX_SPACE: f32 = 20.0;
const DEFAULT_SPACE: f32 = 10.0;
/// The least a staff space is for the names written in the noteheads to be read.
const NOTE_NAMES_MIN_SPACE: f32 = 14.0;
/// How fast a score scrolls by itself at a step of speed, in pixels a second at the usual size.
const SCROLL_PIXELS_PER_STEP: f32 = 3.5;
const DEFAULT_SCROLL_SPEED: u32 = 4;

#[derive(Debug, Clone, Copy, PartialEq)]
struct Key {
    track: usize,
    width: u32,
    notation: bool,
    tab: bool,
    rhythm: bool,
    names: bool,
}

pub struct ScoreView {
    /// The song file of a score the tablature editor wrote, which it can open again.
    pub editable: Option<String>,
    /// Whether the texts of the beats are words written under the staves, as in a score of the editor.
    pub is_text_below: bool,
    /// Where the score is in the repertoire it was opened from, as the index of its song and how many there are.
    pub setlist_position: Option<(usize, usize)>,
    score: Score,
    title: String,
    artist: String,
    track: usize,
    notation: bool,
    tab: bool,
    rhythm: bool,
    /// Whether the name of each note is written inside its head.
    note_names: bool,
    /// Whether the score scrolls by itself, at `scroll_speed` steps, and where it is; the scroll is the player's the moment they move it.
    is_scrolling: bool,
    scroll_speed: u32,
    scroll_offset: f32,
    /// The click beside the score, at its tempo and in its time signature.
    metronome: SongMetronome,
    /// The score played with sound, and the line the page was last brought to while it played.
    player: ScorePlayer,
    followed_system: Option<usize>,
    /// How many pixels a space between two lines of a staff takes.
    space: f32,
    laid_out: Option<(Key, Layout)>,
}

impl ScoreView {
    pub fn new(score: Score, title: String, artist: String) -> ScoreView {
        // The first track that has strings to play: a drum track is not read from a staff.
        let track = score.tracks.iter().position(|track| !track.is_percussion).unwrap_or(0);
        let timing = SongTiming { tempo: u32::try_from(score.tempo).ok().filter(|&tempo| tempo > 0), time: score.headers.first().map(|header| (header.numerator as u32, header.denominator as u32)) };
        let metronome = SongMetronome::for_song(&timing);
        let player = ScorePlayer::new(&score, track);
        ScoreView { editable: None, is_text_below: false, setlist_position: None, score, title, artist, track, notation: true, tab: true, rhythm: true, note_names: false, is_scrolling: false, scroll_speed: DEFAULT_SCROLL_SPEED, scroll_offset: 0.0, metronome, player, followed_system: None, space: DEFAULT_SPACE, laid_out: None }
    }

    /// What is on the screen, for it to be printed: the score, the track of it being read, its title and its artist.
    pub fn shown(&self) -> (&Score, usize, &str, &str) {
        (&self.score, self.track, &self.title, &self.artist)
    }

    /// The toolbar and the score. Answers what the window should do next.
    pub fn show(&mut self, ui: &mut Ui, colors: &SongColors, settings: &Settings) -> ScoreAction {
        let mut action = ScoreAction::None;
        let track_before = self.track;
        ui.horizontal_wrapped(|ui| {
            let back = if self.setlist_position.is_some() { "← Repertorio" } else { "← Canciones" };
            if ui.button(back).clicked() {
                action = ScoreAction::Close;
            }
            if let Some((index, count)) = self.setlist_position {
                if ui.add_enabled(index > 0, egui::Button::new("‹ Anterior")).clicked() {
                    action = ScoreAction::Step(-1);
                }
                ui.label(format!("{}/{}", index + 1, count));
                if ui.add_enabled(index + 1 < count, egui::Button::new("Siguiente ›")).clicked() {
                    action = ScoreAction::Step(1);
                }
            }
            if ui.button("PDF").on_hover_text("Exportar a PDF la pista que se ve").clicked() {
                action = ScoreAction::ExportPdf;
            }
            if let Some(file_name) = &self.editable {
                if ui.button("Editar tablatura").clicked() {
                    action = ScoreAction::Edit(file_name.clone());
                }
            }
            ui.separator();
            let names: Vec<String> = self.score.tracks.iter().enumerate().map(|(index, track)| format!("{}. {}", index + 1, if track.name.trim().is_empty() { "Pista" } else { track.name.trim() })).collect();
            let selected = names.get(self.track).cloned().unwrap_or_default();
            egui::ComboBox::from_id_salt("score_track").selected_text(selected).show_ui(ui, |ui| {
                for (index, name) in names.iter().enumerate() {
                    ui.selectable_value(&mut self.track, index, name);
                }
            });
            ui.separator();
            ui.checkbox(&mut self.notation, "Partitura");
            ui.checkbox(&mut self.tab, "Tablatura");
            ui.add_enabled(self.tab, egui::Checkbox::new(&mut self.rhythm, "Ritmo"));
            let was_named = self.note_names;
            ui.add_enabled(self.notation, egui::Checkbox::new(&mut self.note_names, "Nombres de las notas"));
            // A name needs a head it fits in: the score grows to the least size the letters read at.
            if self.note_names && !was_named && self.space < NOTE_NAMES_MIN_SPACE {
                self.space = NOTE_NAMES_MIN_SPACE;
            }
            ui.separator();
            ui.label("Tamaño");
            ui.add(egui::Slider::new(&mut self.space, MIN_SPACE..=MAX_SPACE).show_value(false));
        });
        if self.track != track_before {
            self.player.set_track(&self.score, self.track);
            self.followed_system = None;
        }
        // One of them is always shown.
        if !self.notation && !self.tab {
            self.notation = true;
        }
        ui.separator();
        ui.label(RichText::new(self.title.clone()).size(22.0).strong());
        let details: Vec<String> = [self.artist.trim(), self.score.album.trim()].iter().filter(|text| !text.is_empty()).map(|text| text.to_string()).collect();
        if !details.is_empty() || self.score.tempo > 0 {
            let tempo = if self.score.tempo > 0 { format!("♩ = {}", self.score.tempo) } else { String::new() };
            let line = [details.join(" · "), tempo].into_iter().filter(|part| !part.is_empty()).collect::<Vec<_>>().join("   ");
            ui.label(RichText::new(line).color(colors.muted));
        }
        ui.horizontal_wrapped(|ui| {
            self.player.show(ui, colors);
            ui.separator();
            if ui.add_enabled(!self.player.is_playing(), egui::Button::new(if self.is_scrolling { "⏸ Detener" } else { "▶ Desplazar" })).on_hover_text("Desplaza la partitura sola, a la velocidad de al lado").clicked() {
                self.is_scrolling = !self.is_scrolling;
            }
            ui.add(egui::DragValue::new(&mut self.scroll_speed).range(1..=20).prefix("Velocidad "));
            ui.separator();
            self.metronome.show(ui, colors);
        });
        ui.add_space(6.0);
        let space = self.space;
        let width_units = ((ui.available_width() - 24.0) / space).max(30.0);
        let key = Key { track: self.track, width: width_units.round() as u32, notation: self.notation, tab: self.tab, rhythm: self.rhythm, names: self.note_names && self.notation };
        if self.laid_out.as_ref().map(|(known, _)| *known) != Some(key) {
            let note_names = key.names.then(|| ["C", "D", "E", "F", "G", "A", "B"].iter().map(|letter| shown_note(letter, settings.notation, settings.accidental_signs)).collect());
            let options = layout::Options { width: key.width as f32, notation: key.notation, tab: key.tab, rhythm: key.rhythm, note_names, text_below: self.is_text_below };
            self.laid_out = Some((key, layout::layout(&self.score, self.track, &options)));
        }
        let Some((_, page)) = &self.laid_out else {
            return action;
        };
        let panel = ui.visuals().panel_fill;
        // Two things moving the page at once would fight over it.
        self.player.update();
        let cursor = self.player.cursor();
        let is_playing = self.player.is_playing();
        if is_playing {
            self.is_scrolling = false;
            ui.ctx().request_repaint();
        }
        let followed = self.followed_system;
        // A score that scrolls by itself is moved a frame at a time; the player's wheel or drag takes it back.
        let mut area = ScrollArea::vertical().auto_shrink([false, false]);
        if self.is_scrolling {
            let seconds = ui.input(|input| input.stable_dt).min(0.1);
            if ui.input(|input| input.smooth_scroll_delta.y != 0.0) {
                self.is_scrolling = false;
            } else {
                self.scroll_offset += self.scroll_speed as f32 * SCROLL_PIXELS_PER_STEP * seconds * space / DEFAULT_SPACE;
                area = area.vertical_scroll_offset(self.scroll_offset);
                ui.ctx().request_repaint();
            }
        }
        let output = area.show(ui, |ui| -> Option<usize> {
            let size = Vec2::new(page.width * space + 12.0, page.height * space + 24.0);
            let (rect, _) = ui.allocate_exact_size(size, egui::Sense::hover());
            let origin = Pos2::new(rect.left() + 6.0, rect.top() + 6.0);
            let clip = ui.clip_rect();
            let painter = ui.painter_at(rect);
            for system in &page.systems {
                let (top, bottom) = (origin.y + system.top * space, origin.y + (system.top + system.height) * space);
                if bottom < clip.top() - 20.0 || top > clip.bottom() + 20.0 {
                    continue;
                }
                for draw in &system.draws {
                    paint(&painter, draw, origin, space, colors, panel);
                }
            }
            // The cursor runs along the staves of the line it is in, and the page is brought to that line each time it moves on.
            let cursor = cursor?;
            let (index, system) = page.systems.iter().enumerate().find(|(_, system)| system.spans.iter().any(|span| span.index == cursor.measure))?;
            let span = system.spans.iter().find(|span| span.index == cursor.measure)?;
            let x = origin.x + span.x_at(cursor.tick) * space;
            let line = [Pos2::new(x, origin.y + system.cursor_top * space), Pos2::new(x, origin.y + system.cursor_bottom * space)];
            painter.line_segment(line, Stroke::new((0.3 * space).max(2.0), colors.chord.gamma_multiply(0.85)));
            if is_playing && followed != Some(index) {
                let top = origin.y + system.top * space;
                ui.scroll_to_rect(egui::Rect::from_min_max(Pos2::new(rect.left(), top), Pos2::new(rect.right(), top + system.height * space)), Some(egui::Align::TOP));
            }
            Some(index)
        });
        self.followed_system = if is_playing { output.inner } else { None };
        // Where the score is, for the next frame to go on from it, and the end of it ends the run.
        if self.is_scrolling {
            let reached = output.state.clamped_offset().y;
            if reached + 1.0 < self.scroll_offset {
                self.is_scrolling = false;
            }
        }
        if !self.is_scrolling {
            self.scroll_offset = output.state.clamped_offset().y;
        }
        action
    }
}

fn color_of(tone: Tone, colors: &SongColors, panel: Color32) -> Color32 {
    match tone {
        Tone::Ink => colors.text,
        Tone::Muted => colors.muted,
        Tone::Accent => colors.chord,
        Tone::Paper => panel,
    }
}

fn at(origin: Pos2, space: f32, x: f32, y: f32) -> Pos2 {
    Pos2::new(origin.x + x * space, origin.y + y * space)
}

pub(crate) fn paint(painter: &egui::Painter, draw: &Draw, origin: Pos2, space: f32, colors: &SongColors, panel: Color32) {
    match draw {
        Draw::Line { x1, y1, x2, y2, width, tone } => {
            painter.line_segment([at(origin, space, *x1, *y1), at(origin, space, *x2, *y2)], Stroke::new((width * space).max(1.0), color_of(*tone, colors, panel)));
        }
        Draw::Polyline { points, width, tone } => {
            let points: Vec<Pos2> = points.iter().map(|(x, y)| at(origin, space, *x, *y)).collect();
            painter.add(Shape::line(points, Stroke::new((width * space).max(1.0), color_of(*tone, colors, panel))));
        }
        Draw::Polygon { points, tone } => {
            let points: Vec<Pos2> = points.iter().map(|(x, y)| at(origin, space, *x, *y)).collect();
            painter.add(Shape::convex_polygon(points, color_of(*tone, colors, panel), Stroke::NONE));
        }
        Draw::Ellipse { x, y, rx, ry, angle, filled, width, tone } => {
            let (sin, cos) = angle.sin_cos();
            let points: Vec<Pos2> = (0..28)
                .map(|step| {
                    let t = step as f32 / 28.0 * std::f32::consts::TAU;
                    let (px, py) = (rx * t.cos(), ry * t.sin());
                    at(origin, space, x + px * cos - py * sin, y + px * sin + py * cos)
                })
                .collect();
            let color = color_of(*tone, colors, panel);
            if *filled {
                painter.add(Shape::convex_polygon(points, color, Stroke::NONE));
            } else {
                painter.add(Shape::closed_line(points, Stroke::new((width * space).max(1.0), color)));
            }
        }
        Draw::Text { x, y, text, size, anchor, style, masks, tone } => {
            let font = FontId::new((size * space).max(7.0), if *style == TextStyle::Bold { theme::bold() } else { egui::FontFamily::Proportional });
            let align = match anchor {
                Anchor::Left => Align2::LEFT_CENTER,
                Anchor::Center => Align2::CENTER_CENTER,
                Anchor::Right => Align2::RIGHT_CENTER,
            };
            let position = at(origin, space, *x, *y);
            let color = color_of(*tone, colors, panel);
            if *masks {
                let galley = painter.layout_no_wrap(text.clone(), font.clone(), color);
                let rect = align.anchor_size(position, galley.size());
                painter.rect_filled(rect.expand(1.5), 2.0, panel);
            }
            painter.text(position, align, text, font, color);
        }
    }
}

/// The score the file holds, or what is wrong with it said for the player.
pub fn open(bytes: &[u8]) -> Result<Score, String> {
    guitarpro::read(bytes).map_err(|error| error.to_string())
}

