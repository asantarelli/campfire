// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The little of XML a `score.gpif` uses: elements, attributes, text, CDATA and the predefined entities. A DTD is refused, and so is
//! a document with more elements, or nested deeper, than any score has. The elements are held in one list and name their children by
//! number, so that a hostile document costs no recursion.

use crate::Error;

const MAX_ELEMENTS: usize = 1_500_000;
const MAX_DEPTH: usize = 64;

#[derive(Default)]
struct Element {
    name: String,
    attributes: Vec<(String, String)>,
    content: String,
    children: Vec<usize>,
}

pub struct Document {
    elements: Vec<Element>,
}

/// One element of a document.
#[derive(Clone, Copy)]
pub struct Node<'a> {
    document: &'a Document,
    index: usize,
}

impl Document {
    pub fn parse(xml: &str) -> Result<Document, Error> {
        // The first element stands for the document, whose only child is the root.
        let mut elements = vec![Element::default()];
        let mut stack = vec![0];
        let mut rest = xml;
        while !rest.is_empty() {
            let open = *stack.last().unwrap_or(&0);
            if !rest.starts_with('<') {
                let end = rest.find('<').unwrap_or(rest.len());
                elements[open].content.push_str(&decoded(&rest[..end]));
                rest = &rest[end..];
            } else if let Some(data) = rest.strip_prefix("<![CDATA[") {
                let (text, after) = data.split_once("]]>").ok_or_else(corrupt)?;
                elements[open].content.push_str(text);
                rest = after;
            } else if let Some(comment) = rest.strip_prefix("<!--") {
                rest = comment.split_once("-->").ok_or_else(corrupt)?.1;
            } else if let Some(instruction) = rest.strip_prefix("<?") {
                rest = instruction.split_once("?>").ok_or_else(corrupt)?.1;
            } else if rest.starts_with("<!") {
                return Err(corrupt());
            } else if let Some(closing) = rest.strip_prefix("</") {
                let (name, after) = closing.split_once('>').ok_or_else(corrupt)?;
                if stack.len() == 1 || name.trim() != elements[open].name {
                    return Err(corrupt());
                }
                stack.pop();
                rest = after;
            } else {
                if elements.len() > MAX_ELEMENTS {
                    return Err(corrupt());
                }
                let (element, is_closed, after) = opening(&rest[1..])?;
                let index = elements.len();
                elements.push(element);
                elements[open].children.push(index);
                if !is_closed {
                    stack.push(index);
                    if stack.len() > MAX_DEPTH {
                        return Err(corrupt());
                    }
                }
                rest = after;
            }
        }
        if stack.len() != 1 || elements[0].children.is_empty() {
            return Err(corrupt());
        }
        Ok(Document { elements })
    }

    pub fn root(&self) -> Node<'_> {
        Node { document: self, index: self.elements[0].children[0] }
    }
}

impl<'a> Node<'a> {
    fn element(self) -> &'a Element {
        &self.document.elements[self.index]
    }

    pub fn name(self) -> &'a str {
        &self.element().name
    }

    pub fn text(self) -> &'a str {
        self.element().content.trim()
    }

    pub fn attribute(self, name: &str) -> Option<&'a str> {
        self.element().attributes.iter().find(|(key, _)| key == name).map(|(_, value)| value.as_str())
    }

    pub fn children(self) -> impl Iterator<Item = Node<'a>> {
        self.element().children.iter().map(move |index| Node { document: self.document, index: *index })
    }

    pub fn child(self, name: &str) -> Option<Node<'a>> {
        self.children().find(|child| child.name() == name)
    }

    pub fn child_text(self, name: &str) -> &'a str {
        self.child(name).map_or("", Node::text)
    }

    pub fn all(self, name: &'a str) -> impl Iterator<Item = Node<'a>> {
        self.children().filter(move |child| child.name() == name)
    }

    /// The words of the child called `name`, which a file writes with spaces between them.
    pub fn words(self, name: &str) -> impl Iterator<Item = &'a str> {
        self.child_text(name).split_ascii_whitespace()
    }
}

/// The element that starts `rest` (after its `<`), whether it closes itself, and what follows it.
fn opening(rest: &str) -> Result<(Element, bool, &str), Error> {
    let (name, mut rest) = word(rest)?;
    let mut element = Element { name: name.to_string(), ..Element::default() };
    loop {
        rest = rest.trim_start();
        if let Some(after) = rest.strip_prefix("/>") {
            return Ok((element, true, after));
        }
        if let Some(after) = rest.strip_prefix('>') {
            return Ok((element, false, after));
        }
        let (key, after) = word(rest)?;
        let value = after.trim_start().strip_prefix('=').ok_or_else(corrupt)?.trim_start();
        let quote = value.chars().next().filter(|quote| *quote == '"' || *quote == '\'').ok_or_else(corrupt)?;
        let (value, after) = value[1..].split_once(quote).ok_or_else(corrupt)?;
        element.attributes.push((key.to_string(), decoded(value)));
        rest = after;
    }
}

fn word(rest: &str) -> Result<(&str, &str), Error> {
    let end = rest.find(|character: char| !(character.is_alphanumeric() || "_:.-".contains(character))).unwrap_or(rest.len());
    if end == 0 {
        return Err(corrupt());
    }
    Ok(rest.split_at(end))
}

/// The text with its entities read; an ampersand that starts none stays as it is.
fn decoded(raw: &str) -> String {
    if !raw.contains('&') {
        return raw.to_string();
    }
    let mut text = String::with_capacity(raw.len());
    let mut rest = raw;
    while let Some(at) = rest.find('&') {
        text.push_str(&rest[..at]);
        rest = &rest[at..];
        let entity = rest.bytes().take(10).position(|byte| byte == b';').and_then(|end| Some((entity_of(&rest[1..end])?, end)));
        match entity {
            Some((character, end)) => {
                text.push(character);
                rest = &rest[end + 1..];
            }
            None => {
                text.push('&');
                rest = &rest[1..];
            }
        }
    }
    text.push_str(rest);
    text
}

fn entity_of(name: &str) -> Option<char> {
    match name {
        "amp" => Some('&'),
        "lt" => Some('<'),
        "gt" => Some('>'),
        "quot" => Some('"'),
        "apos" => Some('\''),
        _ => {
            let number = name.strip_prefix('#')?;
            let code = match number.strip_prefix('x') {
                Some(hex) => u32::from_str_radix(hex, 16).ok()?,
                None => number.parse().ok()?,
            };
            char::from_u32(code).filter(|character| *character != '\0' && code <= 0xFFFF)
        }
    }
}

fn corrupt() -> Error {
    Error::Corrupt("XML")
}
