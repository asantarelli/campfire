// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A track of a `score.gpif` and the notes of its beats. A fretted instrument says the string and the fret of each note; drums and
//! instruments with no neck say only a pitch, which is set on six strings: a drum as its number on a string of its own, a pitch
//! where a guitar in standard tuning would play it, an octave up while it is under its lowest string.

use std::collections::HashMap;

use super::xml::Node;
use crate::model::{Bend, ChordShape, Note, NoteEffects, NoteKind, Slide};

const STANDARD_TUNING: [i32; 6] = [64, 59, 55, 50, 45, 40];
const MAX_STRINGS: usize = 7;
const PLACED_STRINGS: usize = 6;
const MAX_FRET: i32 = 99;
const MAX_CHORD_STRINGS: usize = 7;

/// A track as far as its beats need it. Guitar Pro 6 keeps the properties on the track, and 7 and 8 on its staff, of which the first
/// is read.
pub struct GpifTrack {
    /// The General MIDI instrument it is played with, where the file says it.
    pub program: Option<i32>,
    pub name: String,
    /// How many staves it has, each with a bar of its own in every measure.
    pub staves: usize,
    pub is_percussion: bool,
    /// The tuning from the lowest string, as the file counts its strings, or empty for an instrument that has none.
    tuning: Vec<i32>,
    pub capo: i32,
    /// The name and the diagram of every chord, by the number a beat names it with.
    pub chords: HashMap<String, (String, Option<ChordShape>)>,
    /// The drum each articulation of the instrument plays, in the order a note counts them.
    articulations: Vec<i32>,
}

impl GpifTrack {
    pub fn of(node: Node<'_>) -> GpifTrack {
        let staves: Vec<Node> = node.child("Staves").map(|staves| staves.all("Staff").collect()).unwrap_or_default();
        let properties: Vec<Node> = staves
            .first()
            .and_then(|staff| staff.child("Properties"))
            .or_else(|| node.child("Properties"))
            .map(|properties| properties.all("Property").collect())
            .unwrap_or_default();
        let property = |name: &str| properties.iter().copied().find(|property| property.attribute("name") == Some(name));
        let is_percussion = node.child("InstrumentSet").is_some_and(|set| set.child_text("Type") == "drumKit")
            || node.child("GeneralMidi").is_some_and(|midi| midi.attribute("table") == Some("Percussion"))
            || node.child("Instrument").and_then(|instrument| instrument.attribute("ref")).is_some_and(|name| name.starts_with("drm"));
        let tuning = match property("Tuning") {
            Some(tuning) if !is_percussion => tuning.words("Pitches").filter_map(|pitch| pitch.parse().ok()).collect(),
            _ => Vec::new(),
        };
        let mut chords = HashMap::new();
        for collection in ["ChordCollection", "DiagramCollection"] {
            let Some(items) = property(collection).and_then(|property| property.child("Items")) else { continue };
            for item in items.all("Item") {
                let Some(id) = item.attribute("id") else { continue };
                let name = item.attribute("name").unwrap_or("").to_string();
                chords.insert(id.to_string(), (name, item.child("Diagram").and_then(shape)));
            }
        }
        let mut articulations = Vec::new();
        if let Some(elements) = node.child("InstrumentSet").and_then(|set| set.child("Elements")) {
            for element in elements.all("Element") {
                let Some(list) = element.child("Articulations") else { continue };
                articulations.extend(list.all("Articulation").map(|articulation| articulation.child_text("OutputMidiNumber").parse().unwrap_or(0)));
            }
        }
        let program = node
            .child("Sounds")
            .and_then(|sounds| sounds.child("Sound"))
            .and_then(|sound| sound.child("MIDI"))
            .or_else(|| node.child("GeneralMidi"))
            .and_then(|midi| midi.child_text("Program").parse().ok());
        GpifTrack {
            program,
            name: node.child_text("Name").to_string(),
            staves: staves.len().max(1),
            is_percussion,
            tuning,
            capo: property("CapoFret").and_then(|capo| capo.child_text("Fret").parse().ok()).unwrap_or(0),
            chords,
            articulations,
        }
    }

    /// The open notes of the score's track, from the highest string.
    pub fn strings(&self) -> Vec<i32> {
        if self.is_percussion {
            vec![0; PLACED_STRINGS]
        } else if self.tuning.is_empty() {
            STANDARD_TUNING.to_vec()
        } else {
            self.tuning.iter().rev().take(MAX_STRINGS).copied().collect()
        }
    }

    /// The notes of one beat on the strings of the score.
    pub fn notes(&self, nodes: &[Node<'_>]) -> Vec<Note> {
        if self.is_percussion {
            nodes
                .iter()
                .filter_map(|node| self.drum(*node).map(|fret| (fret, *node)))
                .take(PLACED_STRINGS)
                .enumerate()
                .map(|(index, (fret, node))| note(node, index as u8 + 1, fret))
                .collect()
        } else if self.tuning.is_empty() {
            placed(nodes)
        } else {
            let mut notes: Vec<Note> = Vec::new();
            for note in nodes.iter().filter_map(|node| self.fretted(*node)) {
                if notes.iter().all(|held| held.string != note.string) {
                    notes.push(note);
                }
            }
            notes.sort_by_key(|note| note.string);
            notes
        }
    }

    fn fretted(&self, node: Node<'_>) -> Option<Note> {
        let fret: i32 = property_of(node, "Fret")?.child_text("Fret").parse().ok()?;
        let from_lowest: i32 = property_of(node, "String")?.child_text("String").parse().ok()?;
        // A string past the seventh of the highest has no place in the score.
        let string = self.tuning.len() as i64 - i64::from(from_lowest);
        let strings = self.tuning.len().min(MAX_STRINGS) as i64;
        ((1..=strings).contains(&string) && (0..=MAX_FRET).contains(&fret)).then(|| note(node, string as u8, fret))
    }

    fn drum(&self, node: Node<'_>) -> Option<i32> {
        let articulation: Option<i32> = node.child_text("InstrumentArticulation").parse().ok();
        let sound = articulation.and_then(|index| usize::try_from(index).ok()).and_then(|index| self.articulations.get(index).copied()).filter(|midi| *midi > 0);
        Some(sound.or_else(|| midi_of(node)).or(articulation)?.clamp(0, MAX_FRET))
    }
}

fn shape(diagram: Node<'_>) -> Option<ChordShape> {
    let count: usize = diagram.attribute("stringCount")?.parse().ok()?;
    if !(1..=MAX_CHORD_STRINGS).contains(&count) {
        return None;
    }
    let base: i32 = diagram.attribute("baseFret").and_then(|base| base.parse().ok()).unwrap_or(0);
    let base = base.clamp(0, MAX_FRET);
    let mut frets = vec![-1; count];
    for fret in diagram.all("Fret") {
        let Some(string) = fret.attribute("string").and_then(|string| string.parse::<usize>().ok()) else { continue };
        let Some(value) = fret.attribute("fret").and_then(|value| value.parse::<i32>().ok()) else { continue };
        if string < count {
            frets[count - 1 - string] = if value > 0 { base.saturating_add(value) } else { value };
        }
    }
    Some(ChordShape { first_fret: base + 1, frets })
}

fn placed(nodes: &[Node<'_>]) -> Vec<Note> {
    let mut pitched: Vec<(i32, Node)> = nodes.iter().filter_map(|node| midi_of(*node).map(|midi| (midi, *node))).collect();
    pitched.sort_by_key(|(midi, _)| -i64::from(*midi));
    let mut taken = [false; PLACED_STRINGS];
    let mut notes = Vec::new();
    for (midi, node) in pitched {
        let mut pitch = midi.clamp(0, 127);
        while pitch < STANDARD_TUNING[PLACED_STRINGS - 1] {
            pitch += 12;
        }
        if let Some(index) = (0..PLACED_STRINGS).find(|index| !taken[*index] && pitch >= STANDARD_TUNING[*index]) {
            taken[index] = true;
            notes.push(note(node, index as u8 + 1, (pitch - STANDARD_TUNING[index]).min(MAX_FRET)));
        }
    }
    notes.sort_by_key(|note| note.string);
    notes
}

fn property_of<'a>(node: Node<'a>, name: &str) -> Option<Node<'a>> {
    node.child("Properties")?.children().find(|property| property.name() == "Property" && property.attribute("name") == Some(name))
}

fn midi_of(node: Node<'_>) -> Option<i32> {
    property_of(node, "Midi")?.child_text("Number").parse().ok()
}

fn note(node: Node<'_>, string: u8, fret: i32) -> Note {
    let is_on = |name: &str| property_of(node, name).is_some_and(|property| property.child("Enable").is_some());
    let accent: i32 = node.child_text("Accent").parse().unwrap_or(0);
    let slide: i32 = property_of(node, "Slide").and_then(|property| property.child_text("Flags").parse().ok()).unwrap_or(0);
    let slides = [(1, Slide::Shift), (2, Slide::Legato), (4, Slide::OutDown), (8, Slide::OutUp), (16, Slide::InFromBelow), (32, Slide::InFromAbove)];
    let kind = if node.child("Tie").is_some_and(|tie| tie.attribute("destination") == Some("true")) {
        NoteKind::Tie
    } else if is_on("Muted") {
        NoteKind::Dead
    } else {
        NoteKind::Normal
    };
    Note {
        string,
        fret,
        kind,
        effects: NoteEffects {
            hammer: is_on("HopoOrigin"),
            slide: slides.iter().find(|(bit, _)| slide & bit != 0).map(|(_, slide)| *slide),
            bend: is_on("Bended").then(|| bend(node)),
            harmonic: is_on("Harmonic") || property_of(node, "HarmonicType").is_some(),
            vibrato: node.child("Vibrato").is_some(),
            palm_mute: is_on("PalmMuted"),
            let_ring: node.child("LetRing").is_some(),
            ghost: node.child("AntiAccent").is_some(),
            accent: accent & 8 != 0,
            heavy_accent: accent & 4 != 0,
            trill: node.child("Trill").is_some(),
            ..NoteEffects::default()
        },
    }
}

/// A bend is written as where it starts, up to two places in its middle and where it ends, 100 being its length and a whole tone.
fn bend(node: Node<'_>) -> Bend {
    let value = |name: &str| property_of(node, name).and_then(|property| property.child_text("Float").parse::<f32>().ok());
    let point = |offset: f32, height: f32| (((offset * 12.0 / 100.0).round() as i32).clamp(0, 12), ((height / 25.0).round() as i32).clamp(0, 24));
    let mut points = vec![point(value("BendOriginOffset").unwrap_or(0.0), value("BendOriginValue").unwrap_or(0.0))];
    if let Some(middle) = value("BendMiddleValue") {
        points.push(point(value("BendMiddleOffset1").unwrap_or(50.0), middle));
        points.push(point(value("BendMiddleOffset2").unwrap_or(50.0), middle));
    }
    points.push(point(value("BendDestinationOffset").unwrap_or(100.0), value("BendDestinationValue").unwrap_or(0.0)));
    let mut distinct = Vec::new();
    for point in points {
        if !distinct.contains(&point) {
            distinct.push(point);
        }
    }
    Bend { points: distinct }
}
