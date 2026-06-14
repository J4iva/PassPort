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
- **STT (Fase 5)**: **Vosk 0.3.45** (Kaldi) embebido en el bot (jar con natives vía JNA); modelo
  español `vosk-model-small-es-0.42`. **ffmpeg** (binario externo) decodifica OGG/Opus → PCM 16 kHz.
- **App Android (Fase 6, `app/`)**: **Kotlin 2.2.20 + Jetpack Compose** (Compose BOM 2026.03.01,
  Material 3). **AGP 8.13.0** + **Gradle 8.13**, compileSdk 36 / minSdk 26. Reutiliza
  `passport-core` (Java) **tal cual** vía **core library desugaring** variante nio
  (`desugar_jdk_libs_nio 2.1.5`), que backporta `java.time` y `java.nio.file` a Android.
- **LLM on-device (app)**: **LiteRT-LM 0.13.1** (`com.google.ai.edge.litertlm:litertlm-android`),
  ejecutando **Gemma-3n E2B** (`.litertlm`); sucesor de MediaPipe LLM Inference (en mantenimiento).
- **STT on-device (app, Fase 6.4)**: **Vosk para Android** (`com.alphacephei:vosk-android:0.3.45`,
  AAR con `libvosk.so`), MISMA API `org.vosk.Model`/`Recognizer` que el bot. La captura usa
  **`AudioRecord`** (PCM mono/16 kHz/s16le directo → sin decodificador). JNA en variante **`@aar`**
  (`net.java.dev.jna:jna:5.13.0@aar`) por sus libs nativas. El modelo `vosk-model-small-es-0.42`
  (~40 MB) va **empaquetado en el APK** (`assets/model-es`).
- **Tests**: **JUnit 5**.

## 3. Estructura del proyecto

```
PassPort/
├── estructura.md, README.md, passport-integration.md   # docs (integration = fuente de verdad del formato)
├── .env.example                  # plantilla de variables (sin secretos reales)
├── .gitignore                    # excluye .env, secretos, sync-repo/, build/
├── settings.gradle, build.gradle, gradle.properties, gradlew[.bat]
├── passport-core/                # NÚCLEO PORTABLE (reutilizable en la futura app Android)
│   └── src/main/java/com/passport/core/
│       ├── model/    Intent(sellado)→Task/Note/Event/SessionIntent; *Record; NoteMode
│       ├── util/     Uuids, IsoUtc, Sanitize, Validation(+Exception), SpanishDateResolver
│       ├── repo/     GitGateway(interfaz), RepoWriter, SubjectResolver(resolveOrCreate), Manifest
│       ├── intent/   IntentExtractor(interfaz), IntentException
│       ├── stt/      Transcriber(interfaz, PCM 16 kHz→texto), TranscriptionException
│       └── service/  PassportService(router); Task/Note/Event/SessionWriter; Outcome→*Result
│   └── src/test/...  tests de utils, modelo, golden (notas/sesión), colisión, refs cruzadas, routing
├── passport-bot/                 # FRONTEND Fase 1 (desktop self-hosted)
    └── src/main/java/com/passport/bot/
        ├── Config, DotEnv   # configuración del entorno + carga de .env
        ├── Authorization    # allowlist de chat_id
        ├── OllamaIntentExtractor   # texto → Intent vía Gemma/Ollama
        ├── VoskTranscriber  # impl de Transcriber: PCM → texto (STT on-device con Vosk)
        ├── AudioDecoder     # OGG/Opus → PCM 16 kHz vía ffmpeg (lo único platform-specific)
        ├── JGitGateway      # impl de GitGateway con JGit (token inyectado)
        ├── auth/            # GitHub OAuth Device Flow + almacén de token
        │   ├── GitHubDeviceAuth, GitHubAuthenticator   # login con código, sin tokens
        │   └── TokenStore, DpapiTokenStore, InMemoryTokenStore  # token cifrado (DPAPI)
        ├── TelegramFrontend # recibe (texto/voz), confirma y escribe
        └── Main             # arranque + resolución de auth + STT opcional
└── app/                          # FRONTEND Fase 6: app Android (Kotlin + Compose)
    ├── build.gradle              # AGP 8.13 + Kotlin 2.2.20 + Compose BOM; desugaring nio; buildConfig=true (GITHUB_CLIENT_ID + URLs de modelos)
    ├── local.properties[.example]  # github.clientId + model.{e2b,lite}.{url,sha256,bytes} → BuildConfig; lo real NO se versiona
    └── src/main/
        ├── AndroidManifest.xml, res/   # tema mínimo; permiso RECORD_AUDIO (notas de voz)
        ├── assets/model-es/            # modelo Vosk (lo aporta el build vía `fetchVoskModel`; NO versionado; se empaqueta en el APK y se desempaqueta a filesDir en 1er uso)
        └── java/com/passport/app/
            ├── MainActivity.kt   # host único; hoistea el modo de apariencia y monta AppRoot
            ├── AppPrefs.kt       # config no secreta: client_id (cae a BuildConfig), repo, rama, themeMode, onboardingDone
            ├── auth/             # token cifrado (Keystore), GitHubDeviceAuth + DeviceLoginRunner (bucle Device Flow reusable)
            ├── git/  llm/        # REST a GitHub (repo + GitHubAccountClient /user/repos); LLM: LiteRtTextGenerator + ModelCatalog/ModelManager (descarga del modelo)
            ├── intent/           # IntentService (orquesta interpret→apply en IO, reúsa el cableado de Ajustes)
            ├── history/          # HistoryService (lee commits del repo vía REST, SOLO lectura, para HISTORIAL)
            ├── onboarding/       # OnboardingService (listar/crear repo + persistir; cierra el welcome)
            ├── voice/            # STT: MicRecorder (AudioRecord+RMS), VoskAndroidTranscriber, VoiceService
            └── ui/
                ├── AppRoot.kt, Page.kt   # pager AJUSTES·HISTORIAL·VOZ·CHAT·MANUAL + overlay + welcome (1er arranque)
                ├── Platform.kt   # copyToClipboard/openBrowser (compartidos AJUSTES↔welcome)
                ├── ascii/        # vocabulario terminal: Button, TextField, Rule, Sphere, TickCross…
                ├── theme/        # PassportTheme (mono), Color, Type, ThemeMode (SYSTEM/LIGHT/DARK)
                ├── state/        # ChatController, FlowController, DraftIntent + DraftMapping(toIntent/toDraft)…
                └── screen/       # welcome (BIENVENIDA + paso descarga modelo), model (ModelDownloadPanel reusable), settings (AJUSTES), historial, audio (VOZ), chat, manual, flow
```

## 4. Decisiones clave

- **El repo de sync es el buzón** (no una API en el escritorio): cero superficie nueva en
  PASS, funciona asíncrono y reutiliza el importador ya endurecido de PASS.
- **Núcleo portable separado del frontend**: el bot de Telegram es el escalón 1; la app
  Android (Fase 6) reusa `passport-core` **tal cual** y solo cambia las costuras: `IntentExtractor`
  (Gemma-3n on-device vía LiteRT-LM), `Transcriber` (vosk-android), `GitGateway` (JGit en el móvil) y
  el almacén de token (Android Keystore). Por eso se eligió **Java** (lo usa el autor y es el
  lenguaje de Android) en vez de C++ (mal encaje para bots/UI Android). **Verificado en 6.0**: el
  core corre on-device sin cambios — `record`/`sealed`/`java.time`/`java.nio.file` funcionan vía
  **desugaring nio**. La UI Android se hace en **Kotlin + Compose** sobre ese core Java.
- **Versiones Android ancladas a compileSdk 36**: se fija el Compose BOM a 2026.03.01 (ui 1.10.6) y
  `core-ktx 1.18.0`/`activity-compose 1.13.0` (minCompileSdk 36). El BOM siguiente (ui 1.11.x) y
  `core 1.19.0` exigen compileSdk 37 + AGP 9.x; se evita para compilar contra la plataforma
  instalada (android-36) sin saltar al major AGP 9 (Kotlin integrado).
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
- **LLM on-device (Fase 6): Gemma-3n E2B `.litertlm` vía LiteRT-LM.** Se migró desde el provisional
  Gemma-3 1B sobre MediaPipe LLM Inference por dos motivos: (1) MediaPipe `tasks-genai` pasó a **modo
  mantenimiento** y Google traslada features/optimización a **LiteRT-LM** (sucesor directo); (2) el 1B
  era demasiado pequeño (prosa de notas floja). **Gemma-3n E2B** (efectivo ~2B, pensado para móvil)
  mejora la calidad sin salirse de la RAM de gama media. La costura `TextGenerator`
  (`LiteRtTextGenerator` + `EngineHolder`, carga única del `Engine`) aísla el runtime. Trade-off: el
  `.litertlm` pesa ~3 GB (vs ~555 MB del 1B), más descarga/almacenamiento → el 1B queda como perfil
  "lite" opcional para gama baja.
- **Clasificación con constrained decoding (Fase B).** La salida JSON se fuerza a un esquema vía
  **tool-calling** de LiteRT-LM (lo único expuesto en Kotlin; no hay `responseFormat` suelto):
  `TextGenerator` gana `generateJson(prompt, jsonSchema)` (default delega en el de 1 arg → el bot
  Ollama no cambia); `LlmIntentExtractor` aporta el `CLASSIFICATION_SCHEMA` y `LiteRtTextGenerator` lo
  envuelve en un `OpenApiTool`, capturando los argumentos que el modelo pasa al tool (válidos **por
  construcción** → mata el "vuelca el menú"). La **red de seguridad del parser se mantiene** como
  fallback (Gemma-3n no es FunctionGemma; si no emite el tool-call, se cae a su texto libre);
  eliminarla queda condicionado a verificar on-device que el tool-call dispara de forma fiable.
- **STT con Vosk (no Whisper), Fase 5**: el frontend acepta notas de voz; el audio se transcribe
  en el backend con Vosk (Kaldi) y el texto entra en el pipeline existente. Se eligió Vosk por su
  **API oficial de Java y de Android** (el MISMO motor se reutiliza on-device en la app, Fase 6),
  su bajo consumo y que es **embebible en el JVM sin servidor**. La interfaz `Transcriber` vive en
  el núcleo (recibe PCM 16 kHz, portable); `VoskTranscriber` y la decodificación con **ffmpeg**
  (`AudioDecoder`, lo único platform-specific) viven en el bot. Con un bot de Telegram la
  transcripción corre en el backend, no en el móvil. Su menor precisión se cubre con la confirmación
  humana + un eco de la transcripción. Audio = fichero no confiable (§8.6): topes de duración/tamaño,
  `ProcessBuilder` sin shell y borrado tras transcribir.
- **VOZ real on-device (Fase 6.4): hablar → texto → el MISMO pipeline del chat.** La voz no tiene
  lógica propia: solo produce texto y entra por `FlowController.submitVoice` → `interpret` (igual que
  el chat). `MicRecorder` captura con **`AudioRecord`** PCM mono/16 kHz/s16le **directo** — así que en
  Android **NO** hace falta `AudioDecoder`/ffmpeg/MediaCodec (eso era para el OGG de Telegram)— y de
  ese PCM saca el RMS para la onda. `VoskAndroidTranscriber` cumple el mismo `Transcriber` del núcleo
  reusando `org.vosk.Model`/`Recognizer` (carga única vía `VoskModelHolder`). El modelo va EN el APK
  (`assets/model-es`, ~40 MB) y se desempaqueta a `filesDir` en el 1er uso. **No se versiona** (Apache-2.0,
  URL pública): el build lo **descarga automáticamente** a `assets` si falta, vía el task Gradle
  `fetchVoskModel` (enganchado a `preBuild`) → un clon limpio/CI compila un APK con voz funcional sin
  pasos manuales (`vosk.model.url`/`vosk.model.root` en `local.properties` permiten un mirror propio).
  Seguridad (§8.6):
  `RECORD_AUDIO` se pide en runtime; audio acotado (tope de duración/bytes), **nunca a disco** y
  transcripción **100% offline** (sin red, sin salir del dispositivo). **Gotcha clave:** JNA debe ser
  la variante `@aar` (trae `libjnidispatch.so`); la transitiva de vosk es el JAR de escritorio y peta
  con `UnsatisfiedLinkError` → se excluye y se fija `jna:5.13.0@aar`.
- **AJUSTES en estética terminal + welcome previsto (Fase 6)**: el panel AJUSTES
  (`ui/screen/settings/SettingsScreen.kt`) reúne, con los componentes ASCII y monocromos de
  `estetica.md`, tres secciones: **SESIÓN** (login GitHub Device Flow + client_id, token cifrado en
  Keystore), **REPO** (`owner/repo` + rama + probar conexión) y **APARIENCIA** (modo
  claro/oscuro/sistema). El **modo de apariencia** se persiste en `AppPrefs.themeMode` (`ThemeMode`)
  y se hoistea en `MainActivity` → `PassportTheme(darkTheme)` para recomponer al instante (override
  real sobre el "seguir al sistema" por defecto). AJUSTES es la superficie para **editar/modificar
  después** lo que el welcome configuró por primera vez.
- **BIENVENIDA (welcome) del primer arranque (Fase 6.x): conexión a GitHub sin fricción.** Se monta
  `ui/screen/welcome/WelcomeScreen.kt` como capa SUPERIOR de `AppRoot` (sobre pager y overlay),
  **gateada** por `(sin token O repo en blanco) && !onboardingDone` (evita re-mostrarla a usuarios ya
  configurados de builds previas). Es una máquina de pasos (`WelcomeStep`): intro → cómo funciona
  (VOZ/CHAT·MANUAL/HISTORIAL, breve) → conectar GitHub → elegir/crear repo → listo. **Dos fricciones
  eliminadas para un usuario promedio:** (1) el **client_id** se **embebe** vía
  `BuildConfig.GITHUB_CLIENT_ID` (leído de `local.properties`, NO versionado; es PÚBLICO — el Device
  Flow no usa client_secret) y `AppPrefs.clientId` cae a él, así que el welcome solo pide "iniciar
  sesión"; (2) el **repo** se **elige de una lista** de los repos del usuario (`GitHubAccountClient`
  → `GET /user/repos`) o se **crea uno privado** (`POST /user/repos`, `auto_init`), con la **rama
  autodetectada** (`default_branch`) — sin teclear `owner/repo` ni rama. El bucle de login Device
  Flow se extrae a `auth/DeviceLoginRunner` (reusado por AJUSTES y welcome, sin duplicar). El
  **token sigue solo cifrado en Keystore** y nunca se muestra; al terminar se persiste repo+rama y
  `onboardingDone=true`. Tras el repo, un paso final **MODEL** ofrece descargar el modelo de IA.
- **Modelo de IA descargable en runtime (no en el APK), Fase 6.x.** El `.litertlm` pesa demasiado
  para empaquetarlo, así que se **descarga tras instalar** (patrón estándar de apps LLM on-device),
  desde el WELCOME (paso MODEL) y desde AJUSTES (sección MODELO IA), con el mismo
  `ui/screen/model/ModelDownloadPanel`. `llm/ModelCatalog` define dos modelos —**LITE 1B (~0,5 GB,
  predeterminado**: ligero y alojable gratis en un Release de GitHub) y **E2B "completo" (~3 GB,
  mejor calidad**, opción avanzada que requiere hosting en CDN — no cabe en un Release de GitHub,
  límite 2 GiB/fichero)— con URL+SHA-256+bytes en `BuildConfig` desde `local.properties` (las **URLs
  las aloja el dev**; el `.litertlm` de Gemma en HF/Kaggle está *gated*, así que no hay descarga
  anónima → self-host cumpliendo los términos de Gemma). `llm/ModelManager` usa **`DownloadManager`** (sobrevive a 2º plano; notificación del
  sistema), descarga a un `.part`, **verifica SHA-256** y solo entonces lo instala; solo-WiFi por
  defecto, comprobación de espacio, y reanuda el seguimiento desde `AppPrefs.pendingDownloadId`.
  `IntentService.interpret()` resuelve el modelo instalado vía `ModelManager` (error accionable si
  falta). Si no hay URL configurada, la UI muestra "no disponible" y MANUAL sigue funcionando sin IA.
- **CHAT y MANUAL reales (Fase 6.3): UI nueva cableada al stack LLM→Intent→repo.** La interpretación
  y el push viven centralizados en `intent/IntentService`
  (`interpret` carga Gemma y extrae la intención; `apply` verifica sesión+repo y sube, todo en
  `Dispatchers.IO`) y la UI lo invoca. **CHAT**: `FlowController.submitChat(texto)` → INTERPRETANDO →
  Resumen **editable** (los 4 tipos) → al confirmar, `DraftIntent.toIntent` reconstruye la intención
  desde lo editado y la sube. **MANUAL**: el formulario crea el `DraftIntent` y reusa el mismo
  `toIntent` + `IntentService.apply` (sin LLM). El puente clave es `state/DraftMapping`
  (`DraftIntent ↔ Intent`), que **re-parsea las fechas con `SpanishDateResolver`** (formato canónico
  `dd/MM/yyyy a las HH:MM`, ida y vuelta sin pérdida). Errores (sin modelo / sin sesión / red) caen a
  una `AppPhase.Error` con mensaje seguro (sin token) y reintento. **VOZ sigue de maqueta** (no sube
  nada) hasta el STT on-device de la Fase 6.4.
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
- **Dependencias externas en runtime (STT, opcional)**: **ffmpeg** en el PATH y el modelo
  **`vosk-model-small-es-0.42`** descargado/descomprimido (define `VOSK_MODEL_PATH`). Sin ellos el
  bot funciona igual, pero las notas de voz quedan desactivadas.
- **Despliegue Fase 1**: proceso Java auto-alojado en la máquina del usuario (always-on
  para recibir mensajes).
- **Requisito**: JDK 17+ instalado para compilar/ejecutar.
- **Build de release de la app (Fase 6)**: `app/build.gradle` define `buildTypes.release` con
  **R8** (`minifyEnabled` + `shrinkResources`) y `app/proguard-rules.pro` con keep-rules para las
  libs que usan reflexión/JNI (Gson en `passport-core`, LiteRT-LM, Vosk, JNA) y `-assumenosideeffects`
  para `android.util.Log` (ningún log sobrevive al APK público). `debug` usa `applicationIdSuffix`
  para convivir con release. **Firma**: `signingConfigs.release` lee las credenciales de
  `keystore.properties` (gitignored) o de variables de entorno; sin ellas, el release cae a la firma
  debug. Plantilla: `keystore.properties.example`. Para Play se recomienda Play App Signing.
- **Licencia**: **GPL-3.0** (`LICENSE`). Política de seguridad/divulgación en `SECURITY.md`.
