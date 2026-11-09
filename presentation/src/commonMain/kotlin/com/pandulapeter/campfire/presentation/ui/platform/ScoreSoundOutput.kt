/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.platform

import com.pandulapeter.campfire.guitarpro.playback.ScoreSynth

/**
 * Where the sound of a score goes: it plays a [ScoreSynth] from the frame it is at until the score is over or [stop] is called.
 * The samples are drawn on a thread of the output's own, a little ahead of what is heard (the queue is what keeps a busy
 * device from stuttering), so [heardFrame] is what a cursor follows rather than the synth's own position.
 */
internal interface ScoreSoundOutput {

    /** The rate the synth has to be made for. */
    val sampleRate: Int

    /** Starts playing [synth] from where it is, replacing anything playing. [onFinished] is called, off the main thread, when it has played out. */
    fun start(synth: ScoreSynth, onFinished: () -> Unit)

    /** The frame of the synth that is sounding now, or -1 where nothing plays. */
    fun heardFrame(): Long

    /** Stops at once and lets go of the device. */
    fun stop()
}

/** The device's sound output for a score, or null where there is none (the iOS and web builds do not play scores). */
internal expect fun scoreSoundOutput(): ScoreSoundOutput?
