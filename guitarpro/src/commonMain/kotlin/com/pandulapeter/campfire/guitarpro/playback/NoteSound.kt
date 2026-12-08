/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.playback

/** How much the hand holds a string while it sounds: not at all, with the palm on the bridge, or so much that it only clicks. */
public enum class Muting { NONE, PALM, DEAD }

/** Where the pitch of a sounding note is [ms] after it starts, in semitones over the one it was struck at. */
public data class PitchPoint(val ms: Double, val semitones: Double)

/** A stretch of a sounding note, in milliseconds from its start. */
public data class TimeSpan(val fromMs: Double, val toMs: Double)
