// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! Plays one track of the score that is open: play, pause and the speed it is played at. The position is the score's own time, at the
//! tempo it was written in whatever the speed, taken from what the sound card has played.

use eframe::egui::{self, Ui};
use guitarpro::model::Score;
use guitarpro::playback::{timeline, Cursor, Playback, Synth};

use crate::audio::AudioOutput;
use crate::theme::SongColors;

const SPEED_MIN: u32 = 25;
const SPEED_MAX: u32 = 150;
const SPEED_STEP: u32 = 5;
const SPEED_DEFAULT: u32 = 100;

pub struct ScorePlayer {
    /// Opened with the first play and dropped with the score, which stops it.
    output: Option<AudioOutput>,
    error: Option<String>,
    playback: Playback,
    is_playing: bool,
    speed_percent: u32,
    position_ms: f64,
    /// Whether a click counts the beats along with the score, at its tempo and in its time signature whatever they change to.
    is_click_enabled: bool,
}

impl ScorePlayer {
    pub fn new(score: &Score, track: usize) -> ScorePlayer {
        ScorePlayer { output: None, error: None, playback: timeline(score, track), is_playing: false, speed_percent: SPEED_DEFAULT, position_ms: 0.0, is_click_enabled: false }
    }

    /// Starts over on another track: what was playing stops.
    pub fn set_track(&mut self, score: &Score, track: usize) {
        self.load(timeline(score, track));
    }

    /// Starts over on another playback: what was playing stops.
    pub fn load(&mut self, playback: Playback) {
        self.pause();
        self.playback = playback;
        self.position_ms = 0.0;
    }

    /// Plays from the beat `tick` ticks into the measure `index`.
    pub fn play_from(&mut self, index: usize, tick: u32) {
        self.pause();
        self.position_ms = self.playback.millis_of(index, tick);
        self.play();
    }

    pub fn toggle(&mut self) {
        if self.is_playing {
            self.pause();
        } else {
            self.play();
        }
    }

    fn toggle_click(&mut self) {
        self.is_click_enabled = !self.is_click_enabled;
        if let Some(output) = &self.output {
            output.set_score_click(self.is_click_enabled);
        }
    }

    pub fn is_playing(&self) -> bool {
        self.is_playing
    }

    /// Whether there is anything to hear: a track with no notes plays nothing, unless the drum machine is on.
    pub fn can_play(&self) -> bool {
        !self.playback.notes.is_empty() || !self.playback.hits.is_empty()
    }

    /// Where the cursor is, or `None` before the first play and after the last note.
    pub fn cursor(&self) -> Option<Cursor> {
        if self.is_playing || self.position_ms > 0.0 {
            self.playback.cursor_at(self.position_ms)
        } else {
            None
        }
    }

    fn frames_per_ms(&self, sample_rate: u32) -> f64 {
        sample_rate as f64 / 1000.0 / (self.speed_percent as f64 / 100.0)
    }

    fn play(&mut self) {
        if self.is_playing || !self.can_play() {
            return;
        }
        if self.output.is_none() {
            match AudioOutput::new() {
                Ok(output) => self.output = Some(output),
                Err(error) => {
                    self.error = Some(error);
                    return;
                }
            }
        }
        let Some(output) = &self.output else { return };
        self.error = None;
        let rate = output.sample_rate();
        let mut synth = Synth::new(&self.playback, rate, self.speed_percent as f64 / 100.0);
        synth.seek((self.position_ms * self.frames_per_ms(rate)) as u64);
        synth.click = self.is_click_enabled;
        output.play_score(synth);
        self.is_playing = true;
    }

    pub fn pause(&mut self) {
        if !self.is_playing {
            return;
        }
        if let Some(output) = &self.output {
            let frames = output.stop_score();
            self.position_ms = frames as f64 / self.frames_per_ms(output.sample_rate());
        }
        self.is_playing = false;
    }

    fn change_speed(&mut self, percent: u32) {
        let was_playing = self.is_playing;
        self.pause();
        self.speed_percent = percent.clamp(SPEED_MIN, SPEED_MAX);
        if was_playing {
            self.play();
        }
    }

    /// Takes the position from what the sound card has played, once a frame.
    pub fn update(&mut self) {
        if !self.is_playing {
            return;
        }
        let Some(output) = &self.output else { return };
        match output.score_progress() {
            Some((frames, false)) => self.position_ms = frames as f64 / self.frames_per_ms(output.sample_rate()),
            _ => {
                // Played out, or the device took it: the score starts again from its beginning.
                output.stop_score();
                self.is_playing = false;
                self.position_ms = 0.0;
            }
        }
    }

    pub fn show(&mut self, ui: &mut Ui, colors: &SongColors) {
        let label = if self.is_playing { "⏸ Pausar" } else { "▶ Reproducir" };
        if ui.add_enabled(self.can_play(), egui::Button::new(label)).on_hover_text("Toca la partitura con sonido").clicked() {
            self.toggle();
        }
        let speed = self.speed_percent;
        if ui.add_enabled(self.can_play(), egui::Button::new("−").small()).on_hover_text("Tocar más lento").clicked() {
            self.change_speed(speed.saturating_sub(SPEED_STEP));
        }
        ui.label(format!("{} %", self.speed_percent));
        if ui.add_enabled(self.can_play(), egui::Button::new("+").small()).on_hover_text("Tocar más rápido").clicked() {
            self.change_speed(speed + SPEED_STEP);
        }
        if ui.add_enabled(self.can_play(), egui::Button::new("♩ Metrónomo").selected(self.is_click_enabled)).on_hover_text("Marca el compás junto con la partitura, siguiendo sus cambios de tempo").clicked() {
            self.toggle_click();
        }
        if let Some(error) = &self.error {
            ui.colored_label(colors.muted, error);
        }
    }
}
