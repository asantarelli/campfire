// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The tablature editor: a score of up to eight tracks written on a neck, heard, and saved as a song of the library. The editing
//! itself is `guitarpro::editing`'s; what is kept and saved is `controller`'s. It opens only scores it wrote.
//!
//! Nothing of the file the idea comes from is taken: no demo tab, no preset chord list, no name.

mod controller;
mod dialogs;
mod score;
mod sheet;
mod toolbar;

use std::path::{Path, PathBuf};
use std::time::Instant;

use eframe::egui::{self, Key, Modifiers, ScrollArea, Ui};
use guitarpro::editing::{measure_loop, NoteTechnique, ScoreEditing};
use guitarpro::layout::Layout;
use guitarpro::model::Score;
use guitarpro::playback::{timeline_with, DrumRhythm};
use library::Library;

pub use controller::Replacement;
use controller::{Controller, Saved, Template};
pub use score::progression_score;

use crate::score_player::ScorePlayer;
use crate::settings::{Instrument, Settings};
use crate::theme::SongColors;

/// As many passes over a looped measure as nobody sits through.
const LOOP_PASSES: i32 = 100;
/// How wide the editor has to be for the tracks to stand beside the page.
const SIDE_PANEL_FROM: f32 = 900.0;
const SIDE_PANEL_WIDTH: f32 = 270.0;
/// The least height that leaves the tablature a line between the tools and the neck; a lower editor scrolls whole.
const PINNED_FROM: f32 = 420.0;
const COMPACT_SHEET_HEIGHT: f32 = 220.0;
const TECHNIQUE_KEYS: [(Key, NoteTechnique); 9] = [
    (Key::L, NoteTechnique::Tie),
    (Key::H, NoteTechnique::Hammer),
    (Key::S, NoteTechnique::Slide),
    (Key::V, NoteTechnique::Vibrato),
    (Key::P, NoteTechnique::PalmMute),
    (Key::I, NoteTechnique::LetRing),
    (Key::X, NoteTechnique::Dead),
    (Key::O, NoteTechnique::Ghost),
    (Key::A, NoteTechnique::Accent),
];

/// What the editor asks of the window around it.
#[derive(Debug, PartialEq)]
pub enum TabEvent {
    /// A song was written into the library.
    Saved,
    /// An imported score is in the editor, as a copy.
    OpenedCopy,
    /// The score was written to a MIDI file.
    Exported,
    Failed(String),
}

/// What the player was made for, which is what says when it has to be made anew.
#[derive(PartialEq)]
struct Played {
    score: Score,
    track: usize,
    heard: Vec<usize>,
    looped: Option<usize>,
    rhythm: Option<DrumRhythm>,
}

/// A window of the editor that is open over it.
enum Dialog {
    /// The title and the artist, and whether the score is saved once they are given.
    Details { title: String, artist: String, saves: bool },
    Chord(String),
    /// The words written under the tablature from the beat of the cursor on.
    Words(String),
    TrackName(String),
}

/// The editor as it stands, held for as long as the app runs, so that leaving the tool loses nothing.
#[derive(Default)]
pub struct TabEditor {
    controller: Controller,
    player: Option<ScorePlayer>,
    played: Option<Played>,
    laid_out: Option<(u32, usize, Score, Layout)>,
    /// The cursor the page was last brought to, and the line it was last brought to while playing.
    followed_cursor: Option<(usize, usize)>,
    followed_system: Option<usize>,
    dialog: Option<Dialog>,
    event: Option<TabEvent>,
}

impl TabEditor {
    /// `draft_path` is the file that keeps what is not saved.
    pub fn new(draft_path: PathBuf) -> TabEditor {
        TabEditor { controller: Controller::new(Some(draft_path)), ..TabEditor::default() }
    }

    /// Falls silent and writes the draft, which is what leaving the screen does.
    pub fn leave(&mut self) {
        self.player = None;
        self.played = None;
        self.dialog = None;
        self.controller.pending = None;
        self.controller.flush_draft();
    }

    pub fn take_event(&mut self) -> Option<TabEvent> {
        self.event.take()
    }

    /// Puts what `replacement` says in the editor, asking first where that would drop changes.
    pub fn request(&mut self, replacement: Replacement, settings: &Settings, library: &Library) {
        self.controller.start(template_of(settings.instrument));
        let result = self.controller.request(replacement, library);
        self.report(result);
    }

    fn report(&mut self, result: Result<(), String>) {
        let has_opened_copy = std::mem::take(&mut self.controller.has_opened_copy);
        if let Err(message) = result {
            self.event = Some(TabEvent::Failed(message));
        } else if has_opened_copy {
            self.event = Some(TabEvent::OpenedCopy);
        }
    }

    /// Saves the score, asking for a title first where it has none.
    fn save(&mut self, library: &Library) {
        match self.controller.save(library) {
            Ok(Saved::Written) => self.event = Some(TabEvent::Saved),
            Ok(Saved::NeedsTitle) => self.ask_details(true),
            Err(message) => self.event = Some(TabEvent::Failed(message)),
        }
    }

    /// Writes the score to a MIDI file where the player says, saved or not.
    fn export_midi(&mut self) {
        let Some(shown) = self.controller.document() else { return };
        let title = Some(shown.title.trim()).filter(|title| !title.is_empty()).unwrap_or("Tablatura");
        let artist = Some(shown.artist.trim()).filter(|artist| !artist.is_empty());
        let name = Path::new(&library::names::song_file_name(artist, title)).with_extension("mid").to_string_lossy().into_owned();
        let mut score = shown.editing.score().clone();
        score.title = shown.title.clone();
        let Some(path) = rfd::FileDialog::new().set_title("Exportar a MIDI").set_file_name(name).add_filter("MIDI", &["mid"]).save_file() else { return };
        self.event = Some(match std::fs::write(path, guitarpro::midi::write(&score)) {
            Ok(()) => TabEvent::Exported,
            Err(error) => TabEvent::Failed(format!("No se pudo exportar: {error}")),
        });
    }

    fn ask_details(&mut self, saves: bool) {
        if let Some(shown) = self.controller.document() {
            self.dialog = Some(Dialog::Details { title: shown.title.clone(), artist: shown.artist.clone(), saves });
        }
    }

    /// The editor. `openable` is the songs that hold a score, each with the title it is listed under.
    pub fn show(&mut self, ui: &mut Ui, settings: &Settings, colors: &SongColors, library: &Library, openable: &[(String, String)]) {
        let template = template_of(settings.instrument);
        self.controller.start(template.clone());
        self.keys(ui, library);
        self.prepare_player();
        self.header(ui, colors, library, openable);
        self.tools(ui);
        ui.separator();
        let is_wide = ui.available_width() >= SIDE_PANEL_FROM;
        if is_wide {
            egui::Panel::right("tab_tracks").resizable(false).exact_size(SIDE_PANEL_WIDTH).show(ui, |ui| {
                ScrollArea::vertical().auto_shrink([false, false]).show(ui, |ui| self.track_panel(ui, settings, colors, &template));
            });
        }
        if ui.available_height() >= PINNED_FROM {
            egui::Panel::bottom("tab_neck").resizable(false).show(ui, |ui| {
                self.neck(ui, settings, colors);
                self.play_bar(ui, colors);
            });
            if !is_wide {
                self.folded_tracks(ui, settings, colors, &template);
            }
            self.sheet(ui, colors, f32::INFINITY);
        } else {
            ScrollArea::vertical().id_salt("tab_page").auto_shrink([false, false]).show(ui, |ui| {
                if !is_wide {
                    self.folded_tracks(ui, settings, colors, &template);
                }
                self.sheet(ui, colors, COMPACT_SHEET_HEIGHT);
                self.neck(ui, settings, colors);
                self.play_bar(ui, colors);
            });
        }
        self.dialogs(ui.ctx(), library);
        if let Some(left) = self.controller.tick(Instant::now()) {
            ui.ctx().request_repaint_after(left);
        }
    }

    /// The tracks and the settings of the written one, folded away above the page of a narrow window.
    fn folded_tracks(&mut self, ui: &mut Ui, settings: &Settings, colors: &SongColors, template: &Template) {
        egui::CollapsingHeader::new("Pistas y ajustes").id_salt("tab_folded_tracks").show(ui, |ui| {
            ScrollArea::vertical().id_salt("tab_folded_scroll").max_height(180.0).show(ui, |ui| self.track_panel(ui, settings, colors, template));
        });
    }

    /// Makes the player anew, which stops it, as the score or what is heard of it changes.
    fn prepare_player(&mut self) {
        let Some(shown) = self.controller.document() else { return };
        let editing: &ScoreEditing = &shown.editing;
        let looped = self.controller.is_measure_looped.then(|| editing.cursor().measure);
        let rhythm = self.controller.rhythm;
        let wanted = Played { score: editing.score().clone(), track: editing.track(), heard: self.controller.heard(), looped, rhythm };
        if self.played.as_ref() == Some(&wanted) {
            return;
        }
        let playback = match looped {
            Some(measure) => timeline_with(&measure_loop(&wanted.score, measure, LOOP_PASSES), wanted.track, &wanted.heard, rhythm),
            None => timeline_with(&wanted.score, wanted.track, &wanted.heard, rhythm),
        };
        match &mut self.player {
            Some(player) => player.load(playback),
            None => {
                let mut player = ScorePlayer::new(&wanted.score, wanted.track);
                player.load(playback);
                self.player = Some(player);
            }
        }
        self.played = Some(wanted);
        self.followed_system = None;
    }

    fn play_from_cursor(&mut self) {
        let Some(shown) = self.controller.document() else { return };
        let measure = shown.editing.cursor().measure;
        let tick = shown.editing.beat().start - shown.editing.score().headers[measure].start;
        let index = if self.controller.is_measure_looped { 0 } else { measure };
        if let Some(player) = &mut self.player {
            player.play_from(index, tick);
        }
    }

    /// The editor from the keyboard: the arrows move, digits write the fret, + and - change the figure to a shorter and a longer one,
    /// a point dots it, R makes it a rest, Delete takes the note away, Space plays, Ctrl with Z, Y and S undo, redo and save, and a
    /// letter switches each technique (`TECHNIQUE_KEYS`).
    fn keys(&mut self, ui: &mut Ui, library: &Library) {
        if self.dialog.is_some() || self.controller.pending.is_some() || ui.ctx().egui_wants_keyboard_input() {
            return;
        }
        let pressed = |ui: &mut Ui, modifiers: Modifiers, key: Key| ui.input_mut(|input| input.consume_key(modifiers, key));
        if pressed(ui, Modifiers::COMMAND, Key::S) {
            self.save(library);
        }
        if pressed(ui, Modifiers::COMMAND, Key::Z) {
            self.controller.edit(ScoreEditing::undo);
        }
        if pressed(ui, Modifiers::COMMAND, Key::Y) {
            self.controller.edit(ScoreEditing::redo);
        }
        if ui.input(|input| input.modifiers.command || input.modifiers.alt) {
            return;
        }
        let digits = [Key::Num0, Key::Num1, Key::Num2, Key::Num3, Key::Num4, Key::Num5, Key::Num6, Key::Num7, Key::Num8, Key::Num9];
        for (digit, key) in digits.into_iter().enumerate() {
            if pressed(ui, Modifiers::NONE, key) {
                self.controller.type_digit(digit as i32, Instant::now());
            }
        }
        for (key, step) in [
            (Key::ArrowLeft, ScoreEditing::left as fn(&mut ScoreEditing)),
            (Key::ArrowRight, ScoreEditing::right),
            (Key::ArrowUp, ScoreEditing::up),
            (Key::ArrowDown, ScoreEditing::down),
            (Key::R, ScoreEditing::rest),
            (Key::Insert, ScoreEditing::insert),
            (Key::Delete, ScoreEditing::erase),
            (Key::Backspace, ScoreEditing::erase),
        ] {
            if pressed(ui, Modifiers::NONE, key) {
                self.controller.edit(step);
            }
        }
        for (key, technique) in TECHNIQUE_KEYS {
            if pressed(ui, Modifiers::NONE, key) {
                self.controller.edit(|editing| editing.toggle(technique));
            }
        }
        if pressed(ui, Modifiers::NONE, Key::Plus) || pressed(ui, Modifiers::NONE, Key::Equals) {
            self.controller.step_figure(1);
        }
        if pressed(ui, Modifiers::NONE, Key::Minus) {
            self.controller.step_figure(-1);
        }
        if pressed(ui, Modifiers::NONE, Key::Period) {
            self.controller.toggle_dot();
        }
        if pressed(ui, Modifiers::NONE, Key::Space) {
            if let Some(player) = &mut self.player {
                player.toggle();
            }
        }
    }
}

/// The strings a new score is written for: those of the player's instrument, from the first.
fn template_of(instrument: Instrument) -> Template {
    Template { track_name: instrument.name().to_string(), strings: instrument.tuning().strings.iter().rev().copied().collect() }
}
