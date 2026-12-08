// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The progression tree: a song built branch by branch or drawn up at random, each chord drawn on the player's instrument, heard with
//! the rhythm of its section, shown as tablature, and made into a song of the library. The rules of the tree are
//! `chordpro::progression`'s, the condition on what it may show at first included.
//!
//! **What is shown is what sounds**: playback and auditions use the notes of the shape drawn for each chord.

mod draw;
mod player;
mod screen;
mod shapes;

use chordpro::progression::{Form, Level, Progression, Section, SectionKind, Style, MAX_SECTIONS};
use chordpro::training::Rng;

use player::Player;
use shapes::Shapes;

const HISTORY_SIZE: usize = 50;
const DEFAULT_TEMPO: u32 = 90;
/// The keys a random one is picked from: those of C, D, E, F, G, A and B.
const NATURAL_ROOTS: [i32; 7] = [0, 2, 4, 5, 7, 9, 11];
/// A, E and D minor; C, G and D major.
const EASY_MINOR_ROOTS: [i32; 3] = [9, 4, 2];
const EASY_MAJOR_ROOTS: [i32; 3] = [0, 7, 2];
const ATTEMPTS: usize = 5;

/// What a random song is asked to be; what is left open is picked as it is drawn up.
#[derive(Debug, Clone, Copy, PartialEq)]
struct RandomOptions {
    style: Option<Style>,
    key: Option<i32>,
    form: Form,
    level: Level,
}

impl Default for RandomOptions {
    fn default() -> Self {
        RandomOptions { style: None, key: None, form: Form::Full, level: Level::Intermediate }
    }
}

/// The tree as it stands: the song being built, the section and the step looked at, and what it was before each change. It starts with
/// no chord in it, and is held for as long as the app runs.
pub struct Tree {
    progression: Progression,
    history: Vec<Progression>,
    section: usize,
    /// The step whose controls are shown, the last one where `None`.
    selected: Option<usize>,
    key: usize,
    is_minor_start: bool,
    tempo: u32,
    /// Whether the section looked at shows its tablature, and the song made of the progression carries it.
    is_tab_shown: bool,
    has_click: bool,
    random: RandomOptions,
    is_asking_random: bool,
    shapes: Shapes,
    player: Player,
    /// The text of the song asked to be made, until the window takes it.
    created: Option<String>,
    /// The score asked to be taken to the tablature editor, until the tools take it.
    brought: Option<guitarpro::model::Score>,
}

impl Default for Tree {
    fn default() -> Self {
        Tree {
            progression: Progression::default(),
            history: Vec::new(),
            section: 0,
            selected: None,
            key: 0,
            is_minor_start: true,
            tempo: DEFAULT_TEMPO,
            is_tab_shown: true,
            has_click: false,
            random: RandomOptions::default(),
            is_asking_random: false,
            shapes: Shapes::default(),
            player: Player::default(),
            created: None,
            brought: None,
        }
    }
}

impl Tree {
    /// Falls silent, which is what leaving the screen does.
    pub fn leave(&mut self) {
        self.player.close();
        self.is_asking_random = false;
    }

    /// The song asked to be made of the progression, once.
    pub fn take_created(&mut self) -> Option<String> {
        self.created.take()
    }

    /// The score asked to be taken to the tablature editor, once.
    pub fn take_brought(&mut self) -> Option<guitarpro::model::Score> {
        self.brought.take()
    }

    fn current(&self) -> &Section {
        &self.progression.sections[self.section]
    }

    fn select_section(&mut self, index: usize) {
        if index < self.progression.sections.len() && index != self.section {
            self.section = index;
            self.selected = None;
        }
    }

    /// Puts `next` in the song's place, which an undo takes back, and stops what plays.
    fn replace(&mut self, next: Progression, section: usize) {
        if next == self.progression {
            return;
        }
        self.player.stop();
        self.history.push(std::mem::replace(&mut self.progression, next));
        if self.history.len() > HISTORY_SIZE {
            self.history.remove(0);
        }
        self.section = section.min(self.progression.sections.len() - 1);
        self.selected = None;
    }

    /// Changes the section looked at, keeping the step selected where the section is as long as it was.
    fn change_section(&mut self, change: impl FnOnce(&mut Section)) {
        let mut next = self.progression.clone();
        change(&mut next.sections[self.section]);
        let is_as_long = next.sections[self.section].steps.len() == self.current().steps.len();
        let selected = self.selected;
        self.replace(next, self.section);
        if is_as_long {
            self.selected = selected;
        }
    }

    fn add_section(&mut self, kind: SectionKind) {
        if self.progression.sections.len() < MAX_SECTIONS {
            let mut next = self.progression.clone();
            next.sections.push(Section::new(kind));
            let last = next.sections.len() - 1;
            self.replace(next, last);
        }
    }

    fn duplicate_section(&mut self) {
        let mut next = self.progression.clone();
        next.duplicate(self.section);
        self.replace(next, self.section + 1);
    }

    /// Takes the section looked at out of the song; the last one left is emptied instead.
    fn remove_section(&mut self) {
        let mut next = self.progression.clone();
        next.sections.remove(self.section);
        if next.sections.is_empty() {
            next = Progression::default();
        }
        self.replace(next, self.section.saturating_sub(1));
    }

    fn undo(&mut self) {
        let Some(previous) = self.history.pop() else {
            return;
        };
        self.player.stop();
        self.progression = previous;
        self.section = self.section.min(self.progression.sections.len() - 1);
        self.selected = None;
    }

    /// Draws a whole song up as the options ask, whatever they leave open picked by `rng`; an undo takes it back.
    fn generate(&mut self, rng: &mut Rng) {
        let options = self.random;
        let style = options.style.unwrap_or_else(|| Style::ALL[rng.below(Style::ALL.len())]);
        // A beginner's key left to chance is one whose chords are mostly open ones.
        let roots: &[i32] = match options.level {
            Level::Beginner if style.is_minor() => &EASY_MINOR_ROOTS,
            Level::Beginner => &EASY_MAJOR_ROOTS,
            _ => &NATURAL_ROOTS,
        };
        let key = options.key.unwrap_or_else(|| roots[rng.below(roots.len())]);
        let mut song = chordpro::progression::song(style, key, options.form, options.level, rng);
        // Drawing the song already there up again would look like nothing happened.
        for _ in 0..ATTEMPTS {
            if song == self.progression {
                song = chordpro::progression::song(style, key, options.form, options.level, rng);
            }
        }
        self.replace(song, 0);
        self.tempo = style.tempo();
        self.key = key as usize;
        self.is_minor_start = style.is_minor();
    }
}

/// A section as it is called: its kind and which one of that kind it is.
fn section_name(progression: &Progression, index: usize) -> String {
    format!("{} {}", kind_name(progression.sections[index].kind), progression.number_of(index))
}

fn kind_name(kind: SectionKind) -> &'static str {
    match kind {
        SectionKind::Intro => "Intro",
        SectionKind::Verse => "Verso",
        SectionKind::Chorus => "Coro",
        SectionKind::Bridge => "Puente",
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use chordpro::progression::Chord;

    #[test]
    fn a_change_is_taken_back_by_an_undo() {
        let mut tree = Tree::default();
        tree.change_section(|section| section.add(Some(Chord::new(9, "m"))));
        assert!(!tree.progression.is_empty());
        tree.undo();
        assert!(tree.progression.is_empty());
    }

    #[test]
    fn the_last_section_is_emptied_rather_than_removed() {
        let mut tree = Tree::default();
        tree.change_section(|section| section.add(Some(Chord::new(9, "m"))));
        tree.remove_section();
        assert_eq!(tree.progression, Progression::default());
    }

    #[test]
    fn a_random_song_takes_the_tempo_of_its_style_in_a_natural_key() {
        let mut tree = Tree::default();
        tree.generate(&mut Rng::new(12345));
        assert!(!tree.progression.is_empty());
        assert!(NATURAL_ROOTS.contains(&(tree.key as i32)));
        assert!(Style::ALL.iter().any(|style| style.tempo() == tree.tempo));
    }
}
