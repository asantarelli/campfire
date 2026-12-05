<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# Herramientas de práctica: plan de trabajo

Escrito el 4 de diciembre de 2026, con la versión 5.4.2 entregada para probar.

## Estado

| Versión | Contenido | Commit |
|---|---|---|
| 5.4.0 | Academia de práctica y Árbol de progresión como pantallas propias | `f23ae285b`, local, sin subir |
| 5.4.1 | Desplegables en Escalas, Ajustes (teléfono) y partitura | commit local, junto con la 5.4.2 |
| 5.4.2 | Botones del editor agrupados, Afinador en el teléfono, "Vista" en vez de "Vista previa" | `a7a2d4a5a`, local, sin subir |
| 5.5.0 | Tablatura en el Árbol: bajo cada sección, dedos de la mano derecha o flechas, cursor, y dentro de la canción creada | probada el 5 de diciembre, commit local, sin subir |
| 5.6.0 | Variante Rust: Academia, Árbol con su tablatura y botones que ya no se cortan en ventanas angostas | probada el 5 de diciembre, commit local, sin subir |

## Pasos 1 y 2: probar y cerrar la etapa en Kotlin

Hechos el 4 de diciembre: la 5.4.2 se probó y quedó en un commit local. Subir a GitHub solo si se pide.

El 5 de diciembre se agregó la tablatura del Árbol (5.5.0), a pedido, antes del porte para que pase a Rust una sola vez.

**Se sigue por el paso 3.**

## Paso 3: portar a Rust, en este orden

Cada punto se cierra con sus pruebas antes de pasar al siguiente. Los seis puntos quedaron hechos y probados el 5 de diciembre.

1. **Lógica de la Academia** (`chordpro/training`: ejercicios de dedos, escalas, arpegios y seguimiento de notas) a los
   crates `rust/chordpro` / `rust/instruments`, traduciendo también las pruebas.
2. **Pantalla Academia** en `rust/sdcancionero`, apoyada en el audio, el afinador y el entrenador de mástil que ya tiene.
3. **Lógica del Árbol** (`chordpro/progression`, la tablatura incluida), con la misma condición que en Kotlin: la progresión que empieza en
   re menor del original no aparece como inicial. Se conserva el crédito a SkofGzz.
4. **Pantalla Árbol**, con el generador "Al azar", los gráficos de acordes y la tablatura con su cursor.
5. **Revisión de botones cortados** en la versión Rust, con el mismo criterio: lo excluyente en desplegables, el resto
   en varias líneas.
6. Instaladores de 32 bits y prueba en la notebook.

## Paso 4: Guitar Suite

Mismo ciclo, empezando recién cuando el paso 3 esté aprobado. El análisis y la propuesta (puntos 1 y 2) están en
[editor-de-tablatura.md](editor-de-tablatura.md), a la espera de aprobación.

1. Análisis a fondo de la herramienta original (`L:\Downloads\wiki_musical_suite.html`): qué se toma, qué se adapta y
   qué queda afuera. Quedaron anotadas las pistas paralelas y los 12 timbres; el modo ensayo y el chat con IA se
   descartaron.
2. Propuesta de pantallas, como destino propio a pantalla completa, para aprobar antes de programar.
3. Implementación en Kotlin, prueba, y después Rust.

## Pendientes menores, sin apuro

- Fallan en Windows 3 pruebas unitarias (`DocumentGoldenTest`, `JvmFileStorageTest`) y 7 de interfaz
  (`ScaleSheetTitleTest`, `ImportReviewTest`, `PedalCoverageTest`), desde antes de estas versiones. Las pruebas de
  interfaz necesitan además un ajuste temporal del build en Windows (`tools/screenshots/CLAUDE.md`).
