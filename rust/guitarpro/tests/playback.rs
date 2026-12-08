// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

use guitarpro::model::{Beat, BeatStatus, Duration, Measure, MeasureHeader, Note, NoteEffects, NoteKind, Score, Slide, Track, TrackSound, QUARTER_TICKS};
use guitarpro::playback::{play_order, timeline, timeline_with, Drum, DrumRhythm, Muting, PitchPoint, PlayedHit, PlayedMeasure, PlayedNote, Playback, Synth};

const RATE: u32 = 48_000;

fn header(start: u32, open: bool, close: i32, endings: u8) -> MeasureHeader {
    MeasureHeader {
        numerator: 4,
        denominator: 4,
        is_repeat_open: open,
        repeat_close: close,
        repeat_alternative: endings,
        marker: None,
        key_change: None,
        has_double_bar: false,
        start,
    }
}

fn plain(start: u32) -> MeasureHeader {
    header(start, false, -1, 0)
}

fn note(string: u8, fret: i32, kind: NoteKind) -> Note {
    Note { string, fret, kind, effects: NoteEffects::default() }
}

fn beat(start: u32, notes: Vec<Note>, tempo: Option<i32>) -> Beat {
    let status = if notes.is_empty() { BeatStatus::Rest } else { BeatStatus::Normal };
    Beat { start, duration: Duration::new(4), status, notes, text: None, chord: None, chord_shape: None, tempo, stroke: None }
}

/// A measure of four quarter notes on the first string; the ones in `changes` carry a tempo.
fn measure(start: u32, fret: i32, changes: &[(usize, i32)]) -> Measure {
    let beats = (0..4).map(|i| beat(start + i as u32 * QUARTER_TICKS, vec![note(1, fret, NoteKind::Normal)], changes.iter().find(|(at, _)| *at == i).map(|(_, tempo)| *tempo))).collect();
    Measure { voices: vec![beats] }
}

fn score(headers: Vec<MeasureHeader>, measures: Vec<Measure>, capo: i32) -> Score {
    let track = Track { name: "Guitar".into(), strings: vec![64, 59, 55, 50, 45, 40], capo, is_percussion: false, measures, sound: TrackSound::Steel };
    Score { tempo: 120, headers, tracks: vec![track], ..Score::default() }
}

#[test]
fn a_repeat_is_played_as_many_times_as_its_closing_measure_says() {
    assert_eq!(play_order(&[plain(0), plain(3840), plain(7680)]), vec![0, 1, 2]);
    assert_eq!(play_order(&[plain(0), header(3840, true, -1, 0), header(7680, false, 3, 0), plain(11520)]), vec![0, 1, 2, 1, 2, 1, 2, 3]);
    assert_eq!(play_order(&[plain(0), header(3840, false, 2, 0), plain(7680)]), vec![0, 1, 0, 1, 2]);
}

#[test]
fn the_endings_are_played_on_their_own_passes() {
    let order = play_order(&[header(0, true, -1, 0), header(3840, false, 2, 1), header(7680, false, -1, 2), plain(11520)]);
    assert_eq!(order, vec![0, 1, 0, 2, 3]);
}

#[test]
fn a_damaged_file_cannot_make_the_order_endless() {
    let headers: Vec<MeasureHeader> = (0..40).map(|i| header(i * 3840, true, 127, 0)).collect();
    assert!(play_order(&headers).len() <= 20_000);
}

#[test]
fn the_notes_sound_at_the_pitch_of_the_string_the_capo_and_the_fret() {
    let playback = timeline(&score(vec![plain(0)], vec![measure(0, 3, &[])], 2), 0);
    assert_eq!(playback.notes[0].pitch, 64 + 2 + 3);
    assert_eq!(playback.notes.len(), 4);
    assert!((playback.notes[1].start_ms - 500.0).abs() < 0.001);
    assert!((playback.duration_ms() - 2000.0).abs() < 0.001);
}

#[test]
fn a_tempo_that_changes_inside_a_measure_speeds_up_what_follows_it() {
    let playback = timeline(&score(vec![plain(0)], vec![measure(0, 0, &[(2, 240)])], 0), 0);
    assert!((playback.notes[2].start_ms - 1000.0).abs() < 0.001);
    assert!((playback.notes[3].start_ms - 1250.0).abs() < 0.001);
    assert!((playback.duration_ms() - 1500.0).abs() < 0.001);
}

#[test]
fn the_tempo_a_measure_changes_to_is_kept_for_the_measures_after_it() {
    let playback = timeline(&score(vec![plain(0), plain(3840)], vec![measure(0, 0, &[(0, 60)]), measure(3840, 0, &[])], 0), 0);
    assert!((playback.measures[1].start_ms - 4000.0).abs() < 0.001);
    assert_eq!(playback.measures[1].bpm, 60);
}

/// The notes of one measure of quarters, each beat of one note or none.
fn notes_of(notes: Vec<Option<Note>>) -> Vec<PlayedNote> {
    let beats = notes.into_iter().enumerate().map(|(i, note)| beat(i as u32 * QUARTER_TICKS, note.into_iter().collect(), None)).collect();
    timeline(&score(vec![plain(0)], vec![Measure { voices: vec![beats] }], 0), 0).notes
}

fn played(fret: i32, effects: NoteEffects) -> Option<Note> {
    Some(Note { effects, ..note(1, fret, NoteKind::Normal) })
}

#[test]
fn a_hammer_on_goes_on_with_the_string_and_a_shift_slide_glides_and_strikes_again() {
    let hammered = notes_of(vec![played(5, NoteEffects { hammer: true, ..NoteEffects::default() }), played(7, NoteEffects::default())]);
    assert_eq!(hammered.len(), 1);
    assert!((hammered[0].duration_ms - 1000.0).abs() < 0.001);
    assert!((hammered[0].slides.last().expect("a glide").semitones - 2.0).abs() < 0.001);
    let shifted = notes_of(vec![played(5, NoteEffects { slide: Some(Slide::Shift), ..NoteEffects::default() }), played(8, NoteEffects::default())]);
    assert_eq!(shifted.len(), 2);
    assert!((shifted[0].slides.last().expect("a glide").semitones - 3.0).abs() < 0.001);
    assert!(shifted[1].slides.is_empty());
}

#[test]
fn a_rest_lets_the_string_go_so_a_hammer_on_does_not_cross_it() {
    let apart = notes_of(vec![played(5, NoteEffects { hammer: true, ..NoteEffects::default() }), None, played(7, NoteEffects::default())]);
    assert_eq!(apart.len(), 2);
    assert!(apart[0].slides.is_empty());
}

#[test]
fn how_a_note_is_played_changes_how_hard_it_is_struck_how_it_is_held_and_how_long_it_rings() {
    let effects = [
        NoteEffects { palm_mute: true, ..NoteEffects::default() },
        NoteEffects { ghost: true, ..NoteEffects::default() },
        NoteEffects { accent: true, vibrato: true, ..NoteEffects::default() },
        NoteEffects { let_ring: true, ..NoteEffects::default() },
    ];
    let notes = notes_of(effects.into_iter().map(|effects| played(3, effects)).collect());
    assert_eq!(notes[0].muting, Muting::Palm);
    assert!(notes[1].gain < 1.0);
    assert!(notes[2].gain > 1.0);
    assert_eq!(notes[2].vibratos.len(), 1);
    assert!(notes[3].duration_ms > 500.0);
}

#[test]
fn a_string_that_slides_ends_at_the_pitch_it_slides_to_and_a_muted_one_dies_sooner() {
    let mut note = PlayedNote::plain(0.0, 1000.0, 64, 1);
    note.slides = vec![PitchPoint { ms: 100.0, semitones: 0.0 }, PitchPoint { ms: 200.0, semitones: 5.0 }];
    let heard = render_one(note);
    let expected = 440.0 * 2f64.powf((69 - 69) as f64 / 12.0);
    assert!((frequency_of(&heard, 14_400) / expected - 1.0).abs() < 0.02);
    let loudness = |samples: &[f32]| samples[24_000..28_000].iter().map(|sample| sample.abs()).sum::<f32>();
    let mut muted = PlayedNote::plain(0.0, 1000.0, 64, 1);
    muted.muting = Muting::Palm;
    assert!(loudness(&render_one(muted)) < loudness(&render_one(PlayedNote::plain(0.0, 1000.0, 64, 1))) / 4.0);
}

fn render_one(note: PlayedNote) -> Vec<f32> {
    let measure = PlayedMeasure { index: 0, start_ms: 0.0, end_ms: 1000.0, bpm: 60, length_ticks: 3840 };
    let playback = Playback { notes: vec![note], measures: vec![measure], ..Playback::default() };
    render(&mut Synth::new(&playback, RATE, 1.0), 40_000)
}

#[test]
fn a_tied_note_lengthens_the_note_before_it_and_a_rest_is_silent_where_a_dead_note_only_clicks() {
    let tied = Measure { voices: vec![vec![beat(0, vec![note(1, 5, NoteKind::Normal)], None), beat(QUARTER_TICKS, vec![note(1, 5, NoteKind::Tie)], None)]] };
    let playback = timeline(&score(vec![plain(0)], vec![tied], 0), 0);
    assert_eq!(playback.notes.len(), 1);
    assert!((playback.notes[0].duration_ms - 1000.0).abs() < 0.001);
    let dead = notes_of(vec![None, Some(note(1, 0, NoteKind::Dead))]);
    assert_eq!(dead.len(), 1);
    assert_eq!(dead[0].muting, Muting::Dead);
    assert!(dead[0].duration_ms < 100.0);
}

#[test]
fn a_repeated_measure_is_played_again_further_along_in_time_and_the_cursor_finds_it() {
    let playback = timeline(&score(vec![header(0, true, -1, 0), header(3840, false, 2, 0)], vec![measure(0, 1, &[]), measure(3840, 2, &[])], 0), 0);
    assert_eq!(playback.measures.iter().map(|m| m.index).collect::<Vec<_>>(), vec![0, 1, 0, 1]);
    assert!((playback.duration_ms() - 8000.0).abs() < 0.001);
    let cursor = playback.cursor_at(5000.0).expect("a cursor");
    assert_eq!(cursor.measure, 0);
    assert!((cursor.fraction - 0.5).abs() < 0.001);
    assert_eq!(playback.position_at(-5.0), 0);
    assert_eq!(playback.position_at(99_000.0), 3);
}

#[test]
fn a_percussion_track_and_a_missing_track_make_no_notes() {
    let mut drums = score(vec![plain(0)], vec![measure(0, 0, &[])], 0);
    drums.tracks[0].is_percussion = true;
    assert!(timeline(&drums, 0).notes.is_empty());
    assert!(timeline(&drums, 5).notes.is_empty());
    assert!((timeline(&drums, 5).duration_ms() - 2000.0).abs() < 0.001);
}

fn one_note(fret: i32) -> Score {
    score(vec![plain(0)], vec![Measure { voices: vec![vec![beat(0, vec![note(1, fret, NoteKind::Normal)], None)]] }], 0)
}

fn render(synth: &mut Synth, frames: usize) -> Vec<f32> {
    let mut out = vec![0.0; frames];
    synth.render(&mut out);
    out
}

/// The pitch heard, from the lag at which the signal best matches itself.
fn frequency_of(samples: &[f32], from: usize) -> f64 {
    let window = 4096;
    let (mut best_lag, mut best) = (0usize, f64::NEG_INFINITY);
    for lag in (RATE as usize / 1500)..(RATE as usize / 70) {
        let sum: f64 = (from..from + window).map(|i| samples[i] as f64 * samples[i + lag] as f64).sum();
        if sum > best {
            best = sum;
            best_lag = lag;
        }
    }
    RATE as f64 / best_lag as f64
}

#[test]
fn a_note_sounds_at_its_pitch_the_high_ones_too() {
    for fret in [0, 5, 12, 17] {
        let playback = timeline(&one_note(fret), 0);
        let mut synth = Synth::new(&playback, RATE, 1.0);
        let heard = frequency_of(&render(&mut synth, 20_000), 2_000);
        let expected = 440.0 * 2f64.powf((64 + fret - 69) as f64 / 12.0);
        assert!((heard / expected - 1.0).abs() < 0.02, "fret {fret}: expected {expected}, heard {heard}");
    }
}

#[test]
fn the_same_score_is_the_same_samples_however_the_blocks_are_cut_and_seeking_skips_what_came_before() {
    let playback = timeline(&score(vec![plain(0)], vec![measure(0, 3, &[])], 0), 0);
    let whole = render(&mut Synth::new(&playback, RATE, 1.0), 40_000);
    let mut synth = Synth::new(&playback, RATE, 1.0);
    let mut pieces = Vec::new();
    for size in [1usize, 777, 4_800, 123, 34_299] {
        pieces.extend(render(&mut synth, size));
    }
    assert_eq!(whole, pieces);
    assert!(whole.iter().all(|sample| sample.abs() <= 1.0));

    let mut seeked = Synth::new(&playback, RATE, 1.0);
    seeked.seek(46_000);
    let after = render(&mut seeked, 4_000);
    // The note before it is not played, the one at the second beat (48 000 frames) is.
    assert!(after.iter().take(2_000).all(|sample| *sample == 0.0));
    assert!(after.iter().skip(2_000).any(|sample| *sample != 0.0));
    assert_eq!(seeked.position(), 50_000);
}

#[test]
fn half_the_speed_doubles_the_time_of_everything_and_the_synth_finishes() {
    let playback = timeline(&score(vec![plain(0)], vec![measure(0, 0, &[])], 0), 0);
    let mut synth = Synth::new(&playback, RATE, 0.5);
    assert_eq!(synth.total_frames(), 2 * 2000 * RATE as u64 / 1000);
    assert!(!synth.is_finished());
    assert!((synth.ms_of(RATE as u64) - 500.0).abs() < 0.001);
    let frames = (synth.total_frames() + 10) as usize;
    let _ = render(&mut synth, frames);
    let _ = render(&mut synth, 4 * RATE as usize);
    assert!(synth.is_finished());
}

#[test]
fn the_cursor_in_ticks_follows_the_beats_also_where_the_tempo_changes_inside_the_measure() {
    let playback = timeline(&score(vec![plain(0)], vec![measure(0, 0, &[(2, 240)])], 0), 0);
    let tick = |ms: f64| playback.cursor_at(ms).expect("a cursor").tick;
    assert!((tick(1000.0) - 1920.0).abs() < 0.001);
    assert!((tick(1125.0) - 2400.0).abs() < 0.001);
    assert!((tick(1250.0) - 2880.0).abs() < 0.001);
    assert!((tick(250.0) - 480.0).abs() < 0.001);
}

#[test]
fn a_metronome_counting_the_score_clicks_on_every_beat_of_every_pass_at_the_tempo_of_the_moment() {
    let playback = timeline(&score(vec![header(0, true, -1, 0), header(3840, false, 2, 0)], vec![measure(0, 0, &[(2, 240)]), measure(3840, 0, &[])], 0), 0);
    assert_eq!(playback.clicks.len(), 16);
    assert_eq!(playback.clicks.iter().take(4).map(|click| click.is_accent).collect::<Vec<_>>(), vec![true, false, false, false]);
    let starts: Vec<i64> = playback.clicks.iter().take(4).map(|click| click.start_ms.round() as i64).collect();
    assert_eq!(starts, vec![0, 500, 1000, 1250]);
    assert_eq!(playback.clicks.iter().filter(|click| click.is_accent).count(), 4);
}

#[test]
fn a_click_sounds_on_the_beats_only_while_it_is_switched_on() {
    use guitarpro::playback::PlayedClick;
    let playback = Playback {
        notes: vec![],
        measures: vec![PlayedMeasure { index: 0, start_ms: 0.0, end_ms: 1000.0, bpm: 120, length_ticks: 3840 }],
        beats: vec![],
        clicks: vec![PlayedClick { start_ms: 0.0, is_accent: true }, PlayedClick { start_ms: 500.0, is_accent: false }],
        hits: vec![],
    };
    assert!(render(&mut Synth::new(&playback, RATE, 1.0), 36_000).iter().all(|sample| *sample == 0.0));
    let mut synth = Synth::new(&playback, RATE, 1.0);
    synth.click = true;
    let heard = render(&mut synth, 36_000);
    assert!(heard[..500].iter().any(|sample| sample.abs() > 0.1));
    assert!(heard[2_000..22_000].iter().all(|sample| *sample == 0.0));
    assert!(heard[24_000..24_500].iter().any(|sample| sample.abs() > 0.1));
    assert!(heard.iter().all(|sample| sample.abs() <= 1.0));
}

#[test]
fn every_instrument_sounds_a_note_at_its_pitch_and_none_is_like_another() {
    let mut heard: Vec<Vec<f32>> = Vec::new();
    for sound in TrackSound::ALL {
        let mut note = PlayedNote::plain(0.0, 1000.0, 57, 1);
        note.sound = sound;
        let samples = render_one(note);
        // Measured where a tremolo is at its loudest, since a sound that swells matches itself better periods later.
        let pitch = frequency_of(&samples, RATE as usize / 8);
        assert!((pitch - 220.0).abs() < 4.0, "{sound:?}: {pitch}");
        assert!(samples.iter().all(|sample| sample.abs() <= 1.0), "{sound:?}");
        assert!(!heard.contains(&samples), "{sound:?}");
        heard.push(samples);
    }
}

#[test]
fn every_drum_is_heard_where_it_is_struck() {
    for drum in Drum::ALL {
        let measure = PlayedMeasure { index: 0, start_ms: 0.0, end_ms: 1000.0, bpm: 60, length_ticks: 3840 };
        let playback = Playback { measures: vec![measure], hits: vec![PlayedHit { start_ms: 100.0, drum, gain: 1.0 }], ..Playback::default() };
        let samples = render(&mut Synth::new(&playback, RATE, 1.0), 12_000);
        let start = RATE as usize / 10;
        assert!(samples[..start].iter().all(|sample| *sample == 0.0), "{drum:?}");
        assert!(samples[start..].iter().any(|sample| sample.abs() > 0.02), "{drum:?}");
        assert!(samples.iter().all(|sample| sample.abs() <= 1.0), "{drum:?}");
    }
}

#[test]
fn the_drum_machine_goes_round_under_every_measure_and_stays_inside_it() {
    let two = score(vec![plain(960), plain(4800)], vec![measure(960, 0, &[]), measure(4800, 0, &[])], 0);
    assert!(timeline(&two, 0).hits.is_empty());
    let kicks: Vec<i64> = timeline_with(&two, 0, &[0], Some(DrumRhythm::Pop))
        .hits
        .iter()
        .filter(|hit| hit.drum == Drum::Kick)
        .map(|hit| hit.start_ms.round() as i64)
        .collect();
    assert_eq!(kicks, vec![0, 500, 1000, 1500, 2000, 2500, 3000, 3500]);
    for rhythm in DrumRhythm::ALL {
        for length in [1920, 2880, 3840, 6720] {
            let strokes = rhythm.strokes(length);
            assert!(!strokes.is_empty() && strokes.iter().all(|stroke| stroke.0 < length), "{rhythm:?} in {length}");
        }
    }
}

#[test]
fn the_notes_of_a_percussion_track_are_strokes_of_the_drums_their_frets_name() {
    let mut drums = score(vec![plain(960)], vec![measure(960, 38, &[])], 0);
    drums.tracks[0].is_percussion = true;
    let playback = timeline(&drums, 0);
    assert!(playback.notes.is_empty());
    assert_eq!(playback.hits.len(), 4);
    assert!(playback.hits.iter().all(|hit| hit.drum == Drum::Snare));
}
