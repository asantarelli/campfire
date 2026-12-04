/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.academy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.training.NoteFollower
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.academy_heard
import com.pandulapeter.campfire.presentation.resources.academy_listen_hint
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.platform.rememberMicrophonePermission
import com.pandulapeter.campfire.presentation.ui.tuner.TunerListeningEffect
import com.pandulapeter.campfire.presentation.ui.tuner.TunerNoticeCard
import com.pandulapeter.campfire.presentation.ui.tuner.canListenWithoutTap
import com.pandulapeter.campfire.presentation.ui.tuner.noteNameWithOctave
import com.pandulapeter.campfire.presentation.ui.tuner.tunerNoticeOf
import com.pandulapeter.campfire.tuner.api.model.TunerListening

/**
 * Practicing with the player's own instrument: the microphone is listened to while this is shown, and [onPlayed] is called as
 * [target], a MIDI note, is heard. A microphone that cannot be listened to says why, as the tuner does.
 */
@Composable
internal fun AcademyListening(
    viewModel: CampfireViewModel,
    target: Int,
    notation: ChordNotation,
    onPlayed: () -> Unit,
) = Column(modifier = Modifier.fillMaxWidth()) {
    val state = viewModel.tunerController.tunerState.collectAsStateWithLifecycle()
    val hasRequested by viewModel.tunerController.hasTurnedOnMicrophone.collectAsStateWithLifecycle()
    val permission = rememberMicrophonePermission()
    val status = permission.status
    val notice by remember(status, hasRequested) {
        derivedStateOf { tunerNoticeOf(status = status, listening = state.value.listening, hasRequested = hasRequested) }
    }
    val heard by remember { derivedStateOf { (state.value.listening as? TunerListening.Hearing)?.reading?.note } }
    TunerListeningEffect(
        canListen = canListenWithoutTap(status = status, hasRequested = hasRequested),
        onListeningChanged = viewModel.tunerController::setListeningForNotes,
    )
    // The tap that showed this is the player asking to be heard, so a microphone that was never asked about is asked for at once.
    LaunchedEffect(Unit) {
        if (!canListenWithoutTap(status = status, hasRequested = hasRequested)) {
            (permission.request ?: viewModel.tunerController::requestMicrophone).invoke()
        }
    }
    val follower = remember { NoteFollower() }
    val currentOnPlayed by rememberUpdatedState(onPlayed)
    LaunchedEffect(target) {
        snapshotFlow { heard }.collect { if (follower.hear(it, target)) currentOnPlayed() }
    }
    val shownNotice = notice
    if (shownNotice != null) {
        TunerNoticeCard(notice = shownNotice, permission = permission, onListen = viewModel.tunerController::requestMicrophone)
    } else {
        Text(
            modifier = Modifier.fillMaxWidth(),
            text = heard?.let { stringResource(Res.string.academy_heard, noteNameWithOctave(it, notation)) } ?: stringResource(Res.string.academy_listen_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
