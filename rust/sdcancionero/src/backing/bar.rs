// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The bar under a song that has audio: from the start, play and pause, where it stands, how fast it plays, and the stretch
//! repeated.

use std::time::Duration;

use eframe::egui;

use super::matching::{AudioFile, Match};
use super::player::Command;
use super::{format_time, Backing};
use crate::icons;

const SPEEDS: [u32; 9] = [125, 110, 100, 90, 80, 75, 70, 60, 50];
/// The room the controls after the slider take, which it leaves them.
const ROOM_AFTER_SLIDER: f32 = 210.0;
const REDRAW: Duration = Duration::from_millis(150);

impl Backing {
    /// Draws the bar, where the song on the screen has audio or names a file that is not there.
    pub fn show_bar(&mut self, ui: &mut egui::Ui) {
        let Some(found) = self.current.clone() else {
            return;
        };
        egui::Panel::bottom("backing_track").show(ui, |ui| {
            ui.add_space(4.0);
            ui.horizontal(|ui| match found {
                Match::Missing(name) => {
                    ui.label(format!("«{name}» no está en la carpeta de audios."));
                }
                Match::Found(file) => self.controls(ui, &file),
            });
            ui.add_space(4.0);
        });
    }

    fn controls(&mut self, ui: &mut egui::Ui, file: &AudioFile) {
        if !self.is_vlc_installed {
            ui.label(format!("Instalá VLC para escuchar «{}».", file.name));
            return;
        }
        let status = self.player.status();
        if ui.button(icons::label(icons::RESTART, "Inicio")).on_hover_text("Reproducir desde el principio").clicked() {
            self.player.send(Command::Restart(file.path.clone()));
        }
        let play = if status.is_playing { icons::label(icons::PAUSE, "Pausa") } else { icons::label(icons::PLAY, "Audio") };
        if ui.button(play).on_hover_text(&file.name).clicked() {
            self.player.send(Command::PlayPause(file.path.clone()));
        }
        if status.has_failed {
            ui.label("No se pudo reproducir el audio.");
            return;
        }
        ui.label(format_time(status.position_ms));
        self.slider(ui, status.position_ms, status.duration_ms);
        ui.label(format_time(status.duration_ms));
        egui::ComboBox::from_id_salt("backing_speed").width(64.0).selected_text(format!("{}%", self.speed_percent)).show_ui(ui, |ui| {
            for speed in SPEEDS {
                if ui.selectable_value(&mut self.speed_percent, speed, format!("{speed}%")).changed() {
                    self.player.send(Command::Speed(speed as f32 / 100.0));
                }
            }
        });
        let (label, help) = self.repeat.button();
        let button = egui::Button::new(label).selected(self.repeat.stretch().is_some());
        if ui.add_enabled(status.duration_ms > 0, button).on_hover_text(help).clicked() {
            self.repeat = self.repeat.marked(status.position_ms, status.duration_ms);
            self.player.send(Command::Repeat(self.repeat.stretch()));
        }
        if status.is_playing {
            ui.ctx().request_repaint_after(REDRAW);
        } else {
            // A command is answered from another thread, so the bar looks again shortly after.
            ui.ctx().request_repaint_after(REDRAW * 4);
        }
    }

    /// The place is taken from the handle while it is dragged, and asked of the player once it is let go of.
    fn slider(&mut self, ui: &mut egui::Ui, position_ms: u64, duration_ms: u64) {
        let mut fraction = self.dragged.unwrap_or_else(|| if duration_ms > 0 { position_ms as f32 / duration_ms as f32 } else { 0.0 });
        ui.spacing_mut().slider_width = (ui.available_width() - ROOM_AFTER_SLIDER).max(80.0);
        let response = ui.add_enabled(duration_ms > 0, egui::Slider::new(&mut fraction, 0.0..=1.0).show_value(false));
        if response.dragged() {
            self.dragged = Some(fraction);
        } else if response.drag_stopped() || response.changed() {
            self.dragged = None;
            self.player.send(Command::Seek((fraction * duration_ms as f32) as u64));
        }
    }
}
