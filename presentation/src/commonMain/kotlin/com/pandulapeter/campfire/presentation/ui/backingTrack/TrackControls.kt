/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.backingTrack

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.backing_track_failed
import com.pandulapeter.campfire.presentation.resources.backing_track_no_vlc
import com.pandulapeter.campfire.presentation.resources.backing_track_pause
import com.pandulapeter.campfire.presentation.resources.backing_track_play
import com.pandulapeter.campfire.presentation.resources.backing_track_position
import com.pandulapeter.campfire.presentation.resources.backing_track_restart
import com.pandulapeter.campfire.presentation.resources.ic_media_restart
import com.pandulapeter.campfire.presentation.resources.ic_pause
import com.pandulapeter.campfire.presentation.resources.ic_play
import com.pandulapeter.campfire.presentation.ui.platform.BackingTrackPlayer
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource

/**
 * The controls of one track: from the start, play and pause, where it stands, how fast it plays, and the stretch repeated.
 * A narrow window drops the two times and leaves their room to the slider. Nothing here takes the focus, which the keys that
 * step through the song need.
 */
@Composable
internal fun TrackControls(
    player: BackingTrackPlayer,
    file: AudioFile,
) {
    val scope = rememberCoroutineScope()
    val session = remember(player, file.location) { BackingTrackSession(player = player, location = file.location, scope = scope) }
    DisposableEffect(session) { onDispose { player.stop() } }
    LaunchedEffect(session) {
        while (true) {
            session.refresh()
            delay(if (session.isPlaying) PLAYING_POLL_MILLIS else IDLE_POLL_MILLIS)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (player.pausesInBackground) session.pause() }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val showsTimes = maxWidth >= MINIMUM_WIDTH_FOR_TIMES
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                modifier = Modifier.focusProperties { canFocus = false },
                onClick = session::restart,
            ) {
                Icon(painter = painterResource(Res.drawable.ic_media_restart), contentDescription = stringResource(Res.string.backing_track_restart))
            }
            FilledTonalIconButton(
                modifier = Modifier.focusProperties { canFocus = false },
                onClick = session::playPause,
            ) {
                Icon(
                    painter = painterResource(if (session.isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
                    contentDescription = stringResource(if (session.isPlaying) Res.string.backing_track_pause else Res.string.backing_track_play),
                )
            }
            when {
                !player.isAvailable -> TrackMessage(modifier = Modifier.weight(1f), text = stringResource(Res.string.backing_track_no_vlc))
                session.hasFailed -> TrackMessage(modifier = Modifier.weight(1f), text = stringResource(Res.string.backing_track_failed))
                else -> {
                    if (showsTimes) TrackTime(millis = session.positionMillis)
                    TrackSlider(modifier = Modifier.weight(1f).padding(horizontal = 8.dp), session = session)
                    if (showsTimes) TrackTime(millis = session.durationMillis)
                }
            }
            SpeedMenu(speed = session.speed, onSelected = session::changeSpeed)
            LoopButton(loop = session.loop, isEnabled = session.durationMillis > 0L, onClick = session::markLoop)
        }
    }
}

/** The position is taken from the thumb while it is dragged, and asked of the player once it is let go of. */
@Composable
private fun TrackSlider(
    modifier: Modifier = Modifier,
    session: BackingTrackSession,
) {
    var draggedTo by remember(session) { mutableStateOf<Float?>(null) }
    val duration = session.durationMillis
    val description = stringResource(Res.string.backing_track_position)
    Slider(
        modifier = modifier.focusProperties { canFocus = false }.semantics { contentDescription = description },
        value = draggedTo ?: if (duration > 0L) (session.positionMillis.toFloat() / duration).coerceIn(0f, 1f) else 0f,
        enabled = duration > 0L,
        onValueChange = { draggedTo = it },
        onValueChangeFinished = {
            draggedTo?.let { session.seekTo((it * duration).toLong()) }
            draggedTo = null
        },
    )
}

@Composable
private fun TrackTime(millis: Long) = Text(
    text = formatTrackTime(millis),
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun TrackMessage(
    modifier: Modifier = Modifier,
    text: String,
) = Text(
    modifier = modifier.padding(horizontal = 8.dp),
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
)

private val MINIMUM_WIDTH_FOR_TIMES = 480.dp
private const val PLAYING_POLL_MILLIS = 150L
private const val IDLE_POLL_MILLIS = 600L
