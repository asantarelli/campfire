// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The audio file a song is played along with, `{meta: audio name.mp3}`: a file name and never a path, since every device keeps
//! its audio in a folder of its own.

use std::collections::BTreeMap;

use crate::directives;
use crate::edit::body_start_index;
use crate::text_rewriter::join_lines;

const KEY: &str = "audio";

/// The file name the custom metadata of a song declares, or `None` where it declares none.
pub fn audio_of(custom: &BTreeMap<String, Vec<String>>) -> Option<String> {
    custom
        .iter()
        .find(|(key, _)| key.eq_ignore_ascii_case(KEY))
        .and_then(|(_, values)| values.iter().find(|value| !value.trim().is_empty()))
        .map(|value| value.trim().to_string())
}

/// `text` with `file_name` as its audio: the first audio line is rewritten in place and every other one dropped, or a new one is
/// written into the header. No name removes them all.
pub fn set_audio(text: &str, file_name: Option<&str>) -> String {
    let name: String = file_name.unwrap_or("").chars().filter(|c| !matches!(c, '{' | '}' | '\n' | '\r')).collect();
    let new_line = Some(name.trim()).filter(|name| !name.is_empty()).map(|name| format!("{{meta: {KEY} {name}}}"));
    let lines = directives::split_lines(text);
    let mut kept: Vec<String> = Vec::with_capacity(lines.len() + 1);
    let mut has_written = false;
    for line in &lines {
        if !is_audio(line) {
            kept.push(line.clone());
        } else if let (Some(new_line), false) = (&new_line, has_written) {
            kept.push(new_line.clone());
            has_written = true;
        }
    }
    if let (Some(new_line), false) = (new_line, has_written) {
        // After the last header line that says something, else at the top.
        let after = (0..body_start_index(&kept))
            .rev()
            .find(|&index| !kept[index].trim().is_empty() && !kept[index].trim().starts_with('#'))
            .map_or(0, |index| index + 1);
        kept.insert(after, new_line);
    }
    if kept == lines {
        text.to_string()
    } else {
        join_lines(&kept, text)
    }
}

fn is_audio(line: &str) -> bool {
    directives::match_directive(line.trim()).is_some_and(|directive| {
        directive.name == "meta" && directive.value.as_deref().is_some_and(|value| value.split_whitespace().next().is_some_and(|key| key.eq_ignore_ascii_case(KEY)))
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::notation::ChordNotation;
    use crate::parser;

    #[test]
    fn the_audio_is_written_into_the_header_and_read_back() {
        let text = set_audio("{title: Zamba}\n\n[C]Line\n", Some("zamba en do.mp3"));
        assert_eq!(text, "{title: Zamba}\n{meta: audio zamba en do.mp3}\n\n[C]Line\n");
        assert_eq!(audio_of(&parser::parse(&text, ChordNotation::Standard).metadata.custom).as_deref(), Some("zamba en do.mp3"));
    }

    #[test]
    fn another_file_takes_the_line_and_none_takes_it_out() {
        let text = "{title: Zamba}\r\n{meta: audio old.mp3}\r\n{key: C}\r\n";
        assert_eq!(set_audio(text, Some("new.mp3")), "{title: Zamba}\r\n{meta: audio new.mp3}\r\n{key: C}\r\n");
        assert_eq!(set_audio(text, None), "{title: Zamba}\r\n{key: C}\r\n");
    }
}
