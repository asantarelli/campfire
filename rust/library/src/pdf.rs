// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The text of a PDF, as a chord sheet would be typed: line by line, a stanza apart from the next, and the chords of a row at the
//! columns of the words they stand over, whatever face the page is set in. A scanned page has no text and gives none.

use pdf_extract::{Document, MediaBox, OutputDev, OutputError, Transform};

/// The most of a file that is read: a song is a few pages, and a book of hundreds is not one.
const MAX_PAGES: usize = 20;

/// What a character is taken to measure, in units of its size, where the reader of the file knows no width for its font.
const UNKNOWN_WIDTH: f64 = 0.6;

/// How many sizes of a line its next one may start under it and still follow it; further down, a stanza ends.
const LINE_PITCH: f64 = 2.25;

/// A character as it stands on its page, `y` counted from the top.
#[derive(Debug, Clone)]
struct Glyph {
    x: f64,
    y: f64,
    width: f64,
    size: f64,
    text: String,
}

#[derive(Default)]
struct Pages {
    pages: Vec<Vec<Glyph>>,
    top: f64,
    left: f64,
    /// The last place the file gave for a character of no known width, and where the ones written there have got to.
    unmeasured: Option<(f64, f64, f64)>,
}

impl OutputDev for Pages {
    fn begin_page(&mut self, _: u32, media_box: &MediaBox, _: Option<(f64, f64, f64, f64)>) -> Result<(), OutputError> {
        self.top = media_box.ury;
        self.left = media_box.llx;
        self.pages.push(Vec::new());
        Ok(())
    }

    fn end_page(&mut self) -> Result<(), OutputError> {
        Ok(())
    }

    fn output_character(&mut self, trm: &Transform, width: f64, _: f64, font_size: f64, char: &str) -> Result<(), OutputError> {
        // The size on the page is the side of the square with the area the font's own square is stretched to.
        let size = ((trm.m11 * trm.m22 - trm.m12 * trm.m21).abs()).sqrt() * font_size.abs();
        if let Some(glyphs) = self.pages.last_mut() {
            // Spaces are kept where the file writes them, since they say where a word ends more surely than a gap does.
            let text = if char.trim().is_empty() { " ".to_string() } else { char.to_string() };
            let (mut x, y, size) = (trm.m31 - self.left, self.top - trm.m32, size.max(1.0));
            let mut width = width * size;
            if width <= 0.0 {
                // With no width the file's position stays put through a run, so the run is walked here, as in a monospaced face.
                width = size * UNKNOWN_WIDTH;
                let along = match self.unmeasured {
                    Some((at, line, reached)) if at == x && line == y => reached,
                    _ => x,
                };
                self.unmeasured = Some((x, y, along + width));
                x = along;
            }
            glyphs.push(Glyph { x, y, width, size, text });
        }
        Ok(())
    }

    fn begin_word(&mut self) -> Result<(), OutputError> {
        Ok(())
    }

    fn end_word(&mut self) -> Result<(), OutputError> {
        Ok(())
    }

    fn end_line(&mut self) -> Result<(), OutputError> {
        Ok(())
    }
}

/// A line of a page: its text, and where each of its characters starts.
struct Line {
    y: f64,
    size: f64,
    text: String,
    xs: Vec<f64>,
}

/// The text of the PDF in `bytes`, `None` where it cannot be read or holds none.
pub fn text_of(bytes: &[u8]) -> Option<String> {
    // The reader panics on some malformed files, which must cost the file and not the app.
    std::panic::catch_unwind(|| read(bytes)).ok().flatten()
}

fn read(bytes: &[u8]) -> Option<String> {
    let mut document = Document::load_mem(bytes).ok()?;
    if document.is_encrypted() {
        document.decrypt("").ok()?;
    }
    if document.get_pages().len() > MAX_PAGES {
        return None;
    }
    let mut pages = Pages::default();
    pdf_extract::output_doc(&document, &mut pages).ok()?;
    let mut text = String::new();
    for glyphs in pages.pages {
        for column in columns(glyphs) {
            if !text.is_empty() {
                text.push('\n');
            }
            text.push_str(&typed(&column));
        }
    }
    Some(text).filter(|text| !text.trim().is_empty())
}

/// The glyphs of a page grouped into its rows, from the top.
fn rows(mut glyphs: Vec<Glyph>) -> Vec<Vec<Glyph>> {
    glyphs.sort_by(|a, b| a.y.total_cmp(&b.y));
    let mut rows: Vec<Vec<Glyph>> = Vec::new();
    for glyph in glyphs {
        match rows.last_mut() {
            Some(row) if (glyph.y - row[0].y).abs() < row[0].size.max(glyph.size) * 0.4 => row.push(glyph),
            _ => rows.push(vec![glyph]),
        }
    }
    rows.retain(|row| row.iter().any(|glyph| glyph.text != " "));
    for row in &mut rows {
        row.sort_by(|a, b| a.x.total_cmp(&b.x));
    }
    rows
}

/// The stretches of a row that no wide gap breaks.
fn segments(row: Vec<Glyph>) -> Vec<Vec<Glyph>> {
    let mut segments: Vec<Vec<Glyph>> = Vec::new();
    for glyph in row.into_iter().filter(|glyph| glyph.text != " ") {
        match segments.last_mut() {
            Some(segment) if segment.last().is_some_and(|last| glyph.x - (last.x + last.width) < glyph.size) => segment.push(glyph),
            _ => segments.push(vec![glyph]),
        }
    }
    segments
}

/// Where the columns after the first one of a page start: an edge many rows begin a stretch at, with a strip before it that
/// hardly any row writes in. A row of chords spaced widely has such edges too, but the words under it run across the strip.
fn column_edges(rows: &[Vec<Glyph>]) -> Vec<f64> {
    const SAME_EDGE: f64 = 4.0;
    if rows.len() < 3 {
        return Vec::new();
    }
    let left = rows.iter().filter_map(|row| row.iter().find(|glyph| glyph.text != " ")).map(|glyph| glyph.x).fold(f64::MAX, f64::min);
    let mut starts: Vec<(f64, f64)> = rows.iter().flat_map(|row| segments(row.clone())).map(|segment| (segment[0].x, segment[0].size)).filter(|(x, size)| *x > left + size * 6.0).collect();
    starts.sort_by(|a, b| a.0.total_cmp(&b.0));
    let mut edges: Vec<f64> = Vec::new();
    let mut index = 0;
    while index < starts.len() {
        let (x, size) = starts[index];
        let together = starts[index..].iter().take_while(|start| start.0 - x <= SAME_EDGE).count();
        index += together;
        let crossing = rows.iter().filter(|row| row.iter().any(|glyph| glyph.text != " " && glyph.x < x - 1.0 && glyph.x + glyph.width > x - size * 0.8)).count();
        if together >= (rows.len() / 5).max(3) && crossing <= (rows.len() / 12).max(1) && edges.last().is_none_or(|&last| x - last > size * 6.0) {
            edges.push(x);
        }
    }
    edges
}

/// The lines of a page in the order they are read: column by column where it has several.
fn columns(glyphs: Vec<Glyph>) -> Vec<Vec<Line>> {
    let rows = rows(glyphs);
    let edges = column_edges(&rows);
    let mut columns: Vec<Vec<Line>> = (0..=edges.len()).map(|_| Vec::new()).collect();
    for row in rows {
        let mut parts: Vec<Vec<Glyph>> = (0..=edges.len()).map(|_| Vec::new()).collect();
        // A stretch that runs on past an edge, a title across the page, stays whole in the column it starts in.
        let starts: Vec<(f64, usize)> = segments(row.clone()).iter().map(|segment| (segment[0].x, edges.iter().filter(|&&edge| segment[0].x >= edge - 4.0).count())).collect();
        for glyph in row {
            let column = starts.iter().rev().find(|start| start.0 <= glyph.x).map_or(0, |start| start.1);
            parts[column].push(glyph);
        }
        for (column, part) in parts.into_iter().enumerate() {
            if part.iter().any(|glyph| glyph.text != " ") {
                columns[column].push(line(part));
            }
        }
    }
    columns
}

fn line(mut glyphs: Vec<Glyph>) -> Line {
    glyphs.sort_by(|a, b| a.x.total_cmp(&b.x));
    let first = glyphs.iter().position(|glyph| glyph.text != " ").unwrap_or(0);
    glyphs.drain(..first);
    while glyphs.last().is_some_and(|glyph| glyph.text == " ") {
        glyphs.pop();
    }
    let (y, size) = (glyphs[0].y, glyphs.iter().map(|glyph| glyph.size).fold(0.0, f64::max));
    let mut line = Line { y, size, text: String::new(), xs: Vec::new() };
    let mut end = glyphs[0].x;
    for glyph in glyphs {
        // A gap is as many spaces as fit in it, one at the least, which keeps what is laid out in columns apart.
        let gap = glyph.x - end;
        if gap > glyph.size * 0.18 {
            let spaces = (gap / (glyph.size * 0.5)).round().max(1.0) as usize;
            for index in 0..spaces {
                line.text.push(' ');
                line.xs.push(end + gap * index as f64 / spaces as f64);
            }
        }
        let characters = glyph.text.chars().count().max(1);
        for (index, character) in glyph.text.chars().enumerate() {
            line.text.push(character);
            line.xs.push(glyph.x + glyph.width * index as f64 / characters as f64);
        }
        end = end.max(glyph.x + glyph.width);
    }
    line
}

/// The lines as they would be typed.
fn typed(lines: &[Line]) -> String {
    let left = lines.iter().filter_map(|line| line.xs.first().copied()).fold(f64::MAX, f64::min);
    let mut text = String::new();
    for (index, line) in lines.iter().enumerate() {
        if index > 0 && line.y - lines[index - 1].y > lines[index - 1].size.max(line.size) * LINE_PITCH {
            text.push('\n');
        }
        let words = lines.get(index + 1).filter(|next| next.y - line.y < line.size * LINE_PITCH && !chordpro::convert::is_chord_row(&next.text));
        if chordpro::convert::is_chord_row(&line.text) {
            if let Some(words) = words {
                text.push_str(&over(line, words, left));
                text.push('\n');
                continue;
            }
        }
        let indent = ((line.xs[0] - left) / (line.size * 0.5)).round().max(0.0) as usize;
        // A line of words keeps no indent, so that the columns of the chords over it are counted from its first letter.
        let is_aligned = chordpro::convert::is_chord_row(&line.text) || line.text.contains('|');
        if is_aligned {
            text.push_str(&" ".repeat(indent));
        }
        text.push_str(&line.text);
        text.push('\n');
    }
    text
}

/// The row of chords with each of them at the column of the character of `words` it stands over on the page.
fn over(chords: &Line, words: &Line, left: f64) -> String {
    let characters: Vec<char> = chords.text.chars().collect();
    let advance = words.size * 0.5;
    let mut row = String::new();
    let mut index = 0;
    while index < characters.len() {
        if characters[index] == ' ' {
            index += 1;
            continue;
        }
        let x = chords.xs[index];
        let first = words.xs.first().copied().unwrap_or(left);
        let last = words.xs.last().copied().unwrap_or(left);
        let column = if x < first {
            0
        } else if x > last + advance {
            words.xs.len() + ((x - last) / advance).round() as usize
        } else {
            // The character that starts nearest to where the chord does.
            words.xs.iter().enumerate().min_by(|a, b| (a.1 - x).abs().total_cmp(&(b.1 - x).abs())).map_or(0, |(position, _)| position)
        };
        let written = row.chars().count();
        let column = column.max(if written == 0 { 0 } else { written + 1 });
        row.push_str(&" ".repeat(column - written));
        while index < characters.len() && characters[index] != ' ' {
            row.push(characters[index]);
            index += 1;
        }
    }
    row
}
