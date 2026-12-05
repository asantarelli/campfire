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

import com.pandulapeter.campfire.chordpro.model.ChordTuning

/** The song a progression makes, as the text of a ChordPro file with no header, ready for the editor to add one. */
public object ProgressionChordPro {

    /**
     * Each section of [progression] that has chords as a ChordPro section named by [label], a bar per bracket and four bars
     * a line. A section played more than once says how many times after its name; a silent bar is `N.C.`. The key is that of
     * the first chord chosen.
     *
     * With a fretted [tuning] and the shapes [shapeOf] gives (null for a chord without one), a section also gets the
     * tablature of its rhythm inside it: one bar for each chord it plays, in the order they first come. A section whose
     * tablature an earlier one already shows gets none.
     */
    public fun text(
        progression: Progression,
        preferFlats: Boolean,
        tempo: Int,
        tuning: ChordTuning? = null,
        shapeOf: (ProgressionChord) -> List<Int?>? = { null },
        label: (index: Int) -> String,
    ): String {
        val written = mutableSetOf<String>()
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
                val tab = tuning?.let { tab(section, preferFlats, it, shapeOf) }?.takeIf(written::add)?.let { "\n$it" }.orEmpty()
                "{start_of_$environment: $name}\n$lines$tab\n{end_of_$environment}"
            }
        val key = progression.sections.firstNotNullOfOrNull { it.tonic }
            ?.let { "{key: ${ProgressionChord(it.root, if (it.isMinor) "m" else "").name(preferFlats)}}\n" }
            .orEmpty()
        return "$key{tempo: $tempo}\n\n$sections\n"
    }

    /** The tablature environment of [section], or null where none of its chords has a shape to play. */
    private fun tab(
        section: ProgressionSection,
        preferFlats: Boolean,
        tuning: ChordTuning,
        shapeOf: (ProgressionChord) -> List<Int?>?,
    ): String? {
        val bars = section.steps.mapNotNull { it.chord }.distinct().mapNotNull { chord ->
            val strikes = shapeOf(chord)?.let { ProgressionTab.bar(section.rhythm, chord, it, tuning) }.orEmpty()
            if (strikes.isEmpty()) null else WrittenTabBar(chord.name(preferFlats), strikes)
        }
        if (bars.isEmpty()) return null
        return "{start_of_tab-${tuning.instrument.id}}\n${tabLines(bars, tuning).joinToString("\n")}\n{end_of_tab}"
    }

    private const val NO_CHORD = "N.C."
    private const val BARS_PER_LINE = 4
}
