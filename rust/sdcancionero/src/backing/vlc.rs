// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! A VLC without a window that the app starts for itself and speaks to over its HTTP interface, on a port of this computer only
//! and behind a password made up for the occasion.

use std::hash::{BuildHasher, Hasher, RandomState};
use std::io::{Read, Write};
use std::net::{Ipv4Addr, SocketAddr, TcpListener, TcpStream};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::time::Duration;

use serde_json::Value;

const TIMEOUT: Duration = Duration::from_secs(2);
const START_ATTEMPTS: usize = 80;
const START_POLL: Duration = Duration::from_millis(100);

/// What VLC says about what it is playing.
#[derive(Debug, Clone, PartialEq)]
pub struct VlcStatus {
    /// `playing`, `paused`, or `stopped`.
    pub state: String,
    pub length_seconds: u64,
    /// How far into the track, from 0 to 1, which is finer than the whole seconds VLC counts its time in.
    pub position: f64,
    pub rate: f64,
}

pub fn parse_status(text: &str) -> Option<VlcStatus> {
    let value: Value = serde_json::from_str(text).ok()?;
    Some(VlcStatus {
        state: value.get("state")?.as_str()?.to_string(),
        length_seconds: value.get("length").and_then(Value::as_i64).map_or(0, |length| length.max(0) as u64),
        position: value.get("position").and_then(Value::as_f64).unwrap_or(0.0).clamp(0.0, 1.0),
        rate: value.get("rate").and_then(Value::as_f64).unwrap_or(1.0),
    })
}

/// VLC where its installer puts it, `None` where it is not installed.
pub fn find_executable() -> Option<PathBuf> {
    ["ProgramW6432", "ProgramFiles", "ProgramFiles(x86)"]
        .iter()
        .filter_map(std::env::var_os)
        .map(|folder| PathBuf::from(folder).join("VideoLAN").join("VLC").join("vlc.exe"))
        .find(|path| path.is_file())
}

/// The address VLC is given a file by, every byte that is not plain percent encoded.
pub fn file_address(path: &Path) -> String {
    let path = path.to_string_lossy().replace('\\', "/");
    // A share of the network is named by its host where a disk has nothing.
    let (start, rest) = match path.strip_prefix("//") {
        Some(share) => ("file://", share),
        None => ("file:///", path.trim_start_matches('/')),
    };
    format!("{start}{}", percent_encode(rest, b"/:"))
}

fn percent_encode(text: &str, kept: &[u8]) -> String {
    text.bytes()
        .map(|byte| {
            if byte.is_ascii_alphanumeric() || b"-._~".contains(&byte) || kept.contains(&byte) {
                (byte as char).to_string()
            } else {
                format!("%{byte:02X}")
            }
        })
        .collect()
}

fn base64(bytes: &[u8]) -> String {
    const ALPHABET: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    bytes
        .chunks(3)
        .flat_map(|chunk| {
            let group = (0..3).fold(0u32, |group, index| group << 8 | u32::from(chunk.get(index).copied().unwrap_or(0)));
            (0..4).map(move |index| if index <= chunk.len() { ALPHABET[(group >> (18 - 6 * index) & 63) as usize] as char } else { '=' })
        })
        .collect()
}

pub struct Vlc {
    process: Child,
    port: u16,
    authorization: String,
}

impl Vlc {
    /// Starts `executable` and waits for it to answer, `None` where it does not.
    pub fn start(executable: &Path) -> Option<Vlc> {
        let port = TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).and_then(|listener| listener.local_addr()).ok()?.port();
        // The seeds of the standard library's hashes are the system's randomness.
        let password = format!("{:016x}{:016x}", RandomState::new().build_hasher().finish(), RandomState::new().build_hasher().finish());
        let process = Command::new(executable)
            .args(["-I", "dummy", "--dummy-quiet", "--extraintf", "http", "--http-host", "127.0.0.1"])
            .args(["--http-port", &port.to_string(), "--http-password", &password])
            .args(["--no-video", "--no-one-instance", "--ignore-config"])
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .spawn()
            .ok()?;
        let mut vlc = Vlc { process, port, authorization: format!("Basic {}", base64(format!(":{password}").as_bytes())) };
        for _ in 0..START_ATTEMPTS {
            if vlc.request(&[]).is_some() {
                return Some(vlc);
            }
            if !vlc.is_alive() {
                return None;
            }
            std::thread::sleep(START_POLL);
        }
        None
    }

    pub fn is_alive(&mut self) -> bool {
        matches!(self.process.try_wait(), Ok(None))
    }

    /// Sends the command in `parameters`, if any, and answers where VLC stands, which may still be from before the command.
    pub fn request(&self, parameters: &[(&str, &str)]) -> Option<VlcStatus> {
        let query: String = parameters.iter().enumerate().map(|(index, (name, value))| format!("{}{name}={}", if index == 0 { "?" } else { "&" }, percent_encode(value, b""))).collect();
        let address = SocketAddr::from((Ipv4Addr::LOCALHOST, self.port));
        let mut stream = TcpStream::connect_timeout(&address, TIMEOUT).ok()?;
        stream.set_read_timeout(Some(TIMEOUT)).ok()?;
        stream.set_write_timeout(Some(TIMEOUT)).ok()?;
        // HTTP 1.0, so that the answer comes whole and the connection closes behind it.
        write!(stream, "GET /requests/status.json{query} HTTP/1.0\r\nHost: 127.0.0.1\r\nAuthorization: {}\r\n\r\n", self.authorization).ok()?;
        let mut answer = Vec::new();
        stream.read_to_end(&mut answer).ok()?;
        let answer = String::from_utf8_lossy(&answer);
        let (head, body) = answer.split_once("\r\n\r\n")?;
        if head.split_whitespace().nth(1) != Some("200") {
            return None;
        }
        parse_status(body)
    }
}

/// VLC is a process of its own, which would otherwise go on playing after the app is closed.
impl Drop for Vlc {
    fn drop(&mut self) {
        let _ = self.process.kill();
        let _ = self.process.wait();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_status_is_read_and_anything_else_is_not_one() {
        let status = parse_status(r#"{"state":"paused","length":20,"position":0.155,"rate":0.75}"#).unwrap();
        assert_eq!(status, VlcStatus { state: "paused".into(), length_seconds: 20, position: 0.155, rate: 0.75 });
        assert_eq!(parse_status("<html>401</html>"), None);
    }

    #[test]
    fn a_path_becomes_an_address_and_a_password_a_header() {
        assert_eq!(file_address(Path::new(r"D:\Pistas\Ñandú 100%+.mp3")), "file:///D:/Pistas/%C3%91and%C3%BA%20100%25%2B.mp3");
        assert_eq!(file_address(Path::new(r"\\nas\musica\a.mp3")), "file://nas/musica/a.mp3");
        assert_eq!(base64(b":secret"), "OnNlY3JldA==");
        assert_eq!(base64(b"abc"), "YWJj");
        assert_eq!(base64(b"abcd"), "YWJjZA==");
    }
}
