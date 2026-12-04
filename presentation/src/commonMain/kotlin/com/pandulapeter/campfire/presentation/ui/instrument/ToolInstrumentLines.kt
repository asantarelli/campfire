/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.instrument

import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt

/**
 * Whether a tool's instrument pill, [pillWidth] wide uncut, stands beside its trailing controls ([trailingWidth], parted
 * by [gap]) on a line [lineWidth] wide, rather than on a line of its own over them: only where it fits whole, since a
 * pill cut short to make room names neither the instrument nor the tuning.
 */
internal fun pillSharesLine(
    lineWidth: Int,
    trailingWidth: Int,
    gap: Int,
    pillWidth: Int,
) = lineWidth - trailingWidth - gap >= pillWidth

/** Where a tool's instrument line puts its pill and its trailing controls, part of the way to the pill's own line. */
internal data class ToolLinePlaces(
    val pillMaxWidth: Int,
    val trailingY: Int,
    val height: Int,
)

/**
 * The line at [progress] (0 beside, 1 under) of the way from the trailing controls standing beside the pill, centred in
 * the [lineHeight] line, to standing under it, [gap] below the pill and end-aligned as before: the controls travel
 * straight down, the line grows with them by exactly as much, so that what stands under the line (the Tuner's mode
 * toggle under the play circle) keeps its distance to them throughout, and the pill widens into the room they leave only
 * once they have cleared it, so that it never reaches under them.
 */
internal fun toolLinePlaces(
    progress: Float,
    lineWidth: Int,
    lineHeight: Int,
    gap: Int,
    pillHeight: Int,
    trailingWidth: Int,
    trailingHeight: Int,
): ToolLinePlaces {
    // The expressive spring overshoots both ends.
    val fraction = progress.coerceIn(0f, 1f)
    val pillBottom = (lineHeight - pillHeight) / 2 + pillHeight
    val besideY = (lineHeight - trailingHeight) / 2
    val trailingY = lerp(besideY, pillBottom + gap, fraction)
    val slack = lineHeight - besideY - trailingHeight
    val room = lineWidth - trailingWidth - gap
    val cleared = ((trailingY - pillBottom).toFloat() / gap.coerceAtLeast(1)).coerceIn(0f, 1f)
    return ToolLinePlaces(
        // A slide that starts beside the pill on a window narrower than the controls leaves a negative room.
        pillMaxWidth = lerp(room, lineWidth, cleared).coerceAtLeast(0),
        trailingY = trailingY,
        height = maxOf(lineHeight, trailingY + trailingHeight + slack),
    )
}
