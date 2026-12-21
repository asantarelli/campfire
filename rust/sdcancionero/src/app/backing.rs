// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The song's audio as the app holds it: which track the song on the screen has, the menu that picks another, and the folder in
//! the settings.

use super::*;
use crate::backing::matching::{self, SongNames};

impl App {
    /// Keeps the bar on the song on the screen; leaving it stops what it plays.
    pub(super) fn follow_backing_track(&mut self) {
        let found = self.open.as_ref().filter(|_| self.screen == Screen::Song).and_then(|open| {
            let metadata = &open.shown.metadata;
            let declared = chordpro::audio::audio_of(&metadata.custom);
            let title = metadata.display_title(open.file_name.trim_end_matches(".cho"));
            matching::find(
                self.backing.files(),
                &SongNames { declared: declared.as_deref(), title: &title, artist: metadata.artist.as_deref(), file_name: &open.file_name },
            )
        });
        self.backing.set_current(found);
    }

    /// The song's menu of audio files, offered once there is a folder: the file picked is written into the song.
    pub(super) fn audio_menu(&mut self, ui: &mut egui::Ui) {
        if self.settings.audio_folder.is_empty() {
            return;
        }
        let declared = self.open.as_ref().and_then(|open| chordpro::audio::audio_of(&open.shown.metadata.custom));
        let mut chosen: Option<Option<String>> = None;
        ui.menu_button("Audio ▾", |ui| {
            if ui.radio(declared.is_none(), "Por el nombre (Artista - Título)").clicked() {
                chosen = Some(None);
                ui.close();
            }
            ui.separator();
            ui.add(egui::TextEdit::singleline(&mut self.audio_search).hint_text("Buscar en los audios"));
            let wanted = library::names::normalized_name(&self.audio_search);
            ScrollArea::vertical().max_height(320.0).show(ui, |ui| {
                for file in self.backing.files().iter().filter(|file| library::names::normalized_name(&file.name).contains(&wanted)) {
                    if ui.radio(declared.as_deref() == Some(file.name.as_str()), &file.name).clicked() {
                        chosen = Some(Some(file.name.clone()));
                        ui.close();
                    }
                }
                if self.backing.files().is_empty() {
                    ui.label("No hay audios en la carpeta.");
                }
            });
        });
        if let Some(file_name) = chosen {
            self.set_song_audio(file_name.as_deref());
        }
    }

    fn set_song_audio(&mut self, audio: Option<&str>) {
        let Some(file_name) = self.open.as_ref().map(|open| open.file_name.clone()) else {
            return;
        };
        let written = self.library.read_song(&file_name).and_then(|text| match text {
            Some(text) => {
                let changed = chordpro::audio::set_audio(&text, audio);
                self.library.write_song(&file_name, &changed).map(|()| Some(changed))
            }
            None => Ok(None),
        });
        match written {
            Ok(Some(text)) => {
                if let Some(open) = &mut self.open {
                    open.song = parser::parse(&text, ChordNotation::Standard);
                    open.move_song(self.settings.prefer_flats);
                }
                self.reload_songs();
            }
            Ok(None) => self.say("La canción ya no existe."),
            Err(error) => self.say(format!("No se pudo guardar el audio de la canción: {error}")),
        }
    }

    /// The row of the settings that names the folder of the audio files.
    pub(super) fn audio_folder_setting(&mut self, ui: &mut egui::Ui) -> bool {
        let mut changed = false;
        ui.label("Audio de las canciones");
        ui.vertical(|ui| {
            ui.horizontal_wrapped(|ui| {
                if ui.button("Elegir carpeta…").clicked() {
                    if let Some(folder) = rfd::FileDialog::new().set_title("Carpeta de audios").pick_folder() {
                        self.settings.audio_folder = folder.to_string_lossy().into_owned();
                        changed = true;
                    }
                }
                if !self.settings.audio_folder.is_empty() && ui.button("Quitar").clicked() {
                    self.settings.audio_folder.clear();
                    changed = true;
                }
            });
            if changed {
                self.backing.list(&self.settings.audio_folder);
            }
            if !self.settings.audio_folder.is_empty() {
                ui.label(RichText::new(&self.settings.audio_folder).small());
                ui.label(RichText::new(format!("{} archivos de audio. Cada canción toma el llamado Artista - Título.", self.backing.files().len())).small().weak());
                if !self.backing.is_vlc_installed() {
                    ui.label("Instalá VLC para reproducirlos.");
                }
            }
        });
        ui.end_row();
        changed
    }
}
