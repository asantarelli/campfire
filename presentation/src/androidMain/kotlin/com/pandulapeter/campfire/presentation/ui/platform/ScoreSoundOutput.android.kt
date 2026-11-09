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

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.pandulapeter.campfire.guitarpro.playback.ScoreSynth

internal actual fun scoreSoundOutput(): ScoreSoundOutput? = AndroidScoreSoundOutput()

/** An `AudioTrack` of 16-bit mono fed from a thread of its own; a blocking write paces it. */
private class AndroidScoreSoundOutput : ScoreSoundOutput {

    override val sampleRate = SAMPLE_RATE

    @Volatile
    private var track: AudioTrack? = null

    @Volatile
    private var firstFrame = 0L

    override fun start(synth: ScoreSynth, onFinished: () -> Unit) {
        stop()
        val track = try {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val minimum = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(minimum, QUEUED_FRAMES * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            onFinished()
            return
        }
        firstFrame = synth.position
        this.track = track
        track.play()
        Thread({ feed(track, synth, onFinished) }, "ScoreSound").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun feed(track: AudioTrack, synth: ScoreSynth, onFinished: () -> Unit) {
        val samples = FloatArray(BLOCK_FRAMES)
        val pcm = ShortArray(BLOCK_FRAMES)
        var written = 0L
        try {
            while (this.track === track && !synth.isFinished) {
                synth.render(samples, 0, BLOCK_FRAMES)
                for (index in 0 until BLOCK_FRAMES) {
                    pcm[index] = (samples[index] * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                val count = track.write(pcm, 0, BLOCK_FRAMES)
                if (count < 0) break
                written += count
            }
            // Played out, not stopped: the head has to reach the last frame written before the caller is told.
            while (this.track === track && synth.isFinished && track.playbackHeadPosition < written) Thread.sleep(POLL_MILLIS)
        } catch (_: Exception) {
            // A device that went away ends the score like a stop does.
        }
        if (this.track === track) {
            stop()
            onFinished()
        }
    }

    override fun heardFrame(): Long = track?.let { firstFrame + (it.playbackHeadPosition.toLong() and 0xFFFFFFFFL) } ?: -1L

    override fun stop() {
        val track = track ?: return
        this.track = null
        runCatching {
            track.pause()
            track.flush()
        }
        track.release()
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        const val BLOCK_FRAMES = 960
        const val QUEUED_FRAMES = SAMPLE_RATE / 10
        const val POLL_MILLIS = 20L
    }
}
