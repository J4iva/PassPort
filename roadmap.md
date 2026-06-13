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

## ⏳ Fase 5 — Voz a texto (STT) — POR DETERMINAR
- Aceptar **notas de voz**: transcribir el audio a texto (STT) y meterlo en el mismo pipeline
  de intención. Motor de STT, on-device vs servidor, idiomas, límites de tamaño/duración del
  audio y borrado tras transcribir... **están por determinar**.

## ⏳ Fase 6 — App propia (Android) — POR DETERMINAR
- App móvil (Android primero) que reutilice `passport-core`, con el LLM pequeño **on-device**
  y commit/push al repo desde el móvil. Estructura, funcionamiento, UI y modelo concretos
  **están por determinar**; se planificará en su momento.

## Backlog (sin orden fijo)
- **Edición/borrado** de elementos (tombstones, §5.5).
- **Multi-usuario** (auth por `chat_id`) si se abre a más gente.
