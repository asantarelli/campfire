/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

/**
 * Which tracks are heard of [count]: those soloed where any is, and otherwise all that are not muted. A solo is heard whether or
 * not it is muted too.
 */
internal fun heardTracks(count: Int, muted: Set<Int>, soloed: Set<Int>): List<Int> {
    val tracks = (0 until count).toList()
    val solo = tracks.filter { it in soloed }
    return solo.ifEmpty { tracks.filter { it !in muted } }
}

/** [marked] tracks after the one at [removed] is taken out, those after it having moved up. */
internal fun withoutTrack(marked: Set<Int>, removed: Int): Set<Int> = marked.mapNotNull {
    when {
        it < removed -> it
        it > removed -> it - 1
        else -> null
    }
}.toSet()

/** [name], numbered from 2 where a track is called so already. */
internal fun freeTrackName(name: String, taken: List<String>): String =
    if (name !in taken) name else generateSequence(2) { it + 1 }.map { "$name $it" }.first { it !in taken }

/** A four string bass in standard tuning, from the first string. */
internal val BASS_STRINGS = listOf(43, 38, 33, 28)

/** A guitar in standard tuning, from the first string. */
internal val GUITAR_STRINGS = listOf(64, 59, 55, 50, 45, 40)
