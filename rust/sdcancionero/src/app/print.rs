// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! Saving songs as a PDF: one of them, or a whole repertoire in its order and at its keys.

use super::{App, SongEntry};
use crate::pdf::{self, Body, Part};
use chordpro::notation::ChordNotation;
use chordpro::{parser, transposer};

impl App {
    /// The song of the library as it is printed, `transposition` semitones from the key the file asks for.
    fn part_of(&self, file_name: &str, transposition: i32) -> Option<Part> {
        let text = self.library.read_song(file_name).ok().flatten()?;
        let song = parser::parse(&text, ChordNotation::Standard);
        let title = self.songs.iter().find(|entry| entry.file_name == file_name).map(SongEntry::display_title).unwrap_or_else(|| file_name.trim_end_matches(".cho").to_string());
        let artist = song.metadata.artist.clone();
        if self.is_score(file_name) {
            let bytes = guitarpro::song::bytes_of(&song.metadata.custom)?;
            let score = guitarpro::read(&bytes).ok()?;
            let track = pdf::readable_track(&score);
            let is_text_below = guitarpro::song::is_editor_made(&song.metadata.custom);
            return Some(Part { title, details: artist.unwrap_or_default(), body: Body::Score { score, track, is_text_below } });
        }
        let shown = transposer::transpose_song(&song, song.metadata.transpose + transposition, self.settings.prefer_flats);
        let key = shown.metadata.key.clone().map(|key| format!("Tono: {key}"));
        let capo = shown.metadata.capo.filter(|&capo| capo > 0).map(|capo| format!("Cejilla {capo}"));
        let details = [artist, key, capo].into_iter().flatten().collect::<Vec<_>>().join("  ·  ");
        Some(Part { title, details, body: Body::Sheet(shown) })
    }

    pub(super) fn export_song_pdf(&mut self, file_name: &str, transposition: i32) {
        match self.part_of(file_name, transposition) {
            Some(part) => self.save_pdf(&[part], file_name.trim_end_matches(".cho")),
            None => self.say("No se pudo leer la canción."),
        }
    }

    pub(super) fn export_shown_score_pdf(&mut self) {
        let Some(view) = &self.score else {
            return;
        };
        let (score, track, title, artist) = view.shown();
        let part = Part { title: title.to_string(), details: artist.to_string(), body: Body::Score { score: score.clone(), track, is_text_below: view.is_text_below } };
        let name = library::names::normalized_name(title);
        self.save_pdf(&[part], &name);
    }

    /// The repertoire on the screen, one song after the other. A song that is gone from the library is left out and said so.
    pub(super) fn export_setlist_pdf(&mut self) {
        let Some(state) = &self.current_setlist else {
            return;
        };
        let name = state.file_name.trim_end_matches(".setlist.json").to_string();
        let entries: Vec<(String, i32)> = state.setlist.songs.iter().map(|song| (song.file.clone(), song.transposition as i32)).collect();
        let parts: Vec<Part> = entries.iter().filter_map(|(file, transposition)| self.part_of(file, *transposition)).collect();
        if parts.is_empty() {
            return self.say("El repertorio no tiene canciones para imprimir.");
        }
        let missing = entries.len() - parts.len();
        if missing > 0 {
            self.say(format!("Canciones que no se pudieron leer y quedan afuera: {missing}."));
        }
        self.save_pdf(&parts, &name);
    }

    fn save_pdf(&mut self, parts: &[Part], name: &str) {
        let Some(path) = rfd::FileDialog::new().set_title("Exportar a PDF").set_file_name(format!("{name}.pdf")).add_filter("PDF", &["pdf"]).save_file() else {
            return;
        };
        let options = pdf::Options { notation: self.settings.notation, accidental_signs: self.settings.accidental_signs, show_chords: self.settings.show_chords };
        match std::fs::write(&path, pdf::of(parts, &options)) {
            Ok(()) => self.say(format!("PDF guardado en {}", path.display())),
            Err(error) => self.say(format!("No se pudo guardar el archivo: {error}")),
        }
    }
}
