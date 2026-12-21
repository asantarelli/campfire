/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.chordpro.edit

import com.pandulapeter.campfire.chordpro.ChordProParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChordProAudioTest {

    @Test
    fun `the audio of a song is written into its header and read back`() {
        val text = ChordProAudio.set("{title: Zamba}\n\n[C]Line\n", "zamba en do.mp3")

        assertEquals("zamba en do.mp3", ChordProAudio.of(ChordProParser.parse(text).metadata.custom))
        assertEquals("{title: Zamba}\n{meta: audio zamba en do.mp3}\n\n[C]Line\n", text)
    }

    @Test
    fun `choosing another file rewrites the line in place`() {
        val text = ChordProAudio.set("{title: Zamba}\r\n{meta: audio old.mp3}\r\n{key: C}\r\n", "new.mp3")

        assertEquals("{title: Zamba}\r\n{meta: audio new.mp3}\r\n{key: C}\r\n", text)
    }

    @Test
    fun `no file takes the line out`() {
        val text = ChordProAudio.set("{title: Zamba}\n{meta: audio old.mp3}\n", null)

        assertEquals("{title: Zamba}\n", text)
        assertNull(ChordProAudio.of(ChordProParser.parse(text).metadata.custom))
    }

    @Test
    fun `a name cannot end the directive early`() {
        val text = ChordProAudio.set("{title: Zamba}\n", "a}\n{title: b.mp3")

        assertEquals("{title: Zamba}\n{meta: audio atitle: b.mp3}\n", text)
    }
}
