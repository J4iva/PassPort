# PassPort — estructura

## 1. Qué resuelve

Conector que convierte **lenguaje natural** ("entregar la práctica 3 de Cálculo el viernes",
"apunta para Cálculo: la integral por partes es…") en datos reales de **PASS** (la app de
escritorio de estudio). No habla con PASS directamente: escribe ficheros en el **repo
privado de GitHub** que PASS ya usa para sincronizar, y PASS los importa solo en su
siguiente sync. Crea los 4 tipos del doc — **tareas** (`data/events` con `[T]`), **eventos**
de calendario, **sesiones** de estudio (sesión + evento enlazado) y **notas de clase**
(`notes/*.md`) — desde un **bot de Telegram**, clasificando el tipo con el LLM; el objetivo
final es una app móvil propia con el LLM on-device.

## 2. Tecnologías

- **Java 17**, **Gradle** (wrapper incluido; multi-módulo).
- **passport-core**: Java puro + **Gson** (JSON). Sin dependencias de Telegram/Android.
- **passport-bot**: **TelegramBots 7.10** (long polling + client), **JGit 6.10** (git por
  HTTPS), **JNA/jna-platform** (DPAPI de Windows para cifrar el token), cliente HTTP
  nativo (`java.net.http`) hacia **Ollama** y hacia el **OAuth Device Flow** de GitHub.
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
│       ├── model/    Intent(sellado)→Task/Note/Event/SessionIntent; *Record; NoteMode
│       ├── util/     Uuids, IsoUtc, Sanitize, Validation(+Exception), SpanishDateResolver
│       ├── repo/     GitGateway(interfaz), RepoWriter, SubjectResolver(resolveOrCreate), Manifest
│       ├── intent/   IntentExtractor(interfaz), IntentException
│       └── service/  PassportService(router); Task/Note/Event/SessionWriter; Outcome→*Result
│   └── src/test/...  tests de utils, modelo, golden (notas/sesión), colisión, refs cruzadas, routing
└── passport-bot/                 # FRONTEND Fase 1 (desktop self-hosted)
    └── src/main/java/com/passport/bot/
        ├── Config, DotEnv   # configuración del entorno + carga de .env
        ├── Authorization    # allowlist de chat_id
        ├── OllamaIntentExtractor   # texto → Intent vía Gemma/Ollama
        ├── JGitGateway      # impl de GitGateway con JGit (token inyectado)
        ├── auth/            # GitHub OAuth Device Flow + almacén de token
        │   ├── GitHubDeviceAuth, GitHubAuthenticator   # login con código, sin tokens
        │   └── TokenStore, DpapiTokenStore, InMemoryTokenStore  # token cifrado (DPAPI)
        ├── TelegramFrontend # recibe, confirma y escribe
        └── Main             # arranque + resolución de auth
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
- **Router de intención con tipos sellados**: el LLM clasifica (tarea/nota) por inferencia
  libre y `PassportService` despacha al *writer* por subtipo de `Intent`. Añadir
  eventos/sesiones es incremental. La clasificación se cubre con la **confirmación humana**,
  que muestra el TIPO antes de escribir. Las **notas** referencian la asignatura por
  **nombre** (no por id), así que no tocan `data/subjects/`.
- **Fechas deterministas con prioridad sobre el LLM**: `SpanishDateResolver` (en el núcleo,
  portable) resuelve fechas relativas/absolutas en español; el extractor le da prioridad y
  cae a la fecha del LLM si no detecta nada, y a la confirmación humana si no hay fecha.
  Arregla el cálculo poco fiable de fechas del modelo pequeño.
- **Notas redactadas por IA, marcadas como tal**: modo "elaborar" con el **mismo modelo
  pequeño** (no uno más potente, por el objetivo on-device); por su poca fiabilidad como
  fuente de conocimiento se marca la nota (`ia-generada` + banner + `## Dudas`) y la
  confirmación humana es la red de seguridad.
- **Gemma vía Ollama en Fase 1**: forma más simple de correr un LLM local en Java sin
  bindings nativos. Open source y local = privacidad.
- **Auth de GitHub por OAuth Device Flow** (no PAT manual): el usuario autoriza con un
  código en el navegador, igual de cómodo que el login de GCM que usa PASS pero **portable
  a Android** (a diferencia de GCM/CLI). El `client_id` es público; el token resultante se
  guarda **cifrado con DPAPI** (Windows) y mañana en Android Keystore. Se mantiene un PAT
  como escape hatch opcional.
- **Secretos solo en variables de entorno** (token del bot): nunca en el repo ni en el
  código (`.gitignore` estricto + `.env.example` como plantilla).

## 5. Herramientas

- **Build / ejecución**: Gradle wrapper — `./gradlew build`, `./gradlew :passport-bot:run`.
- **Tests**: `./gradlew test` (JUnit 5).
- **Gestor de paquetes**: Gradle + Maven Central.
- **Dependencia externa en runtime**: **Ollama** corriendo localmente con un modelo Gemma
  (`ollama pull gemma2:2b`).
- **Despliegue Fase 1**: proceso Java auto-alojado en la máquina del usuario (always-on
  para recibir mensajes).
- **Requisito**: JDK 17+ instalado para compilar/ejecutar.
