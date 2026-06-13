# PassPort — estructura

## 1. Qué resuelve

Conector que convierte **lenguaje natural** ("entregar la práctica 3 de Cálculo el viernes")
en datos reales de **PASS** (la app de escritorio de estudio). No habla con PASS
directamente: escribe ficheros en el **repo privado de GitHub** que PASS ya usa para
sincronizar, y PASS los importa solo en su siguiente sync. Fase 1 cubre **crear tareas**
desde un **bot de Telegram**; el objetivo final es una app móvil propia con el LLM
on-device.

## 2. Tecnologías

- **Java 17**, **Gradle** (wrapper incluido; multi-módulo).
- **passport-core**: Java puro + **Gson** (JSON). Sin dependencias de Telegram/Android.
- **passport-bot**: **TelegramBots 7.10** (long polling + client), **JGit 6.10** (git por
  HTTPS con PAT), cliente HTTP nativo (`java.net.http`) hacia **Ollama**.
- **LLM**: **Gemma** pequeño (p. ej. `gemma2:2b`) servido localmente por **Ollama**.
- **Tests**: **JUnit 5**.

## 3. Estructura del proyecto

```
PassPort/
├── estructura.md, README.md, passport-integration.md   # docs (integration = fuente de verdad del formato)
├── .env.example                  # plantilla de variables (sin secretos reales)
├── .gitignore                    # excluye .env, secretos, sync-repo/, build/
├── settings.gradle, build.gradle, gradlew[.bat]
├── passport-core/                # NÚCLEO PORTABLE (reutilizable en la futura app Android)
│   └── src/main/java/com/passport/core/
│       ├── model/    Intent, IntentType, EventRecord, SubjectRecord
│       ├── util/     Uuids, IsoUtc, Sanitize, Validation(+Exception)
│       ├── repo/     GitGateway(interfaz), RepoWriter, SubjectResolver, Manifest, GitException
│       ├── intent/   IntentExtractor(interfaz), IntentException
│       └── service/  TaskWriter, TaskResult       # orquesta el flujo F1
│   └── src/test/...  tests de utils, modelo, validación y flujo completo (FakeGitGateway)
└── passport-bot/                 # FRONTEND Fase 1 (desktop self-hosted)
    └── src/main/java/com/passport/bot/
        ├── Config           # lee secretos/ajustes del entorno
        ├── Authorization    # allowlist de chat_id
        ├── OllamaIntentExtractor   # texto → Intent vía Gemma/Ollama
        ├── JGitGateway      # impl de GitGateway con JGit
        ├── TelegramFrontend # recibe, confirma y escribe
        └── Main             # arranque
```

## 4. Decisiones clave

- **El repo de sync es el buzón** (no una API en el escritorio): cero superficie nueva en
  PASS, funciona asíncrono y reutiliza el importador ya endurecido de PASS.
- **Núcleo portable separado del frontend**: el bot de Telegram es el escalón 1; la app
  Android (Fase 2) reusará `passport-core` tal cual y solo cambiará `IntentExtractor`
  (Gemma on-device vía MediaPipe) y, si hace falta, `GitGateway`. Por eso se eligió
  **Java** (lo usa el autor y es el lenguaje de Android) en vez de C++ (mal encaje para
  bots/UI Android).
- **El LLM solo emite intención validada; el código construye los ficheros, UUID y rutas**
  (§8.2 del doc de integración): seguridad y robustez frente a modelos pequeños poco
  fiables generando JSON. `RepoWriter` + `Validation` son el único punto de escritura.
- **Gemma vía Ollama en Fase 1**: forma más simple de correr un LLM local en Java sin
  bindings nativos. Open source y local = privacidad.
- **Secretos solo en variables de entorno** (token del bot, PAT de GitHub): nunca en el
  repo ni en el código (`.gitignore` estricto + `.env.example` como plantilla).

## 5. Herramientas

- **Build / ejecución**: Gradle wrapper — `./gradlew build`, `./gradlew :passport-bot:run`.
- **Tests**: `./gradlew test` (JUnit 5).
- **Gestor de paquetes**: Gradle + Maven Central.
- **Dependencia externa en runtime**: **Ollama** corriendo localmente con un modelo Gemma
  (`ollama pull gemma2:2b`).
- **Despliegue Fase 1**: proceso Java auto-alojado en la máquina del usuario (always-on
  para recibir mensajes).
- **Requisito**: JDK 17+ instalado para compilar/ejecutar.
