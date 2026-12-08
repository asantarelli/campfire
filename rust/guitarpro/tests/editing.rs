// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

use guitarpro::editing::{measure_loop, new_score, EditCursor, NoteTechnique, ScoreEditing, MAX_TRACKS};
use guitarpro::model::{BeatStatus, Duration, NoteKind};
use guitarpro::playback::{timeline, timeline_of};

const GUITAR: [i32; 6] = [64, 59, 55, 50, 45, 40];
const BASS: [i32; 4] = [43, 38, 33, 28];

fn quarters() -> ScoreEditing {
    let mut editing = ScoreEditing::new(new_score("Guitar", &GUITAR));
    editing.lasting(Duration::new(4));
    editing
}

fn ticks(editing: &ScoreEditing, measure: usize) -> u32 {
    editing.written().measures[measure].voices[0].iter().map(|beat| beat.duration.ticks()).sum()
}

#[test]
fn a_measure_stays_full_whatever_the_figures_are_changed_to() {
    let mut editing = quarters();
    for value in [1, 2, 4, 8, 16] {
        editing.lasting(Duration::new(value));
        assert_eq!(ticks(&editing, 0), 3840);
    }
    editing.lasting(Duration { is_dotted: true, ..Duration::new(1) });
    assert_eq!(editing.beat().duration, Duration::new(16), "a figure the measure has no room for is refused");
}

#[test]
fn a_run_of_notes_of_one_figure_is_written_without_picking_it_again_and_adds_measures() {
    let mut editing = quarters();
    for _ in 0..5 {
        editing.write(1);
        editing.right();
    }
    assert_eq!(editing.score().headers.len(), 2);
    assert_eq!(editing.cursor(), EditCursor { measure: 1, beat: 1, string: 1 });
    assert_eq!(editing.beat().duration, Duration::new(4));
    assert_eq!(editing.score().headers[1].start, 960 + 3840);
}

#[test]
fn writing_replaces_the_note_of_the_string_and_erasing_the_last_one_leaves_a_rest() {
    let mut editing = quarters();
    editing.write(3);
    editing.write(5);
    assert_eq!(editing.beat().notes.len(), 1);
    assert_eq!(editing.beat().notes[0].fret, 5);
    editing.write(99);
    assert_eq!(editing.beat().notes[0].fret, 5);
    editing.erase();
    assert_eq!(editing.beat().status, BeatStatus::Rest);
}

#[test]
fn undo_and_redo_go_back_and_forth_between_the_changes() {
    let mut editing = quarters();
    editing.write(3);
    let written = editing.score().clone();
    editing.undo();
    assert_eq!(editing.beat().status, BeatStatus::Rest);
    assert!(editing.can_redo());
    editing.redo();
    assert_eq!(editing.score(), &written);
    editing.write(3);
    editing.undo();
    assert_eq!(editing.beat().status, BeatStatus::Rest, "writing what is there changes nothing");
}

#[test]
fn a_new_signature_keeps_what_fits() {
    let mut editing = quarters();
    for _ in 0..4 {
        editing.write(1);
        editing.right();
    }
    editing.at(EditCursor::default());
    editing.signature(3, 4);
    assert_eq!(ticks(&editing, 0), 2880);
    assert_eq!(ticks(&editing, 1), 2880);
}

#[test]
fn tracks_share_the_measures_and_each_has_its_own_notes() {
    let mut editing = quarters();
    editing.write(3);
    editing.add_track("Bass", &BASS);
    assert_eq!(editing.track(), 1);
    editing.add_measure();
    assert!(editing.score().tracks.iter().all(|track| track.measures.len() == 2));
    editing.on_track(0);
    assert_eq!(editing.written().name, "Guitar");
    editing.on_track(1);
    editing.remove_track();
    editing.remove_track();
    assert_eq!(editing.score().tracks.len(), 1);
    for _ in 0..20 {
        editing.add_track("More", &BASS);
    }
    assert_eq!(editing.score().tracks.len(), MAX_TRACKS);
}

#[test]
fn the_tracks_heard_sound_together_and_the_cursor_follows_the_written_one() {
    let mut editing = quarters();
    editing.write(3);
    editing.add_track("Bass", &BASS);
    editing.write(5);
    let both = timeline_of(editing.score(), 1, &[0, 1]);
    assert_eq!(both.notes.iter().map(|note| note.pitch).collect::<Vec<_>>(), vec![67, 48]);
    assert_eq!(both.beats.len(), 1);
    assert_eq!(timeline(editing.score(), 0).notes.len(), 1);
}

#[test]
fn a_measure_practiced_is_a_score_of_its_own_played_over() {
    let mut editing = quarters();
    editing.write(1);
    editing.add_measure();
    let looped = measure_loop(editing.score(), 1, 4);
    assert_eq!(looped.headers.len(), 1);
    assert_eq!(timeline(&looped, 0).measures.len(), 4);
}

fn four_notes() -> ScoreEditing {
    let mut editing = ScoreEditing::new(new_score("Guitarra", &[64, 59, 55, 50, 45, 40]));
    editing.lasting(Duration::new(4));
    for fret in 1..=4 {
        editing.write(fret);
        if fret < 4 {
            editing.right();
        }
    }
    editing.at(EditCursor { measure: 0, beat: 0, string: 1 });
    editing
}

fn frets(editing: &ScoreEditing, measure: usize) -> Vec<Option<i32>> {
    editing.score().tracks[0].measures[measure].voices[0].iter().map(|beat| beat.notes.first().map(|note| note.fret)).collect()
}

#[test]
fn an_insertion_leaves_a_rest_at_the_cursor_and_moves_what_follows_into_a_new_measure() {
    let mut editing = four_notes();
    editing.insert();
    assert_eq!(frets(&editing, 0), vec![None, Some(1), Some(2), Some(3)]);
    assert_eq!(frets(&editing, 1)[0], Some(4));
    assert_eq!(editing.score().headers.len(), 2);
}

#[test]
fn a_repeat_is_opened_and_closed_on_measures() {
    let mut editing = four_notes();
    editing.add_measure();
    editing.at(EditCursor { measure: 0, beat: 0, string: 1 });
    editing.toggle_repeat_open();
    editing.at(EditCursor { measure: 1, beat: 0, string: 1 });
    editing.repeat_close(3);
    assert!(editing.score().headers[0].is_repeat_open);
    assert_eq!(editing.score().headers[1].repeat_close, 3);
    editing.repeat_close(0);
    assert_eq!(editing.score().headers[1].repeat_close, -1);
}

#[test]
fn a_technique_takes_a_note_and_a_tie_writes_the_note_it_holds_and_follows_its_fret() {
    let mut editing = ScoreEditing::new(new_score("Guitar", &GUITAR));
    assert!(!editing.can_apply(NoteTechnique::Vibrato));
    editing.write(5);
    assert!(!editing.can_apply(NoteTechnique::Tie));
    editing.toggle(NoteTechnique::Vibrato);
    assert!(editing.has(NoteTechnique::Vibrato));
    editing.right();
    editing.toggle(NoteTechnique::Tie);
    assert_eq!(editing.note().map(|note| (note.kind, note.fret)), Some((NoteKind::Tie, 5)));
    editing.left();
    editing.write(7);
    assert!(editing.has(NoteTechnique::Vibrato));
    editing.right();
    assert_eq!(editing.note().map(|note| (note.kind, note.fret)), Some((NoteKind::Tie, 7)));
    editing.left();
    editing.erase();
    editing.right();
    assert_eq!(editing.note().map(|note| note.kind), Some(NoteKind::Normal));
}

#[test]
fn a_slide_and_a_hammer_on_and_let_ring_and_palm_mute_take_each_others_place() {
    let mut editing = ScoreEditing::new(new_score("Guitar", &GUITAR));
    editing.write(3);
    editing.toggle(NoteTechnique::Hammer);
    editing.toggle(NoteTechnique::Slide);
    assert!(editing.has(NoteTechnique::Slide) && !editing.has(NoteTechnique::Hammer));
    editing.toggle(NoteTechnique::LetRing);
    editing.toggle(NoteTechnique::PalmMute);
    assert!(editing.has(NoteTechnique::PalmMute) && !editing.has(NoteTechnique::LetRing));
}

#[test]
fn every_technique_and_the_words_are_in_the_file_written() {
    let mut editing = ScoreEditing::new(new_score("Guitar", &GUITAR));
    editing.text("  Hay una casa  ");
    for (index, technique) in NoteTechnique::ALL.into_iter().enumerate().skip(1) {
        editing.write(index as i32);
        editing.toggle(technique);
        editing.right();
    }
    editing.toggle(NoteTechnique::Tie);
    let file = guitarpro::writer::write(editing.score()).expect("a file");
    let read = guitarpro::read(&file).expect("the file written");
    assert_eq!(read.tracks[0].measures.iter().map(|measure| &measure.voices[0]).collect::<Vec<_>>(), editing.score().tracks[0].measures.iter().map(|measure| &measure.voices[0]).collect::<Vec<_>>());
    assert_eq!(read.tracks[0].measures[0].voices[0][0].text.as_deref(), Some("Hay una casa"));
}
