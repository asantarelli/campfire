// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A PDF file written by hand: A4 pages of lines, shapes and texts in the fonts every reader has, so that nothing is embedded and no
//! library is needed. Positions are in points from the top left of the page; texts are encoded as WinAnsi, which holds Spanish.

pub const PAGE_WIDTH: f32 = 595.28;
pub const PAGE_HEIGHT: f32 = 841.89;

/// The fonts of a page, in the order they are declared in the file.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Font {
    Sans,
    SansBold,
    SansItalic,
    Mono,
    MonoBold,
}

const FONT_NAMES: [&str; 5] = ["Helvetica", "Helvetica-Bold", "Helvetica-Oblique", "Courier", "Courier-Bold"];

/// How wide a character of the monospaced fonts is, in units of the text size.
pub const MONO_ADVANCE: f32 = 0.6;

pub type Rgb = (u8, u8, u8);

/// How wide `text` is at `size`: exact for the monospaced fonts, and close enough to center a short label for the others.
pub fn width_of(text: &str, font: Font, size: f32) -> f32 {
    let count = |character: char| match (font, character) {
        (Font::Mono | Font::MonoBold, _) => MONO_ADVANCE,
        (_, 'i' | 'j' | 'l' | '\'' | '|') => 0.23,
        (_, 'f' | 't' | 'r' | 'I' | ' ' | '.' | ',' | ':' | ';' | '(' | ')' | '/') => 0.31,
        (_, 'm' | 'M' | 'W') => 0.86,
        (_, character) if character.is_uppercase() => 0.69,
        _ => 0.556,
    };
    text.chars().map(count).sum::<f32>() * size
}

/// One page being drawn.
#[derive(Default)]
pub struct Page {
    content: Vec<u8>,
}

impl Page {
    fn command(&mut self, command: String) {
        self.content.extend_from_slice(command.as_bytes());
        self.content.push(b'\n');
    }

    /// A text whose baseline starts at (`x`, `y`).
    pub fn text(&mut self, x: f32, y: f32, text: &str, font: Font, size: f32, color: Rgb) {
        self.command(format!("BT /F{} {size:.2} Tf {} rg {x:.2} {:.2} Td", font as usize + 1, fill(color), PAGE_HEIGHT - y));
        self.content.push(b'(');
        for byte in win_ansi(text) {
            if matches!(byte, b'(' | b')' | b'\\') {
                self.content.push(b'\\');
            }
            self.content.push(byte);
        }
        self.content.extend_from_slice(b") Tj ET\n");
    }

    pub fn polyline(&mut self, points: &[(f32, f32)], width: f32, color: Rgb) {
        if points.len() > 1 {
            self.command(format!("{width:.2} w 1 J 1 j {} RG {} S", fill(color), path(points)));
        }
    }

    pub fn polygon(&mut self, points: &[(f32, f32)], color: Rgb) {
        if points.len() > 2 {
            self.command(format!("{} rg {} h f", fill(color), path(points)));
        }
    }

    pub fn rectangle(&mut self, x: f32, y: f32, width: f32, height: f32, color: Rgb) {
        self.polygon(&[(x, y), (x + width, y), (x + width, y + height), (x, y + height)], color);
    }
}

fn fill((red, green, blue): Rgb) -> String {
    format!("{:.3} {:.3} {:.3}", red as f32 / 255.0, green as f32 / 255.0, blue as f32 / 255.0)
}

fn path(points: &[(f32, f32)]) -> String {
    points.iter().enumerate().map(|(index, (x, y))| format!("{x:.2} {:.2} {}", PAGE_HEIGHT - y, if index == 0 { "m" } else { "l" })).collect::<Vec<_>>().join(" ")
}

/// The bytes of `text` as the fonts read them. What they have no letter for is written as the nearest they do have.
fn win_ansi(text: &str) -> Vec<u8> {
    let mut bytes = Vec::with_capacity(text.len());
    for character in text.chars() {
        match character {
            '\t' => bytes.extend_from_slice(b"    "),
            ' '..='~' | '\u{a0}'..='\u{ff}' => bytes.push(character as u8),
            '€' => bytes.push(0x80),
            '…' => bytes.push(0x85),
            '‘' => bytes.push(0x91),
            '’' => bytes.push(0x92),
            '“' => bytes.push(0x93),
            '”' => bytes.push(0x94),
            '•' => bytes.push(0x95),
            '–' => bytes.push(0x96),
            '—' => bytes.push(0x97),
            '♭' => bytes.push(b'b'),
            '♯' => bytes.push(b'#'),
            'ő' => bytes.push(0xF6),
            'ű' => bytes.push(0xFC),
            'Ő' => bytes.push(0xD6),
            'Ű' => bytes.push(0xDC),
            _ => bytes.push(b'?'),
        }
    }
    bytes
}

/// The whole file: the pages after the catalogue and the fonts, and the table that says where each object starts.
pub fn file(pages: &[Page]) -> Vec<u8> {
    const FIRST_PAGE: usize = 3 + FONT_NAMES.len();
    let kids: Vec<String> = (0..pages.len()).map(|index| format!("{} 0 R", FIRST_PAGE + 2 * index)).collect();
    let fonts: Vec<String> = (0..FONT_NAMES.len()).map(|index| format!("/F{} {} 0 R", index + 1, 3 + index)).collect();
    let mut objects: Vec<Vec<u8>> = vec![
        b"<< /Type /Catalog /Pages 2 0 R >>".to_vec(),
        format!("<< /Type /Pages /Kids [{}] /Count {} >>", kids.join(" "), pages.len()).into_bytes(),
    ];
    objects.extend(FONT_NAMES.iter().map(|name| format!("<< /Type /Font /Subtype /Type1 /BaseFont /{name} /Encoding /WinAnsiEncoding >>").into_bytes()));
    for (index, page) in pages.iter().enumerate() {
        let contents = FIRST_PAGE + 2 * index + 1;
        objects.push(format!("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {PAGE_WIDTH} {PAGE_HEIGHT}] /Resources << /Font << {} >> >> /Contents {contents} 0 R >>", fonts.join(" ")).into_bytes());
        let mut stream = format!("<< /Length {} >>\nstream\n", page.content.len()).into_bytes();
        stream.extend_from_slice(&page.content);
        stream.extend_from_slice(b"\nendstream");
        objects.push(stream);
    }
    let mut bytes = b"%PDF-1.4\n%\xE2\xE3\xCF\xD3\n".to_vec();
    let mut offsets = Vec::with_capacity(objects.len());
    for (index, object) in objects.iter().enumerate() {
        offsets.push(bytes.len());
        bytes.extend_from_slice(format!("{} 0 obj\n", index + 1).as_bytes());
        bytes.extend_from_slice(object);
        bytes.extend_from_slice(b"\nendobj\n");
    }
    let table = bytes.len();
    bytes.extend_from_slice(format!("xref\n0 {}\n0000000000 65535 f \n", objects.len() + 1).as_bytes());
    for offset in offsets {
        bytes.extend_from_slice(format!("{offset:010} 00000 n \n").as_bytes());
    }
    bytes.extend_from_slice(format!("trailer\n<< /Size {} /Root 1 0 R >>\nstartxref\n{table}\n%%EOF\n", objects.len() + 1).as_bytes());
    bytes
}
