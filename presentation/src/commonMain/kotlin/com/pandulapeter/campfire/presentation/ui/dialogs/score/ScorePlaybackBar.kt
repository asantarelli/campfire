/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.metronome.api.model.MetronomePattern
import com.pandulapeter.campfire.metronome.api.model.MetronomePlayback
import com.pandulapeter.campfire.metronome.api.model.TimeSignature
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_add
import com.pandulapeter.campfire.presentation.resources.ic_metronome_body
import com.pandulapeter.campfire.presentation.resources.ic_pause
import com.pandulapeter.campfire.presentation.resources.ic_play
import com.pandulapeter.campfire.presentation.resources.ic_subtract
import com.pandulapeter.campfire.presentation.resources.score_click_start
import com.pandulapeter.campfire.presentation.resources.score_click_stop
import com.pandulapeter.campfire.presentation.resources.score_scroll_faster
import com.pandulapeter.campfire.presentation.resources.score_scroll_slower
import com.pandulapeter.campfire.presentation.resources.score_scroll_speed
import com.pandulapeter.campfire.presentation.resources.score_scroll_start
import com.pandulapeter.campfire.presentation.resources.score_scroll_stop
import com.pandulapeter.campfire.presentation.resources.score_tempo_faster
import com.pandulapeter.campfire.presentation.resources.score_tempo_slower
import com.pandulapeter.campfire.presentation.resources.score_tempo_value
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import org.jetbrains.compose.resources.painterResource

/**
 * What the player plays along with: the score scrolling by itself (play, and the two buttons that set its speed, which is the one a
 * song's auto scroll keeps) and a click at the score's tempo in its time signature, whose tempo can be stepped to practice it slower.
 * The click is there only while the Metronome is switched on, and goes with the sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScorePlaybackBar(
    viewModel: CampfireViewModel,
    score: Score,
    listState: LazyListState,
    space: Int,
    player: ScorePlayer?,
    isShown: Boolean,
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val speed = userPreferences?.autoScrollSpeed ?: UserPreferences.DEFAULT_AUTO_SCROLL_SPEED
    var isScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(isShown) { if (!isShown) isScrolling = false }
    ScoreAutoScrollEffect(
        isRunning = isScrolling,
        listState = listState,
        dpPerSecond = scoreScrollDpPerSecond(speed, space),
        onFinished = { isScrolling = false },
    )
    // Two things moving the page at once would fight over it.
    val isPlaying = player?.isPlaying == true
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            isScrolling = false
            // The score has a click of its own that follows its tempo, and two would not agree.
            viewModel.metronomeController.stopMetronome()
        }
    }
    val timeSignature = remember(score) { score.openingTimeSignature() }
    var bpm by remember(score) { mutableIntStateOf(MetronomePattern.coerceBpm(score.tempo.takeIf { it > 0 } ?: MetronomePattern.DEFAULT_BPM)) }
    val playback by viewModel.metronomeController.metronomePlayback.collectAsStateWithLifecycle()
    val isClickPlaying = playback is MetronomePlayback.Playing
    // A tempo stepped while the click plays is heard from the next beat.
    LaunchedEffect(bpm) { if (isClickPlaying) viewModel.metronomeController.updateMetronomeForScore(bpm, timeSignature) }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(GROUP_GAP),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (player != null) {
            ControlGroup { ScorePlayControls(player = player) }
        }
        ControlGroup {
            // There is nothing to scroll in a score that fits the sheet.
            ScrollControls(
                isScrolling = isScrolling,
                isEnabled = !isPlaying && (isScrolling || listState.canScrollForward),
                speed = speed,
                onToggled = { isScrolling = !isScrolling },
                onSpeedChanged = viewModel.preferencesController::setAutoScrollSpeed,
            )
        }
        if (userPreferences?.isMetronomeEnabled != false) {
            ControlGroup {
                ClickControls(
                    isPlaying = isClickPlaying,
                    isEnabled = !isPlaying,
                    bpm = bpm,
                    onToggled = { viewModel.metronomeController.toggleMetronomeForScore(bpm, timeSignature) },
                    onTempoChanged = { bpm = MetronomePattern.coerceBpm(it) },
                )
            }
        }
    }
}

/** Buttons that belong together, which go to the next line as one where the sheet is narrow. */
@Composable
private fun ControlGroup(content: @Composable RowScope.() -> Unit) = Row(
    horizontalArrangement = Arrangement.Start,
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)

/** The score scrolling by itself: play, and the two buttons that set its speed. */
@Composable
private fun ScrollControls(
    isScrolling: Boolean,
    isEnabled: Boolean,
    speed: Int,
    onToggled: () -> Unit,
    onSpeedChanged: (Int) -> Unit,
) {
    IconButton(enabled = isEnabled, onClick = onToggled) {
        Icon(
            painter = painterResource(if (isScrolling) Res.drawable.ic_pause else Res.drawable.ic_play),
            contentDescription = stringResource(if (isScrolling) Res.string.score_scroll_stop else Res.string.score_scroll_start),
        )
    }
    val speedDescription = stringResource(Res.string.score_scroll_speed, speed)
    StepButton(painterResource(Res.drawable.ic_subtract), stringResource(Res.string.score_scroll_slower)) { onSpeedChanged(speed - 1) }
    Text(
        modifier = Modifier.semantics { contentDescription = speedDescription },
        text = speed.toString(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    StepButton(painterResource(Res.drawable.ic_add), stringResource(Res.string.score_scroll_faster)) { onSpeedChanged(speed + 1) }
}

/** The click at the score's time signature, and the tempo it is practiced at. */
@Composable
private fun ClickControls(
    isPlaying: Boolean,
    isEnabled: Boolean,
    bpm: Int,
    onToggled: () -> Unit,
    onTempoChanged: (Int) -> Unit,
) {
    IconToggleButton(enabled = isEnabled, checked = isPlaying, onCheckedChange = { onToggled() }) {
        Icon(
            painter = painterResource(Res.drawable.ic_metronome_body),
            contentDescription = stringResource(if (isPlaying) Res.string.score_click_stop else Res.string.score_click_start),
        )
    }
    StepButton(painterResource(Res.drawable.ic_subtract), stringResource(Res.string.score_tempo_slower)) { onTempoChanged(bpm - TEMPO_STEP) }
    Text(
        text = stringResource(Res.string.score_tempo_value, bpm),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    StepButton(painterResource(Res.drawable.ic_add), stringResource(Res.string.score_tempo_faster)) { onTempoChanged(bpm + TEMPO_STEP) }
}

@Composable
private fun StepButton(
    icon: androidx.compose.ui.graphics.painter.Painter,
    description: String,
    onClick: () -> Unit,
) = IconButton(modifier = Modifier.size(STEP_BUTTON_SIZE), onClick = onClick) {
    Icon(painter = icon, contentDescription = description)
}

/** The time signature the score opens in, which the click counts by: 4/4 where it names none the click can count. */
internal fun Score.openingTimeSignature(): TimeSignature {
    val header = headers.firstOrNull() ?: return TimeSignature.COMMON_TIME
    return TimeSignature.parse("${header.numerator}/${header.denominator}") ?: TimeSignature.COMMON_TIME
}

private const val TEMPO_STEP = 5
private val GROUP_GAP = 8.dp
private val STEP_BUTTON_SIZE = 36.dp
