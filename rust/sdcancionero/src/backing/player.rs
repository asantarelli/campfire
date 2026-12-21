// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! One track at a time, played by VLC from a thread of its own so that the window never waits for it. The repeated stretch is
//! kept here too, so that it goes on while the window is not drawn.

use std::path::PathBuf;
use std::sync::mpsc::{Receiver, RecvTimeoutError, Sender};
use std::sync::{Arc, Mutex};
use std::thread::JoinHandle;
use std::time::Duration;

use super::vlc::{self, Vlc, VlcStatus};

const POLL: Duration = Duration::from_millis(150);
const PLAY_ATTEMPTS: usize = 40;
const PLAY_POLL: Duration = Duration::from_millis(50);

pub enum Command {
    PlayPause(PathBuf),
    /// Plays from the start of the repeated stretch, or of the track where none is marked.
    Restart(PathBuf),
    Seek(u64),
    Speed(f32),
    /// The start and the end, in milliseconds, of the stretch to repeat.
    Repeat(Option<(u64, u64)>),
    Stop,
}

#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct Status {
    pub is_playing: bool,
    pub position_ms: u64,
    /// 0 until the track has been loaded, which the first play does.
    pub duration_ms: u64,
    pub has_failed: bool,
}

pub struct Player {
    sender: Option<Sender<Command>>,
    status: Arc<Mutex<Status>>,
    worker: Option<JoinHandle<()>>,
}

impl Player {
    pub fn new() -> Player {
        let (sender, receiver) = std::sync::mpsc::channel();
        let status = Arc::new(Mutex::new(Status::default()));
        let shared = status.clone();
        let worker = std::thread::spawn(move || Worker::default().run(receiver, &shared));
        Player { sender: Some(sender), status, worker: Some(worker) }
    }

    pub fn send(&self, command: Command) {
        if let Some(sender) = &self.sender {
            let _ = sender.send(command);
        }
    }

    pub fn status(&self) -> Status {
        self.status.lock().map(|status| *status).unwrap_or_default()
    }
}

/// Waits for the thread, which takes VLC with it: a process that is left behind would go on playing.
impl Drop for Player {
    fn drop(&mut self) {
        self.sender = None;
        if let Some(worker) = self.worker.take() {
            let _ = worker.join();
        }
    }
}

/// What the thread knows: VLC, once a play has started it, and what it was asked for that VLC forgets - the speed, which it puts
/// back to normal when a track ends, and the place asked for in an ended track, which it does not jump in.
struct Worker {
    vlc: Option<Vlc>,
    loaded: Option<PathBuf>,
    speed: f32,
    repeat: Option<(u64, u64)>,
    pending_ms: Option<u64>,
    length_seconds: u64,
    has_failed: bool,
}

impl Default for Worker {
    fn default() -> Self {
        Worker { vlc: None, loaded: None, speed: 1.0, repeat: None, pending_ms: None, length_seconds: 0, has_failed: false }
    }
}

impl Worker {
    fn run(mut self, receiver: Receiver<Command>, shared: &Mutex<Status>) {
        loop {
            // Nothing to poll while nothing is loaded.
            let command = if self.loaded.is_some() {
                receiver.recv_timeout(POLL)
            } else {
                receiver.recv().map_err(|_| RecvTimeoutError::Disconnected)
            };
            match command {
                Ok(command) => self.handle(command),
                Err(RecvTimeoutError::Timeout) => {}
                Err(RecvTimeoutError::Disconnected) => break,
            }
            let status = self.status();
            if let Ok(mut shared) = shared.lock() {
                *shared = status;
            }
        }
    }

    fn request(&self, parameters: &[(&str, &str)]) -> Option<VlcStatus> {
        self.vlc.as_ref()?.request(parameters)
    }

    fn state(&self) -> String {
        self.request(&[]).map(|status| status.state).unwrap_or_default()
    }

    fn handle(&mut self, command: Command) {
        match command {
            Command::PlayPause(path) => {
                if self.loaded.as_ref() == Some(&path) && self.state() == "playing" {
                    self.request(&[("command", "pl_forcepause")]);
                } else {
                    self.has_failed = !self.play(path);
                }
            }
            Command::Restart(path) => {
                self.has_failed = !self.play(path);
                if !self.has_failed {
                    self.seek(self.repeat.map_or(0, |(start, _)| start));
                }
            }
            Command::Seek(position_ms) => self.seek(position_ms),
            Command::Speed(speed) => {
                self.speed = speed;
                self.request(&[("command", "rate"), ("val", &speed.to_string())]);
            }
            Command::Repeat(repeat) => self.repeat = repeat,
            Command::Stop => {
                self.request(&[("command", "pl_stop")]);
                self.request(&[("command", "pl_empty")]);
                self.loaded = None;
                self.repeat = None;
                self.pending_ms = None;
                self.length_seconds = 0;
                self.has_failed = false;
                self.speed = 1.0;
            }
        }
    }

    /// Plays `path` from where it stands, or from the start where it is not the loaded track or that has ended.
    fn play(&mut self, path: PathBuf) -> bool {
        if !self.vlc.as_mut().is_some_and(Vlc::is_alive) {
            self.loaded = None;
            self.vlc = vlc::find_executable().and_then(|executable| Vlc::start(&executable));
        }
        if self.vlc.is_none() {
            return false;
        }
        let state = self.state();
        let is_loaded = self.loaded.as_ref() == Some(&path) && (state == "playing" || state == "paused");
        if !is_loaded {
            if self.loaded.as_ref() != Some(&path) {
                self.pending_ms = None;
                self.length_seconds = 0;
            }
            if !self.start(path) {
                return false;
            }
        } else if state == "paused" {
            self.request(&[("command", "pl_forceresume")]);
        }
        self.request(&[("command", "rate"), ("val", &self.speed.to_string())]);
        if let Some(position) = self.pending_ms.take() {
            self.jump(position);
        }
        true
    }

    /// Loads `path` and waits for it to sound, so that what follows - a jump, the speed - has a track to act on.
    fn start(&mut self, path: PathBuf) -> bool {
        self.request(&[("command", "pl_empty")]);
        self.request(&[("command", "in_play"), ("input", &vlc::file_address(&path))]);
        self.loaded = Some(path);
        for _ in 0..PLAY_ATTEMPTS {
            let Some(status) = self.request(&[]) else {
                return false;
            };
            if status.state == "playing" && status.length_seconds > 0 {
                self.length_seconds = status.length_seconds;
                return true;
            }
            std::thread::sleep(PLAY_POLL);
        }
        self.state() == "playing"
    }

    fn seek(&mut self, position_ms: u64) {
        let state = self.state();
        if state == "playing" || state == "paused" {
            self.jump(position_ms);
        } else {
            self.pending_ms = Some(position_ms);
        }
    }

    /// By percentage of the length, the one way VLC takes a place finer than a whole second.
    fn jump(&self, position_ms: u64) {
        if self.length_seconds == 0 {
            return;
        }
        let percent = (position_ms as f64 / (self.length_seconds as f64 * 10.0)).clamp(0.0, 100.0);
        self.request(&[("command", "seek"), ("val", &format!("{percent:.3}%"))]);
    }

    /// Where the track stands, after putting back the speed and going back to the start of a stretch that is past its end.
    fn status(&mut self) -> Status {
        let mut status = Status { has_failed: self.has_failed, duration_ms: self.length_seconds * 1000, ..Status::default() };
        if self.loaded.is_none() {
            return status;
        }
        let Some(vlc) = self.request(&[]) else {
            return status;
        };
        if vlc.length_seconds > 0 {
            self.length_seconds = vlc.length_seconds;
        }
        status.duration_ms = self.length_seconds * 1000;
        status.is_playing = vlc.state == "playing";
        let is_loaded = status.is_playing || vlc.state == "paused";
        status.position_ms = self.pending_ms.filter(|_| !is_loaded).unwrap_or((vlc.position * self.length_seconds as f64 * 1000.0) as u64);
        if status.is_playing && (vlc.rate - f64::from(self.speed)).abs() > 0.001 {
            self.request(&[("command", "rate"), ("val", &self.speed.to_string())]);
        }
        if let Some((start, end)) = self.repeat {
            if status.is_playing && status.position_ms >= end {
                self.jump(start);
                status.position_ms = start;
            }
        }
        status
    }
}
