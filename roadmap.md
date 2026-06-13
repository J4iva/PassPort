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

## Backlog (sin orden fijo)
- **Resolutor de fechas determinista**: arreglar el cálculo de fechas relativas de tareas
  ("viernes que viene"), hoy delegado en el LLM y poco fiable.
- **Audio / STT**: aceptar notas de voz además de texto.
- **App Android** con Gemma **on-device** (MediaPipe / AI Edge), reutilizando `passport-core`.
- **Edición/borrado** de elementos (tombstones, §5.5).
- **Multi-usuario** (auth por `chat_id`) si se abre a más gente.
