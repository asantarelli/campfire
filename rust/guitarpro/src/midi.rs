// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! Standard MIDI Files, written from a score and read into one, as the Kotlin `midi` package does: the same bytes for a score, and
//! the same score for a file.

mod grid;
mod measures;
mod parser;
mod reader;
mod strings;
mod writer;

pub use reader::{read, reads};
pub use writer::write;

const OFF: u8 = 0x80;
const ON: u8 = 0x90;
const CONTROL_CHANGE: u8 = 0xB0;
const PROGRAM_CHANGE: u8 = 0xC0;
const CHANNEL_PRESSURE: u8 = 0xD0;
const SYSTEM_EXCLUSIVE: u8 = 0xF0;
const ESCAPE: u8 = 0xF7;
const META: u8 = 0xFF;

const TRACK_NAME: u8 = 0x03;
const MARKER: u8 = 0x06;
const END_OF_TRACK: u8 = 0x2F;
const TEMPO: u8 = 0x51;
const TIME_SIGNATURE: u8 = 0x58;
const KEY_SIGNATURE: u8 = 0x59;

const TREMOLO_DEPTH: u8 = 92;
const CHORUS_DEPTH: u8 = 93;

/// The channel General MIDI keeps for drums, counted from 0.
const PERCUSSION_CHANNEL: u8 = 9;
