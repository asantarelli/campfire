// This file is part of Campfire.
// Copyright (c) Pandula Péter 2017-2026.
// https://github.com/pandulapeter/campfire
//
// This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
// If a copy of the MPL was not distributed with this file, You can obtain one at
// https://mozilla.org/MPL/2.0/.

//! The places a note of one part may start and end at. A player is never quite in time, so every quarter is taken as divided in
//! thirty-seconds or in triplets, whichever its notes are nearer to, and each note is moved to the closest of those places.

use std::collections::{BTreeMap, BTreeSet};

use crate::model::QUARTER_TICKS;

const STRAIGHT: u32 = QUARTER_TICKS / 8;
const TRIPLET: u32 = QUARTER_TICKS / 6;

pub(super) struct Grid {
    /// The quarters divided in triplets, counted from the start.
    triplets: BTreeSet<u32>,
}

impl Grid {
    pub(super) fn new(onsets: impl Iterator<Item = u32>) -> Grid {
        let mut quarters: BTreeMap<u32, Vec<u32>> = BTreeMap::new();
        for onset in onsets {
            quarters.entry(onset / QUARTER_TICKS).or_default().push(onset % QUARTER_TICKS);
        }
        let off = |onsets: &[u32], step: u32| -> u32 { onsets.iter().map(|&onset| onset.abs_diff(nearest(onset, step))).sum() };
        let triplets = quarters.into_iter().filter(|(_, onsets)| off(onsets, TRIPLET) < off(onsets, STRAIGHT)).map(|(quarter, _)| quarter).collect();
        Grid { triplets }
    }

    pub(super) fn is_triplet(&self, tick: u32) -> bool {
        self.triplets.contains(&(tick / QUARTER_TICKS))
    }

    pub(super) fn step(&self, tick: u32) -> u32 {
        if self.is_triplet(tick) {
            TRIPLET
        } else {
            STRAIGHT
        }
    }

    pub(super) fn snapped(&self, tick: u32) -> u32 {
        let quarter = tick / QUARTER_TICKS * QUARTER_TICKS;
        quarter + nearest(tick - quarter, self.step(tick))
    }

    /// Where the quarters in triplets between `from` and `to` start and end, which no figure may cross.
    pub(super) fn bounds(&self, from: u32, to: u32) -> impl Iterator<Item = u32> + '_ {
        self.triplets
            .range(from / QUARTER_TICKS..=to / QUARTER_TICKS)
            .flat_map(|quarter| [quarter * QUARTER_TICKS, (quarter + 1) * QUARTER_TICKS])
            .filter(move |tick| (from..=to).contains(tick))
    }
}

fn nearest(tick: u32, step: u32) -> u32 {
    (tick + step / 2) / step * step
}
