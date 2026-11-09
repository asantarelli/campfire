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
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

internal actual fun scoreSoundOutput(): ScoreSoundOutput? = DesktopScoreSoundOutput()

/**
 * A `SourceDataLine` of 16-bit mono fed from a daemon thread; the line's buffer is the queue, and a write that blocks on a full
 * one paces the thread. A computer with no audio device cannot open a line, and the score then plays nothing.
 */
private class DesktopScoreSoundOutput : ScoreSoundOutput {

    override val sampleRate = SAMPLE_RATE

    @Volatile
    private var line: SourceDataLine? = null

    @Volatile
    private var firstFrame = 0L

    override fun start(synth: ScoreSynth, onFinished: () -> Unit) {
        stop()
        val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
        val line = try {
            AudioSystem.getSourceDataLine(format).apply {
                open(format, QUEUED_FRAMES * format.frameSize)
                start()
            }
        } catch (_: Exception) {
            onFinished()
            return
        }
        firstFrame = synth.position
        this.line = line
        Thread({ feed(line, synth, onFinished) }, "ScoreSound").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun feed(line: SourceDataLine, synth: ScoreSynth, onFinished: () -> Unit) {
        val samples = FloatArray(BLOCK_FRAMES)
        val bytes = ByteArray(BLOCK_FRAMES * 2)
        try {
            while (this.line === line && !synth.isFinished) {
                synth.render(samples, 0, BLOCK_FRAMES)
                for (index in 0 until BLOCK_FRAMES) {
                    val sample = (samples[index] * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    bytes[index * 2] = sample.toByte()
                    bytes[index * 2 + 1] = (sample shr 8).toByte()
                }
                if (line.write(bytes, 0, bytes.size) < bytes.size) break
            }
            // Played out, not stopped: what was queued is let finish before the caller is told.
            if (this.line === line && synth.isFinished) line.drain()
        } catch (_: Exception) {
            // A device that went away ends the score like a stop does.
        }
        if (this.line === line) {
            stop()
            onFinished()
        }
    }

    override fun heardFrame(): Long = line?.let { firstFrame + it.longFramePosition } ?: -1L

    override fun stop() {
        val line = line ?: return
        this.line = null
        // Stopping and flushing first is what returns a write blocked on a full buffer.
        line.stop()
        line.flush()
        line.close()
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        const val BLOCK_FRAMES = 960
        const val QUEUED_FRAMES = SAMPLE_RATE / 10
    }
}
