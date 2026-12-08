// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The windows of the editor: the title and the artist, the chord and the words of a beat, the name of a track, and the question
//! before changes are dropped.

use eframe::egui::{self, Align2, Context, Key, Ui};
use library::Library;

use super::{Dialog, TabEditor};

/// A line of a verse, and short enough for the file to hold it in any alphabet.
const MAX_WORDS: usize = 80;

fn window(title: &str) -> egui::Window<'_> {
    egui::Window::new(title).collapsible(false).resizable(false).anchor(Align2::CENTER_CENTER, [0.0, 0.0])
}

/// A field that takes the keyboard as its window opens.
fn field(ui: &mut Ui, text: &mut String, hint: &str) {
    let response = ui.add(egui::TextEdit::singleline(text).hint_text(hint).desired_width(280.0));
    if ui.memory(|memory| memory.focused().is_none()) {
        response.request_focus();
    }
}

/// The two buttons that end a window, Escape and Enter pressing them. Answers whether it was confirmed, `None` while it stays open.
fn ending(ui: &mut Ui, confirm: &str) -> Option<bool> {
    let mut answer = None;
    ui.horizontal(|ui| {
        if ui.button(confirm).clicked() || ui.input(|input| input.key_pressed(Key::Enter)) {
            answer = Some(true);
        }
        if ui.button("Cancelar").clicked() || ui.input(|input| input.key_pressed(Key::Escape)) {
            answer = Some(false);
        }
    });
    answer
}

impl TabEditor {
    pub(super) fn dialogs(&mut self, context: &Context, library: &Library) {
        if self.controller.pending.is_some() {
            let mut answer = None;
            window("Descartar cambios").show(context, |ui| {
                ui.label("Esta tablatura tiene cambios sin guardar, que se pierden si seguís.");
                answer = ending(ui, "Descartar");
            });
            if let Some(is_confirmed) = answer {
                if let Some(replacement) = self.controller.pending.take().filter(|_| is_confirmed) {
                    let result = self.controller.replace(replacement, library);
                    self.report(result);
                }
            }
            return;
        }
        let Some(mut dialog) = self.dialog.take() else { return };
        let mut answer = None;
        match &mut dialog {
            Dialog::Details { title, artist, saves } => {
                window("Título y artista").show(context, |ui| {
                    field(ui, title, "Título");
                    ui.add(egui::TextEdit::singleline(artist).hint_text("Artista").desired_width(280.0));
                    answer = ending(ui, if *saves { "Guardar" } else { "Listo" });
                });
            }
            Dialog::Chord(name) => {
                window("Nombre del acorde").show(context, |ui| {
                    field(ui, name, "Am7");
                    ui.label("Dejalo vacío para no poner acorde");
                    answer = ending(ui, "Listo");
                });
            }
            Dialog::Words(words) => {
                window("Letra").show(context, |ui| {
                    field(ui, words, "Letra desde esta nota");
                    if let Some((end, _)) = words.char_indices().nth(MAX_WORDS) {
                        words.truncate(end);
                    }
                    ui.label("Se escribe debajo de la tablatura. Dejala vacía para quitarla.");
                    answer = ending(ui, "Listo");
                });
            }
            Dialog::TrackName(name) => {
                window("Nombre de la pista").show(context, |ui| {
                    field(ui, name, "");
                    answer = ending(ui, "Listo");
                });
            }
        }
        match answer {
            None => self.dialog = Some(dialog),
            Some(false) => {}
            Some(true) => match dialog {
                Dialog::Details { title, artist, saves } => {
                    self.controller.details(title.trim(), artist.trim());
                    // A save that still has no title asks again.
                    if saves {
                        self.save(library);
                    }
                }
                Dialog::Chord(name) => self.controller.edit(|editing| editing.chord(&name)),
                Dialog::Words(words) => self.controller.edit(|editing| editing.text(&words)),
                Dialog::TrackName(name) => self.controller.edit(|editing| editing.rename_track(&name)),
            },
        }
    }
}
