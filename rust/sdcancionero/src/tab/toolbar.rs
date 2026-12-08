// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The controls of the editor: the score and its file, the figure and the measure, the tracks, and what plays.

use eframe::egui::{self, RichText, Ui};
use guitarpro::editing::{NoteTechnique, ScoreEditing, CAPOS, DENOMINATORS, MAX_TRACKS, TEMPOS};
use guitarpro::model::TrackSound;
use guitarpro::playback::DrumRhythm;
use library::Library;

use super::controller::{Replacement, Template, BASS_STRINGS, FIGURE_VALUES};
use super::{Dialog, TabEditor};
use crate::settings::Settings;
use crate::theme::SongColors;
use crate::tools::{shown_note, ROOTS};

/// The numbers of times a repeat is offered to be played.
const REPEAT_CHOICES: [i32; 3] = [2, 3, 4];
const GUITAR_STRINGS: [i32; 6] = [64, 59, 55, 50, 45, 40];
const TIME_SIGNATURES: [(u8, u8); 8] = [(2, 4), (3, 4), (4, 4), (5, 4), (6, 8), (7, 8), (9, 8), (12, 8)];

/// A technique as the menu names it, and the key that switches it.
fn technique_label(technique: NoteTechnique) -> (&'static str, &'static str) {
    match technique {
        NoteTechnique::Tie => ("Ligadura de prolongación", "L"),
        NoteTechnique::Hammer => ("Ligado (hammer-on / pull-off)", "H"),
        NoteTechnique::Slide => ("Slide", "S"),
        NoteTechnique::Vibrato => ("Vibrato", "V"),
        NoteTechnique::PalmMute => ("Palm mute", "P"),
        NoteTechnique::LetRing => ("Dejar sonar", "I"),
        NoteTechnique::Dead => ("Nota muerta", "X"),
        NoteTechnique::Ghost => ("Nota fantasma", "O"),
        NoteTechnique::Accent => ("Acento", "A"),
    }
}

fn sound_name(sound: TrackSound) -> &'static str {
    match sound {
        TrackSound::Nylon => "Guitarra de nylon",
        TrackSound::Steel => "Guitarra de acero",
        TrackSound::Clean => "Eléctrica limpia",
        TrackSound::TwelveString => "Doce cuerdas",
        TrackSound::Tremolo => "Con trémolo",
        TrackSound::Overdrive => "Distorsión",
        TrackSound::Piano => "Piano",
        TrackSound::Bass => "Bajo",
    }
}

fn rhythm_name(rhythm: Option<DrumRhythm>) -> &'static str {
    match rhythm {
        None => "Sin batería",
        Some(DrumRhythm::Rock) => "Rock",
        Some(DrumRhythm::Ballad) => "Balada",
        Some(DrumRhythm::Pop) => "Pop",
        Some(DrumRhythm::Shuffle) => "Shuffle",
        Some(DrumRhythm::Funk) => "Funk",
        Some(DrumRhythm::Reggae) => "Reggae",
        Some(DrumRhythm::Bossa) => "Bossa nova",
        Some(DrumRhythm::Cumbia) => "Cumbia",
        Some(DrumRhythm::Waltz) => "Vals",
        Some(DrumRhythm::SixEight) => "Seis por ocho",
    }
}

fn figure_name(value: u8) -> &'static str {
    match value {
        1 => "Redonda",
        2 => "Blanca",
        4 => "Negra",
        8 => "Corchea",
        16 => "Semicorchea",
        32 => "Fusa",
        _ => "Semifusa",
    }
}

impl TabEditor {
    /// The title of the score, and what is done to it as a whole.
    pub(super) fn header(&mut self, ui: &mut Ui, colors: &SongColors, library: &Library, openable: &[(String, String)]) {
        let Some(shown) = self.controller.document() else { return };
        let title = Some(shown.title.trim()).filter(|title| !title.is_empty()).unwrap_or("Sin título").to_string();
        let (is_dirty, can_undo, can_redo) = (shown.is_dirty(), shown.editing.can_undo(), shown.editing.can_redo());
        ui.horizontal_wrapped(|ui| {
            ui.label(RichText::new(title).size(20.0).strong());
            if is_dirty {
                ui.label(RichText::new("Sin guardar").color(colors.muted));
            }
            ui.separator();
            if ui.button("Nueva").on_hover_text("Tablatura nueva").clicked() {
                let result = self.controller.request(Replacement::New, library);
                self.report(result);
            }
            ui.menu_button("Abrir", |ui| {
                if openable.is_empty() {
                    ui.label("Todavía no hay ninguna guardada");
                }
                egui::ScrollArea::vertical().max_height(320.0).show(ui, |ui| {
                    for (file_name, title) in openable {
                        if ui.button(title).clicked() {
                            let result = self.controller.request(Replacement::Open(file_name.clone()), library);
                            self.report(result);
                            ui.close();
                        }
                    }
                });
            });
            if ui.button("Título y artista").clicked() {
                self.ask_details(false);
            }
            if ui.add_enabled(can_undo, egui::Button::new("Deshacer")).on_hover_text("Ctrl+Z").clicked() {
                self.controller.edit(ScoreEditing::undo);
            }
            if ui.add_enabled(can_redo, egui::Button::new("Rehacer")).on_hover_text("Ctrl+Y").clicked() {
                self.controller.edit(ScoreEditing::redo);
            }
            if ui.button(RichText::new("Guardar").strong()).on_hover_text("Ctrl+S").clicked() {
                self.save(library);
            }
            if ui.button("Exportar a MIDI").clicked() {
                self.export_midi();
            }
        });
    }

    /// The cursor, the figure of its beat and what is done to it and to its measure.
    pub(super) fn tools(&mut self, ui: &mut Ui) {
        let Some(shown) = self.controller.document() else { return };
        let beat = shown.editing.beat();
        let duration = beat.duration;
        let chord = beat.chord.clone();
        let words = beat.text.clone();
        let techniques = NoteTechnique::ALL.map(|technique| (technique, shown.editing.has(technique), shown.editing.can_apply(technique)));
        let (measure, count) = (shown.editing.cursor().measure, shown.editing.score().headers.len());
        let header = &shown.editing.score().headers[measure];
        let (opens_repeat, closes_repeat) = (header.is_repeat_open, header.repeat_close as i32);
        ui.horizontal_wrapped(|ui| {
            if ui.button("◀").on_hover_text("Nota anterior").clicked() {
                self.controller.edit(ScoreEditing::left);
            }
            if ui.button("▶").on_hover_text("Nota siguiente").clicked() {
                self.controller.edit(ScoreEditing::right);
            }
            egui::ComboBox::from_id_salt("tab_figure").selected_text(figure_name(duration.value)).show_ui(ui, |ui| {
                for value in FIGURE_VALUES {
                    if ui.selectable_label(duration.value == value, figure_name(value)).clicked() {
                        self.controller.figure(value, None);
                    }
                }
            });
            if ui.selectable_label(duration.is_dotted, "Puntillo").clicked() {
                self.controller.toggle_dot();
            }
            if ui.button("Silencio").on_hover_text("R").clicked() {
                self.controller.edit(ScoreEditing::rest);
            }
            if ui.button("Insertar").on_hover_text("Un lugar nuevo acá, corriendo lo que sigue (tecla Insert)").clicked() {
                self.controller.edit(ScoreEditing::insert);
            }
            ui.menu_button("Técnica", |ui| {
                for (technique, is_on, can_apply) in techniques {
                    let (name, key) = technique_label(technique);
                    ui.add_enabled_ui(can_apply, |ui| {
                        if ui.selectable_label(is_on, name).on_hover_text(key).clicked() {
                            self.controller.edit(|editing| editing.toggle(technique));
                            ui.close();
                        }
                    });
                }
            });
            if ui.button(chord.as_deref().map_or_else(|| "Acorde".to_string(), |chord| format!("Acorde: {chord}"))).clicked() {
                self.dialog = Some(Dialog::Chord(chord.clone().unwrap_or_default()));
            }
            if ui.selectable_label(words.is_some(), "Letra").on_hover_text("Lo que se canta desde esta nota").clicked() {
                self.dialog = Some(Dialog::Words(words.clone().unwrap_or_default()));
            }
            if ui.button("Borrar la nota").on_hover_text("Supr").clicked() {
                self.controller.edit(ScoreEditing::erase);
            }
            ui.menu_button(format!("Compás {} de {count}", measure + 1), |ui| {
                for (label, change) in [("Agregar compás", ScoreEditing::add_measure as fn(&mut ScoreEditing)), ("Duplicar compás", ScoreEditing::duplicate_measure), ("Borrar compás", ScoreEditing::remove_measure)] {
                    if ui.button(label).clicked() {
                        self.controller.edit(change);
                        ui.close();
                    }
                }
            });
            ui.menu_button("Repetir", |ui| {
                if ui.button(if opens_repeat { "Quitar el inicio de repetición" } else { "Empezar repetición acá" }).clicked() {
                    self.controller.edit(ScoreEditing::toggle_repeat_open);
                    ui.close();
                }
                for times in REPEAT_CHOICES {
                    if ui.add_enabled(closes_repeat != times, egui::Button::new(format!("Terminar repetición acá, {times} veces"))).clicked() {
                        self.controller.edit(|editing| editing.repeat_close(times));
                        ui.close();
                    }
                }
                if closes_repeat > -1 && ui.button("Quitar el final de repetición").clicked() {
                    self.controller.edit(|editing| editing.repeat_close(0));
                    ui.close();
                }
            });
        });
    }

    /// The tracks of the score, and the settings of the written one and of the measure of the cursor.
    pub(super) fn track_panel(&mut self, ui: &mut Ui, settings: &Settings, colors: &SongColors, template: &Template) {
        let Some(shown) = self.controller.document() else { return };
        let editing = &shown.editing;
        let names: Vec<String> = editing.score().tracks.iter().map(|track| track.name.clone()).collect();
        let written = editing.track();
        let strings = editing.written().strings.clone();
        let capo = editing.written().capo;
        let (sound, is_percussion) = (editing.written().sound, editing.written().is_percussion);
        let header = &editing.score().headers[editing.cursor().measure];
        let signature = (header.numerator, header.denominator);
        let tempo = editing.score().tempo;
        ui.label(RichText::new("Pistas").strong());
        for (index, name) in names.iter().enumerate() {
            ui.horizontal(|ui| {
                if ui.selectable_label(index == written, name).clicked() {
                    self.controller.edit(|editing| editing.on_track(index));
                }
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    if ui.selectable_label(self.controller.is_soloed(index), "Solo").clicked() {
                        self.controller.toggle_solo(index);
                    }
                    if ui.selectable_label(self.controller.is_muted(index), "Silenciar").clicked() {
                        self.controller.toggle_mute(index);
                    }
                });
            });
        }
        ui.horizontal_wrapped(|ui| {
            ui.add_enabled_ui(names.len() < MAX_TRACKS, |ui| {
                ui.menu_button("Agregar pista", |ui| {
                    for (name, strings) in [("Guitarra", &GUITAR_STRINGS[..]), ("Bajo", &BASS_STRINGS[..])] {
                        if ui.button(name).clicked() {
                            self.controller.add_track(name, strings);
                            ui.close();
                        }
                    }
                });
            });
            if ui.button("Renombrar pista").clicked() {
                self.dialog = Some(Dialog::TrackName(names[written].clone()));
            }
            if ui.add_enabled(names.len() > 1, egui::Button::new("Quitar pista")).clicked() {
                self.controller.remove_track();
            }
        });
        ui.separator();
        if !is_percussion {
            ui.horizontal(|ui| {
                ui.label("Sonido");
                egui::ComboBox::from_id_salt("tab_sound").selected_text(sound_name(sound)).show_ui(ui, |ui| {
                    for choice in TrackSound::ALL {
                        if ui.selectable_label(sound == choice, sound_name(choice)).clicked() {
                            self.controller.edit(|editing| editing.sound(choice));
                        }
                    }
                });
            });
        }
        let tuning: Vec<String> = strings.iter().rev().map(|&pitch| shown_note(ROOTS[pitch.rem_euclid(12) as usize], settings.notation, settings.accidental_signs)).collect();
        ui.label(RichText::new(format!("Afinación de la pista: {}", tuning.join(" "))).color(colors.muted));
        if strings != template.strings && ui.button("Usar mi afinación").clicked() {
            let mine = template.strings.clone();
            self.controller.edit(|editing| editing.retune(&mine));
        }
        let capo_name = |fret: i32| if fret == 0 { "Sin cejilla".to_string() } else { format!("Cejilla en el traste {fret}") };
        egui::ComboBox::from_id_salt("tab_capo").selected_text(capo_name(capo)).show_ui(ui, |ui| {
            for fret in CAPOS {
                if ui.selectable_label(capo == fret, capo_name(fret)).clicked() {
                    self.controller.edit(|editing| editing.capo(fret));
                }
            }
        });
        ui.horizontal(|ui| {
            ui.label("Métrica del compás");
            egui::ComboBox::from_id_salt("tab_signature").width(60.0).selected_text(format!("{}/{}", signature.0, signature.1)).show_ui(ui, |ui| {
                for (numerator, denominator) in TIME_SIGNATURES.into_iter().filter(|(_, denominator)| DENOMINATORS.contains(denominator)) {
                    if ui.selectable_label(signature == (numerator, denominator), format!("{numerator}/{denominator}")).clicked() {
                        self.controller.edit(|editing| editing.signature(numerator, denominator));
                    }
                }
            });
        });
        ui.horizontal(|ui| {
            ui.label("Tempo");
            let mut changed = tempo;
            if ui.add(egui::DragValue::new(&mut changed).range(TEMPOS).suffix(" bpm")).changed() {
                self.controller.edit(|editing| editing.tempo(changed));
            }
        });
    }

    pub(super) fn play_bar(&mut self, ui: &mut Ui, colors: &SongColors) {
        let mut plays_from_cursor = false;
        ui.horizontal_wrapped(|ui| {
            let Some(player) = &mut self.player else { return };
            player.show(ui, colors);
            if ui.add_enabled(player.can_play(), egui::Button::new("Desde acá")).clicked() {
                plays_from_cursor = true;
            }
            if ui.selectable_label(self.controller.is_measure_looped, "Repetir compás").clicked() {
                self.controller.is_measure_looped = !self.controller.is_measure_looped;
            }
            let rhythm = self.controller.rhythm;
            let shown = if rhythm.is_none() { "Batería" } else { rhythm_name(rhythm) };
            egui::ComboBox::from_id_salt("tab_drums").selected_text(shown).show_ui(ui, |ui| {
                for choice in std::iter::once(None).chain(DrumRhythm::ALL.map(Some)) {
                    if ui.selectable_label(rhythm == choice, rhythm_name(choice)).clicked() {
                        self.controller.rhythm = choice;
                    }
                }
            });
        });
        if plays_from_cursor {
            // The player is brought up to date first, since the measure looped may only now be the cursor's.
            self.prepare_player();
            self.play_from_cursor();
        }
    }
}
