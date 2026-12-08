// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A Guitar Pro 6 file (`.gpx`): a small file system of 4 KiB sectors, packed (`BCFZ`) or not (`BCFS`), of which only the score is
//! of any use. The packing is a bit stream that either copies bytes it has already written or brings up to three new ones.

use crate::Error;

const PACKED: &[u8] = b"BCFZ";
const PLAIN: &[u8] = b"BCFS";
const SCORE_NAME: &[u8] = b"score.gpif";
const SECTOR: usize = 0x1000;
const FILE_ENTRY: i32 = 2;
const NAME_LENGTH: usize = 127;
const LENGTH_AT: usize = 0x8C;
const FIRST_BLOCK_AT: usize = 0x94;
const MAX_UNPACKED: i32 = 64 << 20;

pub fn is_gpx(bytes: &[u8]) -> bool {
    bytes.starts_with(PACKED) || bytes.starts_with(PLAIN)
}

/// The XML of the score the container holds.
pub fn score_xml(bytes: &[u8]) -> Result<Vec<u8>, Error> {
    let unpacked;
    let sectors = if bytes.starts_with(PACKED) {
        unpacked = unpack(bytes)?;
        &unpacked[..]
    } else {
        bytes
    };
    let files = sectors.strip_prefix(PLAIN).ok_or(Error::Corrupt("container"))?;
    let mut sector = SECTOR;
    while sector + FIRST_BLOCK_AT + 4 <= files.len() {
        let name = files[sector + 4..sector + 4 + NAME_LENGTH].split(|byte| *byte == 0).next().unwrap_or(&[]);
        if int(files, sector) == FILE_ENTRY && name == SCORE_NAME {
            return content(files, sector);
        }
        sector += SECTOR;
    }
    Err(Error::Corrupt("container with no score"))
}

/// The bytes of the file whose entry is at `entry`: its blocks one after the other, as many bytes of them as it says it has.
fn content(files: &[u8], entry: usize) -> Result<Vec<u8>, Error> {
    let length = usize::try_from(int(files, entry + LENGTH_AT)).ok().filter(|length| *length <= files.len());
    let length = length.ok_or(Error::Corrupt("file length"))?;
    let mut content = Vec::with_capacity(length);
    let mut at = entry + FIRST_BLOCK_AT;
    while content.len() < length && at + 4 <= files.len() {
        let block = int(files, at);
        if block <= 0 || block as usize > files.len() / SECTOR {
            break;
        }
        let from = block as usize * SECTOR;
        let to = (from + SECTOR).min(files.len()).min(from + length - content.len());
        if to > from {
            content.extend_from_slice(&files[from..to]);
        }
        at += 4;
    }
    if content.len() < length {
        return Err(Error::Corrupt("file blocks"));
    }
    Ok(content)
}

fn unpack(bytes: &[u8]) -> Result<Vec<u8>, Error> {
    if bytes.len() < 8 {
        return Err(Error::UnexpectedEnd);
    }
    let length = int(bytes, 4);
    if !(0..=MAX_UNPACKED).contains(&length) {
        return Err(Error::Corrupt("unpacked length"));
    }
    let length = length as usize;
    let mut output = Vec::with_capacity(length.min(1 << 20));
    let mut bits = Bits { bytes, position: 64 };
    // A file may end a few bytes short of the length it names, which leaves the end of its last sector empty.
    while output.len() < length && !bits.is_at_end() {
        if bits.highest_first(1) == 1 {
            let width = bits.highest_first(4);
            let back = bits.lowest_first(width);
            let count = bits.lowest_first(width).min(back).min(length - output.len());
            if count > 0 {
                let from = output.len().checked_sub(back).ok_or(Error::Corrupt("copy"))?;
                output.extend_from_within(from..from + count);
            }
        } else {
            for _ in 0..bits.lowest_first(2) {
                let byte = bits.highest_first(8) as u8;
                if output.len() < length {
                    output.push(byte);
                }
            }
        }
    }
    output.resize(length, 0);
    Ok(output)
}

struct Bits<'a> {
    bytes: &'a [u8],
    position: usize,
}

impl Bits<'_> {
    fn is_at_end(&self) -> bool {
        self.position / 8 >= self.bytes.len()
    }

    fn bit(&mut self) -> usize {
        let bit = self.bytes.get(self.position / 8).map_or(0, |byte| (byte >> (7 - self.position % 8)) & 1);
        self.position += 1;
        bit as usize
    }

    fn highest_first(&mut self, count: usize) -> usize {
        (0..count).fold(0, |value, _| (value << 1) | self.bit())
    }

    fn lowest_first(&mut self, count: usize) -> usize {
        (0..count).fold(0, |value, index| value | (self.bit() << index))
    }
}

fn int(bytes: &[u8], at: usize) -> i32 {
    bytes.get(at..at + 4).and_then(|four| four.try_into().ok()).map_or(0, i32::from_le_bytes)
}
