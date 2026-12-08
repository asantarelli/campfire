// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The tree on the screen: the song map, the section looked at with its branches, the chord selected and the tablature.

use std::time::Duration;

use chordpro::progression::{self, Chord, Form, Role, Rhythm, SectionKind, Style, MAJOR_QUALITIES, MAX_BARS, MAX_REPEATS, MINOR_QUALITIES};
use chordpro::training::Rng;
use chordpro::voicings::Tuning;
use eframe::egui::{self, Color32, RichText, Ui};
use instruments::metronome::TEMPO_RANGE;

use super::draw::{chord_card, tab_bar};
use super::player::{bars_of, Bar, Heard};
use super::{kind_name, section_name, Tree};
use crate::settings::Settings;
use crate::theme::SongColors;
use crate::tools::{shown_chord, shown_note, ROOTS};

/// How many times over a section is laid out to be played; the song is played once.
const SECTION_PASSES: usize = 20;
const SILENCE: &str = "N.C.";
/// How wide the column of the chord selected is, and how wide the window has to be for it to stand beside the song.
const SIDE_WIDTH: f32 = 340.0;
const SIDE_BY_SIDE_WIDTH: f32 = 860.0;

/// What the screen is drawn with.
struct Context<'a> {
    settings: &'a Settings,
    colors: &'a SongColors,
    tuning: Tuning,
    heard: Option<Heard>,
}

impl Context<'_> {
    fn prefer_flats(&self) -> bool {
        self.settings.prefer_flats.unwrap_or(false)
    }

    /// The name of a chord as the player reads it.
    fn name(&self, chord: Chord) -> String {
        shown_chord(&chord.name(self.prefer_flats()), self.settings)
    }

    fn note(&self, index: usize) -> String {
        shown_note(ROOTS[index], self.settings.notation, self.settings.accidental_signs)
    }
}

fn role_name(role: Role) -> &'static str {
    match role {
        Role::BassStep => "Bajo en movimiento",
        Role::Diminished => "Disminuido de paso",
        Role::Dominant => "Dominante",
        Role::Subdominant => "Subdominante",
        Role::Relative => "Relativo",
        Role::SixthDegree => "Sexto grado",
        Role::SecondDegree => "Segundo grado",
        Role::Borrowed => "Prestado",
        Role::Resolution => "Resolución",
    }
}

fn heading(ui: &mut Ui, text: &str) {
    ui.add_space(12.0);
    ui.label(RichText::new(text).strong().size(16.0));
}

impl Tree {
    pub fn show(&mut self, ui: &mut Ui, settings: &Settings, colors: &SongColors) {
        let heard = self.player.heard();
        // The tree shows the section that is heard while the whole song plays.
        if let Some(heard) = heard.filter(|heard| heard.is_song) {
            self.select_section(heard.bar.section);
        }
        let context = Context { settings, colors, tuning: settings.instrument.tuning(), heard };
        self.actions(ui, &context);
        ui.separator();
        egui::ScrollArea::vertical().auto_shrink([false, false]).show(ui, |ui| {
            // The chord selected stands beside the song where the window has the room, and else under the branches.
            let width = ui.available_width();
            let is_wide = width >= SIDE_BY_SIDE_WIDTH;
            if is_wide {
                ui.horizontal_top(|ui| {
                    ui.vertical(|ui| {
                        ui.set_width(width - SIDE_WIDTH - 16.0);
                        self.song(ui, &context, false);
                    });
                    ui.add_space(16.0);
                    ui.vertical(|ui| {
                        ui.set_width(SIDE_WIDTH);
                        self.inspector(ui, &context);
                    });
                });
            } else {
                self.song(ui, &context, true);
            }
            ui.add_space(16.0);
            ui.label(RichText::new("Basado en el árbol de progresión de Wiki Musical, de SkofGzz.").small().color(colors.muted));
        });
        self.random_window(ui.ctx(), &context);
        if self.player.is_playing() {
            ui.ctx().request_repaint_after(Duration::from_millis(30));
        }
    }

    /// The song map and the section looked at: its tablature and its branches, and the chord selected too where `with_inspector`.
    fn song(&mut self, ui: &mut Ui, context: &Context, with_inspector: bool) {
        self.map(ui, context);
        self.section_controls(ui, context);
        if self.current().steps.is_empty() {
            self.start(ui, context);
            return;
        }
        self.tablature(ui, context);
        self.branches(ui, context);
        if with_inspector {
            self.inspector(ui, context);
        }
    }

    /// What can be done to the whole song.
    fn actions(&mut self, ui: &mut Ui, context: &Context) {
        ui.horizontal_wrapped(|ui| {
            if ui.button("Al azar…").clicked() {
                self.is_asking_random = true;
            }
            if ui.add_enabled(!self.history.is_empty(), egui::Button::new("Deshacer")).clicked() {
                self.undo();
            }
            if ui.add_enabled(!self.progression.is_empty(), egui::Button::new("Empezar de nuevo")).clicked() {
                self.replace(Default::default(), 0);
            }
            if ui.add_enabled(!self.progression.is_empty(), egui::Button::new(RichText::new("Crear canción").strong())).on_hover_text("Abre el editor con la canción, sin guardarla").clicked() {
                self.create(context);
            }
            ui.add_enabled_ui(!self.progression.is_empty(), |ui| {
                ui.menu_button("A la tablatura", |ui| {
                    for (label, with_bass) in [("Solo los acordes", false), ("Con pista de bajo", true)] {
                        if ui.button(label).clicked() {
                            self.to_tab(context, with_bass);
                            ui.close();
                        }
                    }
                });
            });
            ui.separator();
            let is_playing_song = context.heard.is_some_and(|heard| heard.is_song);
            if ui.add_enabled(!self.progression.is_empty(), egui::Button::new(if is_playing_song { "Detener" } else { "▶ Tocar canción" }).selected(is_playing_song)).clicked() {
                if is_playing_song {
                    self.player.stop();
                } else {
                    let sections: Vec<usize> = (0..self.progression.sections.len()).collect();
                    self.play(bars_of(&self.progression, &sections, true), 0, true, &context.tuning);
                }
            }
            let mut tempo = self.tempo;
            ui.label("Tempo");
            if ui.add(egui::DragValue::new(&mut tempo).range(TEMPO_RANGE).suffix(" bpm")).changed() {
                self.tempo = tempo;
                if let Some((bars, first, is_song)) = self.player.resume() {
                    self.play(bars, first, is_song, &context.tuning);
                }
            }
            if ui.checkbox(&mut self.has_click, "Clic").changed() {
                self.player.set_click(self.has_click);
            }
        });
        if let Some(heard) = context.heard {
            let said = |bar: Bar| bar.chord.map_or_else(|| "Silencio".to_string(), |chord| context.name(chord));
            ui.label(RichText::new(format!("Suena {} · Sigue {}", said(heard.bar), said(heard.next))).color(context.colors.chord));
        }
        if let Some(error) = &self.player.error {
            ui.colored_label(Color32::from_rgb(0xE5, 0x57, 0x57), error);
        }
    }

    fn play(&mut self, bars: Vec<Bar>, first: usize, is_song: bool, tuning: &Tuning) {
        let Tree { progression, shapes, player, tempo, has_click, .. } = self;
        let passes = if is_song { 1 } else { SECTION_PASSES };
        player.play(bars, first, passes, *tempo, is_song, *has_click, &mut |bar| bar.chord.map(|chord| shapes.sound(progression.sections[bar.section].rhythm, chord, tuning)).unwrap_or_default());
    }

    fn audition(&mut self, chord: Chord, tuning: &Tuning) {
        let pitches = self.shapes.pitches(chord, tuning);
        self.player.audition(&pitches);
    }

    /// Makes a score of the progression, for the tablature editor to take.
    fn to_tab(&mut self, context: &Context, with_bass: bool) {
        self.player.stop();
        let Tree { progression, shapes, tempo, .. } = self;
        self.brought = crate::tab::progression_score(
            progression,
            *tempo,
            &context.tuning,
            context.settings.instrument.name(),
            with_bass.then_some("Bajo"),
            &mut |rhythm, chord| shapes.strikes(rhythm, chord, &context.tuning),
            &|chord| chord.name(context.prefer_flats()),
            &|index| section_name(progression, index),
        );
    }

    /// Makes the song of the progression, for the editor to open unsaved.
    fn create(&mut self, context: &Context) {
        self.player.stop();
        let Tree { progression, shapes, tempo, is_tab_shown, .. } = self;
        let shapes = std::cell::RefCell::new(shapes);
        let tuning = &context.tuning;
        let text = progression::song_text(
            progression,
            context.prefer_flats(),
            *tempo,
            is_tab_shown.then_some(tuning),
            &|chord| shapes.borrow_mut().of(chord, tuning).map(|voicing| voicing.frets),
            &|index| section_name(progression, index),
        );
        self.created = Some(format!("{{title: }}\n{{artist: }}\n{text}"));
    }

    /// Every section at once, each chord drawn; the section and the chord looked at are picked here.
    fn map(&mut self, ui: &mut Ui, context: &Context) {
        for index in 0..self.progression.sections.len() {
            let section = self.progression.sections[index].clone();
            let times = if section.repeats > 1 { format!("  ×{}", section.repeats) } else { String::new() };
            let closed = if section.is_closed { "  ⟲" } else { "" };
            if ui.selectable_label(self.section == index, RichText::new(format!("{}{times}{closed}", section_name(&self.progression, index))).size(15.0).strong()).clicked() {
                self.select_section(index);
            }
            ui.horizontal_wrapped(|ui| {
                for (at, step) in section.steps.iter().enumerate() {
                    let heard = context.heard.filter(|heard| heard.bar.section == index && heard.bar.step == at);
                    let is_selected = heard.is_some() || (context.heard.is_none() && self.section == index && self.selected.unwrap_or(section.steps.len() - 1) == at);
                    let name = step.chord.map_or_else(|| SILENCE.to_string(), |chord| context.name(chord));
                    let voicing = step.chord.and_then(|chord| self.shapes.of(chord, &context.tuning));
                    let bars = if step.bars > 1 { format!("{} compases", step.bars) } else { "1 compás".to_string() };
                    if chord_card(ui, &bars, &name, voicing.as_ref(), context.settings, context.colors, &context.tuning, 0.7, is_selected, &[]).clicked() {
                        self.select_section(index);
                        self.selected = Some(at);
                        if let Some(chord) = step.chord {
                            self.audition(chord, &context.tuning);
                        }
                    }
                }
                if section.steps.is_empty() {
                    ui.label(RichText::new("Sin acordes todavía").color(context.colors.muted));
                }
            });
        }
        ui.horizontal_wrapped(|ui| {
            ui.label("Agregar sección");
            for kind in [SectionKind::Intro, SectionKind::Verse, SectionKind::Chorus, SectionKind::Bridge] {
                if ui.button(format!("+ {}", kind_name(kind))).clicked() {
                    self.add_section(kind);
                }
            }
        });
    }

    /// How the section looked at is played, and what can be done to it as a whole.
    fn section_controls(&mut self, ui: &mut Ui, context: &Context) {
        ui.separator();
        let section = self.current().clone();
        ui.horizontal_wrapped(|ui| {
            ui.label(RichText::new(section_name(&self.progression, self.section)).strong().size(18.0));
            let mut rhythm = section.rhythm;
            egui::ComboBox::from_id_salt("tree_rhythm").selected_text(rhythm.name()).show_ui(ui, |ui| {
                for option in Rhythm::ALL {
                    ui.selectable_value(&mut rhythm, option, option.name());
                }
            });
            if rhythm != section.rhythm {
                self.change_section(|section| section.rhythm = rhythm);
            }
            let mut repeats = section.repeats;
            ui.label("Se toca");
            if ui.add(egui::DragValue::new(&mut repeats).range(1..=MAX_REPEATS).suffix("×")).changed() {
                self.change_section(|section| section.repeats = repeats);
            }
            let is_playing = context.heard.is_some_and(|heard| !heard.is_song);
            if ui.add_enabled(!section.steps.is_empty(), egui::Button::new(if is_playing { "Detener" } else { "▶ Tocar sección" }).selected(is_playing)).clicked() {
                if is_playing {
                    self.player.stop();
                } else {
                    self.play(bars_of(&self.progression, &[self.section], false), 0, false, &context.tuning);
                }
            }
            if ui.button("Duplicar").clicked() {
                self.duplicate_section();
            }
            if ui.button("Quitar sección").clicked() {
                self.remove_section();
            }
        });
    }

    /// What an empty section offers: a first chord in a key, and a way on from where the section before it ended.
    fn start(&mut self, ui: &mut Ui, context: &Context) {
        heading(ui, "Elegí el primer acorde de esta sección");
        ui.horizontal_wrapped(|ui| {
            egui::ComboBox::from_id_salt("tree_key").selected_text(context.note(self.key)).show_ui(ui, |ui| {
                for index in 0..ROOTS.len() {
                    ui.selectable_value(&mut self.key, index, context.note(index));
                }
            });
            ui.selectable_value(&mut self.is_minor_start, false, "Mayor");
            ui.selectable_value(&mut self.is_minor_start, true, "Menor");
            let first = Chord::new(self.key as i32, if self.is_minor_start { "m" } else { "" });
            if ui.button(RichText::new(format!("Empezar en {}", context.name(first))).strong()).clicked() {
                self.change_section(|section| section.add(Some(first)));
                self.audition(first, &context.tuning);
            }
        });
        let previous = self.section.checked_sub(1).map(|index| &self.progression.sections[index]);
        let way_on = previous.and_then(|previous| Some((previous.steps.iter().rev().find_map(|step| step.chord)?, previous.tonic()?)));
        if let Some((ending, tonic)) = way_on {
            heading(ui, &format!("O continuá desde {}", context.name(ending)));
            self.suggestion_cards(ui, context, progression::after(ending, tonic));
        }
    }

    fn suggestion_cards(&mut self, ui: &mut Ui, context: &Context, suggestions: Vec<progression::Suggestion>) {
        ui.horizontal_wrapped(|ui| {
            for suggestion in suggestions {
                let voicing = self.shapes.of(suggestion.chord, &context.tuning);
                if chord_card(ui, role_name(suggestion.role), &context.name(suggestion.chord), voicing.as_ref(), context.settings, context.colors, &context.tuning, 0.95, false, &[]).clicked() {
                    self.change_section(|section| section.add(Some(suggestion.chord)));
                    self.audition(suggestion.chord, &context.tuning);
                }
            }
        });
    }

    /// The branches of the section looked at.
    fn branches(&mut self, ui: &mut Ui, context: &Context) {
        let section = self.current().clone();
        if section.is_closed {
            heading(ui, "Ciclo cerrado");
            ui.label(RichText::new("Para seguir agregando, cortá la sección desde un acorde.").color(context.colors.muted));
            return;
        }
        heading(ui, "Qué puede seguir");
        self.suggestion_cards(ui, context, section.suggestions());
        ui.horizontal_wrapped(|ui| {
            if ui.button("Agregar silencio").clicked() {
                self.change_section(|section| section.add(None));
            }
            if ui.add_enabled(section.can_close(), egui::Button::new("Cerrar el ciclo")).on_hover_text("Cuando el último acorde lleva de vuelta al primero").clicked() {
                self.change_section(|section| section.is_closed = true);
            }
        });
    }

    /// The chord selected drawn large, and the ways to change it by hand.
    fn inspector(&mut self, ui: &mut Ui, context: &Context) {
        let section = self.current().clone();
        if section.steps.is_empty() {
            return;
        }
        let index = self.selected.unwrap_or(section.steps.len() - 1).min(section.steps.len() - 1);
        let step = section.steps[index];
        heading(ui, "Acorde elegido");
        ui.vertical(|ui| {
            let name = step.chord.map_or_else(|| SILENCE.to_string(), |chord| context.name(chord));
            let voicing = step.chord.and_then(|chord| self.shapes.of(chord, &context.tuning));
            // The strings that sound now are lit on the diagram of the chord being heard.
            let lit: Vec<usize> = match (context.heard, step.chord) {
                (Some(heard), Some(chord)) if heard.bar.section == self.section && heard.bar.chord == Some(chord) => {
                    let strikes = self.shapes.strikes(section.rhythm, chord, &context.tuning);
                    progression::columns(&strikes)[..=heard.eighth].iter().rev().flatten().next().map(|column| column.notes.iter().map(|note| note.string).collect()).unwrap_or_default()
                }
                _ => Vec::new(),
            };
            if chord_card(ui, "", &name, voicing.as_ref(), context.settings, context.colors, &context.tuning, 1.4, false, &lit).on_hover_text("Escuchar").clicked() {
                if let Some(chord) = step.chord {
                    self.audition(chord, &context.tuning);
                }
            }
            ui.vertical(|ui| {
                ui.horizontal_wrapped(|ui| {
                    let mut bars = step.bars;
                    ui.label("Compases");
                    if ui.add(egui::DragValue::new(&mut bars).range(1..=MAX_BARS)).changed() {
                        self.change_section(|section| section.hold(index, bars));
                    }
                    if ui.button("Cortar desde acá").on_hover_text("Quita este acorde y los que le siguen").clicked() {
                        self.change_section(|section| section.cut_at(index));
                    }
                    if index > 0 && step.chord.is_some() && ui.button("Hacer silencio").clicked() {
                        self.change_section(|section| section.replace(index, None));
                    }
                });
                match step.chord {
                    Some(chord) => self.chord_editor(ui, context, index, chord),
                    None => {
                        if let Some(tonic) = section.tonic() {
                            if ui.button("Poner un acorde").clicked() {
                                self.change_section(|section| section.replace(index, Some(tonic)));
                            }
                        }
                    }
                }
            });
        });
    }

    /// A chord changed by hand: its root, whether it is major or minor, its extension, and the bass of a slash chord.
    fn chord_editor(&mut self, ui: &mut Ui, context: &Context, index: usize, chord: Chord) {
        let mut changed = chord;
        egui::Grid::new("tree_chord_editor").num_columns(2).show(ui, |ui| {
            ui.label("Nota fundamental");
            egui::ComboBox::from_id_salt("tree_root").selected_text(context.note(chord.root as usize)).show_ui(ui, |ui| {
                for root in 0..ROOTS.len() {
                    ui.selectable_value(&mut changed.root, root as i32, context.note(root));
                }
            });
            ui.end_row();
            ui.label("Modo");
            ui.horizontal(|ui| {
                if ui.selectable_label(!chord.is_minor(), "Mayor").clicked() && chord.is_minor() {
                    changed.quality = MAJOR_QUALITIES[0];
                }
                if ui.selectable_label(chord.is_minor(), "Menor").clicked() && !chord.is_minor() {
                    changed.quality = MINOR_QUALITIES[0];
                }
            });
            ui.end_row();
            ui.label("Tipo de acorde");
            let qualities: &[&'static str] = if chord.is_minor() { &MINOR_QUALITIES } else { &MAJOR_QUALITIES };
            let named = |quality: &'static str| context.name(Chord { quality, bass: None, ..chord });
            egui::ComboBox::from_id_salt("tree_quality").selected_text(named(chord.quality)).show_ui(ui, |ui| {
                for &quality in qualities {
                    ui.selectable_value(&mut changed.quality, quality, named(quality));
                }
            });
            ui.end_row();
            ui.label("Bajo");
            let bass_name = |bass: Option<i32>| bass.map_or_else(|| "Sin bajo".to_string(), |bass| context.note(bass as usize));
            egui::ComboBox::from_id_salt("tree_bass").selected_text(bass_name(chord.bass)).show_ui(ui, |ui| {
                ui.selectable_value(&mut changed.bass, None, bass_name(None));
                for bass in 0..ROOTS.len() as i32 {
                    ui.selectable_value(&mut changed.bass, Some(bass), bass_name(Some(bass)));
                }
            });
            ui.end_row();
        });
        if changed != chord {
            self.change_section(|section| section.replace(index, Some(changed)));
            self.selected = Some(index);
            self.audition(changed, &context.tuning);
        }
    }

    /// The tablature of the section looked at: a bar for each chord it plays.
    fn tablature(&mut self, ui: &mut Ui, context: &Context) {
        ui.add_space(12.0);
        ui.checkbox(&mut self.is_tab_shown, RichText::new("Tablatura").strong().size(16.0));
        let section = self.current().clone();
        if !self.is_tab_shown || section.steps.is_empty() {
            return;
        }
        let tuning = &context.tuning;
        let names: Vec<String> = tuning
            .strings
            .iter()
            .rev()
            .map(|midi| context.note(midi.rem_euclid(12) as usize))
            .collect();
        let mut chords: Vec<Chord> = Vec::new();
        for chord in section.steps.iter().filter_map(|step| step.chord) {
            if !chords.contains(&chord) {
                chords.push(chord);
            }
        }
        ui.horizontal_wrapped(|ui| {
            for chord in chords {
                let strikes = self.shapes.strikes(section.rhythm, chord, tuning);
                if strikes.is_empty() {
                    continue;
                }
                let cursor = context.heard.filter(|heard| heard.bar.section == self.section && heard.bar.chord == Some(chord)).map(|heard| heard.eighth);
                tab_bar(ui, &context.name(chord), &names, &progression::columns(&strikes), cursor, context.colors);
            }
        });
        let is_strummed = matches!(section.rhythm, Rhythm::Strum | Rhythm::UpAndDown);
        let legend = if is_strummed { "↓ rasgueo hacia abajo, ↑ hacia arriba." } else { "Mano derecha: p pulgar, i índice, m medio, a anular." };
        ui.label(RichText::new(format!("El número es el traste (0 es la cuerda al aire). {legend}")).color(context.colors.muted));
    }

    /// The window a random song is asked for in.
    fn random_window(&mut self, ctx: &egui::Context, context: &Context) {
        if !self.is_asking_random {
            return;
        }
        let mut is_open = true;
        let mut is_asked = false;
        egui::Window::new("Canción al azar").open(&mut is_open).collapsible(false).resizable(false).anchor(egui::Align2::CENTER_CENTER, [0.0, 0.0]).show(ctx, |ui| {
            egui::Grid::new("tree_random").num_columns(2).spacing([12.0, 8.0]).show(ui, |ui| {
                ui.label("Nivel");
                egui::ComboBox::from_id_salt("tree_level").selected_text(self.random.level.name()).width(220.0).show_ui(ui, |ui| {
                    for level in chordpro::progression::Level::ALL {
                        ui.selectable_value(&mut self.random.level, level, level.name());
                    }
                });
                ui.end_row();
                ui.label("Estilo");
                let style_name = |style: Option<Style>| style.map_or("Cualquier estilo", Style::name);
                egui::ComboBox::from_id_salt("tree_style").selected_text(style_name(self.random.style)).width(220.0).show_ui(ui, |ui| {
                    ui.selectable_value(&mut self.random.style, None, style_name(None));
                    for style in Style::ALL {
                        ui.selectable_value(&mut self.random.style, Some(style), style.name());
                    }
                });
                ui.end_row();
                ui.label("Tonalidad");
                let key_name = |key: Option<i32>| key.map_or_else(|| "Tonalidad al azar".to_string(), |key| context.note(key as usize));
                egui::ComboBox::from_id_salt("tree_random_key").selected_text(key_name(self.random.key)).width(220.0).show_ui(ui, |ui| {
                    ui.selectable_value(&mut self.random.key, None, key_name(None));
                    for key in 0..ROOTS.len() as i32 {
                        ui.selectable_value(&mut self.random.key, Some(key), key_name(Some(key)));
                    }
                });
                ui.end_row();
                ui.label("Estructura");
                let form_name = |form: Form| if form == Form::Full { "Intro, estrofas y estribillo" } else { "Estrofa y estribillo" };
                egui::ComboBox::from_id_salt("tree_form").selected_text(form_name(self.random.form)).width(220.0).show_ui(ui, |ui| {
                    for form in [Form::Full, Form::Essential] {
                        ui.selectable_value(&mut self.random.form, form, form_name(form));
                    }
                });
                ui.end_row();
            });
            ui.add_space(8.0);
            is_asked = ui.button(RichText::new("Generar").strong().size(16.0)).clicked();
        });
        if is_asked {
            self.generate(&mut Rng::from_time());
        }
        self.is_asking_random = is_open && !is_asked;
    }
}
