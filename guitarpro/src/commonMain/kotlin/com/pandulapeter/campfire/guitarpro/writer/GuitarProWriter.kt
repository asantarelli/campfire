/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.writer

import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Score

public object GuitarProWriter {

    /**
     * The score as a Guitar Pro 5.10 file. What a score holds is read back as it was; the rest of the format (the sound, the page,
     * the mixer) is written as a new file of Guitar Pro has it. A beat's start and a measure's are not written: they follow from
     * the durations.
     *
     * @throws IllegalArgumentException where the score has no measure or no track, a track has not one measure for each header, or
     * a track has no string or more than seven.
     */
    public fun write(score: Score): ByteArray {
        require(score.headers.isNotEmpty() && score.tracks.isNotEmpty()) { "A score needs a measure and a track." }
        require(score.tracks.all { it.measures.size == score.headers.size }) { "Every track needs every measure." }
        require(score.tracks.all { it.strings.size in 1..MAX_STRINGS }) { "A track has from one to seven strings." }
        val sink = ByteSink()
        sink.byteSizeString(VERSION, VERSION_ROOM)
        info(sink, score)
        lyrics(sink)
        sound(sink)
        page(sink)
        sink.intByteSizeString("") // The name of the tempo.
        sink.i32(score.tempo)
        sink.boolean(false) // The tempo is shown.
        sink.u8(score.key)
        sink.i32(0) // The octave.
        mixer(sink, score)
        repeat(DIRECTION_COUNT) { sink.i16(-1) } // No signs that say where to jump.
        sink.i32(0) // The master reverb.
        sink.i32(score.headers.size)
        sink.i32(score.tracks.size)
        headers(sink, score.headers)
        val trackWriter = TrackWriter(sink)
        score.tracks.forEachIndexed { index, track -> trackWriter.track(track, index) }
        sink.zeros(1)
        measures(sink, score)
        return sink.toByteArray()
    }

    private fun info(sink: ByteSink, score: Score) {
        listOf(
            score.title,
            score.subtitle,
            score.artist,
            score.album,
            score.words,
            score.music,
            score.copyright,
            score.tabbedBy,
            "", // The instructions.
        ).forEach(sink::intByteSizeString)
        sink.i32(0) // No notices.
    }

    private fun lyrics(sink: ByteSink) {
        sink.i32(0) // The track they belong to.
        repeat(LYRIC_LINES) {
            sink.i32(1)
            sink.intSizeString("")
        }
    }

    /** The master volume and its flat equalizer. */
    private fun sound(sink: ByteSink) {
        sink.i32(100)
        sink.i32(0)
        sink.zeros(11)
    }

    private fun page(sink: ByteSink) {
        // An A4 sheet in millimetres, its four margins and the size of the score in hundredths.
        listOf(210, 297, 10, 10, 15, 10, 100).forEach(sink::i32)
        sink.u8(0xFF) // Everything of the header and the footer is shown.
        sink.u8(1)
        listOf(
            "%title%",
            "%subtitle%",
            "%artist%",
            "%album%",
            "Words by %words%",
            "Music by %music%",
            "Words & Music by %WORDSMUSIC%",
            "Copyright %copyright%",
            "All Rights Reserved - International Copyright Secured",
            "Page %N%/%P%",
        ).forEach(sink::intByteSizeString)
    }

    /** The 64 channels of the mixer: a steel guitar on each but those of a bass track, and drums on the tenth of every sixteen. */
    private fun mixer(sink: ByteSink, score: Score) {
        val bassChannels = score.tracks.withIndex()
            .filter { (_, track) -> !track.isPercussion && track.strings.max() <= HIGHEST_BASS_STRING }
            .flatMap { (index, _) -> TrackWriter.channelOf(index).let { listOf(it - 1, it) } }
            .toSet()
        repeat(CHANNEL_COUNT) { channel ->
            sink.i32(
                when {
                    channel % CHANNELS_PER_PORT == PERCUSSION_INDEX -> -1
                    channel in bassChannels -> FINGERED_BASS
                    else -> STEEL_GUITAR
                },
            )
            sink.u8(CHANNEL_VOLUME)
            sink.u8(CHANNEL_CENTER)
            sink.zeros(6) // No chorus, reverb, phaser nor tremolo, and two bytes no version uses.
        }
    }

    private fun headers(sink: ByteSink, headers: List<MeasureHeader>) {
        headers.forEachIndexed { index, header ->
            if (index > 0) sink.zeros(1)
            header(sink, header, headers.getOrNull(index - 1))
        }
    }

    private fun header(sink: ByteSink, header: MeasureHeader, previous: MeasureHeader?) {
        var flags = 0
        if (header.numerator != previous?.numerator) flags = flags or 0x01
        if (header.denominator != previous?.denominator) flags = flags or 0x02
        if (header.isRepeatOpen) flags = flags or 0x04
        if (header.repeatClose > -1) flags = flags or 0x08
        if (header.repeatAlternative != 0) flags = flags or 0x10
        if (header.marker != null) flags = flags or 0x20
        if (header.keyChange != null) flags = flags or 0x40
        if (header.hasDoubleBar) flags = flags or 0x80
        sink.u8(flags)
        if (flags and 0x01 != 0) sink.u8(header.numerator)
        if (flags and 0x02 != 0) sink.u8(header.denominator)
        if (flags and 0x08 != 0) sink.u8(header.repeatClose + 1)
        header.marker?.let {
            sink.intByteSizeString(it)
            sink.i32(MARKER_COLOR)
        }
        header.keyChange?.let {
            sink.u8(it)
            sink.u8(0) // Major.
        }
        if (flags and 0x10 != 0) sink.u8(header.repeatAlternative)
        if (flags and 0x03 != 0) beaming(header).forEach(sink::u8)
        if (flags and 0x10 == 0) sink.zeros(1)
        sink.u8(0) // No triplet feel.
    }

    /** How the eighths of a measure are beamed, in four groups: by threes where the measure counts them so, else by twos. */
    private fun beaming(header: MeasureHeader): List<Int> {
        var left = header.numerator * 8 / header.denominator
        val group = if (header.denominator >= 8 && header.numerator % 3 == 0) 3 else 2
        val groups = MutableList(4) { 0 }
        for (index in groups.indices) {
            groups[index] = if (index == groups.lastIndex) left else minOf(group, left)
            left -= groups[index]
        }
        return groups
    }

    /** The file writes the first measure of every track, then the second of every track... each with its two voices. */
    private fun measures(sink: ByteSink, score: Score) {
        val beatWriter = BeatWriter(sink)
        for (index in score.headers.indices) {
            for (track in score.tracks) {
                val voices = track.measures[index].voices
                repeat(VOICE_COUNT) { voice ->
                    val beats = voices.getOrNull(voice).orEmpty()
                    sink.i32(beats.size)
                    beats.forEach(beatWriter::beat)
                }
                sink.u8(0) // The line does not break here.
            }
        }
    }

    private const val VERSION = "FICHIER GUITAR PRO v5.10"
    private const val VERSION_ROOM = 30
    private const val MAX_STRINGS = 7
    private const val VOICE_COUNT = 2
    private const val LYRIC_LINES = 5
    private const val DIRECTION_COUNT = 19
    private const val CHANNEL_COUNT = 64
    private const val CHANNELS_PER_PORT = 16
    private const val PERCUSSION_INDEX = 9
    private const val STEEL_GUITAR = 25
    private const val FINGERED_BASS = 33

    /** The open note of the highest string of a five or four string bass, up to which a track is heard as one. */
    private const val HIGHEST_BASS_STRING = 48
    private const val CHANNEL_VOLUME = 13
    private const val CHANNEL_CENTER = 8
    private const val MARKER_COLOR = 0x0000FF
}
