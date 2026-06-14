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
