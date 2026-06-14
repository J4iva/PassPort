# PassPort — Roadmap / Fases

Registro durable del estado del proyecto. El **detalle de implementación** de cada fase se
diseña justo antes de construirla (en el modo plan de Claude Code, que se sobrescribe); este
fichero es la fuente persistente del roadmap. El **contrato del formato** del repo está en
`passport-integration.md`; la arquitectura, en `estructura.md`.

## ✅ Fase 1 — Tareas (hecha)
- Núcleo Java portable (`passport-core`) + bot de Telegram (`passport-bot`).
- Texto → Gemma (Ollama local) → confirmación humana → `data/events/<id>.json` con prefijo
  `[T]` + asignatura (resuelta/creada en `data/subjects/`).
- Auth GitHub por **OAuth Device Flow** (sin tokens manuales); token cifrado en reposo (DPAPI).
- Validado E2E: una tarea creada desde Telegram llega a PASS.

## ✅ Fase 2 — Notas de clase + router de intención (hecha)
- `Intent` como interfaz **sellada** (`TaskIntent` | `NoteIntent`); `PassportService`
  despacha al *writer* por subtipo.
- El LLM **clasifica** tarea/nota por inferencia libre; la confirmación muestra el TIPO.
- `notes/*.md` con el formato §6.1 (frontmatter local, `## Apuntes`/`## Dudas`), manejo de
  colisión, y referencia a la asignatura **por nombre** (no toca `data/subjects/`).

## ✅ Fase 3 — Eventos y sesiones (hecha)
- **Eventos de calendario** normales (§6.4): como una tarea pero sin `[T]`, con inicio y fin
  (sin fin → +1 h; sin hora → día completo).
- **Sesiones de estudio planificadas** (§6.3): `data/sessions/<id>.json` + un evento
  enlazado (`source_session_id` ↔ `event_id`) escritos en el mismo push; `strategy_id:null`,
  50 min por defecto.
- Con esto PassPort cubre los **4 tipos** que escribe (§10 del doc).

## ✅ Fase 4 — Notas redactadas por IA + fechas deterministas (hecha)
- **Notas redactadas por IA (modo "elaborar")**: además del modo *dictado* (el modelo limpia/
  estructura lo que dictas), un modo donde el LLM **redacta** los apuntes de un tema. El
  cuerpo se genera en **dos pasos** (1ª llamada clasifica/extrae; 2ª genera el texto), porque
  meter Markdown largo en un campo JSON hacía que el modelo pequeño copiara el esquema.
  - **Con el MISMO modelo pequeño** (`gemma2:2b`): NO se usa uno más potente (de cara al
    on-device). Como es poco fiable como fuente de conocimiento, la nota se **marca como IA**:
    tag `ia-generada` + banner "⚠️ Borrador IA, revisar" + `## Dudas` rellenada. La
    **confirmación humana** es la red de seguridad.
- **Resolutor de fechas determinista**: `SpanishDateResolver` parsea en código las fechas en
  español (relativas y absolutas) y **tiene prioridad** sobre la del LLM; *fallback* a la del
  LLM si no detecta nada, y a la confirmación humana si no hay fecha. Arregla el bug de fechas
  mal calculadas (tareas, eventos y sesiones).
- Validado E2E desde el móvil (nota IA y fecha relativa correctas).

## ⚠️ Fase 5 — Voz a texto (STT) — implementada, NO se prueba (se desecha al portar)
- Acepta **notas de voz**: el bot descarga el audio, lo transcribe y mete el texto en el MISMO
  pipeline de intención (`audio → texto → extractor → confianza → confirmación → apply`). Una nota
  de voz dictada cae natural en `NoteMode.DICTATED`, pero vale para los 4 tipos.
- **Motor: Vosk** (Kaldi), no Whisper. Razón: API oficial de Java *y* de Android → el **mismo motor
  se reutiliza on-device** en la Fase 6 (objetivo del usuario); bajo consumo, embebible en el JVM
  sin servidor, offline. Modelo `vosk-model-small-es-0.42` (~39 MB), descargado **out-of-band**
  (`VOSK_MODEL_PATH`); el grande es un *drop-in*. Su menor precisión la cubre la **confirmación
  humana** (ya es la red de seguridad) + un **eco** de la transcripción ("He entendido: «…»").
- **La transcripción corre en el backend (PC), no en el móvil**: con un bot de Telegram el audio
  viaja sí o sí al backend. El "on-device" llega en la Fase 6 cambiando **solo** `AudioDecoder`.
- **Costura portable**: interfaz `Transcriber` en `passport-core` (recibe PCM 16 kHz); impl
  `VoskTranscriber` y decodificación `AudioDecoder` (ffmpeg: OGG/Opus→PCM) en `passport-bot`.
- **Seguridad (§8.6, modo contingencia)**: STT opcional (sin modelo, el bot sirve texto igual);
  mismo allowlist de `chat_id` que el texto; topes de duración/tamaño (`MAX_VOICE_SECONDS=120`,
  `MAX_VOICE_BYTES=10 MiB`) + recorte `-t` de ffmpeg; `ProcessBuilder` sin shell; **borrado del
  audio tras transcribir**; errores sin stack trace al usuario.
- **Decisión: NO se valida E2E.** El bot de Telegram es un escalón desechable y la parte
  específica del bot (descarga del audio de Telegram + `AudioDecoder`/ffmpeg) se **tira** al portar
  a Android. Lo que **se conserva** es la interfaz `Transcriber` (PCM 16 kHz → texto) y la elección
  de **Vosk**: en la app (Fase 6) se graba PCM directo con `AudioRecord` y se usa **vosk-android**,
  reutilizando la lógica de `VoskTranscriber`. Por eso no merece la pena instalar ffmpeg + modelo
  solo para probar el bot.

## ⏳ Fase 6 — App propia (Android), LLM on-device — EN CURSO
App Android que reutiliza `passport-core` (negocio intacto: `PassportService`, `*Intent`/`*Record`,
`*Writer`, `SpanishDateResolver`…), con el LLM pequeño **on-device** y commit/push al repo desde el
móvil. El core es portable vía **desugaring** (D8/R8 para `record`/`sealed`/pattern-matching;
`desugar_jdk_libs` variante **nio** para `java.time` + `java.nio.file`). Solo se reescriben las
**costuras**: git, NLU, STT, token/auth y la UI+orquestación (hoy en `TelegramFrontend`).

**Decisiones fijadas**: UI en **Kotlin + Compose**; **Gemma-3n on-device con LiteRT-LM** (se empezó
con MediaPipe LLM Inference y se migró al pasar éste a modo mantenimiento); git con la **GitHub REST
API** (Git Data API: `blob→tree→commit→ref`) — **JGit NO es
viable en Android** (usa `java.lang.management`, ausente, no cubierto por desugaring), así que se
reusa `RepoWriter` sobre un workTree en `filesDir` y el gateway hace el commit vía REST; token en
**Android Keystore directo (AES/GCM)** (EncryptedSharedPreferences está deprecado en 2026);
**Device Flow** con HTTP reescrito (**OkHttp**, porque `java.net.http` no existe en Android); STT
con **vosk-android + `AudioRecord`** (el `AudioDecoder`/ffmpeg del bot se descarta). Build: AGP +
desugaring nio, minSdk 26.

Sub-roadmap (cada incremento, verificable en el móvil):
- **6.0 — Cimientos + prueba de reuso del core**: módulo `:app` (Kotlin/Compose) + desugaring;
  correr un `Intent` hardcodeado contra el core con un `GitGateway` en memoria. **✅ hecho,
  verificado on-device** (Android 16): el core crea tarea+asignatura+manifest en el móvil sin
  cambios (`java.nio.file`/`java.time`/`record`/`sealed` vía desugaring nio).
- **6.1 — Persistencia + auth** (REST, no JGit):
  - **6.1a ✅ hecho, verificado on-device**: Device Flow (OkHttp) + `AndroidKeystoreTokenStore`
    (AES/GCM) + pantalla de login. El *polling* del token es **resiliente** a cortes de red
    transitorios (la app en 2º plano durante el navegador, o VPN intermitente) — reintenta en vez de
    abortar. El token nunca se loguea.
  - **6.1b ✅ hecho, verificado on-device**: `AndroidRestGateway` (Git Data API:
    `blob→tree→commit→ref`) implementa `GitGateway` sobre un workTree en `filesDir`; `update()`
    materializa el árbol remoto y `commitAllAndPush()` sube un commit **atómico** (con reintento si
    la rama avanzó). Un Intent hardcodeado hizo commit+push real (tarea + asignatura + manifest) a un
    **repo de pruebas privado**. `RepoWriter`/`SubjectResolver`/writers del core **sin tocar**.
  - Modo contingencia (token/OAuth/red): token solo en Keystore, nunca en logs/repo; scope `repo`
    (amplio) — para producción, fine-grained PAT/scope mínimo. Botón "Probar conexión" (GET) de
    diagnóstico.
- **6.2 — LLM on-device**: costura `LiteRtTextGenerator` (LiteRT-LM, carga única del `Engine`) sobre
  el `LlmIntentExtractor` ya en el core + provisión del modelo Gemma-3n E2B; texto → intención
  on-device → confirmar → push. **Migrado de MediaPipe a LiteRT-LM + Gemma-3n E2B** (ver abajo).
- **6.3 — UI/orquestación**: portar el flujo de `TelegramFrontend` a `ViewModel` + pantallas Compose.
- **6.4 — Voz on-device**: `AudioRecord` (PCM 16 kHz) → `Transcriber` con vosk-android.
- **6.5 — Pulido**: ajustes (repo, client_id, zona horaria), gestión de modelos, onboarding, errores.

## 🔄 LLM on-device — migración a LiteRT-LM + Gemma-3n E2B
Tras analizar si Gemma-3 1B/MediaPipe era el mejor encaje (lo era una decisión provisional), se decidió
migrar. Dos motivos: (1) MediaPipe `tasks-genai` está en **modo mantenimiento**, con Google empujando
**LiteRT-LM** como sucesor; (2) el 1B se quedaba corto en prosa de notas. **Gemma-3n E2B** (efectivo
~2B, diseñado para móvil) mejora la calidad sin salir de la RAM de gama media.
- **Fase A ✅ implementada (pendiente de verificar on-device)**: swap de runtime y modelo sin tocar el
  pipeline. `litertlm-android:0.13.1` reemplaza a `mediapipe:tasks-genai`; `LiteRtTextGenerator` +
  `EngineHolder` (carga única del `Engine`, `cacheDir` para acelerar cargas) reemplazan a
  `MediaPipeTextGenerator`; modelo `gemma-3n-E2B-it-int4.litertlm`. `TextGenerator`/`LlmIntentExtractor`
  del core **sin cambios**. Trade-off: el `.litertlm` pesa ~3 GB (vs ~555 MB del 1B) → el 1B queda
  como perfil "lite" opcional (gama baja / poco almacenamiento), seleccionable en 6.5.
  - **Verificar on-device** (gama media real): los 4 tipos; medir latencia de carga, de clasificación
    y de **redacción de nota** (la que vigila el objetivo <3 min) y RAM. Comparar 1B vs E2B.
- **Fase B ✅ implementada (aditiva; pendiente verificación on-device)**: **constrained decoding** para
  la clasificación, expuesto en Kotlin vía **tool/function calling**. Se extendió la costura
  `TextGenerator` con `generateJson(prompt, jsonSchema)` (default = delega en el de 1 arg, así el bot
  Ollama no cambia); `LlmIntentExtractor` aporta el `CLASSIFICATION_SCHEMA` (JSON Schema permisivo:
  objeto plano + `type` enum requerido). `LiteRtTextGenerator` lo envuelve en un `OpenApiTool`
  (`tool(...)`) y **captura los argumentos** que el modelo pasa al tool: el runtime los fuerza al
  esquema → JSON válido **por construcción** (mata el "vuelca el menú" sin depender del prompt).
  - **Decisión deliberada: NO se borra aún la red de seguridad del parser** (`typedSubObjects`/
    `extractJsonObject`). Queda como **fallback**: si Gemma-3n E2B no emite la llamada al tool (no es
    FunctionGemma), se cae a su texto libre y el parser lo maneja como antes. Borrarla queda
    condicionado a verificar on-device que el tool-call dispara de forma fiable.
  - Verificar: que E2B emite el tool-call; validez del JSON; % de clasificación correcta; coste de
    latencia del bucle de tool-calling. Si el constrained decoding es fiable, **entonces** quitar el
    parche del parser.
- **Comparación empírica abierta** (cuando la app esté funcional, 6.3–6.5): si E2B no convenciera,
  candidatos `.litertlm`/LiteRT a medir — **Gemma-3 4B / Gemma-4 E4B** (mejor calidad, riesgo de RAM
  en gama media), **Qwen2.5-3B** (mejor calidad/parámetro <4B), **Phi-4-mini**. Métricas: %
  clasificación, validez JSON sin red de seguridad, calidad de notas, latencia de carga/generación,
  RAM y tamaño del `.litertlm` (descarga).

## Backlog (sin orden fijo)
- **Edición/borrado** de elementos (tombstones, §5.5).
- **Multi-usuario** (auth por `chat_id`) si se abre a más gente.
- **Apartado HISTORIAL (app) — EN ESPERA.** Panel que listará lo ya creado (tareas · eventos ·
  notas · sesiones) leyéndolo del repo (hoy VOZ/CHAT no guardan historial). Ya existe la pantalla
  marcador `ui/screen/historial/HistorialScreen.kt` (estática, "EN ESPERA"); **sin cablear** al
  pager para no chocar con el trabajo de animaciones en `AppRoot.kt`. Para activarlo: (1) añadir
  `HISTORIAL` a `ui/Page.kt`, (2) rama `Page.HISTORIAL -> HistorialScreen()` en el `when` del
  `HorizontalPager` de `AppRoot.kt`, (3) su etiqueta en `labels` de `PagerHint`. Falta decidir su
  posición en el pager.
