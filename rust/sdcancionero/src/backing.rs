// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The audio a song is played along with: a file of a folder of this computer, played by VLC.

mod bar;
pub mod matching;
mod player;
mod vlc;

use std::path::Path;

use matching::{AudioFile, Match};
use player::{Command, Player};

/// The shortest stretch that is repeated, and how far from the end of the track its end is kept.
const MINIMUM_REPEAT_MS: u64 = 1_000;
const END_MARGIN_MS: u64 = 700;

/// The marks of the stretch to repeat: none, the first one (A), or both.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct Repeat {
    start: Option<u64>,
    end: Option<u64>,
}

impl Repeat {
    /// What the next press of the A–B button makes of this: the start, then the end, then nothing again. A second mark before
    /// the first one, or all but on it, moves the start instead.
    fn marked(self, position_ms: u64, duration_ms: u64) -> Repeat {
        match self {
            Repeat { start: None, .. } => Repeat { start: Some(position_ms), end: None },
            Repeat { end: Some(_), .. } => Repeat::default(),
            Repeat { start: Some(start), .. } if position_ms < start + MINIMUM_REPEAT_MS => Repeat { start: Some(position_ms), end: None },
            Repeat { start: Some(start), .. } => {
                let end = position_ms.min(duration_ms.saturating_sub(END_MARGIN_MS)).max(start + MINIMUM_REPEAT_MS);
                Repeat { start: Some(start), end: Some(end) }
            }
        }
    }

    fn stretch(self) -> Option<(u64, u64)> {
        self.start.zip(self.end)
    }

    /// The words of the button and what pressing it does.
    fn button(self) -> (&'static str, &'static str) {
        match (self.start, self.end) {
            (None, _) => ("A–B", "Marcar dónde empieza la parte a repetir (A)"),
            (Some(_), None) => ("A…", "Marcar dónde termina la parte a repetir (B)"),
            _ => ("A–B", "Dejar de repetir"),
        }
    }
}

/// `3:07`, the way a track's times are shown.
fn format_time(milliseconds: u64) -> String {
    let seconds = milliseconds / 1000;
    format!("{}:{:02}", seconds / 60, seconds % 60)
}

/// The audio folder, and the track of the song on the screen.
pub struct Backing {
    player: Player,
    files: Vec<AudioFile>,
    is_vlc_installed: bool,
    current: Option<Match>,
    speed_percent: u32,
    repeat: Repeat,
    /// Where the handle of the slider is while it is dragged.
    dragged: Option<f32>,
}

impl Backing {
    pub fn new(folder: &str) -> Backing {
        let mut backing = Backing {
            player: Player::new(),
            files: Vec::new(),
            is_vlc_installed: false,
            current: None,
            speed_percent: 100,
            repeat: Repeat::default(),
            dragged: None,
        };
        backing.list(folder);
        backing
    }

    /// Reads the folder again, which is done whenever a song is opened, since files may have been copied in.
    pub fn list(&mut self, folder: &str) {
        self.files = if folder.is_empty() { Vec::new() } else { matching::list(Path::new(folder)) };
        self.is_vlc_installed = vlc::find_executable().is_some();
    }

    pub fn files(&self) -> &[AudioFile] {
        &self.files
    }

    pub fn is_vlc_installed(&self) -> bool {
        self.is_vlc_installed
    }

    /// Whether the song on the screen has a bar of its own.
    pub fn has_track(&self) -> bool {
        self.current.is_some()
    }

    /// Takes `found` as the track of the song on the screen, stopping the one before where it is another.
    pub fn set_current(&mut self, found: Option<Match>) {
        if found != self.current {
            if self.current.is_some() {
                self.player.send(Command::Stop);
            }
            self.current = found;
            self.speed_percent = 100;
            self.repeat = Repeat::default();
            self.dragged = None;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_button_marks_a_start_then_an_end_then_forgets_them() {
        let start = Repeat::default().marked(5_000, 60_000);
        assert_eq!(start.stretch(), None);
        assert_eq!(start.marked(3_000, 60_000), Repeat { start: Some(3_000), end: None });
        let whole = start.marked(60_000, 60_000);
        assert_eq!(whole.stretch(), Some((5_000, 59_300)));
        assert_eq!(whole.marked(10_000, 60_000), Repeat::default());
        assert_eq!(format_time(187_900), "3:07");
    }
}
