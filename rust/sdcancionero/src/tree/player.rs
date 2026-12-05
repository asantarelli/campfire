// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! What of the progression tree is being played: its bars laid out in time, and where among them the sound is.

use chordpro::progression::{Chord, Progression, RhythmStrike, BEATS};
use guitarpro::playback::{PlayedClick, PlayedMeasure, PlayedNote, Playback, Synth};

use crate::audio::AudioOutput;

/// How long a chord sounded on its own rings, and how long after one string the next is reached, in milliseconds.
const AUDITION_MS: f64 = 1400.0;
const AUDITION_ROLL_MS: f64 = 30.0;

/// A bar to be played: where it is in the song, and its chord, `None` for a silent one.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Bar {
    pub section: usize,
    pub step: usize,
    pub chord: Option<Chord>,
}

/// The bars of the sections named, in turn, each section as many times as it says where `with_repeats`.
pub fn bars_of(progression: &Progression, sections: &[usize], with_repeats: bool) -> Vec<Bar> {
    let mut bars = Vec::new();
    for &index in sections {
        let Some(section) = progression.sections.get(index) else {
            continue;
        };
        for _ in 0..if with_repeats { section.repeats } else { 1 } {
            for (step, held) in section.steps.iter().enumerate() {
                bars.extend(std::iter::repeat_n(Bar { section: index, step, chord: held.chord }, usize::from(held.bars)));
            }
        }
    }
    bars
}

fn beat_ms(tempo: u32) -> f64 {
    60_000.0 / f64::from(tempo.max(1))
}

/// `bars` laid out in time from the one at `first` and round again, `passes` times over, with a click on every beat.
fn playback_of(bars: &[Bar], first: usize, passes: usize, tempo: u32, sound: &mut dyn FnMut(&Bar) -> Vec<RhythmStrike>) -> Playback {
    let beat = beat_ms(tempo);
    let count = bars.len() * passes;
    let mut notes = Vec::new();
    for at in 0..count {
        let start = (at * BEATS) as f64;
        for strike in sound(&bars[(first + at) % bars.len()]) {
            notes.extend(strike.pitches.iter().map(|&pitch| PlayedNote { start_ms: (start + strike.beat) * beat, duration_ms: strike.length * beat, pitch, string: 1 }));
        }
    }
    notes.sort_by(|a, b| a.start_ms.total_cmp(&b.start_ms));
    Playback {
        notes,
        measures: vec![PlayedMeasure { index: 0, start_ms: 0.0, end_ms: (count * BEATS) as f64 * beat, bpm: tempo, length_ticks: 0 }],
        beats: Vec::new(),
        clicks: (0..count * BEATS).map(|index| PlayedClick { start_ms: index as f64 * beat, is_accent: index % BEATS == 0 }).collect(),
    }
}

/// The bar, counted from the one the run started on, and the eighth of it that sound `ms` into a run.
fn place_at(ms: f64, tempo: u32) -> (usize, usize) {
    let eighths = (ms / (beat_ms(tempo) / 2.0)).max(0.0) as usize;
    (eighths / (BEATS * 2), eighths % (BEATS * 2))
}

struct Run {
    bars: Vec<Bar>,
    first: usize,
    tempo: u32,
    is_song: bool,
}

/// The sound of the tree: a section or the whole song bar by bar, or a chord on its own.
#[derive(Default)]
pub struct Player {
    output: Option<AudioOutput>,
    pub error: Option<String>,
    run: Option<Run>,
}

/// Where a run is: the bar heard, the one after it and the eighth of the bar.
#[derive(Debug, Clone, Copy)]
pub struct Heard {
    pub bar: Bar,
    pub next: Bar,
    pub index: usize,
    pub eighth: usize,
    pub is_song: bool,
}

impl Player {
    fn ensure_output(&mut self) -> bool {
        if self.output.is_none() && self.error.is_none() {
            match AudioOutput::new() {
                Ok(output) => self.output = Some(output),
                Err(error) => self.error = Some(error),
            }
        }
        self.output.is_some()
    }

    pub fn is_playing(&self) -> bool {
        self.run.is_some()
    }

    pub fn stop(&mut self) {
        if self.run.take().is_some() {
            if let Some(output) = &self.output {
                output.stop_score();
            }
        }
    }

    /// Stops and lets go of the sound card.
    pub fn close(&mut self) {
        self.run = None;
        self.output = None;
        self.error = None;
    }

    #[allow(clippy::too_many_arguments)]
    pub fn play(&mut self, bars: Vec<Bar>, first: usize, passes: usize, tempo: u32, is_song: bool, has_click: bool, sound: &mut dyn FnMut(&Bar) -> Vec<RhythmStrike>) {
        self.run = None;
        if bars.is_empty() || !self.ensure_output() {
            return;
        }
        let playback = playback_of(&bars, first, passes, tempo, sound);
        if let Some(output) = &self.output {
            let mut synth = Synth::new(&playback, output.sample_rate(), 1.0);
            synth.click = has_click;
            output.play_score(synth);
            self.run = Some(Run { bars, first, tempo, is_song });
        }
    }

    /// What is being played, to go on with it at another tempo: its bars, the one reached and whether it is the song.
    pub fn resume(&mut self) -> Option<(Vec<Bar>, usize, bool)> {
        let heard = self.heard()?;
        self.run.as_ref().map(|run| (run.bars.clone(), heard.index, heard.is_song))
    }

    pub fn set_click(&self, has_click: bool) {
        if let Some(output) = &self.output {
            output.set_score_click(has_click);
        }
    }

    /// Sounds a chord once, its notes one after the other, unless something longer is playing.
    pub fn audition(&mut self, pitches: &[i32]) {
        if self.run.is_some() || !self.ensure_output() {
            return;
        }
        let notes = pitches.iter().enumerate().map(|(index, &pitch)| PlayedNote { start_ms: index as f64 * AUDITION_ROLL_MS, duration_ms: AUDITION_MS, pitch, string: 1 }).collect();
        let playback = Playback { notes, measures: vec![PlayedMeasure { index: 0, start_ms: 0.0, end_ms: AUDITION_MS, bpm: 60, length_ticks: 0 }], beats: Vec::new(), clicks: Vec::new() };
        if let Some(output) = &self.output {
            output.play_score(Synth::new(&playback, output.sample_rate(), 1.0));
        }
    }

    /// Where the run is, ending it once it has played out.
    pub fn heard(&mut self) -> Option<Heard> {
        let run = self.run.as_ref()?;
        let output = self.output.as_ref()?;
        match output.score_progress() {
            Some((frames, false)) => {
                let (bar, eighth) = place_at(frames as f64 * 1000.0 / f64::from(output.sample_rate()), run.tempo);
                let index = (run.first + bar) % run.bars.len();
                Some(Heard { bar: run.bars[index], next: run.bars[(index + 1) % run.bars.len()], index, eighth, is_song: run.is_song })
            }
            _ => {
                self.run = None;
                None
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use chordpro::progression::{Rhythm, Section, SectionKind};

    fn song() -> Progression {
        let mut section = Section::new(SectionKind::Verse);
        section.add(Some(Chord::new(0, "")));
        section.add(None);
        section.hold(0, 2);
        section.repeats = 2;
        Progression { sections: vec![section] }
    }

    #[test]
    fn the_song_plays_each_bar_a_step_holds_and_each_repeat() {
        let bars = bars_of(&song(), &[0], true);
        assert_eq!(bars.iter().map(|bar| bar.step).collect::<Vec<_>>(), [0, 0, 1, 0, 0, 1]);
        assert_eq!(bars_of(&song(), &[0], false).len(), 3);
    }

    #[test]
    fn a_run_starts_at_the_bar_asked_and_a_silent_bar_sounds_nothing() {
        let bars = bars_of(&song(), &[0], false);
        let playback = playback_of(&bars, 2, 1, 120, &mut |bar| bar.chord.map(|chord| Rhythm::Strum.bar(&chord.voicing())).unwrap_or_default());
        assert_eq!(playback.duration_ms(), 6000.0);
        assert_eq!(playback.notes[0].start_ms, 2000.0);
    }

    #[test]
    fn the_place_in_a_run_is_counted_in_bars_and_eighths() {
        assert_eq!(place_at(0.0, 120), (0, 0));
        assert_eq!(place_at(2600.0, 120), (1, 2));
    }
}
