# Estética de PassPort

> **ASCII con definición — minimalista y funcional.**
> Una interfaz que parece una terminal viva: monocroma, monoespaciada y construida
> con caracteres. Su mayor exponente es **la "bola"**: una esfera 3D dibujada con
> glifos ASCII que respira y se transforma en onda de audio.

---

## 1. Principios

1. **Todo es ASCII.** La UI no usa iconos ni ilustraciones: usa caracteres. Botones,
   campos, separadores, ondas, tick/cruz y la bola se componen de glifos monoespaciados.
2. **Definición por densidad, no por color.** La forma y el degradado se logran con
   rampas de caracteres macizos (`.·:-=+*#%@█`) y bloques (`▁▂▃▄▅▆▇█`), a mayor
   resolución = más caracteres = más fino.
3. **Monocromo puro.** Solo blanco/negro y un gris. El foco se consigue **subiendo de
   gris a tinta plena**, nunca coloreando. Ni siquiera el error/rechazo usa rojo:
   destaca por peso y densidad.
4. **El aire es parte del diseño.** Peso ligero, tracking abierto, interlineado generoso,
   mucho espacio negativo. Minimalismo: solo lo que comunica.
5. **Funcional y vivo.** Cada elemento tiene un porqué y casi todo late, pulsa o
   parpadea — sutil, como un eco de la bola.
6. **Accesible por construcción.** Contraste B/N alto; el arte ASCII es decorativo
   (silenciado a TalkBack) y la acción/etiqueta vive en el contenedor (≥48 dp).

---

## 2. La bola (`AsciiSphere`) — el mayor exponente

Es el héroe de la pantalla de **VOZ** y la pieza que define todo el lenguaje visual.

- **Qué es:** una esfera 3D rasterizada en una rejilla densa de caracteres
  (**59 × 35**), sombreada con iluminación Lambertian sobre la rampa de tinta
  `" .·:-=+*#%@█"` (núcleo macizo → borde tenue). Sin sombreados `░▒▓` (la mono del
  sistema los pinta como semitono punteado: rompen el "macizo").
- **En reposo:** respira. Una escala GPU muy leve (1.0 → 1.035, 2,8 s, ida y vuelta).
- **Al mantener (`hold` 0→1):** el relleno **se disuelve desde el centro** y en el hueco
  **se construye una onda** `▁▂▄▆█` que comparte la MISMA rejilla que la bola — por eso
  la onda "nace donde el relleno se vacía". La respiración se atenúa y la bola se expande.
- **Decisión de densidad:** resolución alta a propósito → más caracteres = degradado y
  forma más finos. La regla aplica a la bola y a cualquier objeto futuro.
- **Rendimiento:** un único `Canvas`, rejilla precomputada una sola vez, cero
  asignaciones por frame; el redibujo se dispara leyendo `hold()` y `frameTick()`.

> La bola fija el patrón: **rasterizar formas en una rejilla de caracteres con la rampa
> de tinta.** El par tick/cruz (`AsciiTickCross`) usa exactamente la misma técnica.

---

## 3. Paleta (monocroma)

| Rol                       | Oscuro      | Claro       |
| ------------------------- | ----------- | ----------- |
| Fondo                     | `#0A0A0A`   | `#FAFAFA`   |
| Tinta (texto/activo)      | `#EDEDED`   | `#141414`   |
| Gris (reglas/secundario)  | `#949494`   | `#6B6B6B`   |

- **Sin color dinámico.** Coloreado por Material You rompería el look de terminal.
- **Sigue el modo claro/oscuro del sistema.**
- **El gris cumple WCAG AA** como texto normal (~6:1 oscuro, ~4.8:1 claro).
- **`error` = tinta.** Rechazar no es rojo: la cruz destaca por peso/densidad.

---

## 4. Tipografía

- **Monoespaciada en todo** (`FontFamily.Monospace`): alinea las cajas y el arte ASCII.
  Futuro pulido: JetBrains Mono / IBM Plex Mono (solo añadir el `.ttf`).
- **Peso ligero**, tracking abierto, interlineado generoso.
- **Etiquetas de sección en MAYÚSCULAS** con tracking amplio (2 sp): `AUDIO`, `TAREA`,
  `ENTREGA`, `CONFIANZA`…

---

## 5. Vocabulario de glifos (`Ascii`)

Fuente única de la que beben todos los componentes:

| Glifo(s)         | Uso                                                  |
| ---------------- | ---------------------------------------------------- |
| `" .·:-=+*#%@█"` | **RAMP** — rampa de densidad de tinta (bola, tick/cruz) |
| `▁▂▃▄▅▆▇█`       | **BLOCKS** — onda de audio, onda "pensando", confianza |
| `▌`              | **CURSOR** — caret de bloque que parpadea            |
| `✓` / `✗`        | **TICK / CROSS** — crear / rechazar   (No se usa)               |
| `·`              | **DOT** — pulso, página activa, marcadores           |

---

## 6. Componentes (idioma terminal)

- **`AsciiButton`** — `[ label ]`, accionable, estilo prompt.
- **`AsciiTextField`** — `> ` + texto + cursor de bloque `▌`. El prompt, placeholder y
  cursor son visuales; el valor es solo el texto del usuario.
- **`AsciiRule`** — hairline horizontal: la fina línea de separación.
- **`AsciiTickCross`** — cruz y tick rasterizados con la rampa (técnica de la bola);
  al pulsar dan un "latido" de escala antes de actuar.
- **`AsciiThinkingWave`** — mini-onda de bloques que late: "passport está pensando"
  (más definición que tres puntos; reusa el vocabulario de la onda de audio).
- **`BlinkingCursor`** — cursor `▌` con alpha por GPU.
- **`ConfidenceBar`** — barra `█` maciza: lleno en tinta, vacío en gris.
- **`BrandWordmark`** — la marca "PassPort" (las dos P), centralizada e idéntica.
- **`PagerHint`** — la página activa va envuelta `·LABEL·` y en tinta; las demás, en gris.

---

## 7. Layout y navegación

- **Una sola `Activity`, todo Compose** bajo `PassportTheme` + `AppRoot`.
- **Pager horizontal de 4 paneles:** `AJUSTES · VOZ · CHAT · MANUAL`. **VOZ es el home**
  (centro), con la bola.
- **Estructura de pantalla:** wordmark arriba → `AsciiRule` → contenido → `AsciiRule` →
  indicador de página abajo.
- **Overlay de flujo** encima del pager (`AnimatedContent`):
  `Interpretando → Transición → Resumen → Creado`.
- **Arranque en negro** (`windowBackground` negro) para evitar el flash blanco antes de
  que entre Compose; barras de sistema transparentes (edge-to-edge).

---

## 8. Movimiento

Todo se mueve poco y al unísono — **eco de la bola**:

- **Respira** — la bola (escala lenta ida/vuelta).
- **Pulsa** — los `·  ·  ·` del chat, la onda "pensando".
- **Parpadea** — el cursor `▌`.
- **Late** — el tick/cruz al pulsar (escala breve antes de la acción).
- **Construye/disuelve** — bola ↔ onda al grabar.

Transiciones cortas y `FastOutSlowInEasing`: presencia, nunca espectáculo.

---

## 9. Accesibilidad

- Contraste B/N alto inherente → cubre el mínimo sin esfuerzo.
- **El arte ASCII es decorativo** → `clearAndSetSemantics {}` (silenciado a TalkBack).
- La **acción y la etiqueta** viven en el contenedor accionable (`role = Button`,
  `onClick`, `≥48 dp`); los estados se anuncian con `liveRegion`.

---

### En una frase

> Una terminal que respira: **caracteres monoespaciados, blanco y negro, mucho aire**, y
> en el centro **una bola ASCII** que se deshace en onda cuando la mantienes pulsada.
