// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A Guitar Pro 6 file (`.gpx`) or the `Content/score.gpif` of a Guitar Pro 7 or 8 one (`.gp`, a zip archive that whoever calls
//! opens). Both hold the same XML, in which measures, bars, voices, beats, notes and rhythms are lists that name each other by number.
//!
//! What the score has no room for is left out: the third and fourth voice, the second staff of a track, strings past the seventh,
//! jumps, and the sound and page of the file.

mod gpx;
mod notes;
mod xml;

use std::collections::HashMap;

use crate::editing::silent_measure;
use crate::model::{Beat, BeatStatus, Duration, Measure, MeasureHeader, Score, Track, TrackSound, QUARTER_TICKS};
use crate::Error;
use notes::GpifTrack;
use xml::{Document, Node};

const SNIFFED: usize = 512;
const MAX_XML: usize = 32 << 20;
const MAX_MEASURES: usize = 2_000;
const MAX_TRACKS: usize = 30;
const MAX_BEATS: usize = 256;
const MAX_WRITTEN_BEATS: usize = 400_000;
const DEFAULT_TEMPO: i32 = 120;

/// Whether `bytes` are a `.gpx` file or the XML of a score.
pub fn reads(bytes: &[u8]) -> bool {
    gpx::is_gpx(bytes) || bytes[..bytes.len().min(SNIFFED)].windows(5).any(|window| window == b"<GPIF")
}

/// The score of `bytes`.
pub fn read(bytes: &[u8]) -> Result<Score, Error> {
    let unpacked;
    let xml = if gpx::is_gpx(bytes) {
        unpacked = gpx::score_xml(bytes)?;
        &unpacked[..]
    } else {
        bytes
    };
    if xml.len() > MAX_XML {
        return Err(Error::Corrupt("XML"));
    }
    let text = String::from_utf8_lossy(xml);
    let document = Document::parse(text.trim_start_matches('\u{FEFF}'))?;
    let root = document.root();
    if root.name() != "GPIF" {
        return Err(Error::NotGuitarPro);
    }
    Reader::new(root).score()
}

struct Tempo {
    bar: usize,
    position: f32,
    beats_per_minute: i32,
}

struct Reader<'a> {
    root: Node<'a>,
    bars: HashMap<&'a str, Node<'a>>,
    voices: HashMap<&'a str, Node<'a>>,
    beats: HashMap<&'a str, Node<'a>>,
    notes: HashMap<&'a str, Node<'a>>,
    rhythms: HashMap<&'a str, Duration>,
    master_bars: Vec<Node<'a>>,
    written: usize,
}

fn by_id<'a>(root: Node<'a>, list: &str) -> HashMap<&'a str, Node<'a>> {
    root.child(list).into_iter().flat_map(Node::children).filter_map(|node| Some((node.attribute("id")?, node))).collect()
}

impl<'a> Reader<'a> {
    fn new(root: Node<'a>) -> Reader<'a> {
        Reader {
            root,
            bars: by_id(root, "Bars"),
            voices: by_id(root, "Voices"),
            beats: by_id(root, "Beats"),
            notes: by_id(root, "Notes"),
            rhythms: by_id(root, "Rhythms").into_iter().map(|(id, node)| (id, duration(node))).collect(),
            master_bars: root.child("MasterBars").map(|bars| bars.all("MasterBar").collect()).unwrap_or_default(),
            written: 0,
        }
    }

    fn score(mut self) -> Result<Score, Error> {
        let tracks = self.tracks();
        if self.master_bars.is_empty() || tracks.is_empty() || self.master_bars.len() > MAX_MEASURES {
            return Err(Error::Corrupt("no measure or no track"));
        }
        let keys: Vec<i32> =
            self.master_bars.iter().map(|bar| bar.child("Key").and_then(|key| key.child_text("AccidentalCount").parse().ok()).unwrap_or(0)).collect();
        let mut start = QUARTER_TICKS;
        let headers: Vec<MeasureHeader> = self
            .master_bars
            .iter()
            .enumerate()
            .map(|(index, bar)| {
                let key_change = (index > 0 && keys[index] != keys[index - 1]).then(|| (keys[index], false));
                let header = MeasureHeader { start, ..header(*bar, key_change) };
                start += header.length();
                header
            })
            .collect();
        let mut tempos = self.tempos();
        let first = tempos.iter().position(|tempo| tempo.bar == 0 && tempo.position == 0.0).map(|index| tempos.remove(index));
        let info = |name: &str| self.root.child("Score").map_or("", |score| score.child_text(name)).to_string();
        let mut score = Score {
            title: info("Title"),
            subtitle: info("SubTitle"),
            artist: info("Artist"),
            album: info("Album"),
            words: info("Words"),
            music: info("Music"),
            copyright: info("Copyright"),
            tabbed_by: info("Tabber"),
            tempo: first.map_or(DEFAULT_TEMPO, |tempo| tempo.beats_per_minute),
            key: keys[0],
            headers,
            ..Score::default()
        };
        // Where each track's first staff is among the bars of a measure.
        let mut staff_at = 0;
        for (index, track) in tracks.iter().enumerate() {
            let changes: &[Tempo] = if index == 0 { &tempos } else { &[] };
            let built = self.track(track, staff_at, &score.headers, changes)?;
            score.tracks.push(built);
            staff_at += track.staves;
        }
        Ok(score)
    }

    fn tracks(&self) -> Vec<GpifTrack> {
        let nodes = by_id(self.root, "Tracks");
        let order: Vec<&str> = self.root.child("MasterTrack").map(|master| master.words("Tracks").collect()).unwrap_or_default();
        let ordered: Vec<Node> = if order.is_empty() {
            self.root.child("Tracks").into_iter().flat_map(Node::children).collect()
        } else {
            order.iter().filter_map(|id| nodes.get(id).copied()).collect()
        };
        ordered.into_iter().take(MAX_TRACKS).map(GpifTrack::of).collect()
    }

    /// The changes of tempo, in quarters a minute: a file may count them in another figure, which it names after the number.
    fn tempos(&self) -> Vec<Tempo> {
        let Some(automations) = self.root.child("MasterTrack").and_then(|master| master.child("Automations")) else { return Vec::new() };
        automations
            .all("Automation")
            .filter(|automation| automation.child_text("Type") == "Tempo")
            .filter_map(|automation| {
                let mut value = automation.words("Value");
                let count: f32 = value.next()?.parse().ok()?;
                let quarters = match value.next() {
                    Some("1") => 0.5,
                    Some("3") => 1.5,
                    Some("4") => 2.0,
                    Some("5") => 3.0,
                    _ => 1.0,
                };
                Some(Tempo {
                    bar: automation.child_text("Bar").parse().unwrap_or(0),
                    position: automation.child_text("Position").parse().unwrap_or(0.0),
                    beats_per_minute: ((count * quarters).round() as i32).clamp(1, 1_000),
                })
            })
            .collect()
    }

    fn track(&mut self, track: &GpifTrack, staff_at: usize, headers: &[MeasureHeader], tempos: &[Tempo]) -> Result<Track, Error> {
        let mut measures: Vec<Measure> = Vec::with_capacity(headers.len());
        for (index, header) in headers.iter().enumerate() {
            let bar = self.master_bars[index].words("Bars").nth(staff_at).and_then(|id| self.bars.get(id).copied());
            let back = match bar.map_or("", |bar| bar.child_text("SimileMark")) {
                "Simple" => Some(1),
                "FirstOfDouble" | "SecondOfDouble" => Some(2),
                _ => None,
            };
            let copied = back.and_then(|back| index.checked_sub(back)).map(|from| measures[from].clone());
            let mut measure = match copied {
                Some(measure) => measure,
                None => self.measure(bar, track, header.length())?,
            };
            for tempo in tempos.iter().filter(|tempo| tempo.bar == index) {
                set_tempo(&mut measure, tempo, header.length());
            }
            // Measures name their voices and beats by number, so a small file could ask for the same ones over and over.
            self.written += measure.voices.iter().map(Vec::len).sum::<usize>();
            if self.written > MAX_WRITTEN_BEATS {
                return Err(Error::Corrupt("too many beats"));
            }
            for voice in &mut measure.voices {
                let mut at = header.start;
                for beat in voice {
                    beat.start = at;
                    at = at.saturating_add(beat.duration.ticks());
                }
            }
            measures.push(measure);
        }
        Ok(Track {
            name: track.name.clone(),
            strings: track.strings(),
            capo: track.capo.clamp(0, 24),
            is_percussion: track.is_percussion,
            measures,
            sound: track.program.map_or_else(|| TrackSound::of(&track.strings()), |program| TrackSound::of_midi(program, false, false)),
        })
    }

    fn measure(&self, bar: Option<Node>, track: &GpifTrack, length: u32) -> Result<Measure, Error> {
        let mut read = Vec::new();
        for id in bar.into_iter().flat_map(|bar| bar.words("Voices")) {
            if let Some(voice) = self.voices.get(id) {
                let beats = self.voice(*voice, track)?;
                if !beats.is_empty() {
                    read.push(beats);
                    if read.len() == 2 {
                        break;
                    }
                }
            }
        }
        if read.is_empty() {
            return Ok(silent_measure(length));
        }
        read.resize(2, Vec::new());
        Ok(Measure { voices: read })
    }

    /// A grace note takes no time of its own: it is the fret the next note of its string is reached from.
    fn voice(&self, voice: Node, track: &GpifTrack) -> Result<Vec<Beat>, Error> {
        let mut result = Vec::new();
        let mut graces: HashMap<u8, i32> = HashMap::new();
        for id in voice.words("Beats") {
            let Some(beat) = self.beats.get(id).copied() else { continue };
            let nodes: Vec<Node> = beat.words("Notes").filter_map(|id| self.notes.get(id).copied()).collect();
            let mut played = track.notes(&nodes);
            if beat.child("GraceNotes").is_some() {
                graces.extend(played.iter().map(|note| (note.string, note.fret)));
                continue;
            }
            for note in &mut played {
                if let Some(fret) = graces.get(&note.string) {
                    note.effects.grace = Some(*fret);
                }
            }
            graces.clear();
            let chord = beat.child("Chord").and_then(|chord| track.chords.get(chord.text()));
            let text = beat.child_text("FreeText");
            result.push(Beat {
                start: 0,
                duration: beat.child("Rhythm").and_then(|rhythm| rhythm.attribute("ref")).and_then(|id| self.rhythms.get(id).copied()).unwrap_or(Duration::new(4)),
                status: if played.is_empty() { BeatStatus::Rest } else { BeatStatus::Normal },
                notes: played,
                text: (!text.is_empty()).then(|| text.to_string()),
                chord: chord.map(|(name, _)| name.clone()),
                chord_shape: chord.and_then(|(_, shape)| shape.clone()),
                tempo: None,
                stroke: None,
            });
            if result.len() > MAX_BEATS {
                return Err(Error::Corrupt("too many beats"));
            }
        }
        Ok(result)
    }
}

fn header(bar: Node, key_change: Option<(i32, bool)>) -> MeasureHeader {
    let (numerator, denominator) = bar.child_text("Time").split_once('/').unwrap_or(("4", "4"));
    let repeat = bar.child("Repeat");
    let section = bar.child("Section").map(|section| {
        [section.child_text("Letter"), section.child_text("Text")].iter().filter(|part| !part.is_empty()).copied().collect::<Vec<_>>().join(" ")
    });
    let is_set = |name: &str| repeat.is_some_and(|repeat| repeat.attribute(name) == Some("true"));
    MeasureHeader {
        numerator: numerator.parse::<i32>().map_or(4, |numerator| numerator.clamp(1, 64) as u8),
        denominator: denominator.parse::<u8>().ok().filter(|value| [1, 2, 4, 8, 16, 32, 64].contains(value)).unwrap_or(4),
        is_repeat_open: is_set("start"),
        repeat_close: if is_set("end") {
            repeat.and_then(|repeat| repeat.attribute("count")).and_then(|count| count.parse::<i32>().ok()).map_or(2, |count| count.clamp(2, 100))
        } else {
            -1
        },
        repeat_alternative: bar
            .words("AlternateEndings")
            .filter_map(|ending| ending.parse::<u32>().ok())
            .filter(|ending| (1..=8).contains(ending))
            .fold(0, |bits, ending| bits | (1 << (ending - 1))),
        marker: section.filter(|marker| !marker.is_empty()),
        key_change,
        has_double_bar: bar.child("DoubleBar").is_some(),
        start: 0,
    }
}

/// The tempo set on the first beat that starts at or after its place in the measure.
fn set_tempo(measure: &mut Measure, tempo: &Tempo, length: u32) {
    let Some(first) = measure.voices.first_mut().filter(|voice| !voice.is_empty()) else { return };
    let at = tempo.position.clamp(0.0, 1.0) * length as f32;
    let mut start = 0;
    let mut index = first.len() - 1;
    for (position, beat) in first.iter().enumerate() {
        if start as f32 >= at - 1.0 {
            index = position;
            break;
        }
        start += beat.duration.ticks();
    }
    first[index].tempo = Some(tempo.beats_per_minute);
}

fn duration(rhythm: Node) -> Duration {
    let value = match rhythm.child_text("NoteValue") {
        "Whole" => 1,
        "Half" => 2,
        "Eighth" => 8,
        "16th" => 16,
        "32nd" => 32,
        "64th" => 64,
        "128th" => 128,
        _ => 4,
    };
    let enters: u8 = rhythm.child("PrimaryTuplet").and_then(|tuplet| tuplet.attribute("num")?.parse().ok()).unwrap_or(1);
    // The tuplets a Guitar Pro 5 file can hold; any other is read as plain figures.
    let times = match enters {
        3 => Some(2),
        5..=7 => Some(4),
        9..=13 => Some(8),
        _ => None,
    };
    Duration {
        value,
        is_dotted: rhythm.child("AugmentationDot").is_some(),
        enters: if times.is_some() { enters } else { 1 },
        times: times.unwrap_or(1),
    }
}
