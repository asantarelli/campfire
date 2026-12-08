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

import androidx.compose.ui.input.pointer.PointerEvent

/**
 * True on platforms driven by a pointer rather than touch, where holding a song row opens nothing: the long press
 * that opens the row's overflow menu is a touch gesture, and the button and the right click that open the same menu are
 * one click away.
 * It is also what the interface scale is decided by (see `interfaceScale`).
 */
internal expect val isDesktopPlatform: Boolean

/**
 * Whether the app's own launch screen is the whole of the startup the user watches, from the first frame the window
 * paints to the app: true only in the desktop application. Android and the web put a startup screen of their own over
 * it (the system splash, the page's loading screen) and iOS shows its storyboard first, so there the launch screen's
 * exit is never watched and is kept short. Not [isDesktopPlatform], which on the web says which input the page is
 * used with rather than what is on screen before it.
 */
internal expect val isLaunchScreenWholeStartup: Boolean

/**
 * Whether Ctrl or Cmd with the scroll wheel is the app's to answer: true only in the desktop application. In a browser
 * that chord is the page's own zoom, which the app leaves alone, and the phones zoom with a pinch.
 */
internal expect val isCtrlWheelZoomOwnedByApp: Boolean

/**
 * Whether a startup screen of the platform's own stays over the app until `onAppReady` - the Android activity's
 * pre-draw gate, the web page's loading screen - so that nothing the launch screen does is ever seen. False on iOS,
 * whose storyboard the system removes at the first frame, and on the desktop, where the launch screen is the whole
 * startup.
 */
internal expect val isStartupScreenHeldUntilAppReady: Boolean

/**
 * Whether the diagrams of a song's chords are pinned down the side of it when the player asks: false on Android, where a
 * panel beside the song leaves an upright phone's lyrics a sliver of the screen, so they are pinned across the top there,
 * see `pinnedChordsPositionShown`.
 */
internal expect val canPinChordsAtSide: Boolean

/** Whether the library is a folder the user can reach from outside the app, and so edit behind its back. */
internal expect val isLibraryEditableOutsideApp: Boolean

/** Which of the app's icons follows the theme color here (see [AppIconSurface]), or null where none can. */
internal expect val appIconSurface: AppIconSurface?

/**
 * The app store of the platform the app is **running on**, which is the one official way to get Campfire there: every
 * platform has exactly one, and a build made by hand is still a build of that platform. The settings screen's rating
 * row opens its listing. Null where the platform has no store - Linux has none,
 * and the web build runs on all of them, so any one choice would be a guess.
 *
 * A build that goes through App Review only ever runs on an Apple platform, so this never names another company's
 * store to one (guideline 2.3.10) without a rule of its own having to say so.
 */
internal expect val platformStore: Distribution?

/**
 * How far a scroll wheel event turned the wheel vertically, in notches (positive towards the user), which is the unit a
 * pointer event reports it in everywhere but the web: a browser hands over the DOM event's own delta, which is in
 * pixels there - about a hundred for a notch - or in lines.
 */
internal expect fun PointerEvent.verticalWheelNotches(): Float

/**
 * The app stores Campfire is published on.
 *
 * @property listingUrl The page a rating is left on, or null for as long as the app is not on that store: it is
 *   filled in on the day the listing goes live, which is the whole of what publishing costs the app. It is an https
 *   address rather than a store's own scheme (`market://`, `ms-windows-store://`) so that it also opens in a
 *   browser, on a desktop where the store app may not be installed at all.
 */
internal enum class Distribution(
    val listingUrl: String?,
) {
    PLAY_STORE(listingUrl = null),
    APP_STORE(listingUrl = null),
    MAC_APP_STORE(listingUrl = null),
    MICROSOFT_STORE(listingUrl = null),
}

/** The builds Campfire is handed out as, each shipping a different set of libraries and assets. */
internal enum class AppBuild { ANDROID, IOS, MACOS, WINDOWS, LINUX, WEB }

/** The build this is, which decides what the Open-source licenses sheet lists: only what it actually ships. */
internal expect val appBuild: AppBuild
