/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.ProgressionRhythm
import com.pandulapeter.campfire.chordpro.progression.ProgressionRole
import com.pandulapeter.campfire.chordpro.progression.ProgressionStyle
import com.pandulapeter.campfire.chordpro.progression.SectionKind
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_add_bridge
import com.pandulapeter.campfire.presentation.resources.progression_add_chorus
import com.pandulapeter.campfire.presentation.resources.progression_add_intro
import com.pandulapeter.campfire.presentation.resources.progression_add_verse
import com.pandulapeter.campfire.presentation.resources.progression_bridge
import com.pandulapeter.campfire.presentation.resources.progression_chorus
import com.pandulapeter.campfire.presentation.resources.progression_intro
import com.pandulapeter.campfire.presentation.resources.progression_rhythm_arpeggio
import com.pandulapeter.campfire.presentation.resources.progression_rhythm_ballad
import com.pandulapeter.campfire.presentation.resources.progression_rhythm_bolero
import com.pandulapeter.campfire.presentation.resources.progression_rhythm_strum
import com.pandulapeter.campfire.presentation.resources.progression_rhythm_up_down
import com.pandulapeter.campfire.presentation.resources.progression_rhythm_walking
import com.pandulapeter.campfire.presentation.resources.progression_role_bass_step
import com.pandulapeter.campfire.presentation.resources.progression_role_borrowed
import com.pandulapeter.campfire.presentation.resources.progression_role_diminished
import com.pandulapeter.campfire.presentation.resources.progression_role_dominant
import com.pandulapeter.campfire.presentation.resources.progression_role_relative
import com.pandulapeter.campfire.presentation.resources.progression_role_resolution
import com.pandulapeter.campfire.presentation.resources.progression_role_second
import com.pandulapeter.campfire.presentation.resources.progression_role_sixth
import com.pandulapeter.campfire.presentation.resources.progression_role_subdominant
import com.pandulapeter.campfire.presentation.resources.progression_style_bolero
import com.pandulapeter.campfire.presentation.resources.progression_style_jazz
import com.pandulapeter.campfire.presentation.resources.progression_style_pop
import com.pandulapeter.campfire.presentation.resources.progression_style_rock
import com.pandulapeter.campfire.presentation.resources.progression_style_theatre
import com.pandulapeter.campfire.presentation.resources.progression_verse

/** The name of every section of [progression]: its kind and which of that kind it is. */
@Composable
internal fun sectionNames(progression: Progression): List<String> {
    val formats = SectionKind.entries.associateWith { kind -> progression.sections.indices.filter { progression.sections[it].kind == kind } }
    return progression.sections.indices.map { index ->
        val kind = progression.sections[index].kind
        stringResource(kind.nameFormat, formats.getValue(kind).indexOf(index) + 1)
    }
}

private val SectionKind.nameFormat
    get() = when (this) {
        SectionKind.INTRO -> Res.string.progression_intro
        SectionKind.VERSE -> Res.string.progression_verse
        SectionKind.CHORUS -> Res.string.progression_chorus
        SectionKind.BRIDGE -> Res.string.progression_bridge
    }

/** What a section of this kind is called where it is added. */
internal val SectionKind.label
    get() = when (this) {
        SectionKind.INTRO -> Res.string.progression_add_intro
        SectionKind.VERSE -> Res.string.progression_add_verse
        SectionKind.CHORUS -> Res.string.progression_add_chorus
        SectionKind.BRIDGE -> Res.string.progression_add_bridge
    }

internal val ProgressionRole.label
    get() = when (this) {
        ProgressionRole.BASS_STEP -> Res.string.progression_role_bass_step
        ProgressionRole.DIMINISHED -> Res.string.progression_role_diminished
        ProgressionRole.DOMINANT -> Res.string.progression_role_dominant
        ProgressionRole.SUBDOMINANT -> Res.string.progression_role_subdominant
        ProgressionRole.RELATIVE -> Res.string.progression_role_relative
        ProgressionRole.SIXTH_DEGREE -> Res.string.progression_role_sixth
        ProgressionRole.SECOND_DEGREE -> Res.string.progression_role_second
        ProgressionRole.BORROWED -> Res.string.progression_role_borrowed
        ProgressionRole.RESOLUTION -> Res.string.progression_role_resolution
    }

internal val ProgressionRhythm.label
    get() = when (this) {
        ProgressionRhythm.STRUM -> Res.string.progression_rhythm_strum
        ProgressionRhythm.UP_AND_DOWN -> Res.string.progression_rhythm_up_down
        ProgressionRhythm.BOLERO -> Res.string.progression_rhythm_bolero
        ProgressionRhythm.ARPEGGIO -> Res.string.progression_rhythm_arpeggio
        ProgressionRhythm.BALLAD -> Res.string.progression_rhythm_ballad
        ProgressionRhythm.WALKING_BASS -> Res.string.progression_rhythm_walking
    }

internal val ProgressionStyle.label
    get() = when (this) {
        ProgressionStyle.BOLERO -> Res.string.progression_style_bolero
        ProgressionStyle.THEATRE -> Res.string.progression_style_theatre
        ProgressionStyle.POP -> Res.string.progression_style_pop
        ProgressionStyle.JAZZ -> Res.string.progression_style_jazz
        ProgressionStyle.ROCK -> Res.string.progression_style_rock
    }
