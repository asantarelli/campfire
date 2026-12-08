/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.ProgressionForm
import com.pandulapeter.campfire.chordpro.progression.ProgressionLevel
import com.pandulapeter.campfire.chordpro.progression.ProgressionSection
import com.pandulapeter.campfire.chordpro.progression.ProgressionStyle
import com.pandulapeter.campfire.chordpro.progression.ProgressionTemplates
import com.pandulapeter.campfire.chordpro.progression.SectionKind
import kotlin.random.Random

/**
 * The progression tree as it stands: the song being built, the section and the step looked at, and what it was before each
 * change, held for the session. It starts with no chord in it.
 */
internal class ProgressionState {

    var progression by mutableStateOf(Progression.EMPTY)
        private set

    var sectionIndex by mutableIntStateOf(0)
        private set

    /** The step of the section whose controls are shown, the last one where null. */
    var selectedStep by mutableStateOf<Int?>(null)

    var keyIndex by mutableIntStateOf(0)

    var isMinorStart by mutableStateOf(true)

    var tempo by mutableIntStateOf(90)

    /** Whether the section looked at shows its tablature, and the song made of the progression carries it. */
    var isTabShown by mutableStateOf(true)

    /** The options of the random song last asked for. */
    var randomOptions by mutableStateOf(RandomOptions())

    /** Draws a whole song up as [options] ask, whatever they leave open picked by [random]; an undo takes it back. */
    fun generate(options: RandomOptions, random: Random = Random.Default) {
        randomOptions = options
        val style = options.style ?: ProgressionStyle.entries.random(random)
        // A beginner's key left to chance is one whose chords are mostly open ones.
        val roots = when {
            options.level != ProgressionLevel.BEGINNER -> NATURAL_ROOTS
            style.isMinor -> EASY_MINOR_ROOTS
            else -> EASY_MAJOR_ROOTS
        }
        val root = options.keyIndex ?: roots.random(random)
        var song = ProgressionTemplates.song(style, root, options.form, random, options.level)
        // Drawing the song already there up again would look like nothing happened.
        repeat(ATTEMPTS) {
            if (song == progression) song = ProgressionTemplates.song(style, root, options.form, random, options.level)
        }
        replace(song, section = 0)
        tempo = options.tempo ?: style.tempo
        keyIndex = root
        isMinorStart = style.isMinor
    }

    private val history = mutableStateListOf<Progression>()

    val canUndo: Boolean get() = history.isNotEmpty()

    val section: ProgressionSection get() = progression.sections[sectionIndex.coerceIn(progression.sections.indices)]

    fun selectSection(index: Int) {
        if (index in progression.sections.indices && index != sectionIndex) {
            sectionIndex = index
            selectedStep = null
        }
    }

    /** Puts [next] in the song's place, which an undo takes back. */
    fun replace(next: Progression, section: Int = sectionIndex) {
        if (next == progression) return
        history.add(progression)
        if (history.size > HISTORY_SIZE) history.removeAt(0)
        progression = next
        sectionIndex = section.coerceIn(next.sections.indices)
        selectedStep = null
    }

    /** Changes the section looked at, keeping the step selected where it is still there. */
    fun changeSection(change: ProgressionSection.() -> ProgressionSection) {
        val index = sectionIndex.coerceIn(progression.sections.indices)
        val selected = selectedStep
        val changed = progression.sections[index].change()
        val sameLength = changed.steps.size == progression.sections[index].steps.size
        replace(progression.copy(sections = progression.sections.mapIndexed { at, section -> if (at == index) changed else section }), index)
        if (sameLength) selectedStep = selected
    }

    fun addSection(kind: SectionKind) {
        if (progression.sections.size < Progression.MAX_SECTIONS) {
            replace(progression.copy(sections = progression.sections + ProgressionSection(kind)), progression.sections.size)
        }
    }

    /** Takes the section looked at out of the song; the last one left is emptied instead. */
    fun removeSection() {
        val rest = progression.sections.filterIndexed { index, _ -> index != sectionIndex }
        replace(if (rest.isEmpty()) Progression.EMPTY else Progression(rest), sectionIndex - 1)
    }

    fun undo() {
        val previous = history.removeLastOrNull() ?: return
        progression = previous
        sectionIndex = sectionIndex.coerceIn(previous.sections.indices)
        selectedStep = null
    }

    private companion object {
        const val HISTORY_SIZE = 50

        /** The keys a random one is picked from: those of C, D, E, F, G, A and B. */
        val NATURAL_ROOTS = listOf(0, 2, 4, 5, 7, 9, 11)

        /** A, E and D minor; C, G and D major. */
        private val EASY_MINOR_ROOTS = listOf(9, 4, 2)
        private val EASY_MAJOR_ROOTS = listOf(0, 7, 2)
        private const val ATTEMPTS = 5
    }
}
