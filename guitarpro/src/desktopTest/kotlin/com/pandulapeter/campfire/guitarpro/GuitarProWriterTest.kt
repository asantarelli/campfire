/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro

import com.pandulapeter.campfire.guitarpro.GuitarProFixtures.NAMES
import com.pandulapeter.campfire.guitarpro.GuitarProFixtures.bytesOf
import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.writer.GuitarProWriter
import kotlin.test.Test
import kotlin.test.assertEquals

class GuitarProWriterTest {

    /** The score without its empty voices: a file of Guitar Pro 3 or 4 has one voice a measure, and one of Guitar Pro 5 two. */
    private fun Score.withoutEmptyVoices() = copy(
        tracks = tracks.map { track -> track.copy(measures = track.measures.map { Measure(it.voices.filter(List<Beat>::isNotEmpty)) }) },
    )

    @Test
    fun `a score read from a file of any version is written and read back as it was`() {
        for (name in NAMES) {
            val score = GuitarProReader.read(bytesOf(name))
            assertEquals(score.withoutEmptyVoices(), GuitarProReader.read(GuitarProWriter.write(score)).withoutEmptyVoices(), name)
        }
    }
}
