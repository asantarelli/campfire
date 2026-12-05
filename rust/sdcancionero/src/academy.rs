// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The practice academy: finger exercises, scales and arpeggios walked a note at a time on the neck of the player's instrument, by
//! hand, at a tempo with the notes sounding, or as the player's own instrument is heard. The last two never run together, since the
//! microphone would hear the speaker. The exercises are `chordpro::exercises`.

use std::time::{Duration, Instant};

use chordpro::exercises::{self, ExerciseNote, FingerPattern, NoteFollower, ACADEMY_SCALES, ARPEGGIOS};
use eframe::egui::{self, Align2, Color32, FontId, RichText, Stroke, Ui};
use guitarpro::playback::{PlayedClick, PlayedMeasure, PlayedNote, Playback, Synth};
use instruments::metronome::TEMPO_RANGE;
use instruments::tuner::{self, Note};

use crate::audio::{AudioInput, AudioOutput};
use crate::settings::Settings;
use crate::theme::{self, SongColors};
use crate::tools::{chord_sheet, shown_note, Neck, ROOTS};

/// How many times over an exercise is laid out to be played, which is longer than anyone practices without a pause.
const PASSES: usize = 40;
const DEFAULT_TEMPO: u32 = 80;
/// How wide the exercise is when something stands beside it, which holds a neck of twelve frets whole, and how wide the window has
/// to be for that.
const MAIN_WIDTH: f32 = 720.0;
const SIDE_BY_SIDE_WIDTH: f32 = MAIN_WIDTH + 220.0;
const LISTENING_INTERVAL: Duration = Duration::from_millis(50);
/// A pitch less clear than this is no note.
const CLEAR_ENOUGH: f32 = 0.85;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Category {
    Fingers,
    Scales,
    Arpeggios,
}

/// An exercise of the academy: its category and what is picked in it, the key as a pitch class from 0 (C), and the fret the hand
/// starts at.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
struct Choice {
    category: Category,
    pattern: FingerPattern,
    scale: usize,
    arpeggio: usize,
    key: usize,
    fret: u8,
}

impl Default for Choice {
    fn default() -> Self {
        Choice { category: Category::Fingers, pattern: FingerPattern::Spider, scale: 0, arpeggio: 0, key: 0, fret: 1 }
    }
}

/// The exercise sounding: when each of its notes starts is its beat, counted from the note it was started on.
struct Run {
    first: usize,
    beat_ms: f64,
}

struct Listening {
    input: Result<AudioInput, String>,
    follower: NoteFollower,
    heard: Option<i32>,
    last_detection: Option<Instant>,
}

/// Where the academy was left, held while the tools are open: the exercise picked, how it is played, and the note reached.
pub struct Academy {
    choice: Choice,
    step: usize,
    tempo: u32,
    has_click: bool,
    output: Option<AudioOutput>,
    output_error: Option<String>,
    run: Option<Run>,
    listening: Option<Listening>,
}

impl Default for Academy {
    fn default() -> Self {
        Academy { choice: Choice::default(), step: 0, tempo: DEFAULT_TEMPO, has_click: false, output: None, output_error: None, run: None, listening: None }
    }
}

/// The frets the hand can start `choice` at: an exercise of the fingers needs a fret for the first of them, a position may begin open.
fn frets(choice: &Choice, strings: usize) -> (u8, u8) {
    if choice.category == Category::Fingers {
        (1, exercises::highest_base_fret(choice.pattern, strings))
    } else {
        (0, exercises::highest_position())
    }
}

/// The notes of `choice` on `open_strings`, the player's strings from the highest, as the rows of a neck are.
fn notes_of(choice: &Choice, open_strings: &[i32]) -> Vec<ExerciseNote> {
    let (lowest, highest) = frets(choice, open_strings.len());
    let fret = choice.fret.clamp(lowest, highest);
    match choice.category {
        Category::Fingers => exercises::finger_exercise(choice.pattern, open_strings, fret),
        Category::Scales => exercises::position_exercise(ACADEMY_SCALES[choice.scale].intervals, choice.key as i32, open_strings, fret),
        Category::Arpeggios => exercises::position_exercise(ARPEGGIOS[choice.arpeggio].intervals, choice.key as i32, open_strings, fret),
    }
}

/// The notes laid out in time to be played, a note a beat, from the one at `first` and round again, with a click on every beat.
fn sequence(pitches: &[i32], first: usize, tempo: u32, passes: usize) -> Playback {
    let beat_ms = 60_000.0 / f64::from(tempo.max(1));
    let count = pitches.len() * passes;
    let start = |index: usize| index as f64 * beat_ms;
    Playback {
        notes: (0..count).map(|index| PlayedNote { start_ms: start(index), duration_ms: beat_ms, pitch: pitches[(first + index) % pitches.len()], string: 1 }).collect(),
        measures: vec![PlayedMeasure { index: 0, start_ms: 0.0, end_ms: start(count), bpm: tempo, length_ticks: 0 }],
        beats: Vec::new(),
        clicks: (0..count).map(|index| PlayedClick { start_ms: start(index), is_accent: index % 4 == 0 }).collect(),
    }
}

/// The note sounding `ms` into a run that started on the note at `first`, of `count` notes.
fn step_at(ms: f64, beat_ms: f64, first: usize, count: usize) -> usize {
    (first + (ms / beat_ms) as usize) % count.max(1)
}

/// A MIDI note as the player reads it, with its octave.
fn note_name(pitch: i32, settings: &Settings) -> String {
    let name = shown_note(ROOTS[pitch.rem_euclid(12) as usize], settings.notation, settings.accidental_signs);
    format!("{name}{}", pitch.div_euclid(12) - 1)
}

impl Academy {
    /// Falls silent and closes the microphone, which never outlive the screen.
    pub fn leave(&mut self) {
        self.run = None;
        self.listening = None;
        self.output = None;
        self.output_error = None;
    }

    fn ensure_output(&mut self) -> bool {
        if self.output.is_none() && self.output_error.is_none() {
            match AudioOutput::new() {
                Ok(output) => self.output = Some(output),
                Err(error) => self.output_error = Some(error),
            }
        }
        self.output.is_some()
    }

    fn stop(&mut self) {
        self.run = None;
        if let Some(output) = &self.output {
            output.stop_score();
        }
    }

    /// Plays the exercise from the note reached.
    fn play(&mut self, notes: &[ExerciseNote]) {
        self.listening = None;
        if !self.ensure_output() {
            return;
        }
        let pitches: Vec<i32> = notes.iter().map(|note| note.pitch).collect();
        let playback = sequence(&pitches, self.step, self.tempo, PASSES);
        if let Some(output) = &self.output {
            let mut synth = Synth::new(&playback, output.sample_rate(), 1.0);
            synth.click = self.has_click;
            output.play_score(synth);
            self.run = Some(Run { first: self.step, beat_ms: 60_000.0 / f64::from(self.tempo) });
        }
    }

    /// Sounds one note on its own.
    fn audition(&mut self, pitch: i32) {
        if !self.ensure_output() {
            return;
        }
        if let Some(output) = &self.output {
            output.play_score(Synth::new(&sequence(&[pitch], 0, DEFAULT_TEMPO, 1), output.sample_rate(), 1.0));
        }
    }

    /// Goes to the note at `index`, which is heard unless the microphone is open.
    fn go_to(&mut self, index: usize, notes: &[ExerciseNote]) {
        self.stop();
        self.step = index % notes.len();
        if self.listening.is_none() {
            self.audition(notes[self.step].pitch);
        }
    }

    /// Moves the note reached along with what sounds.
    fn follow_run(&mut self, count: usize) {
        let Some(run) = &self.run else {
            return;
        };
        let progress = self.output.as_ref().and_then(|output| output.score_progress().map(|(frames, is_finished)| (frames as f64 * 1000.0 / f64::from(output.sample_rate()), is_finished)));
        match progress {
            Some((ms, false)) => self.step = step_at(ms, run.beat_ms, run.first, count),
            _ => self.run = None,
        }
    }

    /// Listens for the note asked for, and moves on when it is played.
    fn listen(&mut self, notes: &[ExerciseNote], reference_pitch: f32) {
        // What the academy sounds itself is not the player.
        let is_sounding = self.output.as_ref().and_then(AudioOutput::score_progress).is_some_and(|(_, is_finished)| !is_finished);
        let Some(listening) = &mut self.listening else {
            return;
        };
        let now = Instant::now();
        if is_sounding || listening.last_detection.is_some_and(|last| now.duration_since(last) < LISTENING_INTERVAL) {
            return;
        }
        listening.last_detection = Some(now);
        let Ok(input) = &listening.input else {
            return;
        };
        let samples = input.latest(tuner::window_length(input.sample_rate()));
        listening.heard = tuner::detect_pitch(&samples, input.sample_rate()).filter(|pitch| pitch.clarity > CLEAR_ENOUGH).map(|pitch| Note::of(pitch.frequency, reference_pitch).midi);
        if listening.follower.hear(listening.heard, notes[self.step].pitch) {
            self.step = (self.step + 1) % notes.len();
        }
    }

    pub fn show(&mut self, ui: &mut Ui, settings: &Settings, colors: &SongColors, reference_pitch: f32) {
        // The tuning lists the strings from the lowest, and a neck is drawn from the highest.
        let strings: Vec<i32> = settings.instrument.tuning().strings.iter().rev().copied().collect();
        egui::ScrollArea::vertical().auto_shrink([false, false]).show(ui, |ui| {
            let before = self.choice;
            self.pickers(ui, settings, strings.len());
            let notes = notes_of(&self.choice, &strings);
            if notes.is_empty() {
                return;
            }
            // Another exercise starts from its first note, in silence.
            if self.choice != before {
                self.stop();
                self.step = 0;
            }
            self.step %= notes.len();
            self.follow_run(notes.len());
            self.listen(&notes, reference_pitch);
            ui.add_space(8.0);
            // The chord an arpeggio spells goes beside the exercise where the window has the room, and else under it.
            let is_arpeggio = self.choice.category == Category::Arpeggios;
            if is_arpeggio && ui.available_width() >= SIDE_BY_SIDE_WIDTH {
                ui.horizontal_top(|ui| {
                    ui.vertical(|ui| {
                        ui.set_width(MAIN_WIDTH);
                        self.practice(ui, &notes, settings, colors);
                    });
                    ui.add_space(16.0);
                    ui.vertical(|ui| self.chord(ui, settings, colors));
                });
            } else {
                self.practice(ui, &notes, settings, colors);
                if is_arpeggio {
                    ui.add_space(12.0);
                    self.chord(ui, settings, colors);
                }
            }
        });
        if self.run.is_some() || self.listening.is_some() {
            ui.ctx().request_repaint_after(Duration::from_millis(30));
        }
    }

    /// The exercise being played: its note on the neck, the ways through it and all its notes.
    fn practice(&mut self, ui: &mut Ui, notes: &[ExerciseNote], settings: &Settings, colors: &SongColors) {
        self.neck(ui, notes, settings, colors);
        ui.add_space(6.0);
        self.transport(ui, notes, settings, colors);
        ui.add_space(8.0);
        self.strip(ui, notes, settings);
    }

    /// The chord of the arpeggio, drawn on the player's instrument; a string pressed on it is heard.
    fn chord(&mut self, ui: &mut Ui, settings: &Settings, colors: &SongColors) {
        let name = format!("{}{}", ROOTS[self.choice.key], ARPEGGIOS[self.choice.arpeggio].suffix);
        let Some(frequency) = chord_sheet(ui, &name, settings, colors, 1, 1.2, &[]) else {
            return;
        };
        if self.listening.is_none() {
            self.stop();
            self.audition(Note::of(frequency, tuner::DEFAULT_REFERENCE_PITCH).midi);
        }
    }

    /// What is practiced: the kind of exercise, which one of it, its key and the fret it starts at.
    fn pickers(&mut self, ui: &mut Ui, settings: &Settings, strings: usize) {
        ui.horizontal_wrapped(|ui| {
            for (category, label) in [(Category::Fingers, "Digitación"), (Category::Scales, "Escalas"), (Category::Arpeggios, "Arpegios")] {
                ui.selectable_value(&mut self.choice.category, category, label);
            }
        });
        ui.horizontal_wrapped(|ui| {
            match self.choice.category {
                Category::Fingers => {
                    ui.label("Ejercicio");
                    egui::ComboBox::from_id_salt("academy_pattern").selected_text(self.choice.pattern.name()).show_ui(ui, |ui| {
                        for pattern in FingerPattern::ALL {
                            ui.selectable_value(&mut self.choice.pattern, pattern, pattern.name());
                        }
                    });
                }
                Category::Scales => {
                    ui.label("Escala");
                    egui::ComboBox::from_id_salt("academy_scale").selected_text(ACADEMY_SCALES[self.choice.scale].name).show_ui(ui, |ui| {
                        for (index, scale) in ACADEMY_SCALES.iter().enumerate() {
                            ui.selectable_value(&mut self.choice.scale, index, scale.name);
                        }
                    });
                }
                Category::Arpeggios => {
                    ui.label("Arpegio");
                    egui::ComboBox::from_id_salt("academy_arpeggio").selected_text(ARPEGGIOS[self.choice.arpeggio].name).show_ui(ui, |ui| {
                        for (index, arpeggio) in ARPEGGIOS.iter().enumerate() {
                            ui.selectable_value(&mut self.choice.arpeggio, index, arpeggio.name);
                        }
                    });
                }
            }
            if self.choice.category != Category::Fingers {
                ui.label("Nota");
                let name = |index: usize| shown_note(ROOTS[index], settings.notation, settings.accidental_signs);
                egui::ComboBox::from_id_salt("academy_key").selected_text(name(self.choice.key)).show_ui(ui, |ui| {
                    for index in 0..ROOTS.len() {
                        ui.selectable_value(&mut self.choice.key, index, name(index));
                    }
                });
            }
            let (lowest, highest) = frets(&self.choice, strings);
            self.choice.fret = self.choice.fret.clamp(lowest, highest);
            ui.label("Traste");
            if ui.add_enabled(self.choice.fret > lowest, egui::Button::new("−")).on_hover_text("Posición más baja").clicked() {
                self.choice.fret -= 1;
            }
            ui.label(RichText::new(self.choice.fret.to_string()).strong());
            if ui.add_enabled(self.choice.fret < highest, egui::Button::new("+")).on_hover_text("Posición más alta").clicked() {
                self.choice.fret += 1;
            }
        });
    }

    /// The note to play on the neck, with the one after it, and where it is said in words.
    fn neck(&mut self, ui: &mut Ui, notes: &[ExerciseNote], settings: &Settings, colors: &SongColors) {
        let note = notes[self.step];
        let next = notes[(self.step + 1) % notes.len()];
        let strings = settings.instrument.tuning().strings.len();
        egui::ScrollArea::horizontal().id_salt("academy_neck").show(ui, |ui| {
            let neck = Neck::show(ui, strings, colors);
            let painter = ui.painter();
            let label = |center, finger: u8, color| {
                painter.text(center, Align2::CENTER_CENTER, finger.to_string(), FontId::new(13.0, theme::bold()), color);
            };
            if (next.row, next.fret) != (note.row, note.fret) {
                let center = neck.dot(next.row, next.fret);
                painter.circle_filled(center, 11.0, ui.visuals().panel_fill);
                painter.circle_stroke(center, 11.0, Stroke::new(2.0, theme::PURPLE));
                label(center, next.finger, colors.text);
            }
            let center = neck.dot(note.row, note.fret);
            painter.circle_filled(center, 13.0, theme::ORANGE);
            label(center, note.finger, Color32::WHITE);
        });
        let name = note_name(note.pitch, settings);
        let said = if note.fret == 0 { format!("Cuerda {} al aire: {name}", note.row + 1) } else { format!("Cuerda {}, traste {}, dedo {}: {name}", note.row + 1, note.fret, note.finger) };
        ui.label(RichText::new(said).size(18.0).strong());
        ui.label(RichText::new(format!("Nota {} de {}", self.step + 1, notes.len())).color(colors.muted));
    }

    /// The ways through the exercise: by hand, at a tempo, or by ear.
    fn transport(&mut self, ui: &mut Ui, notes: &[ExerciseNote], settings: &Settings, colors: &SongColors) {
        ui.horizontal_wrapped(|ui| {
            if ui.button(RichText::new("◀ Anterior").size(16.0)).on_hover_text("Nota anterior").clicked() {
                self.go_to(self.step + notes.len() - 1, notes);
            }
            let is_playing = self.run.is_some();
            if ui.add_sized([110.0, 30.0], egui::Button::new(RichText::new(if is_playing { "Detener" } else { "Tocar" }).size(16.0)).selected(is_playing)).clicked() {
                if is_playing {
                    self.stop();
                } else {
                    self.play(notes);
                }
            }
            if ui.button(RichText::new("Siguiente ▶").size(16.0)).on_hover_text("Nota siguiente").clicked() {
                self.go_to(self.step + 1, notes);
            }
        });
        let mut is_tempo_changed = false;
        ui.horizontal_wrapped(|ui| {
            ui.label("Tempo");
            is_tempo_changed = ui.add(egui::Slider::new(&mut self.tempo, TEMPO_RANGE).suffix(" bpm")).changed();
            if ui.checkbox(&mut self.has_click, "Clic").changed() {
                if let Some(output) = &self.output {
                    output.set_score_click(self.has_click);
                }
            }
        });
        // Another tempo while playing goes on playing, from the note reached.
        if is_tempo_changed && self.run.is_some() {
            self.play(notes);
        }
        ui.horizontal_wrapped(|ui| {
            let mut is_listening = self.listening.is_some();
            if ui.checkbox(&mut is_listening, "Escuchar mi instrumento").changed() {
                self.stop();
                self.listening = is_listening.then(|| Listening { input: AudioInput::new(), follower: NoteFollower::default(), heard: None, last_detection: None });
            }
            match self.listening.as_ref().map(|listening| (&listening.input, listening.heard)) {
                Some((Err(error), _)) => {
                    ui.colored_label(Color32::from_rgb(0xE5, 0x57, 0x57), error);
                }
                Some((Ok(_), Some(heard))) => {
                    ui.label(RichText::new(format!("Se oye: {}", note_name(heard, settings))).color(colors.chord));
                }
                Some((Ok(_), None)) => {
                    ui.label(RichText::new("Tocá la nota marcada y el ejercicio avanza.").color(colors.muted));
                }
                None => {}
            }
        });
        if let Some(error) = &self.output_error {
            ui.colored_label(Color32::from_rgb(0xE5, 0x57, 0x57), error);
        }
    }

    /// Every note of the exercise by name, for going straight to one.
    fn strip(&mut self, ui: &mut Ui, notes: &[ExerciseNote], settings: &Settings) {
        ui.horizontal_wrapped(|ui| {
            for (index, note) in notes.iter().enumerate() {
                if ui.selectable_label(index == self.step, note_name(note.pitch, settings)).clicked() {
                    self.go_to(index, notes);
                }
            }
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const GUITAR: [i32; 6] = [64, 59, 55, 50, 45, 40];

    #[test]
    fn a_fret_outside_the_exercise_is_held_inside_it() {
        let choice = Choice { fret: 0, ..Choice::default() };
        assert_eq!(notes_of(&choice, &GUITAR)[0].fret, 1);
    }

    #[test]
    fn a_scale_is_walked_in_the_key_picked() {
        let choice = Choice { category: Category::Scales, key: 7, fret: 0, ..Choice::default() };
        let notes = notes_of(&choice, &GUITAR);
        assert!(notes.iter().any(|note| note.pitch % 12 == 6), "G major has its F sharp");
        assert!(notes.iter().all(|note| note.pitch % 12 != 5));
    }

    #[test]
    fn a_run_sounds_a_note_a_beat_from_the_note_reached_and_comes_round() {
        let playback = sequence(&[40, 41, 42], 2, 120, 2);
        assert_eq!(playback.notes.iter().map(|note| note.pitch).collect::<Vec<_>>(), [42, 40, 41, 42, 40, 41]);
        assert_eq!(playback.notes[1].start_ms, 500.0);
        assert_eq!(playback.duration_ms(), 3000.0);
        assert_eq!(step_at(0.0, 500.0, 2, 3), 2);
        assert_eq!(step_at(1100.0, 500.0, 2, 3), 1);
    }
}
