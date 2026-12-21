/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.backingTrack

/** A stretch of a track to be repeated, from its two marks: none, the first one (A), or both. */
internal data class TrackLoop(
    val startMillis: Long? = null,
    val endMillis: Long? = null,
) {

    val isComplete get() = endMillis != null

    /**
     * What the next press of the A–B button makes of this: the start at [positionMillis], then the end there, then nothing again.
     * A second mark before the first one, or all but on it, moves the start instead, and the end stays clear of the very end of
     * the track, which would end it before it could be taken back.
     */
    fun marked(positionMillis: Long, durationMillis: Long): TrackLoop = when {
        startMillis == null -> TrackLoop(startMillis = positionMillis)
        endMillis != null -> TrackLoop()
        positionMillis < startMillis + MINIMUM_MILLIS -> TrackLoop(startMillis = positionMillis)
        else -> copy(endMillis = positionMillis.coerceAtMost(durationMillis - END_MARGIN_MILLIS).coerceAtLeast(startMillis + MINIMUM_MILLIS))
    }

    private companion object {
        const val MINIMUM_MILLIS = 1_000L
        const val END_MARGIN_MILLIS = 700L
    }
}

/** `3:07`, the way a track's times are shown. */
internal fun formatTrackTime(millis: Long): String {
    val seconds = millis.coerceAtLeast(0L) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
