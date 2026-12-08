// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The reader of Guitar Pro 6 to 8 files, on a score written here: the samples of real files are not committed.

use guitarpro::model::{Duration, NoteKind};

const SCORE: &str = r#"<?xml version="1.0" encoding="utf-8"?>
<GPIF>
  <Score><Title><![CDATA[Study & more]]></Title></Score>
  <MasterTrack><Tracks>0</Tracks>
    <Automations><Automation><Type>Tempo</Type><Bar>0</Bar><Position>0</Position><Value>100 2</Value></Automation></Automations>
  </MasterTrack>
  <Tracks><Track id="0"><Name>Guitar &amp; voice</Name><Staves><Staff><Properties>
    <Property name="Tuning"><Pitches>40 45 50 55 59 64</Pitches></Property>
  </Properties></Staff></Staves></Track></Tracks>
  <MasterBars><MasterBar><Time>3/4</Time><Repeat start="true" end="true" count="3"/><Bars>0</Bars></MasterBar></MasterBars>
  <Bars><Bar id="0"><Voices>0 -1 -1 -1</Voices></Bar></Bars>
  <Voices><Voice id="0"><Beats>0 1</Beats></Voice></Voices>
  <Beats><Beat id="0"><Rhythm ref="0"/><Notes>0</Notes></Beat><Beat id="1"><Rhythm ref="0"/><Notes>1</Notes></Beat></Beats>
  <Notes>
    <Note id="0"><Properties>
      <Property name="Fret"><Fret>3</Fret></Property><Property name="String"><String>1</String></Property>
    </Properties></Note>
    <Note id="1"><Tie destination="true"/><Properties>
      <Property name="Fret"><Fret>3</Fret></Property><Property name="String"><String>1</String></Property>
    </Properties></Note>
  </Notes>
  <Rhythms><Rhythm id="0"><NoteValue>Eighth</NoteValue><PrimaryTuplet num="3" den="2"/></Rhythm></Rhythms>
</GPIF>"#;

/// An unpacked container of one file: its entry in the second sector and its bytes from the third.
fn container(content: &[u8]) -> Vec<u8> {
    const SECTOR: usize = 0x1000;
    let sectors = content.len().div_ceil(SECTOR);
    let mut bytes = vec![0; SECTOR * (2 + sectors)];
    let mut put = |at: usize, value: &[u8]| bytes[at..at + value.len()].copy_from_slice(value);
    put(SECTOR, &2i32.to_le_bytes());
    put(SECTOR + 4, b"score.gpif");
    put(SECTOR + 0x8C, &(content.len() as i32).to_le_bytes());
    for block in 0..sectors {
        put(SECTOR + 0x94 + 4 * block, &(2 + block as i32).to_le_bytes());
    }
    put(2 * SECTOR, content);
    [b"BCFS".as_slice(), &bytes].concat()
}

#[test]
fn a_score_is_read_from_its_xml_and_from_a_guitar_pro_6_container() {
    let score = guitarpro::gpif::read(SCORE.as_bytes()).unwrap();
    assert_eq!(score.title, "Study & more");
    assert_eq!(score.tempo, 100);
    assert_eq!(score.headers[0].repeat_close, 3);
    let track = &score.tracks[0];
    assert_eq!(track.name, "Guitar & voice");
    assert_eq!(track.strings, [64, 59, 55, 50, 45, 40]);
    let beats = &track.measures[0].voices[0];
    assert_eq!(beats[0].duration, Duration { value: 8, is_dotted: false, enters: 3, times: 2 });
    assert_eq!((beats[0].notes[0].string, beats[0].notes[0].fret), (5, 3));
    assert_eq!(beats[1].notes[0].kind, NoteKind::Tie);
    assert_eq!(guitarpro::gpif::read(&container(SCORE.as_bytes())).unwrap(), score);
}

#[test]
fn a_song_keeps_such_a_score_as_a_guitar_pro_5_file() {
    let text = guitarpro::song::of(SCORE.as_bytes(), "study").unwrap();
    let data: Vec<String> = text.lines().filter_map(|line| line.strip_prefix("{meta: score-data ")?.strip_suffix('}')).map(String::from).collect();
    let custom = [("score".to_string(), vec!["guitarpro".to_string()]), ("score-data".to_string(), data)].into();
    let bytes = guitarpro::song::bytes_of(&custom).unwrap();
    assert_eq!(guitarpro::read(&bytes).unwrap().headers, guitarpro::gpif::read(SCORE.as_bytes()).unwrap().headers);
}

#[test]
fn what_is_damaged_or_is_not_a_score_is_refused() {
    for bytes in ["<GPIF><Score>", "<GPIF/>", "<!DOCTYPE x><GPIF/>", "<other/>", "BCFZ", "BCFSxxxx", "<GPIF a='&é;'", ""] {
        assert!(guitarpro::gpif::read(bytes.as_bytes()).is_err(), "{bytes}");
    }
}
