# Juez — Discrepancias registradas

Registro de las evaluaciones por **panel de jueces** (skill `desarrollo-juez`). Cada entrada es una
implementación **APROBADA** (≥4/5 jueces "correcto"); se anota la discrepancia del/los juez(es)
disidente(s) como deuda/observación consciente aceptada al cerrar. *"Sin discrepancias" = unánime
(5/5).*

---

## 2026-06-14 — UI: VOZ (bola centrada, sin rótulo) + CHAT (input héroe centrado)

- **Idea:** VOZ → quitar el rótulo "VOZ" de encima de la bola y **centrar la bola**. CHAT → quitar
  el rótulo "CHAT", la regla superior y el texto "cuéntame algo…"; placeholder `escribe a passport`
  → `cuéntame`; **input centrado** (como la bola de VOZ) con detalle ASCII `· · ·`; al empezar a
  escribir el input **sube a su sitio** (abajo) con animación y se abre la conversación; el teclado
  (IME) **no** debe ocultar el input.
- **Archivos:** `app/src/main/java/com/passport/app/ui/screen/audio/AudioScreen.kt`,
  `app/src/main/java/com/passport/app/ui/screen/chat/ChatScreen.kt`.
- **Ronda:** 1 (primera corrida **válida** — ver nota).
- **Resultado:** **5/5 "correcto"** (Opus 4.8, confianza alta). **Sin discrepancias (unánime).**
- **Evidencia:** compilado e instalado en dispositivo Android real (`:app:installDebug`) + 4
  capturas (`adb screencap`) que los jueces inspeccionaron: VOZ centrada; CHAT vacío (input
  centrado + `· · ·`); CHAT al teclear (input acoplado abajo, sobre el teclado); CHAT tras enviar.
- **Nota:** las corridas previas del panel salieron vacías por un bug del driver (el runtime de
  Workflow entrega `args` como **string JSON** y el script no lo parseaba → los jueces evaluaban
  sin input). Corregido (`JSON.parse`) antes de esta evaluación; documentado en la skill.

---

## 2026-06-14 — UI: pantalla MANUAL (alta sin LLM: tarea · evento · nota · sesión)

- **Idea:** desarrollar la pantalla **MANUAL** donde se pueda **seleccionar** qué crear (evento,
  tarea, sesión, nota…) y rellenar los campos **a mano**, sin pasar por el LLM, camino del repo de
  GitHub. Restricción: otro agente tocando UI en paralelo.
- **Alcance confirmado por el usuario:** **flujo maqueta** (como VOZ/CHAT; sin push real todavía —
  el cableado al repo llega con la orquestación de la Fase 6.3) y **fechas por texto** resueltas con
  `SpanishDateResolver` del núcleo (determinista, sin LLM).
- **Archivos:** `app/src/main/java/com/passport/app/ui/screen/manual/ManualScreen.kt` (nuevo,
  autocontenido: PICK → FORM por tipo → flash `✓ CREADO`); `app/src/main/java/com/passport/app/ui/AppRoot.kt`
  (único cambio compartido: 1 import + la línea `Page.MANUAL -> ManualScreen()` del pager).
- **Ronda:** 1.
- **Resultado:** **5/5 "correcto"** (Opus 4.8, confianza alta). **Sin discrepancias (unánime).**
- **Evidencia:** `BUILD SUCCESSFUL` + instalado en dispositivo Android real (`:app:installDebug`) +
  3 capturas (`adb screencap`) que los jueces inspeccionaron: PICK (4 botones ASCII), formulario
  EVENTO y el eco determinista de fecha `→ 20/06/2026 · 09:00`.
- **Anti-conflicto:** todo el código nuevo en paquete propio `ui/screen/manual/`; no se tocó
  `Flow.kt`, `SummaryScreen.kt` ni `ui/ascii/`. `AppRoot.kt` cambió a mitad por el otro agente
  (manejo de teclado) y se reaplicó el cambio limpio sobre su versión.

---

## 2026-06-14 — UI: pantalla AJUSTES (sesión · repo · apariencia) + welcome previsto

- **Idea:** maquetar **AJUSTES** en la estética terminal de `estetica.md`; dejar **previsto** que el
  primer arranque tendrá un **welcome** (guía para poner repo + sesiones) y que en AJUSTES se podrán
  **editar/modificar** esos ajustes, incluido el **modo claro/oscuro**.
- **Alcance confirmado por el usuario:** (a) **funcional re-estilizado** — tema
  claro/oscuro/sistema real y persistido, login/cerrar sesión GitHub (Device Flow), repo/rama
  persistidos, probar conexión; se descartan los diagnósticos de dev (push de prueba, test Gemma);
  (b) welcome = **documentar + seam** (no se construye la pantalla).
- **Archivos:** `ui/theme/ThemeMode.kt` (nuevo), `AppPrefs.kt` (themeMode + onboardingDone),
  `MainActivity.kt` (hoist del tema), `ui/AppRoot.kt` (monta `SettingsScreen` + `TODO(welcome)`),
  `ui/ascii/AsciiButton.kt` (param `enabled` aditivo), `ui/screen/settings/SettingsScreen.kt`
  (nuevo: SESIÓN · REPO · APARIENCIA), `estructura.md` (árbol `app/` + decisión clave).
- **Ronda:** 1.
- **Resultado:** **5/5 "correcto"** (Opus 4.8, confianza alta). **Sin discrepancias (unánime).**
- **Evidencia:** `BUILD SUCCESSFUL` + instalado en dispositivo Android real (`:app:installDebug`) +
  2 capturas (`adb screencap`) que los jueces inspeccionaron: AJUSTES en modo oscuro con las 3
  secciones (estado de sesión `✓`, client_id, repo/rama, selector ·SISTEMA·) y el cambio a **modo
  claro** al tocar CLARO (toda la UI recolorea al instante; `·CLARO·` activo). `content-desc`
  limpios `SISTEMA`/`CLARO`/`OSCURO` verificados con `uiautomator`.
- **Observación no vinculante (juez 2, completitud a11y):** los `StatusLine` no usan `liveRegion`
  para anunciar cambios de estado a TalkBack (sugerido en `estetica.md` §9). No es defecto de
  corrección y no afecta el voto (5/5); queda anotado como mejora opcional futura.

---

## 2026-06-14 — CHAT (y MANUAL) de maqueta a real, sin VOZ

- **Idea:** pasar PassPort Android del modo maqueta al modo **real** — cablear el stack
  LLM → Intent → repo GitHub a la UI nueva, **solo CHAT** (sin VOZ). Acordado con el usuario:
  **4 tipos** (tarea/evento/nota/sesión), Resumen **editable** (los cambios se aplican), y cablear
  también **MANUAL**. VOZ sigue de maqueta sin subir nada.
- **Archivos:** nuevos `app/.../intent/IntentService.kt` (orquesta interpret/apply en IO) y
  `app/.../ui/state/DraftMapping.kt` (`DraftIntent ↔ Intent`, re-parseo de fechas con
  `SpanishDateResolver`); modificados `ui/state/Flow.kt` (FlowController real), `ui/AppRoot.kt`,
  `ui/screen/flow/SummaryScreen.kt` (4 tipos editables), `ui/screen/flow/PhaseScaffold.kt`
  (ErrorScreen), `ui/screen/manual/ManualScreen.kt` (push real), `estructura.md`.
- **Ronda:** 1.
- **Resultado:** **5/5 "correcto"** (Opus 4.8, confianza alta). **Sin discrepancias (unánime).**
- **Evidencia:** `:app:compileDebugKotlin` BUILD SUCCESSFUL sin warnings + instalado en dispositivo
  Android real (`:app:installDebug`). CHAT probado end-to-end con captura (`adb screencap`,
  `passport-flow3.png`) que los jueces inspeccionaron: "entregar practica 3 de calculo el viernes a
  las 23:59" → **INTERPRETANDO** (espera a Gemma de verdad, ~90 s la 1ª carga del modelo ~3 GB) →
  **Resumen real**: TAREA · "practica 3 de calculo" · "calculo" · ENTREGA `19/06/2026 a las 23:59`
  (viernes resuelto desde hoy 14/06) · confianza 90% · eco `→ 19/06/2026 · 23:59`. Valores recién
  interpretados, no el `FakeDraft`. El push real no se disparó a propósito (acción externa al repo).

### Observaciones menores no bloqueantes (de votos "correcto")

Los 5 votaron "completamente correcto"; aun así levantaron mejoras menores, aceptadas como deuda
consciente (no afectan a la corrección ni a la subida):

1. **NOTA multilínea (juez 3):** en `SummaryScreen`, APUNTES/DUDAS usan `AsciiTextField`
   (`singleLine=true`); un cuerpo largo de la IA se edita en una sola línea con scroll horizontal. El
   valor completo se conserva y se sube; coherente con la estética terminal.
2. **Eco "día completo" vs 23:59 (juez 3):** para una TAREA sin hora, el eco muestra "· día completo"
   mientras `toIntent` fija la entrega a 23:59 (el eco refleja el parseo, no el valor almacenado).
3. **Carrera teórica tras `cancel()` (juez 3):** la inferencia en curso sigue viva y solo se guarda
   con `if (phase is Thinking)`; un nuevo CHAT antes de que vuelva podría sobrescribir el draft. Muy
   improbable (inferencia secuencial sobre un único modelo).
4. **Asimetría de guard en `apply()` (juez 5):** la rama de error fija `AppPhase.Error` sin
   `if (phase is Applying)`, a diferencia de `interpret()`. Inocuo (CREANDO no ofrece cancelar).
5. **Evento de día completo con fin (juez 5):** `toDraft` renderiza `endLocal` con `withTime=true`
   para un `EventIntent` `allDay`; podría mostrar `00:00` espurio en el eco del campo FIN (no rompe
   la subida).

---

## 2026-06-14 — UI: pestaña HISTORIAL (commits del repo, solo lectura)

- **Idea:** nueva pestaña **HISTORIAL** entre **AJUSTES** (izq) y **VOZ** (dcha) que obtiene el
  historial de **commits** del repo Git de este dispositivo —el repo GitHub de sync configurado en
  AJUSTES, ya que la app empuja vía REST y no tiene clon local— y los muestra con la estética de la
  app. **Meramente informativa** (solo lectura).
- **Archivos:** `app/.../git/GitHubRestClient.kt` (método `commits()` + `CommitInfo` + helper
  `getArray`, solo lectura), `app/.../history/HistoryService.kt` (nuevo: token Keystore + repo
  AppPrefs, mismo patrón seguro que `IntentService` sin escribir), `app/.../ui/screen/historial/HistorialScreen.kt`
  (reescrito: 4 estados — CARGANDO/error+REINTENTAR/SIN COMMITS/lista `LazyColumn`),
  `app/.../ui/Page.kt` (enum gana `HISTORIAL`), `app/.../ui/AppRoot.kt` (rama del `when` + etiqueta
  en `PagerHint`), `estructura.md`.
- **Ronda:** 1.
- **Resultado:** **5/5 "correcto"** (Opus 4.8, confianza alta). **Sin discrepancias (unánime).**
- **Evidencia:** `:app:compileDebugKotlin` + `:app:installDebug` BUILD SUCCESSFUL en dispositivo
  Android real + captura (`adb screencap`, `historial-screen.png`) que los jueces inspeccionaron:
  HISTORIAL con commits reales del repo (mensaje en tinta plena + `shaCorto · autor · dd/MM/yyyy HH:mm`
  en gris, reglas entre items) y la pista inferior `AJUSTES ·HISTORIAL· VOZ CHAT MANUAL` con
  HISTORIAL activo entre AJUSTES y VOZ.
- **Observación cosmética (juez 4, dentro de su voto "correcto"):** si un commit no trae autor,
  `dateIso` podía quedar vacío y dejar un separador `·` colgando en la metalínea. **Corregido tras
  la aprobación** (la metalínea ahora une solo las partes no vacías); recompilado OK. No era defecto
  de corrección ni afectó al voto.
- **Alcance (árbol sucio):** el working tree tenía cambios previos de la Fase 6 ajenos a HISTORIAL
  (permiso de micro, `voiceService`, `ErrorScreen` en `AppRoot.kt`…); se pasó al panel un `diff`
  acotado a los hunks de esta pestaña para que no se atribuyeran deuda ajena.
