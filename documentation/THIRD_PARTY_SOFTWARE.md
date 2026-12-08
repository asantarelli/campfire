<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# Third-party software

Campfire is built with the work of others, which keeps its own license. Each build lists what it ships, with the full
license texts and the projects' NOTICE files, under Settings → About → Open-source licenses; the table below is every
build's, from the Android, desktop, and web runtime dependencies. The texts are under `composeResources/files/licenses`
of the source set of the builds that ship them.

| Component | Copyright | License | Builds |
|---|---|---|---|
| [Accompanist](https://github.com/google/accompanist) Drawable Painter | Google | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | Android |
| [AndroidX](https://developer.android.com/jetpack/androidx) libraries (Activity, AppCompat, Browser, Core, Fragment, ProfileInstaller, and what they need) | The Android Open Source Project | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | Android |
| AndroidX [multiplatform](https://github.com/JetBrains/compose-multiplatform-core) libraries (Annotation, Collection, Graphics Shapes, Lifecycle, Navigation 3, NavigationEvent, SavedState) | The Android Open Source Project, JetBrains | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | All |
| [ANGLE](https://chromium.googlesource.com/angle/angle) | The ANGLE Project Authors | [BSD 3-Clause](../presentation/src/desktopMain/composeResources/files/licenses/angle_bsd_3.txt) | Windows |
| [ChordPro](https://www.chordpro.org) chord shapes | The ChordPro Team | [Artistic 2.0](../presentation/src/commonMain/composeResources/files/licenses/chordpro_artistic_2.0.txt) | All |
| [chords-db](https://github.com/tombatossals/chords-db) and [its fork by Tabsy](https://github.com/tabsy-gr/chords-db) chord shapes | David Rubert and the chords-db contributors, Tabsy contributors | [MIT](../presentation/src/commonMain/composeResources/files/licenses/chords_db_mit.txt) | All |
| [Coil](https://github.com/coil-kt/coil) | Coil Contributors | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | All |
| [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) and Material 3 | JetBrains, The Android Open Source Project | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | All |
| [DNG SDK](https://helpx.adobe.com/camera-raw/digital-negative.html), inside Skia | Adobe Systems Incorporated | [DNG SDK License](../presentation/src/commonMain/composeResources/files/licenses/dng_sdk.txt) | iOS, macOS, Linux |
| [Expat](https://libexpat.github.io), inside Skia | Thai Open Source Software Center Ltd, Clark Cooper, and the Expat maintainers | [MIT](../presentation/src/commonMain/composeResources/files/licenses/expat_mit.txt) | Desktop, iOS, web |
| [FreeType](https://freetype.org), inside Skia | David Turner, Robert Wilhelm, and Werner Lemberg (The FreeType Project) | [FreeType License](../presentation/src/commonMain/composeResources/files/licenses/freetype_ftl.txt) | Linux, web |
| [Google Play In-App Updates](https://developer.android.com/guide/playcore/in-app-updates) and Play services | Google | [Play Core SDK Terms of Service](https://developer.android.com/guide/playcore/license), and [the licenses of what it bundles](../presentation/src/androidMain/composeResources/files/licenses/google_play_third_party_licenses.txt) | Android |
| [Guava](https://github.com/google/guava) ListenableFuture | The Guava Authors | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | Android |
| [HarfBuzz](https://harfbuzz.github.io), inside Skia | Google, Behdad Esfahbod, and the other HarfBuzz authors | [Old MIT](../presentation/src/commonMain/composeResources/files/licenses/harfbuzz_mit.txt) | Desktop, iOS, web |
| [ICU](https://icu.unicode.org), inside Skia | Unicode, Inc. | [Unicode License V3](../presentation/src/commonMain/composeResources/files/licenses/icu_unicode_3.txt) | Desktop, iOS, web |
| [Inter](https://github.com/rsms/inter) | The Inter Project Authors | [SIL Open Font License 1.1](../presentation/src/commonMain/composeResources/files/licenses/inter_ofl.txt) | All |
| [JetBrains Annotations](https://github.com/JetBrains/java-annotations) | JetBrains | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | Android, desktop |
| [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) | The JetBrains Mono Project Authors | [SIL Open Font License 1.1](../presentation/src/commonMain/composeResources/files/licenses/jetbrains_mono_ofl.txt) | All |
| [JetBrains Runtime](https://github.com/JetBrains/JetBrainsRuntime) | Oracle and/or its affiliates, JetBrains | [GPL 2.0 with the Classpath Exception](../presentation/src/desktopMain/composeResources/files/licenses/openjdk_gpl_2.0_classpath_exception.txt) ([additional information](../presentation/src/desktopMain/composeResources/files/licenses/jetbrains_runtime_additional_license_info.txt)) | Desktop |
| [JetBrains Runtime API](https://github.com/JetBrains/JetBrainsRuntimeApi) | JetBrains | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | Desktop |
| [js-joda](https://js-joda.github.io/js-joda/), inside kotlinx-datetime | Philipp Thürwächter, Pattrick Hüper, and the js-joda contributors; Stephen Colebourne and Michael Nascimento Santos | [BSD 3-Clause](../presentation/src/wasmJsMain/composeResources/files/licenses/js_joda_bsd_3.txt) | Web |
| [JSpecify](https://jspecify.dev) | The JSpecify Authors | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | Android, desktop |
| [Koin](https://github.com/InsertKoinIO/koin) | Kotzilla, Koin contributors | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | All |
| [Kotlin](https://kotlinlang.org) and kotlinx (coroutines, serialization, datetime, io, atomicfu, browser) | JetBrains, Kotlin contributors | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) ([NOTICE](../presentation/src/commonMain/composeResources/files/licenses/kotlin_notice.txt)) | All |
| [Ktor](https://github.com/ktorio/ktor) | JetBrains, Ktor contributors | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | All |
| [libjpeg-turbo](https://libjpeg-turbo.org), inside Skia | The libjpeg-turbo Project, D. R. Commander, the Independent JPEG Group | [IJG, BSD 3-Clause, and zlib](../presentation/src/commonMain/composeResources/files/licenses/libjpeg_turbo.txt) | Desktop, iOS, web |
| [libpng](http://www.libpng.org/pub/png/libpng.html), inside Skia | The PNG Reference Library Authors, Cosmin Truta, Glenn Randers-Pehrson, and the other libpng authors | [PNG Reference Library License version 2](../presentation/src/commonMain/composeResources/files/licenses/libpng_2.txt) | Desktop, iOS, web |
| [libwebp](https://chromium.googlesource.com/webm/libwebp), inside Skia | Google | [BSD 3-Clause](../presentation/src/commonMain/composeResources/files/licenses/libwebp_bsd_3.txt) ([PATENTS](../presentation/src/commonMain/composeResources/files/licenses/libwebp_patents.txt)) | Desktop, iOS, web |
| [OkHttp](https://github.com/square/okhttp) | Square | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | Android |
| [Okio](https://github.com/square/okio) | Square | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | All |
| [piex](https://github.com/google/piex), inside Skia | Google | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | iOS, macOS, Linux |
| [Public Suffix List](https://publicsuffix.org), inside OkHttp | Mozilla Foundation | [MPL 2.0](../presentation/src/commonMain/composeResources/files/licenses/mpl_2.0.txt) | Android |
| [Reorderable](https://github.com/Calvin-LL/Reorderable) | Calvin Liang | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | All |
| [Skia](https://skia.org) | Google | [BSD 3-Clause](../presentation/src/commonMain/composeResources/files/licenses/skia_bsd_3.txt) | Desktop, iOS, web |
| [Skiko](https://github.com/JetBrains/skiko) | JetBrains | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) ([NOTICE](../presentation/src/commonMain/composeResources/files/licenses/skiko_notice.txt)) | Desktop, iOS, web |
| [SLF4J](https://www.slf4j.org) | QOS.ch | [MIT](../presentation/src/commonMain/composeResources/files/licenses/slf4j_mit.txt) | Android, desktop |
| [Stately](https://github.com/touchlab/Stately) | Touchlab | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | All |
| [Wuffs](https://github.com/google/wuffs), inside Skia | The Wuffs Authors | [Apache 2.0](../presentation/src/commonMain/composeResources/files/licenses/apache_2.0.txt) | Desktop, iOS, web |
| [zlib](https://zlib.net), inside Skia | Jean-loup Gailly and Mark Adler | [zlib License](../presentation/src/commonMain/composeResources/files/licenses/zlib.txt) | Desktop, iOS, web |

The chord shapes from chords-db and ChordPro were checked and reordered for Campfire; each table's source file names
where its shapes came from.

## The Rust variant: reading PDF files

The 32 bit Windows build reads a PDF with [pdf-extract](https://github.com/jrmuizel/pdf-extract) and
[lopdf](https://github.com/J-F-Liu/lopdf), linked into the executable with what they need. Each crate carries its
license text and its authors' notices.

| Crate | Version | License |
|---|---|---|
| [adobe-cmap-parser](https://crates.io/crates/adobe-cmap-parser) | 0.4.1 | MIT |
| [aes](https://crates.io/crates/aes) | 0.8.4 | MIT OR Apache-2.0 |
| [block-buffer](https://crates.io/crates/block-buffer) | 0.10.4 | MIT OR Apache-2.0 |
| [block-padding](https://crates.io/crates/block-padding) | 0.3.3 | MIT OR Apache-2.0 |
| [cbc](https://crates.io/crates/cbc) | 0.1.2 | MIT OR Apache-2.0 |
| [cff-parser](https://crates.io/crates/cff-parser) | 0.2.0 | MIT OR Apache-2.0 |
| [chacha20](https://crates.io/crates/chacha20) | 0.10.2 | MIT OR Apache-2.0 |
| [cipher](https://crates.io/crates/cipher) | 0.4.4 | MIT OR Apache-2.0 |
| [core_detect](https://crates.io/crates/core_detect) | 1.0.0 | MIT/Apache-2.0 |
| [cpufeatures](https://crates.io/crates/cpufeatures) | 0.2.17 | MIT OR Apache-2.0 |
| [cpufeatures](https://crates.io/crates/cpufeatures) | 0.3.1 | MIT OR Apache-2.0 |
| [crypto-common](https://crates.io/crates/crypto-common) | 0.1.7 | MIT OR Apache-2.0 |
| [digest](https://crates.io/crates/digest) | 0.10.7 | MIT OR Apache-2.0 |
| [ecb](https://crates.io/crates/ecb) | 0.1.2 | MIT |
| [encoding_rs](https://crates.io/crates/encoding_rs) | 0.8.44 | (Apache-2.0 OR MIT) AND BSD-3-Clause |
| [euclid](https://crates.io/crates/euclid) | 0.20.14 | MIT / Apache-2.0 |
| [generic-array](https://crates.io/crates/generic-array) | 0.14.7 | MIT |
| [inout](https://crates.io/crates/inout) | 0.1.4 | MIT OR Apache-2.0 |
| [lopdf](https://crates.io/crates/lopdf) | 0.42.0 | MIT |
| [md-5](https://crates.io/crates/md-5) | 0.10.6 | MIT OR Apache-2.0 |
| [multiversion_no_op](https://crates.io/crates/multiversion_no_op) | 1.0.0 | Apache-2.0 OR MIT |
| [nom](https://crates.io/crates/nom) | 8.0.0 | MIT |
| [pdf-extract](https://crates.io/crates/pdf-extract) | 0.12.1 | MIT |
| [pom](https://crates.io/crates/pom) | 1.1.0 | MIT |
| [postscript](https://crates.io/crates/postscript) | 0.14.1 | Apache-2.0/MIT |
| [rand](https://crates.io/crates/rand) | 0.10.4 | MIT OR Apache-2.0 |
| [rand_core](https://crates.io/crates/rand_core) | 0.10.1 | MIT OR Apache-2.0 |
| [rangemap](https://crates.io/crates/rangemap) | 1.9.0 | MIT/Apache-2.0 |
| [sha2](https://crates.io/crates/sha2) | 0.10.9 | MIT OR Apache-2.0 |
| [stringprep](https://crates.io/crates/stringprep) | 0.1.5 | MIT/Apache-2.0 |
| [tinyvec](https://crates.io/crates/tinyvec) | 1.13.3 | Zlib OR Apache-2.0 OR MIT |
| [ttf-parser](https://crates.io/crates/ttf-parser) | 0.25.1 | MIT OR Apache-2.0 |
| [type1-encoding-parser](https://crates.io/crates/type1-encoding-parser) | 0.1.1 | MIT |
| [typenum](https://crates.io/crates/typenum) | 1.20.1 | MIT OR Apache-2.0 |
| [unicode-bidi](https://crates.io/crates/unicode-bidi) | 0.3.18 | MIT OR Apache-2.0 |
| [unicode-normalization](https://crates.io/crates/unicode-normalization) | 0.1.26 | (MIT OR Apache-2.0) AND Unicode-3.0 |
