/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.gpif

import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.reader.GuitarProException

/**
 * A Guitar Pro 6 file (`.gpx`) or the `Content/score.gpif` of a Guitar Pro 7 or 8 one (`.gp`, a zip archive that whoever calls opens).
 * Both hold the same XML, in which measures, bars, voices, beats, notes and rhythms are lists that name each other by number.
 *
 * What the score has no room for is left out: the third and fourth voice, the second staff of a track, strings past the seventh,
 * jumps, and the sound and page of the file.
 */
public object GpifReader {

    /** Whether [bytes] are a `.gpx` file or the XML of a score. */
    public fun reads(bytes: ByteArray): Boolean =
        GpxContainer.isGpx(bytes) || bytes.copyOf(minOf(bytes.size, SNIFFED)).decodeToString().contains("<GPIF")

    /** @throws GuitarProException where [bytes] are not such a score, or are damaged. */
    public fun read(bytes: ByteArray): Score {
        val xml = if (GpxContainer.isGpx(bytes)) GpxContainer.scoreXml(bytes) else bytes
        if (xml.size > MAX_XML) throw GuitarProException(GuitarProException.Reason.CORRUPT)
        val root = XmlNode.parse(xml.decodeToString().removePrefix("﻿"))
        if (root.name != "GPIF") throw GuitarProException(GuitarProException.Reason.NOT_GUITAR_PRO)
        return GpifScore(root).score()
    }

    private const val SNIFFED = 512
    private const val MAX_XML = 32 shl 20
}
