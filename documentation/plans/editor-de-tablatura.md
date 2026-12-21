<!--
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
-->
# Editor de tablatura (Guitar Suite): análisis y propuesta

Escrito el 5 de diciembre de 2026, con la 5.6.0 en el commit local. **Aprobada el 5 de diciembre; se empieza por la etapa 1.**

## Resumen

Proponemos un **Editor de tablatura** propio, como herramienta a ventana completa, que **guarde en `.gp5`**. Así, lo que
se escribe se ve, suena, se imprime y se sincroniza como cualquier partitura importada, y se abre en otros programas.

Del original tomamos las ideas, no el código: está pensado para el navegador, y nuestra app ya lee, dibuja y toca
partituras. Se hace por etapas, cada una usable por sí sola.

## Qué tiene el original

Análisis hecho leyendo el código de `wiki_musical_suite.html`, sin ejecutarlo.

| Función | Cómo está resuelta allá | Propuesta |
|---|---|---|
| Hoja de tablatura de 6 cuerdas (4 para bajo) | 2, 3 o 4 compases por renglón | Tomar. Los compases por renglón salen solos del ancho |
| Cargar notas desde el mástil o un teclado de piano | Se elige el pulso y se toca el traste | Tomar el mástil, y sumar teclado de PC. El piano queda afuera |
| Figuras, de redonda a semicorchea | No controla que el compás cierre | Tomar, controlando la duración del compás, y sumar silencios y puntillo |
| Agregar y quitar compases y pulsos | Quita solo el último compás | Tomar, en cualquier lugar, y sumar copiar y pegar compases |
| Técnicas: muerta, fantasma, palm mute, slide, vibrato | El slide y el vibrato no suenan | Tomar, en la etapa 4 |
| Nombre de acorde sobre un pulso | Recorre una lista fija | Hacerlo propio: se escribe o se elige, con su diagrama |
| Letra por compás | Para su modo karaoke | Tomar la letra en la etapa 4. El karaoke queda afuera |
| Varias pistas con silenciar y solo | Pistas de igual cantidad de compases | Tomar, en la etapa 2 |
| Traer el Árbol de progresión a las pistas | Una pista por cada una del Árbol, con bajo de fundamental y quinta | Tomar la idea sobre nuestro Árbol: guitarra, y bajo opcional |
| Reproducción en bucle con metrónomo | Temporizador del navegador | Ya lo tenemos, contado por muestras de audio |
| Timbres | 8 en el selector: nylon, acero, limpia, 12 cuerdas, trémolo, saturada, piano y bajo | Etapa 5. Hoy solo imitamos la cuerda pulsada |
| Caja de ritmos | 10 ritmos sintetizados | Etapa 5 |
| MIDI | Importa todo a una pista, a corcheas y hasta 256 pasos; exporta la pista activa | Etapa 5, respetando pistas y figuras |
| Guardar | En el navegador o en un `.json` propio | Reemplazar por `.gp5` en la biblioteca |
| Imprimir | La página del navegador | Ya tenemos impresión y exportación de partituras |
| Maestro IA (chat) | Se conecta a un modelo de lenguaje | Afuera, como ya se había decidido |

### Lo que no se copia

- **La pieza de demostración empieza en re menor (Dm, Dm/C, Bbdim7, A7)**: es la melodía que SkofGzz pidió que no
  apareciera. No entra, ni sus letras, ni la lista fija de acordes que la repite. El editor arranca vacío.
- El nombre «Guitar Suite», la apariencia y los enlaces de donación.
- El código. La autorización recibida menciona el Árbol; para el editor no la necesitamos, porque se escribe propio.

## Qué tenemos y qué falta

| Ya está (Kotlin y Rust) | Falta |
|---|---|
| Modelo de partitura: pistas, compases, pulsos, notas y efectos | Operaciones de edición y deshacer |
| Lector de Guitar Pro 3 a 5 | **Escritor de `.gp5`** |
| Dibujo de pentagrama y tablatura, e impresión | Saber qué pulso y cuerda se tocan en el dibujo, y marcarlos |
| Reproducción de una pista con cursor y metrónomo | Mezcla de varias pistas |
| Sintetizador de cuerda pulsada | Otros timbres y percusión |
| Partituras guardadas como canciones de la biblioteca | Crear una desde cero |
| Mástil táctil (Academia y entrenador) | Usarlo para escribir |

El escritor de `.gp5` es la pieza más delicada. Se prueba escribiendo y volviendo a leer, y contrastando con
PyGuitarPro, que ya usamos para las pruebas del lector.

## Pantallas

Un destino propio, **Editor de tablatura**, junto a las demás herramientas. También se llega desde una partitura de la
biblioteca con **Editar**. Lo excluyente va en desplegables.

### Escritorio

```
┌──────────────────────────────────────────────────────────────────────┐
│ ← Volver   Título ▁▁▁▁▁▁▁▁▁▁   Nueva  Abrir ▾    Deshacer  Guardar  │
│ Figura ▾  Puntillo  Silencio  Técnica ▾  Acorde…  Compás ▾           │
├──────────────────────────────────────────────────┬───────────────────┤
│        Am                     F                  │ Pista ▾           │
│  e ───0───────1───0──────│──────1──────────      │ Instrumento ▾     │
│  B ─────1───────────1────│────────1────────      │ Afinación ▾       │
│  G ───────2───────────2──│──────────2──────      │ Capo ▾            │
│  D ──────────────────────│─3───────────────      │ Compás 4/4 ▾      │
│  A ─0────────────────────│─────────────────      │ Tempo  − 90 +     │
│  E ──────────────────────│─────────────────      │                   │
├──────────────────────────────────────────────────┴───────────────────┤
│  Mástil: tocar un traste escribe la nota en el pulso marcado         │
├──────────────────────────────────────────────────────────────────────┤
│  ▶ Tocar   Desde acá   Repetir compás   Clic   Velocidad ▾           │
└──────────────────────────────────────────────────────────────────────┘
```

Con teclado: las flechas mueven la marca, los números escriben el traste, `+` y `−` cambian la figura, Supr borra,
Espacio toca y Ctrl+S guarda.

### Teléfono

```
┌──────────────────────────┐
│ ← Título        ↶  ⋮  ✓  │
│ Figura ▾ Técnica ▾ Más ▾ │
├──────────────────────────┤
│   tablatura              │
│   (dos compases          │
│    por renglón)          │
├──────────────────────────┤
│ mástil, se desliza       │
├──────────────────────────┤
│ ▶    ♩ 90    Clic        │
└──────────────────────────┘
```

Pista, afinación y compás van en una hoja que se abre desde ⋮. En un teléfono acostado quedan solo la tablatura y el
mástil.

## Reglas

- **Nunca se pisa un archivo importado.** El lector descarta parte de lo que trae un Guitar Pro (sonido, mezclador,
  página), así que **Editar** sobre una partitura importada trabaja sobre una copia, y lo avisa.
- Nada se escribe en la biblioteca hasta **Guardar**. El trabajo sin guardar sobrevive a que el sistema cierre la app.
- Todo queda en el equipo: no hay conexiones nuevas.

## Etapas

| Etapa | Versión | Contenido | Esfuerzo |
|---|---|---|---|
| 1. Escribir y guardar | 5.7.0 | Escritor `.gp5`; una pista de guitarra; notas, figuras, silencios, puntillo, compases, tempo, acordes; deshacer; escuchar; guardar | Muy alto |
| 2. Pistas | 5.8.0 | Varias pistas, bajo, silenciar y solo, mezcla, «Traer del Árbol» | Alto |
| 3. Pendientes | 5.10.0 | Lo anotado de antes, detallado en «La etapa 3» | Medio a muy alto |
| 4. Expresión | 5.11.0 | Técnicas, ligaduras, letra | Alto |
| 5. Extras | 6.0.0 | MIDI, timbres y caja de ritmos | Alto |

Cada etapa se entrega primero en Android y x64, y se prueba antes de seguir. **Rust (32 bits) recomendamos portarlo
después de la etapa 2**, con el editor ya asentado, para no rehacer dos veces los cambios que salgan de las pruebas; y
después, con cada etapa.

## La etapa 3

Lo que fue quedando anotado de entregas anteriores, y que entra antes de seguir con el editor. Cada punto se verifica
al empezarlo, y se entrega en el orden de la lista, en versiones 5.10.x.

Antes de la lista entraron los pedidos del 7 de diciembre, hechos en la 5.10.0: silencios dibujados en la tablatura,
insertar corriendo lo que sigue, repeticiones, la tablatura a lo ancho en el teléfono, y en el Árbol un Azar con más
variedad y con nivel. Queda por definir «importar canciones editadas en Cancionero».

1. **Partituras Guitar Pro, arreglos (hecho):** el PDF de una canción con partitura ya sale con el pentagrama y la
   tablatura; en un repertorio, la partitura es una página más desde la 5.10.1.
2. **Ideas cortas (hecho):** tocar una nota de una escala y ver todos sus lugares en el mástil; escuchar un acorde al
   tocar su diagrama en la hoja del acorde.
3. **Reproductor de pistas (hecho, 6.1.0), en las dos versiones:** en lugar de manejar reproductores ajenos, la app
   toca la pista de cada canción desde una carpeta de audios del dispositivo («Artista - Título.mp3», o la que diga
   `{meta: audio …}`), con pausa, velocidad sin cambiar el tono y repetición de A a B. En Windows usa VLC sin ventana;
   en Android, el reproductor del sistema. Probada y aprobada.
4. **Más formatos Guitar Pro (hecho, 5.10.3):** se leen `.gpx` (6) y `.gp` (7 y 8) en las dos versiones, y se guardan
   convertidos a `.gp5`. Quedan afuera la tercera y la cuarta voz, el segundo pentagrama, las cuerdas después de la
   séptima, los saltos, el doble puntillo y el sonido. Se contrastó con los archivos de prueba de alphaTab, que no van
   al repositorio.
5. **Lo que le falta a Rust (hecho, 5.10.3):** importar PDF, y exportar a PDF canciones, partituras y repertorios. La
   importación de Word y la nube quedaron descartadas el 7 de diciembre.
6. **Pruebas que fallan en Windows (hecho, 5.10.2):** quedan todas pasando. De paso se corrigió que un paso del pedal
   pudiera saltearse un sistema de tablatura sin mostrarlo entero.

En la 5.10.4 entraron dos pedidos del 8 de diciembre: **Editar** abre las partituras importadas como una copia (estaba
en la etapa 4), y en Android los diagramas fijos van en una franja arriba.

## Riesgos

| Riesgo | Cómo se reduce |
|---|---|
| Un `.gp5` mal escrito no abre en otros programas | Pruebas de ida y vuelta, PyGuitarPro, y abrirlo en el programa que use la persona |
| Escribir en el teléfono resulta incómodo | Probar el mástil táctil apenas esté, antes de completar la etapa 1 |
| El editor crece sin límite | Cada etapa cerrada y probada antes de la siguiente |

## Decisiones

Tomadas el 5 de diciembre de 2026:

- Se aprueban las etapas del editor y su orden.
- Se guarda en `.gp5`.
- Rust se porta después de la etapa 2.
- La caja de ritmos y el MIDI entran, en la etapa 5.
- Después de probar la 5.9.0, los pendientes pasan a ser la etapa 3, y Expresión y Extras se corren a la 4 y la 5.

## Avance de la etapa 1

- **Hecho (5 de diciembre):** escritor de `.gp5` (`guitarpro/writer`), contrastado con PyGuitarPro, y lógica de edición
  con deshacer (`guitarpro/editing`), con sus pruebas.
- **Hecho (versión 5.7.0):** la herramienta «Tablatura»: pantalla (hoja, mástil, controles y teclado), guardar en la
  biblioteca, el borrador que sobrevive al cierre, los textos en los tres idiomas y las pruebas de interfaz.
- **Probada y aprobada** la 5.7.0. Sigue la etapa 2.

## Avance de la etapa 2

- **Hecho (versión 5.8.0):** hasta ocho pistas (guitarra o bajo), silenciar y solo, escucha mezclada, y «A la
  tablatura» en el Árbol de progresión, con o sin pista de bajo. Falta probarla en los equipos.
- **Probada y aprobada** la 5.8.0.
- **Hecho (versión 5.9.0):** la versión Rust (32 bits) del escritor, de la edición y de la pantalla. Los dos escritores
  dan los mismos bytes.
- **Probada y aprobada** la 5.9.0.

## Avance de la etapa 4

- **Hecho (versión 5.11.0), en las dos versiones:** el menú **Técnica** (ligadura de prolongación, hammer-on y
  pull-off, slide, vibrato, palm mute, dejar sonar, nota muerta, nota fantasma y acento), cada una con su tecla, y
  todas suenan. La **letra** se escribe desde la nota marcada y va en un renglón debajo de la tablatura, en pantalla y
  en el PDF; en el archivo es el texto del pulso. Falta probarla en los equipos.
- **Probada y aprobada** la 5.11.0.

## Avance de la etapa 5

- **Hecho (versión 6.0.0), en las dos versiones:** cada pista tiene su **sonido** (nylon, acero, eléctrica limpia, doce
  cuerdas, trémolo, distorsión, piano o bajo), que se guarda en el `.gp5`; las pistas de percusión ahora suenan; la
  **caja de ritmos** con diez ritmos acompaña lo que se escucha sin guardarse; y **MIDI**: exportar desde el editor e
  importar un `.mid` a la biblioteca como partitura, con sus pistas y figuras. Probada y aprobada.

