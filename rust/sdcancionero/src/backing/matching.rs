// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The audio folder, and which of its files is a song's: the rules of the Kotlin app's `BackingTrackMatching.kt`.

use std::path::{Path, PathBuf};

use library::names;

const EXTENSIONS: [&str; 9] = ["mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "wma"];
const MAXIMUM_DEPTH: usize = 6;
const MAXIMUM_FILES: usize = 5_000;
/// A dash with a space on either side, so that a hyphenated name stays whole.
const DASHES: [&str; 3] = [" - ", " – ", " — "];

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AudioFile {
    pub name: String,
    pub path: PathBuf,
}

/// What the audio folder has for a song.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Match {
    Found(AudioFile),
    /// The song names a file the folder does not have, which is said rather than answered with another one.
    Missing(String),
}

/// What is known of a song to find its audio by.
pub struct SongNames<'a> {
    /// The file of the `{meta: audio}` of the song.
    pub declared: Option<&'a str>,
    pub title: &'a str,
    pub artist: Option<&'a str>,
    pub file_name: &'a str,
}

/// The audio files of `folder` and of the folders in it, sorted by name; none where it cannot be read.
pub fn list(folder: &Path) -> Vec<AudioFile> {
    let mut files = Vec::new();
    collect(folder, 0, &mut files);
    files.sort_by_key(|file| file.name.to_lowercase());
    files
}

fn collect(folder: &Path, depth: usize, files: &mut Vec<AudioFile>) {
    let Ok(entries) = std::fs::read_dir(folder) else {
        return;
    };
    for entry in entries.flatten() {
        if files.len() >= MAXIMUM_FILES {
            return;
        }
        let name = entry.file_name().to_string_lossy().into_owned();
        match entry.file_type() {
            Ok(kind) if kind.is_dir() && depth < MAXIMUM_DEPTH => collect(&entry.path(), depth + 1, files),
            Ok(kind) if kind.is_file() && extension_start(&name).is_some() => files.push(AudioFile { name, path: entry.path() }),
            _ => {}
        }
    }
}

/// Where the extension of an audio file's name starts, `None` for any other name.
fn extension_start(name: &str) -> Option<usize> {
    let dot = name.rfind('.')?;
    let extension = name[dot + 1..].to_ascii_lowercase();
    EXTENSIONS.contains(&extension.as_str()).then_some(dot)
}

fn stem(name: &str) -> &str {
    extension_start(name).map_or(name, |dot| &name[..dot])
}

/// The audio of a song: the file it declares, its extension optional; else the file named `Artist - Title`, else the one named
/// after the song's own file, else the one named by the title alone, all compared the way song files are named.
pub fn find(files: &[AudioFile], song: &SongNames) -> Option<Match> {
    if let Some(declared) = song.declared {
        let wanted = names::identity_key(declared);
        let found = files.iter().find(|file| names::identity_key(&file.name) == wanted).or_else(|| files.iter().find(|file| names::identity_key(stem(&file.name)) == wanted));
        return Some(found.cloned().map_or_else(|| Match::Missing(declared.to_string()), Match::Found));
    }
    let artist = song.artist.map(str::trim).filter(|artist| !artist.is_empty());
    let expected = names::song_file_name(artist, song.title);
    let by_artist_and_title = |file: &&AudioFile| {
        artist.is_some() && DASHES.iter().find_map(|dash| stem(&file.name).split_once(dash)).is_some_and(|(artist, title)| names::song_file_name(Some(artist), title) == expected)
    };
    let song_stem = names::identity_key(song.file_name.rsplit_once('.').map_or(song.file_name, |(stem, _)| stem));
    let title = names::normalized_name(song.title);
    files
        .iter()
        .find(by_artist_and_title)
        .or_else(|| files.iter().find(|file| names::identity_key(stem(&file.name)) == song_stem))
        .or_else(|| files.iter().find(|file| names::normalized_name(stem(&file.name)) == title))
        .cloned()
        .map(Match::Found)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn files() -> Vec<AudioFile> {
        ["Atahualpa Yupanqui - Luna Tucumana.mp3", "Zamba de mi esperanza.mp3", "base-lenta.ogg", "los_chalchaleros-la_nochera.mp3"]
            .into_iter()
            .map(|name| AudioFile { name: name.to_string(), path: PathBuf::from(name) })
            .collect()
    }

    fn found(declared: Option<&str>, title: &str, artist: Option<&str>, file_name: &str) -> Option<String> {
        match find(&files(), &SongNames { declared, title, artist, file_name })? {
            Match::Found(file) => Some(file.name),
            Match::Missing(name) => Some(format!("missing {name}")),
        }
    }

    #[test]
    fn a_song_finds_its_file_by_name() {
        assert_eq!(found(None, "LUNA TUCUMANA", Some("Atahualpa Yupanqui"), "a.cho").as_deref(), Some("Atahualpa Yupanqui - Luna Tucumana.mp3"));
        assert_eq!(found(None, "Luna tucumana", Some("Mercedes Sosa"), "a.cho"), None);
        assert_eq!(found(None, "Zamba de mi Esperanza", Some("Jorge Cafrune"), "a.cho").as_deref(), Some("Zamba de mi esperanza.mp3"));
        assert_eq!(found(None, "La nochera (vivo)", None, "los_chalchaleros-la_nochera.cho").as_deref(), Some("los_chalchaleros-la_nochera.mp3"));
    }

    #[test]
    fn the_declared_file_wins_and_a_missing_one_is_said() {
        assert_eq!(found(Some("BASE-LENTA.ogg"), "Zamba de mi esperanza", None, "a.cho").as_deref(), Some("base-lenta.ogg"));
        assert_eq!(found(Some("base-lenta"), "Zamba de mi esperanza", None, "a.cho").as_deref(), Some("base-lenta.ogg"));
        assert_eq!(found(Some("otra.mp3"), "Zamba de mi esperanza", None, "a.cho").as_deref(), Some("missing otra.mp3"));
    }
}
