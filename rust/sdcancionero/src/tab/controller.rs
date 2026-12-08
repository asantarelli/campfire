// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! What the tablature editor holds, with nothing of the screen: the score being written, its saving into the library as a song, and the
//! draft that keeps what is not saved while the app is away. Nothing is written into the library before a save.

use std::collections::BTreeSet;
use std::path::PathBuf;
use std::time::{Duration, Instant};

use chordpro::parser;
use guitarpro::editing::writable;
use guitarpro::editing::{new_score, EditCursor, ScoreEditing, MAX_FRET};
use guitarpro::model::{self, Score};
use guitarpro::playback::DrumRhythm;
use guitarpro::{song, writer};
use library::Library;

/// A four string bass in standard tuning, from the first string.
pub const BASS_STRINGS: [i32; 4] = [43, 38, 33, 28];

/// The figures offered, from the longest.
pub const FIGURE_VALUES: [u8; 6] = [1, 2, 4, 8, 16, 32];

const SECOND_DIGIT_WINDOW: Duration = Duration::from_millis(900);
const DRAFT_DELAY: Duration = Duration::from_secs(1);

/// Which tracks are heard of `count`: those soloed where any is, and otherwise all that are not muted. A solo is heard whether or not
/// it is muted too.
pub fn heard_tracks(count: usize, muted: &BTreeSet<usize>, soloed: &BTreeSet<usize>) -> Vec<usize> {
    let solo: Vec<usize> = (0..count).filter(|track| soloed.contains(track)).collect();
    if solo.is_empty() {
        (0..count).filter(|track| !muted.contains(track)).collect()
    } else {
        solo
    }
}

/// `marked` tracks after the one at `removed` is taken out, those after it having moved up.
fn without_track(marked: &BTreeSet<usize>, removed: usize) -> BTreeSet<usize> {
    marked.iter().filter(|&&track| track != removed).map(|&track| if track > removed { track - 1 } else { track }).collect()
}

/// `name`, numbered from 2 where a track is called so already.
fn free_track_name(name: &str, taken: &[String]) -> String {
    if !taken.iter().any(|known| known == name) {
        return name.to_string();
    }
    (2..).map(|number| format!("{name} {number}")).find(|numbered| !taken.contains(numbered)).unwrap_or_default()
}

/// What a saved score holds, which is what says whether anything changed since.
#[derive(Debug, Clone, PartialEq)]
struct Content {
    score: Score,
    title: String,
    artist: String,
}

/// The score open in the editor.
pub struct Document {
    pub editing: ScoreEditing,
    pub title: String,
    pub artist: String,
    /// The song of the library it was opened from or saved as, `None` for one that has never been saved.
    pub file_name: Option<String>,
    /// What that song holds, or what a new score started as; `None` where it is not known, as for a restored draft.
    saved: Option<Content>,
}

impl Document {
    fn content(&self) -> Content {
        Content { score: self.editing.score().clone(), title: self.title.clone(), artist: self.artist.clone() }
    }

    pub fn is_dirty(&self) -> bool {
        self.saved.as_ref().is_none_or(|saved| saved.score != *self.editing.score() || saved.title != self.title || saved.artist != self.artist)
    }

    /// A score nobody has touched, which another instrument or a score to open may take the place of without asking.
    fn is_untouched(&self) -> bool {
        self.file_name.is_none() && !self.is_dirty() && !self.editing.can_undo()
    }

    /// A score of one silent measure, written in quarters until another figure is picked, with nothing to undo.
    fn blank(template: &Template) -> Document {
        let mut quarters = ScoreEditing::new(new_score(&template.track_name, &template.strings));
        quarters.lasting(model::Duration::new(4));
        let editing = ScoreEditing::new(quarters.score().clone());
        let mut document = Document { editing, title: String::new(), artist: String::new(), file_name: None, saved: None };
        document.saved = Some(document.content());
        document
    }
}

/// What a new score is strung with.
#[derive(Debug, Clone, PartialEq)]
pub struct Template {
    pub track_name: String,
    /// One MIDI note per string, from the first.
    pub strings: Vec<i32>,
}

/// The song text of `content`, written over `previous` where there is a song to keep the other lines of.
fn song_text(content: &Content, previous: &str) -> Option<String> {
    let mut score = content.score.clone();
    score.title = content.title.trim().to_string();
    score.artist = content.artist.trim().to_string();
    let bytes = writer::write(&score)?;
    Some(song::replacing_score(previous, &content.title, &content.artist, &bytes))
}

/// A copy of the imported score a song text holds, saved nowhere yet, so that saving it makes a new song; `None` for a song the
/// editor wrote, which `document_of` opens, and for one whose score cannot be read.
fn copy_of(text: &str) -> Option<Document> {
    let metadata = parser::parse_metadata(text);
    if song::is_editor_made(&metadata.custom) {
        return None;
    }
    let score = guitarpro::read(&song::bytes_of(&metadata.custom)?).ok().filter(|score| !score.headers.is_empty() && !score.tracks.is_empty())?;
    let first_with_strings = score.tracks.iter().position(|track| !track.is_percussion).unwrap_or(0);
    let mut editing = ScoreEditing::new(writable(score));
    editing.on_track(first_with_strings);
    Some(Document { editing, title: metadata.title.unwrap_or_default(), artist: metadata.artist.unwrap_or_default(), file_name: None, saved: None })
}

/// The document a song text holds, as saved as `file_name`; `None` unless the editor wrote its score and it reads back. An imported
/// score is only ever opened as a copy: writing over one would lose what the editor does not keep.
fn document_of(text: &str, file_name: Option<String>) -> Option<Document> {
    let metadata = parser::parse_metadata(text);
    if !song::is_editor_made(&metadata.custom) {
        return None;
    }
    let score = guitarpro::read(&song::bytes_of(&metadata.custom)?).ok()?;
    let is_writable = !score.headers.is_empty()
        && !score.tracks.is_empty()
        && score.tracks.iter().all(|track| track.measures.iter().all(|measure| measure.voices.first().is_some_and(|beats| !beats.is_empty())));
    if !is_writable {
        return None;
    }
    Some(Document { editing: ScoreEditing::new(score), title: metadata.title.unwrap_or_default(), artist: metadata.artist.unwrap_or_default(), file_name, saved: None })
}

/// What may take the place of the score in the editor.
#[derive(Debug, Clone, PartialEq)]
pub enum Replacement {
    New,
    Open(String),
    /// A score made somewhere else and saved nowhere yet.
    Brought(Score),
}

/// How a save ended, where it did not fail.
#[derive(Debug, PartialEq)]
pub enum Saved {
    /// The score has no title yet, and nothing was written.
    NeedsTitle,
    Written,
}

#[derive(Default)]
pub struct Controller {
    document: Option<Document>,
    template: Option<Template>,
    /// What was asked to take the place of a score with changes that are not saved, until the player says so.
    pub pending: Option<Replacement>,
    /// The tracks silenced and those heard alone: how the score is listened to, which is not saved with it.
    muted: BTreeSet<usize>,
    soloed: BTreeSet<usize>,
    pub is_measure_looped: bool,
    /// What the drum machine plays under the score, which is not saved with it.
    pub rhythm: Option<DrumRhythm>,
    /// The digit typed last for a fret: where, what it made, and when.
    typed: Option<(EditCursor, i32, Instant)>,
    /// Where the draft is kept; `None` keeps none.
    draft_path: Option<PathBuf>,
    draft_due: Option<Instant>,
    is_draft_read: bool,
    /// Set as an imported score is opened as a copy, for the player to be told once.
    pub has_opened_copy: bool,
}

impl Controller {
    pub fn new(draft_path: Option<PathBuf>) -> Controller {
        Controller { draft_path, ..Controller::default() }
    }

    pub fn document(&self) -> Option<&Document> {
        self.document.as_ref()
    }

    /// Puts a score on the screen: the draft where there is one, and otherwise a new one strung as `template` says.
    pub fn start(&mut self, template: Template) {
        self.restore();
        let is_replaceable = self.document.as_ref().is_none_or(|shown| shown.is_untouched() && shown.editing.score().tracks[0].strings != template.strings);
        if is_replaceable {
            self.document = Some(Document::blank(&template));
        }
        self.template = Some(template);
    }

    fn restore(&mut self) {
        if self.is_draft_read {
            return;
        }
        self.is_draft_read = true;
        if self.document.is_some() {
            return;
        }
        let Some(text) = self.draft_path.as_ref().and_then(|path| std::fs::read_to_string(path).ok()) else { return };
        let Ok(draft) = serde_json::from_str::<serde_json::Value>(&text) else { return };
        let file_name = draft["fileName"].as_str().filter(|name| !name.is_empty()).map(str::to_string);
        self.document = draft["text"].as_str().and_then(|text| document_of(text, file_name));
    }

    /// Changes the score as `change` says.
    pub fn edit(&mut self, change: impl FnOnce(&mut ScoreEditing)) {
        let Some(shown) = &mut self.document else { return };
        let before = shown.editing.score().clone();
        change(&mut shown.editing);
        if *shown.editing.score() != before {
            self.keep_draft();
        }
    }

    /// The figure of the beat under the cursor, its dot kept unless `is_dotted` says otherwise.
    pub fn figure(&mut self, value: u8, is_dotted: Option<bool>) {
        self.edit(|editing| {
            let is_dotted = is_dotted.unwrap_or(editing.beat().duration.is_dotted);
            editing.lasting(model::Duration { is_dotted, ..model::Duration::new(value) });
        });
    }

    /// The next shorter figure for a positive `direction`, the next longer for a negative one.
    pub fn step_figure(&mut self, direction: i32) {
        let Some(shown) = &self.document else { return };
        let value = shown.editing.beat().duration.value;
        let Some(index) = FIGURE_VALUES.iter().position(|&known| known == value) else { return };
        if let Some(&next) = usize::try_from(index as i32 + direction).ok().and_then(|next| FIGURE_VALUES.get(next)) {
            self.figure(next, None);
        }
    }

    pub fn toggle_dot(&mut self) {
        let Some(duration) = self.document.as_ref().map(|shown| shown.editing.beat().duration) else { return };
        self.figure(duration.value, Some(!duration.is_dotted));
    }

    /// A digit typed for a fret: one typed soon after another on the same note makes a fret of two digits, where there is such.
    pub fn type_digit(&mut self, digit: i32, now: Instant) {
        let Some(cursor) = self.document.as_ref().map(|shown| shown.editing.cursor()) else { return };
        let joined = self
            .typed
            .filter(|&(at, _, when)| at == cursor && now.duration_since(when) < SECOND_DIGIT_WINDOW)
            .map(|(_, fret, _)| fret * 10 + digit)
            .filter(|&fret| fret <= MAX_FRET);
        let fret = joined.unwrap_or(digit);
        self.edit(|editing| editing.write(fret));
        self.typed = joined.is_none().then_some((cursor, fret, now));
    }

    /// Writes `fret` on `string` of the beat under the cursor, or takes it away where it is already there.
    pub fn toggle_note(&mut self, string: u8, fret: i32) {
        self.edit(|editing| {
            editing.at(EditCursor { string, ..editing.cursor() });
            if editing.beat().notes.iter().any(|note| note.string == string && note.fret == fret) {
                editing.erase();
            } else {
                editing.write(fret);
            }
        });
    }

    pub fn is_muted(&self, track: usize) -> bool {
        self.muted.contains(&track)
    }

    pub fn is_soloed(&self, track: usize) -> bool {
        self.soloed.contains(&track)
    }

    pub fn toggle_mute(&mut self, track: usize) {
        if !self.muted.remove(&track) {
            self.muted.insert(track);
        }
    }

    pub fn toggle_solo(&mut self, track: usize) {
        if !self.soloed.remove(&track) {
            self.soloed.insert(track);
        }
    }

    /// The tracks that sound.
    pub fn heard(&self) -> Vec<usize> {
        let count = self.document.as_ref().map_or(0, |shown| shown.editing.score().tracks.len());
        heard_tracks(count, &self.muted, &self.soloed)
    }

    /// A silent track of `strings` called `name`, numbered where another is.
    pub fn add_track(&mut self, name: &str, strings: &[i32]) {
        self.edit(|editing| {
            let taken: Vec<String> = editing.score().tracks.iter().map(|track| track.name.clone()).collect();
            editing.add_track(&free_track_name(name, &taken), strings);
        });
    }

    pub fn remove_track(&mut self) {
        let Some(shown) = &self.document else { return };
        let (removed, count) = (shown.editing.track(), shown.editing.score().tracks.len());
        if count == 1 {
            return;
        }
        self.edit(ScoreEditing::remove_track);
        self.muted = without_track(&self.muted, removed);
        self.soloed = without_track(&self.soloed, removed);
    }

    pub fn details(&mut self, title: &str, artist: &str) {
        let Some(shown) = &mut self.document else { return };
        if shown.title == title && shown.artist == artist {
            return;
        }
        shown.title = title.to_string();
        shown.artist = artist.to_string();
        self.keep_draft();
    }

    /// Puts what `replacement` says in the editor. A score with changes that are not saved is only left once the player says so: the
    /// replacement waits in `pending` for [`Controller::replace`].
    pub fn request(&mut self, replacement: Replacement, library: &Library) -> Result<(), String> {
        self.restore();
        if let Some(shown) = &self.document {
            if matches!(&replacement, Replacement::Open(name) if shown.file_name.as_ref() == Some(name)) {
                return Ok(());
            }
            if shown.is_dirty() {
                self.pending = Some(replacement);
                return Ok(());
            }
        }
        self.replace(replacement, library)
    }

    /// [`Controller::request`] without the question, which the player has answered.
    pub fn replace(&mut self, replacement: Replacement, library: &Library) -> Result<(), String> {
        let shown = match replacement {
            Replacement::New => match &self.template {
                Some(template) => Document::blank(template),
                None => return Ok(()),
            },
            Replacement::Open(name) => {
                let unreadable = || "Esta partitura no se puede abrir en el editor.".to_string();
                let text = library.read_song(&name).map_err(|error| error.to_string())?.ok_or_else(unreadable)?;
                match document_of(&text, Some(name)) {
                    Some(mut opened) => {
                        opened.saved = Some(opened.content());
                        opened
                    }
                    None => {
                        let copy = copy_of(&text).ok_or_else(unreadable)?;
                        self.has_opened_copy = true;
                        copy
                    }
                }
            }
            Replacement::Brought(score) => Document { editing: ScoreEditing::new(score), title: String::new(), artist: String::new(), file_name: None, saved: None },
        };
        self.document = Some(shown);
        // Another score in the editor has every track of it heard.
        self.muted.clear();
        self.soloed.clear();
        self.keep_draft();
        Ok(())
    }

    /// Saves the score as a song, over the one it came from.
    pub fn save(&mut self, library: &Library) -> Result<Saved, String> {
        let Some(shown) = &mut self.document else { return Ok(Saved::NeedsTitle) };
        if shown.title.trim().is_empty() {
            return Ok(Saved::NeedsTitle);
        }
        let describe = |error: std::io::Error| format!("No se pudo guardar: {error}");
        let existing = match &shown.file_name {
            Some(name) => library.read_song(name).map_err(describe)?.map(|text| (name.clone(), text)),
            None => None,
        };
        let (name, previous) = match existing {
            Some(found) => found,
            None => {
                let artist = Some(shown.artist.trim()).filter(|artist| !artist.is_empty());
                (library.free_song_name(artist, shown.title.trim()).map_err(describe)?, String::new())
            }
        };
        let content = shown.content();
        let text = song_text(&content, &previous).ok_or("No se pudo escribir la partitura.")?;
        library.write_song(&name, &text).map_err(describe)?;
        shown.file_name = Some(name);
        shown.saved = Some(content);
        self.keep_draft();
        Ok(Saved::Written)
    }

    fn keep_draft(&mut self) {
        self.draft_due = Some(Instant::now() + DRAFT_DELAY);
    }

    /// Writes the draft once what changed has had time to settle. Answers how long is left to wait for it, where anything waits.
    pub fn tick(&mut self, now: Instant) -> Option<Duration> {
        let due = self.draft_due?;
        if now >= due {
            self.flush_draft();
            return None;
        }
        Some(due - now)
    }

    /// Writes a draft that waits now, as the screen or the app is left.
    pub fn flush_draft(&mut self) {
        if self.draft_due.take().is_none() {
            return;
        }
        let (Some(path), Some(shown)) = (&self.draft_path, &self.document) else { return };
        let text = shown.is_dirty().then(|| song_text(&shown.content(), "")).flatten();
        let written = match text {
            Some(text) => std::fs::write(path, serde_json::json!({ "fileName": shown.file_name.clone().unwrap_or_default(), "text": text }).to_string()),
            None => match std::fs::remove_file(path) {
                Err(error) if error.kind() != std::io::ErrorKind::NotFound => Err(error),
                _ => Ok(()),
            },
        };
        if let Err(error) = written {
            eprintln!("The tablature draft could not be written: {error}");
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn folder(name: &str) -> PathBuf {
        let path = std::env::temp_dir().join(format!("sdcancionero-tab-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&path);
        std::fs::create_dir_all(&path).unwrap();
        path
    }

    fn guitar() -> Template {
        Template { track_name: "Guitarra".to_string(), strings: vec![64, 59, 55, 50, 45, 40] }
    }

    fn started(root: &std::path::Path) -> (Controller, Library) {
        let library = Library::open(root.join("library")).unwrap();
        let mut controller = Controller::new(Some(root.join("tab-draft.json")));
        controller.start(guitar());
        (controller, library)
    }

    fn fret_of(controller: &Controller) -> Option<i32> {
        controller.document().unwrap().editing.beat().notes.first().map(|note| note.fret)
    }

    #[test]
    fn two_digits_typed_quickly_make_one_fret_and_slowly_two() {
        let root = folder("digits");
        let (mut controller, _) = started(&root);
        let now = Instant::now();
        controller.type_digit(1, now);
        controller.type_digit(2, now + Duration::from_millis(200));
        assert_eq!(fret_of(&controller), Some(12));
        controller.type_digit(3, now + Duration::from_millis(400));
        assert_eq!(fret_of(&controller), Some(3));
        controller.type_digit(9, now + Duration::from_secs(5));
        assert_eq!(fret_of(&controller), Some(9));
    }

    #[test]
    fn a_save_needs_a_title_and_the_song_opens_again() {
        let root = folder("save");
        let (mut controller, library) = started(&root);
        controller.toggle_note(1, 5);
        assert_eq!(controller.save(&library), Ok(Saved::NeedsTitle));
        controller.details("Mi tema", "Yo");
        assert_eq!(controller.save(&library), Ok(Saved::Written));
        assert!(!controller.document().unwrap().is_dirty());
        let name = controller.document().unwrap().file_name.clone().unwrap();
        assert_eq!(name, "yo-mi_tema.cho");
        controller.replace(Replacement::New, &library).unwrap();
        controller.request(Replacement::Open(name), &library).unwrap();
        assert_eq!(controller.document().unwrap().title, "Mi tema");
        assert_eq!(fret_of(&controller), Some(5));
    }

    #[test]
    fn changes_not_saved_are_asked_about_and_kept_as_a_draft() {
        let root = folder("draft");
        let (mut controller, library) = started(&root);
        controller.toggle_note(2, 3);
        controller.request(Replacement::New, &library).unwrap();
        assert_eq!(controller.pending, Some(Replacement::New));
        assert_eq!(fret_of(&controller), Some(3));
        controller.flush_draft();
        let (restored, _) = started(&root);
        assert_eq!(fret_of(&restored), Some(3));
        assert!(restored.document().unwrap().is_dirty());
    }

    #[test]
    fn an_imported_score_opens_as_a_copy_and_is_saved_as_a_song_of_its_own() {
        let root = folder("copy");
        let (mut controller, library) = started(&root);
        let mut editing = ScoreEditing::new(new_score("Guitarra", &guitar().strings));
        editing.write(7);
        let bytes = writer::write(editing.score()).unwrap();
        let imported = song::replacing_score("", "Suya", "Otro", &bytes).replace("{meta: score-editor 1}", "");
        library.write_song("importada.cho", &imported).unwrap();
        controller.request(Replacement::Open("importada.cho".to_string()), &library).unwrap();
        assert!(controller.has_opened_copy);
        assert_eq!(controller.document().unwrap().file_name, None);
        assert_eq!(fret_of(&controller), Some(7));
        assert_eq!(controller.save(&library), Ok(Saved::Written));
        assert_eq!(library.read_song("importada.cho").unwrap(), Some(imported));
        assert_eq!(controller.document().unwrap().file_name.as_deref(), Some("otro-suya.cho"));
    }

    #[test]
    fn a_solo_wins_over_a_mute_and_both_move_with_a_removed_track() {
        let root = folder("tracks");
        let (mut controller, _) = started(&root);
        controller.add_track("Bajo", &BASS_STRINGS);
        controller.add_track("Bajo", &BASS_STRINGS);
        assert_eq!(controller.document().unwrap().editing.written().name, "Bajo 2");
        controller.toggle_mute(0);
        assert_eq!(controller.heard(), vec![1, 2]);
        controller.toggle_solo(0);
        assert_eq!(controller.heard(), vec![0]);
        controller.toggle_solo(0);
        controller.toggle_solo(2);
        controller.edit(|editing| editing.on_track(1));
        controller.remove_track();
        assert_eq!(controller.heard(), vec![1]);
    }
}
