# PassPort

Conector que convierte texto en lenguaje natural en **tareas** y **notas de clase** de
[PASS](../Pass) a través del repo de sync de GitHub. Empieza como **bot de Telegram** y
apunta a una **app móvil** propia con un LLM pequeño (**Gemma**) on-device.

Lee `passport-integration.md` para el contrato exacto del formato del repo (es la fuente
de verdad) y `estructura.md` para la arquitectura.

## Requisitos

- **JDK 17+** (Temurin/OpenJDK).
- **Ollama** con un modelo Gemma: `ollama pull gemma2:2b`.
- Un **bot de Telegram** (token de [@BotFather](https://t.me/BotFather)).
- Una **OAuth App de GitHub** (para el login por Device Flow, sin tokens manuales):
  [github.com/settings/developers](https://github.com/settings/developers) → New OAuth App
  → marca **Enable Device Flow** → copia el **Client ID** (es público) a `GITHUB_CLIENT_ID`.
  *(Alternativa: definir `GITHUB_PAT` y se salta el Device Flow.)*
- *(Opcional, notas de voz / Fase 5)* **ffmpeg** en el PATH y el modelo
  [`vosk-model-small-es-0.42`](https://alphacephei.com/vosk/models) descomprimido, con
  `VOSK_MODEL_PATH` apuntando a su carpeta. Sin esto el bot ignora las notas de voz.

## Configuración (seguridad)

Los secretos van en variables de **entorno**, nunca en el código ni en el repo:

1. Copia `.env.example` y exporta esas variables en tu shell (o usa un gestor de secretos).
2. Rellena `ALLOWED_CHAT_IDS` con tu(s) `chat_id`: **un bot abierto deja que cualquiera
   escriba en tu PASS**. Esta allowlist es obligatoria.

## Compilar y probar

```bash
./gradlew build        # compila todo
./gradlew test         # tests del núcleo (JUnit 5)
```

## Ejecutar el bot (Fase 1)

```bash
# 1) Arranca Ollama y asegúrate de tener el modelo:
ollama pull gemma2:2b

# 2) Exporta la configuración (ver .env.example) y lanza:
./gradlew :passport-bot:run
```

Flujo: escribes una tarea al bot → Gemma propone qué crear → el bot te pide
**confirmación** → al confirmar, escribe `data/events/<uuid>.json` (con `[T]` + asignatura)
y hace commit+push. PASS la importa en su siguiente sync.

## Verificación end-to-end

Ver la sección de verificación del plan / checklist §9 de `passport-integration.md`:
crear una tarea, comprobar el `.json` en el repo, sincronizar PASS y ver la tarea en
Calendario y en la vista de tareas.

## Estado

- ✅ Fase 1: núcleo + bot de Telegram, **tareas**, solo texto, auth Device Flow.
- ✅ Fase 2: **notas de clase** (`notes/*.md`) + **router de intención** (el LLM clasifica
  el tipo; confirmación humana antes de escribir).
- ✅ Fase 3: **eventos de calendario** y **sesiones de estudio** (sesión + evento enlazado).
  PassPort cubre ya los 4 tipos del doc (tarea/evento/nota/sesión).
- ✅ Fase 4: **notas redactadas por IA** (marcadas como tal) + **resolutor de fechas
  determinista** (prioritario sobre el LLM, con fallback a la IA y a la confirmación).
- ⏳ Fase 5: **notas de voz (STT)** con **Vosk** on-device en el backend; el texto entra en el
  mismo pipeline. Implementada; pendiente de validar E2E (requiere ffmpeg + modelo). Ver `roadmap.md`.
- ⏳ Próximo: app Android con Gemma on-device reutilizando `passport-core`. Ver `roadmap.md`.
