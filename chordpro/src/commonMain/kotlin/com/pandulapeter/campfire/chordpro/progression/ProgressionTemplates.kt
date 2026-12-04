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

import kotlin.random.Random

/** The styles a whole song can be drawn up in, each with the [tempo] suggested for it and the mode its key is in. */
public enum class ProgressionStyle(public val tempo: Int, public val isMinor: Boolean) {
    BOLERO(tempo = 84, isMinor = true),
    THEATRE(tempo = 80, isMinor = true),
    POP(tempo = 96, isMinor = false),
    JAZZ(tempo = 76, isMinor = true),
    ROCK(tempo = 112, isMinor = true),
}

/** The sections a drawn up song is made of. */
public enum class ProgressionForm {
    /** An intro, a verse, a chorus and a second verse. */
    FULL,

    /** A verse and a chorus. */
    ESSENTIAL,
}

/**
 * Whole songs drawn up at random in a style: an intro, and verses and choruses picked from the style's own. The idea and
 * most of the progressions are those of the random song generator of "Wiki Musical" by SkofGzz, used with their
 * permission, without the one they asked to leave out.
 */
public object ProgressionTemplates {

    /** A song of [style] and [form] in the key whose root is the pitch class [root], as [random] picks its parts. */
    public fun song(style: ProgressionStyle, root: Int, form: ProgressionForm = ProgressionForm.FULL, random: Random = Random.Default): Progression {
        val template = templates.getValue(style)
        val first = random.nextInt(template.verses.size)
        // The second verse is another one than the first.
        val second = (first + 1 + random.nextInt(template.verses.size - 1)) % template.verses.size
        val verse = section(SectionKind.VERSE, template.verses[first], root, template.rhythm, repeats = 2)
        val chorus = section(SectionKind.CHORUS, template.choruses[random.nextInt(template.choruses.size)], root, template.chorusRhythm, repeats = 2)
        return Progression(
            when (form) {
                ProgressionForm.ESSENTIAL -> listOf(verse, chorus)
                ProgressionForm.FULL -> listOf(
                    section(SectionKind.INTRO, template.intro, root, template.rhythm, repeats = 1),
                    verse,
                    chorus,
                    section(SectionKind.VERSE, template.verses[second], root, template.rhythm, repeats = 2),
                )
            },
        )
    }

    private fun section(kind: SectionKind, chords: List<Degree>, root: Int, rhythm: ProgressionRhythm, repeats: Int) = ProgressionSection(
        kind = kind,
        steps = chords.map { degree ->
            ProgressionStep(ProgressionChord((root + degree.above).mod(OCTAVE), degree.quality, degree.bass?.let { (root + it).mod(OCTAVE) }))
        },
        rhythm = rhythm,
        repeats = repeats,
        isClosed = true,
    )

    /** A chord of a template: how far above the key's root it and its bass are, and its quality. */
    private class Degree(val above: Int, val quality: String = "", val bass: Int? = null)

    private class Template(
        val rhythm: ProgressionRhythm,
        val chorusRhythm: ProgressionRhythm,
        val intro: List<Degree>,
        val verses: List<List<Degree>>,
        val choruses: List<List<Degree>>,
    )

    private fun chords(vararg degrees: Degree) = degrees.toList()

    private const val OCTAVE = 12

    private val templates = mapOf(
        ProgressionStyle.BOLERO to Template(
            rhythm = ProgressionRhythm.BOLERO,
            chorusRhythm = ProgressionRhythm.ARPEGGIO,
            intro = chords(Degree(5, "m7"), Degree(10, "7"), Degree(3, "maj7"), Degree(7, "7b9")),
            verses = listOf(
                chords(Degree(0, "m9"), Degree(5, "m7"), Degree(2, "m7b5"), Degree(7, "7b13")),
                chords(Degree(0, "m"), Degree(5, "m"), Degree(7, "7"), Degree(0, "m")),
            ),
            choruses = listOf(
                chords(Degree(3, "maj7"), Degree(8, "maj7"), Degree(5, "m6"), Degree(7, "7")),
                chords(Degree(5, "m9"), Degree(10, "7"), Degree(3, "maj7"), Degree(7, "7b9")),
            ),
        ),
        ProgressionStyle.THEATRE to Template(
            rhythm = ProgressionRhythm.ARPEGGIO,
            chorusRhythm = ProgressionRhythm.UP_AND_DOWN,
            intro = chords(Degree(0, "m"), Degree(8, "maj7"), Degree(1, "maj7"), Degree(7, "7")),
            verses = listOf(
                chords(Degree(0, "m"), Degree(8, "maj7"), Degree(5, "m9"), Degree(7, "7b13")),
                chords(Degree(0, "m"), Degree(7, "m", bass = 10), Degree(8, "maj7"), Degree(7, "7")),
            ),
            choruses = listOf(
                chords(Degree(8, "maj7"), Degree(10), Degree(0, "m"), Degree(4, "7")),
                chords(Degree(3, "maj7"), Degree(7, "7"), Degree(5, "m6"), Degree(7, "7sus4")),
            ),
        ),
        ProgressionStyle.POP to Template(
            rhythm = ProgressionRhythm.ARPEGGIO,
            chorusRhythm = ProgressionRhythm.UP_AND_DOWN,
            intro = chords(Degree(0, "maj7"), Degree(5, "maj7"), Degree(9, "m7"), Degree(7, "sus4")),
            verses = listOf(
                chords(Degree(0, "add9"), Degree(7, bass = 11), Degree(9, "m7"), Degree(5, "maj7")),
                chords(Degree(9, "m7"), Degree(5, "maj7"), Degree(0), Degree(7)),
            ),
            choruses = listOf(
                chords(Degree(5, "maj7"), Degree(0), Degree(7), Degree(9, "m7")),
                chords(Degree(5, "maj7"), Degree(5, "m6"), Degree(0, "maj7"), Degree(7, "7")),
            ),
        ),
        ProgressionStyle.JAZZ to Template(
            rhythm = ProgressionRhythm.BALLAD,
            chorusRhythm = ProgressionRhythm.WALKING_BASS,
            intro = chords(Degree(2, "m7b5"), Degree(7, "7b9"), Degree(0, "m9"), Degree(0, "m6")),
            verses = listOf(
                chords(Degree(0, "m9"), Degree(5, "m7"), Degree(10, "9"), Degree(3, "maj9")),
                chords(Degree(2, "m7b5"), Degree(7, "7b13"), Degree(0, "m9"), Degree(9, "m7b5")),
            ),
            choruses = listOf(
                chords(Degree(5, "m9"), Degree(10, "7"), Degree(3, "maj7"), Degree(8, "maj7")),
                chords(Degree(2, "m7b5"), Degree(7, "7b9"), Degree(0, "m9"), Degree(7, "7b13")),
            ),
        ),
        ProgressionStyle.ROCK to Template(
            rhythm = ProgressionRhythm.STRUM,
            chorusRhythm = ProgressionRhythm.UP_AND_DOWN,
            intro = chords(Degree(0, "m"), Degree(10), Degree(8), Degree(7, "sus4")),
            verses = listOf(
                chords(Degree(0, "m"), Degree(3), Degree(10), Degree(5, "m")),
                chords(Degree(0, "m"), Degree(10), Degree(5), Degree(8, "maj7")),
            ),
            choruses = listOf(
                chords(Degree(8), Degree(10), Degree(0, "m"), Degree(3)),
                chords(Degree(5, "m"), Degree(8), Degree(10), Degree(7, "7")),
            ),
        ),
    )
}
