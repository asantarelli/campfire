/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.chordpro.progression

/** The song a progression makes, as the text of a ChordPro file with no header, ready for the editor to add one. */
public object ProgressionChordPro {

    /**
     * Each section of [progression] that has chords as a ChordPro section named by [label], a bar per bracket and four bars
     * a line. A section played more than once says how many times after its name; a silent bar is `N.C.`. The key is that of
     * the first chord chosen.
     */
    public fun text(progression: Progression, preferFlats: Boolean, tempo: Int, label: (index: Int) -> String): String {
        val sections = progression.sections.withIndex()
            .filter { it.value.steps.isNotEmpty() }
            .joinToString("\n\n") { (index, section) ->
                val environment = when (section.kind) {
                    SectionKind.CHORUS -> "chorus"
                    SectionKind.BRIDGE -> "bridge"
                    SectionKind.INTRO, SectionKind.VERSE -> "verse"
                }
                val name = label(index) + if (section.repeats > 1) " (x${section.repeats})" else ""
                val bars = section.steps.flatMap { step -> List(step.bars) { "[${step.chord?.name(preferFlats) ?: NO_CHORD}]" } }
                val lines = bars.chunked(BARS_PER_LINE).joinToString("\n") { it.joinToString(" ") }
                "{start_of_$environment: $name}\n$lines\n{end_of_$environment}"
            }
        val key = progression.sections.firstNotNullOfOrNull { it.tonic }
            ?.let { "{key: ${ProgressionChord(it.root, if (it.isMinor) "m" else "").name(preferFlats)}}\n" }
            .orEmpty()
        return "$key{tempo: $tempo}\n\n$sections\n"
    }

    private const val NO_CHORD = "N.C."
    private const val BARS_PER_LINE = 4
}
