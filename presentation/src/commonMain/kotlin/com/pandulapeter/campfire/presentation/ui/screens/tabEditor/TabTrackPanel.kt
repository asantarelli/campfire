/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.model.TrackSound
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.localization.textResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.tab_editor_capo
import com.pandulapeter.campfire.presentation.resources.tab_editor_capo_fret
import com.pandulapeter.campfire.presentation.resources.tab_editor_no_capo
import com.pandulapeter.campfire.presentation.resources.tab_editor_retune
import com.pandulapeter.campfire.presentation.resources.tab_editor_signature
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_bass
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_clean
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_nylon
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_overdrive
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_piano
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_steel
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_tremolo
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_twelve
import com.pandulapeter.campfire.presentation.resources.tab_editor_tuning
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.mapper.toChordNotation
import com.pandulapeter.campfire.presentation.ui.components.menu.ChoiceMenu
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.instrument.ToolInstrumentSetting
import com.pandulapeter.campfire.presentation.ui.instrument.instrumentTuning
import com.pandulapeter.campfire.presentation.ui.practice.TempoStepper
import com.pandulapeter.campfire.presentation.ui.tuner.shownNoteName

/**
 * The settings of the track and of where the cursor is: the instrument in the player's hands and its tuning, which a new score is
 * strung with and the track can be restrung to, the capo, the time signature from the cursor's measure on, and the tempo.
 */
@Composable
internal fun TabTrackPanel(
    modifier: Modifier = Modifier,
    viewModel: CampfireViewModel,
) = Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val notation = (userPreferences?.chordSpelling ?: UserPreferences.ChordSpelling.Default).notation.toChordNotation()
    val controller = viewModel.tabEditor
    val editing = controller.document?.editing ?: return@Column
    val track = editing.score.tracks[editing.track]
    TabTrackList(
        editing = editing,
        controller = controller,
        onRename = { viewModel.dialogHost.showDialog(DialogType.TabTrackName) },
    )
    HorizontalDivider()
    ToolInstrumentSetting(
        instrument = userPreferences?.instrument ?: UserPreferences.Instrument.GUITAR,
        tuning = userPreferences?.instrumentTuning,
        notation = notation,
        onInstrumentClicked = { viewModel.dialogHost.showDialog(DialogType.Instrument) },
        onTuningClicked = { viewModel.dialogHost.showDialog(DialogType.Tuning) },
    )
    Text(
        text = textResource(Res.string.tab_editor_tuning, track.strings.reversed().joinToString(" ") { shownNoteName(it, notation) }),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    val players = tabStringsOf(userPreferences)
    if (players != track.strings) {
        TextButton(onClick = { controller.edit { it.retune(players) } }) { Text(stringResource(Res.string.tab_editor_retune)) }
    }
    // A drum track is heard with the kit whatever it is set to.
    if (!track.isPercussion) {
        ChoiceMenu(
            title = stringResource(Res.string.tab_editor_sound),
            options = TrackSound.entries.map { stringResource(it.nameResource) },
            selectedIndex = track.sound.ordinal,
            onSelected = { index -> controller.edit { it.sound(TrackSound.entries[index]) } },
        )
    }
    val capos = ScoreEditing.CAPOS.toList()
    ChoiceMenu(
        title = stringResource(Res.string.tab_editor_capo),
        options = capos.map { if (it == 0) stringResource(Res.string.tab_editor_no_capo) else stringResource(Res.string.tab_editor_capo_fret, it) },
        selectedIndex = capos.indexOf(track.capo),
        onSelected = { index -> controller.edit { it.capo(capos[index]) } },
    )
    val header = editing.score.headers[editing.cursor.measure]
    val signature = header.numerator to header.denominator
    val signatures = if (signature in SIGNATURES) SIGNATURES else listOf(signature) + SIGNATURES
    ChoiceMenu(
        title = stringResource(Res.string.tab_editor_signature),
        options = signatures.map { "${it.first}/${it.second}" },
        selectedIndex = signatures.indexOf(signature),
        onSelected = { index -> controller.edit { it.signature(signatures[index].first, signatures[index].second) } },
    )
    TempoStepper(tempo = editing.score.tempo, onTempoChanged = { tempo -> controller.edit { it.tempo(tempo) } })
}

private val TrackSound.nameResource
    get() = when (this) {
        TrackSound.NYLON -> Res.string.tab_editor_sound_nylon
        TrackSound.STEEL -> Res.string.tab_editor_sound_steel
        TrackSound.CLEAN -> Res.string.tab_editor_sound_clean
        TrackSound.TWELVE_STRING -> Res.string.tab_editor_sound_twelve
        TrackSound.TREMOLO -> Res.string.tab_editor_sound_tremolo
        TrackSound.OVERDRIVE -> Res.string.tab_editor_sound_overdrive
        TrackSound.PIANO -> Res.string.tab_editor_sound_piano
        TrackSound.BASS -> Res.string.tab_editor_sound_bass
    }

private val SIGNATURES = listOf(2 to 4, 3 to 4, 4 to 4, 5 to 4, 2 to 2, 3 to 8, 6 to 8, 7 to 8, 9 to 8, 12 to 8)
