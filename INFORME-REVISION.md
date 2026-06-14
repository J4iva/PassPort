<!-- Generado por revisión multi-agente (Claude Opus 4.8) el 2026-06-14.
     Método: 10 revisores en paralelo (6 por área + 4 auditores transversales) ->
     triaje/dedup -> verificación adversarial por hallazgo -> síntesis.
     62 agentes, 103 hallazgos brutos -> 50 confirmados (0 falsos positivos).
     Severidades: 2 críticos, 5 altos, 10 medios, 23 bajos, 10 info. -->
# Informe de revisión — PassPort

PassPort es un proyecto sólido en su arquitectura y su disciplina de seguridad básica (token cifrado en Keystore, `allowBackup=false`, TLS en todas las llamadas, dependencias ancladas, bot self-hosted bien acotado), pero **NO está listo para un lanzamiento público en su estado actual**. Dos defectos críticos rompen funcionalidad anunciada de cabo a rabo: las dos vías estrella de IA (VOZ y CHAT) son inutilizables nada más instalar el APK público porque el modelo Gemma (~3 GB) ni se descarga ni se gestiona en la app, y el modelo Vosk de voz ni siquiera está versionado, así que cualquier clon limpio produce un APK que no transcribe. A esto se suman cinco hallazgos de severidad alta: configuración de release ausente (sin firma propia, sin minify/R8 ni proguard), un path traversal en la materialización del árbol remoto, logging incondicional de contenido del usuario y del `user_code`, una race de generación en el flujo y una fuga del micrófono al rotar la pantalla. El resto del catálogo (10 medios, 23 bajos, 10 informativos) es mayoritariamente deuda de hardening, robustez, UX accesible y coherencia documental. La recomendación es clara: resolver los bloqueantes y luego abordar el endurecimiento de release antes de cualquier publicación.

## Veredicto de release: ¿listo para público?

**NO.** El producto no puede publicarse hasta cerrar los siguientes bloqueantes (todo lo crítico y alto que impide publicar):

- [x] **[CRÍTICO] El modelo Gemma no se descarga ni se gestiona en la app.** VOZ y CHAT fallan siempre tras instalar, con un mensaje que remite a un Ajustes que no ofrece solución. Sin ruta de recuperación in-app. Solo MANUAL funciona.
- [x] **[CRÍTICO] El modelo Vosk (`assets/model-es`) no está versionado en git.** Un clon limpio / CI / segundo dev compila un APK que no transcribe voz. La reproducibilidad del build está rota para un feature anunciado como terminado.
- [x] **[ALTO] Configuración de release ausente.** Sin `buildTypes`, sin `signingConfigs`, sin minify/shrink ni `proguard-rules.pro`. Google Play rechaza un AAB firmado con la clave debug; el binario sale grande, sin ofuscar y con logs sensibles activos.
- [x] **[ALTO] Path traversal + sin límite de tamaño en `AndroidRestGateway.update()`.** Rutas del árbol remoto se materializan sin normalizar ni confinar al worktree: escritura dentro del sandbox de la app (incluido el blob del token cifrado o la BD) y DoS por disco.
- [x] **[ALTO] Logging incondicional de contenido del usuario y del `user_code`.** Hasta 900 chars de la salida del LLM (notas/apuntes/datos personales) y el `user_code` del Device Flow van a logcat en cualquier build, contradiciendo la promesa "100% on-device".
- [x] **[ALTO] Race de generación en `FlowController`.** Una corrutina antigua puede avanzar el flujo nuevo; el usuario puede confirmar y subir al repo una intención equivocada.
- [x] **[ALTO] Fuga de `AudioRecord`/hilo de micrófono al rotar durante una grabación.** Deja el micrófono ocupado, filtra hilo + buffer PCM y pierde la nota en curso en silencio.

> **Actualización (2026-06-14).** Cerrados los **2 críticos** (provisión de modelos Gemma in-app + Vosk
> aprovisionado por el build) y los **5 altos** de esta lista. Resumen de los altos:
> 1. **Release**: `app/build.gradle` con `buildTypes.release` (minify+shrinkResources), `signingConfigs.release`
>    (credenciales desde `keystore.properties`/env, gitignored) y `app/proguard-rules.pro` con keep-rules para
>    Gson/LiteRT-LM/Vosk/JNA y `-assumenosideeffects` para `Log`.
> 2. **Path traversal**: `AndroidRestGateway.update()` normaliza y confina cada ruta al worktree, con tope por
>    blob (`Validation.MAX_FILE_BYTES`) y agregado del árbol (vía `size` de la Trees API).
> 3. **Logging**: `Log.i` de la salida del LLM gateado por `BuildConfig.DEBUG` y sin volcar contenido (solo
>    longitud); eliminado el código muerto `LegacySettingsContent`/`PlaceholderScreen` (con él, el log del
>    `user_code` y la exposición de scopes de `probe()`).
> 4. **Race**: token de generación (`gen`) en `FlowController`; cada corrutina valida su generación antes de
>    mutar la fase.
> 5. **Micrófono**: `DisposableEffect` que llama a `stop()` al destruir la composición, `configChanges` en la
>    Activity (la rotación no recrea), parada dura del bucle al tope y notificación a la UI.
>
> Pendiente antes de subir un AAB a Play: probar `:app:assembleRelease` end-to-end en dispositivo y crear el
> keystore real (ver `keystore.properties.example`). El resto del catálogo (medios/bajos/info) sigue abierto.

---

## Hallazgos por severidad

### CRÍTICO

#### El modelo Gemma (~3 GB) no se descarga ni se gestiona en la app: VOZ y CHAT fallan siempre
Categoría: ux · Ficheros: `app/src/main/java/com/passport/app/intent/IntentService.kt:39-44,64-67`, `app/src/main/java/com/passport/app/ui/screen/settings/SettingsScreen.kt`, `app/src/main/java/com/passport/app/ui/screen/welcome/WelcomeScreen.kt:175`

**Descripción.** `IntentService.interpret()` exige `File(getExternalFilesDir(null), "gemma-3n-E2B-it-int4.litertlm")` y, si falta, lanza `IntentServiceException("Falta el modelo Gemma en el dispositivo. Configúralo desde Ajustes.")`. No existe ningún código que descargue, importe ni gestione ese modelo (la única referencia adicional, en `LegacySettingsContent.kt`, solo lo lee y es código muerto). El AJUSTES real montado (`SettingsScreen`) solo tiene SESIÓN/REPO/APARIENCIA. La única vía actual de aprovisionarlo es `adb push` del dev. El WELCOME, en cambio, promete explícitamente VOZ y CHAT. El modelo Vosk sí va en assets, así que la transcripción funcionaría, pero el paso de interpretar con Gemma muere igual.

**Impacto.** Las dos vías estrella de IA son inutilizables nada más instalar el APK público, sin recuperación: el mensaje manda a un Ajustes sin solución y "reintentar" vuelve a fallar idéntico (`Flow.kt:113,165`). La app aparenta funcionalidades que no entrega.

**Recomendación.** Decidir y cablear la provisión del modelo: (a) sección de gestión de modelos en AJUSTES que descargue el `.litertlm` con barra de progreso, verificación de hash, ubicación en `getExternalFilesDir` y manejo de espacio/fallo de red; o (b) si la descarga in-app de 3 GB no es viable, degradar elegantemente (ocultar/deshabilitar VOZ y CHAT, onboarding honesto) o usar un modelo empaquetable / asset pack. Mínimo inmediato: reescribir el mensaje de error a una acción real y alinear el copy del welcome con lo que la app entrega hoy.

#### El modelo Vosk (`assets/model-es`, ~58 MB) NO está versionado: un clon limpio compila un APK que no transcribe
Categoría: release · Ficheros: `app/src/main/assets/model-es/`, `app/build.gradle:67-69`, `estructura.md:155`, `.gitignore:14`

**Descripción.** `git ls-files app/src/main/assets/` devuelve 0 ficheros: el directorio `model-es` (58 MB, árbol Vosk real) existe en disco pero no está en git, y **no** está cubierto por `.gitignore` (la regla `vosk-model-*/` no casa `model-es`), por lo que es una omisión, no un ignore intencional. Tanto `estructura.md:155` como `build.gradle:67-69` afirman que el modelo va empaquetado en el APK, y el runtime depende de ello (`VoskModelHolder.ensureUnpacked` copia `assets/model-es` → `filesDir`). Cualquier clon/CI compila un APK donde mantener pulsado para grabar lanza "No se pudo cargar el modelo de voz". A diferencia del `.litertlm` (cargado out-of-band por tamaño), el bundle de Vosk en APK es diseño intencional, así que el estado fuera-de-git rompe genuinamente la reproducibilidad.

**Impacto.** La función VOZ no funciona en ningún build hecho desde el repo (solo en la máquina del autor). Bloquea release, CI y colaboración: un segundo dev no puede reproducir la app.

**Recomendación.** Decidir explícitamente y dejar coherente: (A) versionar el modelo con Git LFS y documentar `git lfs pull`; o (B) descargarlo out-of-band en el primer arranque (como el `.litertlm`) y corregir `estructura.md`/`build.gradle`, ajustando `.gitignore` (p. ej. `app/src/main/assets/model-es/`). Añadir verificación en CI de que `assets/model-es/` existe antes de ensamblar y valorar el impacto de +58 MB en el APK universal.

---

### ALTO

#### Configuración de release ausente: sin buildTypes, sin firma, sin R8/minify/shrink ni proguard-rules
Categoría: release · Ficheros: `app/build.gradle:22-53`, `build.gradle`

**Descripción.** `app/build.gradle` no declara ningún bloque `buildTypes` ni `signingConfigs`, y no existe ningún fichero `*proguard*`. Consecuencias agregadas: (1) el artefacto de release usa los defaults de AGP firmado con la debug keystore (Play lo rechaza), sin pipeline de firma; (2) sin `minifyEnabled`/`shrinkResources` el binario sale grande, sin ofuscar (ingeniería inversa trivial del flujo OAuth/Keystore/gateway) y con todos los `Log.*`; (3) sin reglas keep, activar R8 a futuro rompería en runtime las libs que usan reflexión/JNI (Gson en passport-core, LiteRT-LM, Vosk `org.vosk.*`, JNA `com.sun.jna.*`).

**Impacto.** Bloqueante de publicación: no se puede subir a Play un AAB firmado con la clave debug. El binario actual es de facto un build sin endurecer (sin ofuscar, con logs sensibles activos), y cualquier intento de activar R8 a última hora sin keep-rules crashea la app en release.

**Recomendación.** Añadir `buildTypes { release { minifyEnabled true; shrinkResources true; proguardFiles ...,'proguard-rules.pro'; signingConfig signingConfigs.release } debug { applicationIdSuffix '.debug' } }` y `signingConfigs.release` leyendo credenciales de `keystore.properties` gitignored o de variables de entorno (recomendado Play App Signing). Crear `app/proguard-rules.pro` con `-keep` para `com.passport.core.model.**` (Gson), `com.google.ai.edge.litertlm.**`, `org.vosk.**` y `com.sun.jna.**` (+ `-keepclassmembers` JNI) y `-assumenosideeffects` para `android.util.Log`. Probar `assembleRelease` end-to-end (login, interpret, push, voz) antes de publicar.

#### Path traversal y sin límite de tamaño: `AndroidRestGateway.update()` materializa rutas del remoto sin normalizar ni confinar al worktree
Categoría: security · Ficheros: `app/src/main/java/com/passport/app/git/AndroidRestGateway.kt:46-50,102`, `app/src/main/java/com/passport/app/git/GitHubRestClient.kt:84-90`

**Descripción.** En `update()` se itera `remoteBlobs` (path → sha), que provienen íntegramente de la GitHub API (`treeBlobs()` lee `it.get("path").asString` tal cual), y se hace `val dest = worktree.resolve(path); Files.createDirectories(dest.parent); Files.write(dest, api.blobContent(sha))` **sin** normalizar ni comprobar contención. A diferencia de `RepoWriter` (que valida `file.normalize().startsWith(dir.normalize())`), aquí no hay defensa, y esa del núcleo solo cubre lo que escribe el núcleo, no la materialización del árbol remoto. Un path como `../shared_prefs/passport_secure.xml` o `../databases/x` escaparía de `filesDir/worktree`. Además `blobContent()` no impone límite de tamaño (`Validation.MAX_FILE_BYTES` solo aplica a `RepoWriter`), así que un blob enorme puede agotar el almacenamiento.

**Impacto.** Escritura arbitraria de ficheros dentro del sandbox de la app a partir de contenido del repo remoto: corrupción/sobrescritura de SharedPreferences (incluido el blob del token cifrado) o de la BD, manipulación de estado y DoS por disco lleno. El vector es plausible: el WELCOME lista repos donde el usuario es `collaborator`/`organization_member`, y la Git Data API permite trees con paths que contienen `..`.

**Recomendación.** Antes de escribir cada blob: `val dest = worktree.resolve(path).normalize(); if (!dest.startsWith(worktree.normalize())) throw GitException(...)`. Rechazar paths absolutos y segmentos `..`. Aplicar un tope de bytes por blob y un tope agregado del árbol (derivado de `Validation.MAX_FILE_BYTES`) y abortar si se excede. Idealmente materializar solo las subrutas que el núcleo necesita (`data/subjects`, `manifest.json`, `notes/`).

#### Logging incondicional de la salida del LLM (contenido del usuario) y del `user_code` de auth
Categoría: security · Ficheros: `app/src/main/java/com/passport/app/llm/LiteRtTextGenerator.kt:70,91`, `app/src/main/java/com/passport/app/ui/screen/settings/LegacySettingsContent.kt:119,135,139`

**Descripción.** `LiteRtTextGenerator` hace `Log.i("PassPortGemma", ... out.take(900))` de forma incondicional (sin gate `BuildConfig.DEBUG`) tanto en `generate()` como en `generateJson` constrained. Esa salida deriva del texto que el usuario dicta/escribe: títulos, asignaturas y el cuerpo de las notas (apuntes, datos personales/académicos). `LegacySettingsContent` loguea además el `user_code` del Device Flow. El token **no** se loguea (la capa de auth es cuidadosa), así que no es fuga de token, pero sí de datos personales y de material de autorización. Como no hay R8/minify, estos logs viajan al binario público.

**Impacto.** Fuga de contenido personal (notas/apuntes/tareas/asignaturas) y del `user_code` a logcat en producción, accesible vía `adb logcat`, en bug reports y por apps con READ_LOGS en dispositivos comprometidos. Contradice la promesa central "el contenido no sale del dispositivo / 100% on-device".

**Recomendación.** Eliminar estos `Log.i` o gatearlos tras `if (BuildConfig.DEBUG)` y, aun así, no volcar contenido (loguear solo longitud/tipo). Borrar el log del `user_code`. Añadir a proguard-rules `-assumenosideeffects` para `android.util.Log` en release. (Se resuelve en gran parte borrando `LegacySettingsContent` — ver hallazgo de código muerto.)

#### Race de generación en `FlowController`: una corrutina vieja avanza la fase del flujo nuevo
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/ui/state/Flow.kt:75-117,119-123`

**Descripción.** Las corrutinas de `submitVoice`/`interpret`/`confirmDraft` se autoprotegen comprobando solo la **identidad** del tipo de fase (`if (phase !is Thinking) return`), no la **generación** del trabajo. `cancel()` solo cambia el estado y deja el trabajo huérfano sin cancelarlo. Secuencia reproducible: grabar → `Thinking(TRANSCRIBING)` (corrutina A); cancelar → `Browsing` (A sigue viva); enviar por CHAT → `Thinking(INTERPRETING)` (corrutina B); A termina, evalúa `phase !is Thinking` = falso (es el `Thinking` de B), continúa y llama `interpret(textoVozViejo)`, pisando el flujo de B.

**Impacto.** El usuario puede ver/confirmar un resumen que corresponde a una entrada distinta de la última enviada (p. ej. una nota de voz creída cancelada pisa lo escrito en el chat). En el peor caso confirma y sube al repo una intención equivocada. Fallo no determinista pero seguro bajo uso rápido.

**Recomendación.** Introducir un token de generación (`private var gen = 0`, incrementado en cada `submit*`/`cancel`/`retry`/`reject`); capturar `val my = ++gen` al lanzar y, antes de mutar `phase` tras el `await`, comprobar `if (my != gen) return@launch`. Alternativamente guardar el `Job` activo y cancelarlo de verdad en `cancel()`/al iniciar un nuevo flujo.

#### Fuga de `AudioRecord`/hilo de micrófono al recrear la Activity (rotación) mientras se graba
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/ui/AppRoot.kt:83`, `app/src/main/java/com/passport/app/voice/MicRecorder.kt:34,60-77`, `app/src/main/java/com/passport/app/ui/screen/audio/AudioScreen.kt:87`

**Descripción.** `MicRecorder` se crea con `remember { MicRecorder(SPHERE_COLS) }` (sin clave) y arranca un hilo daemon + `AudioRecord` que retienen el micrófono. La captura solo se detiene en `onHoldRelease`. No hay ningún `DisposableEffect`/`onDispose` en todo el ámbito de UI, y la `MainActivity` no declara `configChanges`. Si la Activity se recrea (rotación, cambio de tema/idioma, multiventana) mientras se graba, `remember` reconstruye un `MicRecorder` nuevo y el anterior queda huérfano con `capturing=true`, su hilo vivo y el `AudioRecord` sin `release()`. Además `recording` es `remember{mutableStateOf}` (no Saveable), así que tras rotar la UI cree que no se graba. Relacionado: el `captureLoop` acota los bytes guardados a `MAX_PCM_BYTES` (~60 s) pero el bucle `while(capturing)` sigue leyendo del micro indefinidamente tras el tope (no hay parada dura real).

**Impacto.** Rotar durante una nota de voz deja el micrófono ocupado (indicador persistente, posible bloqueo del mic para otras apps) y filtra un hilo + buffer PCM por cada rotación; la grabación en curso se pierde en silencio. Grabaciones largas mantienen el micro abierto sin límite real (privacidad/batería).

**Recomendación.** Añadir `DisposableEffect(Unit){ onDispose { micRecorder.stop() } }` (o gestionar el recorder en un ViewModel con scope de proceso). Hacer `recording` `rememberSaveable` o derivarlo del recorder. Cuando `total >= MAX_PCM_BYTES`, terminar el bucle (`capturing=false`) y notificar a la UI. Considerar observar el lifecycle para `stop()` en `onStop`.

---

### MEDIO

#### Scope OAuth `repo` excesivo: el token concede control total de TODOS los repos del usuario
Categoría: security · Ficheros: `app/src/main/java/com/passport/app/auth/GitHubDeviceAuth.kt:19`, `passport-bot/src/main/java/com/passport/bot/Main.java:19`

**Descripción.** El Device Flow pide scope `repo`, que en OAuth clásico otorga lectura/escritura sobre todos los repositorios privados y públicos, no solo el repo de sync elegido. El token, almacenado en el dispositivo, es una credencial de alto privilegio: si se extrae (p. ej. vía el path traversal de `AndroidRestGateway`, root o backup de otro vector), el atacante controla toda la cuenta de repos. El producto solo necesita escribir en un repo privado de datos.

**Impacto.** Sobre-privilegio: el blast radius de una fuga del token es "toda la cuenta de repos de GitHub" en vez de "un repo de datos". Violación del principio de mínimo privilegio en una credencial que vive en un móvil de consumo.

**Recomendación.** Migrar a una GitHub App con permiso `Contents: read/write` limitado al repo seleccionado (fine-grained), o documentar/recomendar un fine-grained PAT acotado a un repo. Si se mantiene OAuth clásico, dejar claro en el WELCOME el alcance del acceso concedido.

#### Clave del Keystore sin requerir desbloqueo del dispositivo y `clear()` del token ante cualquier excepción de descifrado
Categoría: security · Ficheros: `app/src/main/java/com/passport/app/auth/AndroidKeystoreTokenStore.kt:27-42,58-73`

**Descripción.** El esquema cripto es correcto (AES-256/GCM, IV de 12B por save, tag 128b, clave no exportable del AndroidKeyStore). Dos problemas: (1) la clave se genera sin `setUnlockedDeviceRequired(true)` ni `setUserAuthenticationRequired(...)`: el token (scope `repo`) se descifra aunque el dispositivo esté bloqueado y por cualquier código del proceso. (2) `load()` captura toda `Exception` y llama a `clear()` borrando el blob; el catch es demasiado amplio: un fallo transitorio (Keystore no disponible, `AEADBadTagException` puntual) destruye un token válido, forzando re-login sin motivo.

**Impacto.** Token de larga vida descifrable con el dispositivo bloqueado (mayor ventana de exfiltración) y pérdida de sesión espuria ante cualquier hipo recuperable del Keystore.

**Recomendación.** Añadir `.setUnlockedDeviceRequired(true)` (API 28+, gatear por `Build.VERSION`; minSdk es 26) al `KeyGenParameterSpec`. En `load()`, solo hacer `clear()` ante `KeyPermanentlyInvalidatedException` y blob corrupto; ante otras, devolver `null` sin borrar. Valorar StrongBox/biometría para una credencial "toda la cuenta", documentando el trade-off con el uso en background.

#### Polling del Device Flow reintenta indefinidamente ante errores no-pending y no distingue `expired_token`/`access_denied`
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/auth/GitHubDeviceAuth.kt:53-60,76-87`, `app/src/main/java/com/passport/app/auth/DeviceLoginRunner.kt:33-51`, `passport-bot/src/main/java/com/passport/bot/auth/GitHubDeviceAuth.java:86-92`

**Descripción.** `pollOnce()` no comprueba `resp.isSuccessful` antes de `JsonParser.parseString(text).asJsonObject`; si la respuesta no es JSON (cuerpo vacío/HTML de 5xx/429), la excepción sube a `DeviceLoginRunner.run()`, que siempre la trata como "fallo de red transitorio" y hace `continue`, reintentando hasta agotar `expiresInSeconds` (~15 min) sin tope ni backoff. Además, a diferencia del bot, no distingue `expired_token` (→ debería ser `Expired`) ni `access_denied` (→ "autorización denegada"); ambos caen en `Failed` genérico con el código crudo.

**Impacto.** Ante errores reales de GitHub (client_id revocado, rate limit, server error) la app aparenta "Esperando autorización… red inestable" durante ~15 min en vez de informar; y muestra mensajes crudos/imprecisos en `access_denied`/`expired_token`, justo en el primer contacto (login).

**Recomendación.** En `pollOnce` comprobar `resp.isSuccessful` y parsear defensivamente; mapear `expired_token` → `Expired` y `access_denied` → `Failed("autorización denegada")`. En `DeviceLoginRunner` distinguir `IOException` de red (reintentar con tope de N fallos consecutivos) de errores HTTP/parse no recuperables (abortar con mensaje claro).

#### El worktree es un único directorio compartido sin aislamiento entre escrituras concurrentes
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/intent/IntentService.kt:58-61`, `app/src/main/java/com/passport/app/git/AndroidRestGateway.kt:39-54`, `passport-core/src/main/java/com/passport/core/service/TaskWriter.java:55-72`

**Descripción.** Cada `apply()` construye un `AndroidRestGateway` nuevo pero todos resuelven el mismo path `filesDir/worktree`. El writer del núcleo hace `update()` → `cleanWorktree()` (borra todo el árbol) y luego escribe y pushea. Si dos `apply()` corren a la vez (uno desde CHAT/VOZ vía `FlowController.confirmDraft` y otro desde `ManualScreen`, con su propio flag `applying` no compartido), el `cleanWorktree()` de uno puede borrar lo recién escrito por el otro, o `Files.walk` fallar. Hoy la UI mitiga (overlay + flag), pero el aislamiento depende de la coreografía de la UI, no del servicio.

**Impacto.** Bajo uso normal no se dispara, pero es un acoplamiento frágil: cualquier cambio que permita lanzar dos altas a la vez (o un futuro uso en background) corrompería el commit.

**Recomendación.** Serializar `apply()` en `IntentService` (un `Mutex` de corrutina) o usar un worktree por operación con UUID que se limpia al terminar. Hacer cumplir la invariante "una sola operación de escritura a la vez" en el servicio, no en la UI.

#### BOT_TOKEN de Telegram real en texto plano en `.env` del árbol de trabajo
Categoría: security · Ficheros: `.env:4`, `.env:6`

**Descripción.** El `.env` de la raíz contiene un `BOT_TOKEN` de Telegram aparentemente vivo y `ALLOWED_CHAT_IDS` en claro. Está en `.gitignore` y no trackeado (verificado: ausente de HEAD y del historial completo), así que no se filtra en el repo. Pero el secreto vive en claro en disco y es un token de producción del bot self-hosted, con riesgo de fuga por `git add -f` accidental, zip/backup o compartir el directorio. `GITHUB_CLIENT_ID` y `SYNC_REPO_URL` no son secretos.

**Impacto.** Superficie menor (bot self-hosted, no se distribuye), pero un `BOT_TOKEN` filtrado permite controlar el bot de Telegram. Como aparenta ser real, conviene tratarlo como expuesto.

**Recomendación.** Revocar/regenerar el `BOT_TOKEN` en @BotFather por precaución y meter el nuevo solo en `.env`. Confirmar que `.env` nunca se commitea. Considerar mover los secretos del dev a variables de entorno del SO en vez de un fichero en el árbol del proyecto.

#### Callejón sin salida en el WELCOME si el `client_id` está en blanco: remite a un Ajustes inalcanzable
Categoría: ux · Ficheros: `app/src/main/java/com/passport/app/ui/screen/welcome/WelcomeScreen.kt:100-102`, `app/src/main/java/com/passport/app/ui/AppRoot.kt:195`, `app/build.gradle:34`

**Descripción.** `connect()` del welcome, si `prefs.clientId` está en blanco (`BuildConfig.GITHUB_CLIENT_ID = ""` cuando `local.properties` no define `github.clientId`), muestra "✗ falta el client_id · configúralo en Ajustes". Pero el WELCOME se monta como capa superior gateada por `showWelcome` que cubre el pager: AJUSTES no es alcanzable hasta completar/saltar el welcome, y el welcome no se cierra hasta DONE. El usuario queda atrapado: no puede conectar ni llegar a Ajustes.

**Impacto.** En cualquier APK público construido sin `client_id` embebido (release mal aprovisionado, o un colaborador que clone sin `local.properties`), el primer arranque es un bloqueo total.

**Recomendación.** En el WELCOME, si falta `client_id`, ofrecer un campo inline para introducirlo (como `SettingsScreen`) o un botón "omitir/ir a Ajustes" que cierre el welcome. Mejor aún: garantizar el `client_id` por defecto en el build de release y validar en CI que `BuildConfig.GITHUB_CLIENT_ID` no sea vacío.

#### El tag de asignatura no sanea `]`, `[` ni `,`: puede romper o inyectar el frontmatter YAML de la nota
Categoría: security · Ficheros: `passport-core/src/main/java/com/passport/core/util/Sanitize.java:38`, `passport-core/src/main/java/com/passport/core/model/NoteRecord.java:67-89`

**Descripción.** En `NoteRecord.toMarkdown()` los tags se serializan como lista YAML en línea: `tags: [pass, <Sanitize.toTag(subjectName)>]`. `toTag()` solo hace `trim` + `toLowerCase` + reemplaza espacios por guiones; no elimina `]`, `[` ni `,`. El `subjectName` procede del usuario/LLM sin filtrar esos chars. Ej.: `"Mate, Física"` → inserta un elemento extra en la lista; `"Cálculo]extra"` → `tags: [pass, cálculo]extra]`, YAML inválido. Es la misma clase de inyección en formato estructurado que `oneLine()` sí defiende para newlines, pero el camino del tag quedó descubierto. (Variante menor: `oneLine()` permite `:` en el valor de `subject:`, YAML ambiguo en algunos parsers.)

**Impacto.** Una nota cuya asignatura contenga `]`, `[` o `,` (comas en nombres compuestos son comunes) genera frontmatter corrupto o con tags inyectados; PASS puede descartar la nota en silencio o clasificarla mal. Fallo de robustez/integridad de datos disparable por texto normal.

**Recomendación.** En `Sanitize.toTag()` eliminar también los chars estructurales (`[`,`]`,`,`,`:`) además de colapsar espacios; o, mejor, serializar `tags` citando cada elemento (`tags: ["pass", "..."]`) con escape de comillas, reutilizando el mismo quoting para `subject`. Añadir tests con asignatura que contenga coma y corchete.

#### Clientes OkHttp sin timeouts y reinstanciados por operación; `update()` descarga todos los blobs en serie
Categoría: performance · Ficheros: `app/src/main/java/com/passport/app/git/GitHubRestClient.kt:25`, `app/src/main/java/com/passport/app/git/GitHubAccountClient.kt:21`, `app/src/main/java/com/passport/app/auth/GitHubDeviceAuth.kt:21`, `app/src/main/java/com/passport/app/git/AndroidRestGateway.kt:39-54`, `app/src/main/java/com/passport/app/intent/IntentService.kt:59`, `app/src/main/java/com/passport/app/history/HistoryService.kt:32`

**Descripción.** Los tres clientes crean `OkHttpClient()` sin timeouts explícitos (no hay `callTimeout` global; respuestas a medias encadenan tramos de 10s, y en el polling del Device Flow se acumula). Cada cliente se construye de nuevo en cada llamada de servicio, desperdiciando el pool de conexiones que OkHttp recomienda compartir. Y `AndroidRestGateway.update()` materializa todos los blobs del árbol secuencialmente (un GET por fichero, sin paralelismo ni límite). El bot sí fija `connectTimeout(10s)`.

**Impacto.** Posibles cuelgues prolongados de red, jank en login y mayor consumo de recursos/cuota REST. En repos grandes, "crear una tarea" puede tardar y descargar todo el árbol; amplifica el impacto de un remoto malicioso con muchos blobs (relacionado con el path traversal). No crítico para repos de prueba, pero escala mal.

**Recomendación.** Definir un `OkHttpClient` compartido (objeto/lazy a nivel de proceso) con `callTimeout` (~30s) y connect/read/write explícitos, e inyectarlo a los tres clientes. En el gateway, materializar selectivamente solo `data/subjects`, `manifest.json` y `notes/` (o por SHA bajo demanda) y/o paralelizar con límite; evitar `update()` completo en operaciones de solo lectura como `probe`.

#### Código muerto/andamiaje en el binario público: `LegacySettingsContent` y `PlaceholderScreen`
Categoría: architecture · Ficheros: `app/src/main/java/com/passport/app/ui/screen/settings/LegacySettingsContent.kt:1-305`, `app/src/main/java/com/passport/app/ui/screen/PlaceholderScreen.kt:1-34`, `app/src/main/java/com/passport/app/MainActivity.kt:20`, `app/src/main/java/com/passport/app/intent/IntentService.kt:65`

**Descripción.** `LegacySettingsContent()` (~305 líneas) y `PlaceholderScreen` no se invocan desde ningún composable; `AppRoot` monta pantallas reales. Sus KDoc mienten ("Se conserva íntegro y se reengancha desde Ajustes"). `LegacySettingsContent` reimplementa por triplicado lógica ya centralizada (bucle del Device Flow ya en `DeviceLoginRunner`; probe + push de prueba; cableado `interpret`+`apply` ya en `IntentService`), define copias privadas de `copyToClipboard`/`openBrowser` (ya en `ui/Platform.kt`) y contiene el logging inseguro del `user_code`. Sin R8/minify, todo entra en el APK.

**Impacto.** Mayor superficie de mantenimiento y de seguridad: dos rutas para operaciones críticas (auth + escritura al repo) que pueden divergir; el logging inseguro y un push de prueba viven aquí; KDocs que mienten despistan en zonas sensibles.

**Recomendación.** Eliminar `LegacySettingsContent.kt` y `PlaceholderScreen.kt` del módulo (o sacarlos de `src/main`). Centralizar `copyToClipboard`/`openBrowser` solo en `ui/Platform.kt`. Quitar las referencias en comentarios de `MainActivity`/`IntentService`/`SettingsScreen`/`estructura.md` y desacoplar `MODEL_FILENAME` de Legacy. Hacerlo en el mismo commit que actualiza la doc.

#### Deriva docs↔código generalizada: estado de fases, pager, flag onboarding, glifos y nomenclatura desfasados
Categoría: coherence · Ficheros: `README.md:58-69`, `estructura.md:24,160-182`, `roadmap.md:147`, `estetica.md:85,110-115`, `app/src/main/java/com/passport/app/AppPrefs.kt:38-46`, `app/src/main/java/com/passport/app/ui/AppRoot.kt:59-95`, `passport-core/src/main/java/com/passport/core/model/Intent.java:6`, `passport-core/src/main/java/com/passport/core/util/Sanitize.java:6`

**Descripción.** Numerosos comentarios/documentos contradicen el código: (1) el KDoc de `onboardingDone` dice "Hoy NADIE lo lee aún" pero `AppRoot:94` sí lo lee para gatear el welcome. (2) README lista hasta Fase 5 y describe el producto como "bot de Telegram", cuando la app ya es el producto principal (Fase 6). (3) `roadmap.md:147` describe HISTORIAL como "EN ESPERA/sin cablear" cuando está implementado y montado. (4) `estetica.md:85` marca tick/cruz como "(No se usa)" cuando son centrales, y varios sitios hablan de "pager de 4 paneles" cuando son 5 (falta HISTORIAL). (5) `SettingsScreen:52` referencia un `TODO(welcome)` inexistente. (6) `Intent.java`/`Sanitize.java` dicen "Fase 1/2 solo tareas" cuando eventos/sesiones/notas ya están implementados. (7) Inconsistencia VOZ (UI) vs AUDIO (código).

**Impacto.** La documentación y los comentarios engañan sobre qué está vivo y qué es andamiaje, justo en zonas sensibles (auth/onboarding). Riesgo de regresión (eliminar `onboardingDone`), de reimplementar features ya entregados y de erosionar la confianza en todo el set de docs. Sin impacto en runtime.

**Recomendación.** Barrido de actualización: corregir el KDoc de `onboardingDone`; actualizar README/`estructura.md`/`roadmap.md` al estado real (Fase 6, app como producto principal, HISTORIAL completado); corregir `estetica.md` (tick/cruz se usan, 5 paneles, overlay completo); quitar `TODO(welcome)`; actualizar `Intent.java`/`Sanitize.java`; documentar la equivalencia AUDIO=VOZ. Hacerlo en el commit que borra el código muerto.

---

### BAJO

#### App sin icono de lanzador propio: usa el icono por defecto de Android
Categoría: release · Ficheros: `app/src/main/AndroidManifest.xml:12-16`, `app/src/main/res/`

**Descripción.** El `<application>` no declara `android:icon` ni `android:roundIcon`, y `res/` solo contiene `values/`; no hay `mipmap-*/` ni `drawable/` con `ic_launcher`. La app instalada muestra el icono verde por defecto. Play exige un icono 512x512 en la ficha y, en la práctica, un launcher icon propio.

**Impacto.** Pulido de calidad pendiente para publicación: la app aparece con el icono genérico de Android, sin identidad visual en el lanzador ni en la tienda. No afecta a funcionalidad ni a la ejecución.

**Recomendación.** Crear un adaptive icon (`mipmap-anydpi-v26` con foreground/background) en todas las densidades acorde a la estética terminal/monocroma, y declarar `android:icon`/`android:roundIcon`. Preparar el 512x512 para la ficha de Play.

#### Internacionalización ausente: toda la UI está en castellano hardcodeado
Categoría: ux · Ficheros: `app/src/main/res/values/strings.xml:1-4`, `app/src/main/java/com/passport/app/ui/screen/welcome/WelcomeScreen.kt`, `app/src/main/java/com/passport/app/ui/screen/settings/SettingsScreen.kt`

**Descripción.** `strings.xml` solo define `app_name`. Todos los textos visibles (welcome, ajustes, manual, errores de los `*Service` y de `FlowController`) son literales en español embebidos en Kotlin. No hay `values-en/` ni extracción de strings, y se mezclan cadenas de UI con lógica.

**Impacto.** La app solo es usable en español. Para un release amplio en Play es una limitación de mercado y de calidad; el mantenimiento es más difícil por mezclar UI y lógica.

**Recomendación.** Decidir explícitamente el alcance lingüístico (es-only es legítimo si está documentado). Si se quiere ir más allá, extraer las cadenas a `strings.xml` y proveer al menos `values-en/`; marcar `localeConfig` si se soportan varios idiomas.

#### APK universal sin abiFilters/splits: las libs nativas se empaquetan para todas las ABIs
Categoría: release · Ficheros: `app/build.gradle:55-93`

**Descripción.** No se define `ndk { abiFilters }`, `splits { abi {} }` ni `packagingOptions`. Las deps con `.so` (`vosk-android` → `libvosk.so`, `jna 5.13.0@aar` → `libjnidispatch.so`) aportan binarios para arm64-v8a, armeabi-v7a, x86 y x86_64. Sin filtrado, todas van en un único APK universal. Sumado al modelo Vosk en assets y a la ausencia de shrinkResources, el APK resulta innecesariamente grande.

**Impacto.** APK mayor de lo necesario (incluye binarios x86/x86_64 que no se usan en la mayoría de móviles físicos): más tiempo de descarga/instalación. Sin impacto de seguridad ni corrección.

**Recomendación.** Para Play, usar Android App Bundle (AAB), que hace el split por ABI automáticamente. Para sideload, añadir `splits { abi { ... include 'arm64-v8a','armeabi-v7a'; universalApk false } }` o `ndk { abiFilters }`. Excluir x86/x86_64 salvo para el emulador.

#### Asimetría TASK: una tarea sin asignatura del LLM pasa el resumen pero revienta al confirmar
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/ui/state/DraftMapping.kt:32-38,70-77`, `passport-core/src/main/java/com/passport/core/intent/LlmIntentExtractor.java:208`

**Descripción.** En `toDraft`, TASK toma `subjectName().orEmpty()`; en `toIntent`, TASK exige `subjectName.required("asignatura")` (lanza `DraftException` si vacío). El extractor del núcleo no obliga a que la tarea traiga asignatura. Por tanto un mensaje que Gemma clasifique como tarea sin asignatura llega al Resumen con ASIGNATURA vacío y, al confirmar, falla con "Falta el campo asignatura" en vez de avisar antes. El requisito es correcto; el problema es dónde se valida. MANUAL, en cambio, sí valida antes de construir.

**Impacto.** UX: el usuario revisa el resumen, confirma y solo entonces ve el error, teniendo que volver a editar. Caso poco frecuente pero real con modelos pequeños. El error es reintentable y el borrador se conserva, así que no hay crash ni corrupción.

**Recomendación.** Validar la presencia de asignatura para TASK al entrar al Resumen (resaltar el campo) o dejar claro que es obligatoria. Alinear las reglas de obligatoriedad entre `LlmIntentExtractor`, `DraftMapping.toIntent` y la validación de `ManualScreen`.

#### `submitVoice` marca todos los errores de transcripción como no reintentables y `retry()` no puede re-transcribir
Categoría: ux · Ficheros: `app/src/main/java/com/passport/app/ui/state/Flow.kt:82-93,156-167`

**Descripción.** En `submitVoice`, tanto "texto en blanco" como cualquier excepción de transcripción (incluido "No se pudo cargar el modelo de voz", transitorio) se fijan con `retryable=false`, así que `ErrorScreen` no ofrece REINTENTAR. Y aunque fuera reintentable, `retry()` solo sabe re-interpretar (`lastText`) o re-aplicar (`lastDraft`): no re-transcribe el PCM (ya consumido y no guardado), así que un reintento de la transcripción es imposible por diseño. Además, el mensaje de texto-en-blanco dice "Inténtalo otra vez" pero solo aparece "volver".

**Impacto.** UX inconsistente: un fallo de carga del modelo de voz (resoluble reintentando) obliga a regrabar desde cero; la rama de retry para voz nunca podría funcionar. Confusión menor, sin riesgo de datos.

**Recomendación.** Decidir la política: si se quiere permitir reintentar la transcripción, conservar el último PCM y añadir una rama en `retry()`; si no, dejar `retryable=false` pero alinear el mensaje ("vuelve a grabar").

#### Mensajes de error del push de GitHub exponen el cuerpo crudo (`text.take(180)`) a la UI
Categoría: ux · Ficheros: `app/src/main/java/com/passport/app/git/GitHubRestClient.kt:175,184`, `app/src/main/java/com/passport/app/git/AndroidRestGateway.kt:86-87`, `app/src/main/java/com/passport/app/ui/state/Flow.kt:187-188`

**Descripción.** En `post()`/`patch()`, los `IOException` incluyen `${text.take(180)}` (primeros 180 chars del cuerpo de error de GitHub). Ese mensaje se propaga: `AndroidRestGateway` lo envuelve en `GitException("No se pudo subir al remoto: "+e.message)` y `FlowController.friendly()` lo muestra tal cual. El token no viaja en el cuerpo (va en cabecera, nunca se loguea), así que no es fuga de secreto; pero expone detalles internos de la API (nombres de campos, mensajes en inglés), rompiendo la promesa de "mensajes redactados/amables" que sí cumplen `HistoryService` y `OnboardingService`.

**Impacto.** Sin riesgo de secreto. UX pobre e inconsistente: en un fallo de push el usuario puede ver un volcado parcial de JSON de GitHub en inglés en vez de un mensaje claro en español.

**Recomendación.** No incluir el cuerpo crudo en el mensaje que llega a la UI (mantenerlo solo en logs de debug). Traducir los `IOException` de push a mensajes amables (como `listRepos`/`createRepo`) o redactar en `AndroidRestGateway` antes de propagar. Centralizar `redact()`.

#### Acceso JSON sin defensa ante respuestas inesperadas de GitHub en varios puntos del parseo REST
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/git/GitHubRestClient.kt:62-80`, `app/src/main/java/com/passport/app/auth/GitHubDeviceAuth.kt:53-60`

**Descripción.** Varios accesos asumen la forma exacta de la respuesta sin validar presencia de campos: `requestDeviceCode` hace `o.get("device_code").asString` (el bot comprueba `has(...)`); `commits()` hace `o.get("sha").asString` y `c.get("message").asString` sin null-check; `branchHead` hace `get(...)!!` y luego `.getAsJsonObject("object").get("sha").asString`. Las excepciones se propagan y acaban capturadas arriba, pero el resultado es opaco (NPE/`JsonSyntaxException`) en lugar de algo accionable.

**Impacto.** Robustez/diagnóstico: ante respuestas inesperadas (cambios de API) la app falla con excepciones genéricas en vez de mensajes claros. No explotable (la fuente es la API oficial sobre HTTPS).

**Recomendación.** Validar presencia de campos clave (`has(...)`) antes de leerlos, al estilo del bot, y lanzar mensajes accionables. Centralizar un helper de extracción segura compartido entre `GitHubRestClient` y `GitHubAccountClient`.

#### `tokenStore.load()` (descifrado Keystore + posible `clear()`) se ejecuta en el hilo de UI en varias rutas de arranque
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/auth/AndroidKeystoreTokenStore.kt:27-42`, `app/src/main/java/com/passport/app/onboarding/OnboardingService.kt:26`, `app/src/main/java/com/passport/app/ui/AppRoot.kt:92-95`

**Descripción.** `tokenStore.load()` se llama síncrono en el hilo de UI en `AppRoot` (al construir `showWelcome`), `WelcomeScreen` (`hasSession`) y `OnboardingService.hasSession()`. `load()` hace descifrado AES/GCM con clave respaldada por hardware (lento en el primer acceso, que genera la clave) y, ante blob corrupto/clave invalidada, ejecuta `clear()`. En el resto de servicios `load()` corre en `Dispatchers.IO`, pero estas tres rutas de UI no.

**Impacto.** Jank/ANR potencial en el arranque del welcome en gama baja, y el efecto secundario `clear()` (borrado del token) en el hilo de UI es sorprendente. Probabilidad y severidad bajas.

**Recomendación.** Cargar la presencia de sesión fuera del hilo de UI (`LaunchedEffect` + `withContext(Dispatchers.IO)`) o cachear un booleano. Evitar que `load()` haga el `clear()` implícito en el hilo principal.

#### `EngineHolder` cierra el Engine anterior antes de validar el nuevo: estado inconsistente y posible fuga si `initialize()` falla
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/llm/LiteRtTextGenerator.kt:104-135`

**Descripción.** `engine()` está sincronizado para el caso normal, pero: (1) si `loadedPath` cambia hace `instance?.close()` y crea uno nuevo; si `created.initialize()` lanza, el holder queda sin engine válido aunque antes hubiera uno funcional; (2) `created` no se cierra si `initialize()` lanza (posible fuga de recursos nativos); (3) cerrar el engine viejo mientras otra coroutine sostiene una `Conversation` sobre él puede provocar fallos concurrentes. En la práctica `modelPath` es constante, así que el riesgo es bajo y solo (2) puede dispararse hoy (en el primer load fatal).

**Impacto.** Riesgo bajo dado que `modelPath` es constante. Posibles fallos/fugas de recursos nativos en fallo de carga del modelo o si en el futuro se permite cambiar de modelo en caliente.

**Recomendación.** Cerrar el engine anterior solo después de que el nuevo se inicialice con éxito; envolver `initialize()` en try/catch que cierre `created` y no toque `instance` si falla. Documentar que cambiar `modelPath` en caliente requiere que no haya conversaciones activas.

#### `MicRecorder.start()/stop()` sin sincronización: el ciclo de vida del `AudioRecord` puede solaparse
Categoría: correctness · Ficheros: `app/src/main/java/com/passport/app/voice/MicRecorder.kt:34-53,80-92`, `app/src/main/java/com/passport/app/ui/AppRoot.kt:135-148`

**Descripción.** En `stop()` el orden es `capturing=false` → `thread.join(500)` → `record.stop()/release()`. El `AudioRecord.stop()` se invoca después del join, no antes, así que no desbloquea el `ar.read()` que pueda estar bloqueado; si el join expira, se libera el `AudioRecord` mientras el hilo sigue dentro de `read()` con un record ya released → `IllegalStateException` tragada por el `catch (t: Throwable)`. Además `start()` solo se protege con `if (capturing) return` y no comprueba `thread != null`, así que un `start()` posterior podría crear un segundo `AudioRecord`. (Las llamadas se despachan en el hilo principal de Compose, así que el defecto real es secuencial —timing del join + falta de idempotencia—, no una data race.)

**Impacto.** En el peor caso, captura cortada/corrupta o una excepción nativa tragada que deja la onda congelada; baja probabilidad de crash. El invariante de un único `AudioRecord` no está garantizado por código.

**Recomendación.** En `stop()`, usar `AudioRecord.stop()` para desbloquear `read()` antes del join, y comprobar que el hilo terminó antes de `release()`. Dar idempotencia a `start()` (parar un thread vivo antes de arrancar otro).

#### `checkContentSize` valida el JSON compacto pero `RepoWriter` escribe la versión pretty (mayor)
Categoría: correctness · Ficheros: `passport-core/src/main/java/com/passport/core/util/Validation.java:31`, `passport-core/src/main/java/com/passport/core/repo/RepoWriter.java:91`

**Descripción.** `Validation.checkEvent/checkSession/checkSubject` miden `record.toJson().toString()` (JSON compacto), pero `RepoWriter.write()` re-serializa con Gson `setPrettyPrinting()`, produciendo un fichero mayor que lo validado. La última línea de defensa mide un artefacto distinto del que se escribe: un registro cercano al límite (descripción muy larga) podría pasar la validación compacta y escribirse >256 KiB en pretty. Las notas (`writeNote`) sí miden el markdown real, así que ahí es consistente.

**Impacto.** Un registro de datos artificialmente grande podría validarse OK y escribirse >256 KiB, siendo ignorado por PASS sin que PassPort lo detecte. Muy improbable con el modelo de datos actual (el overhead del pretty-print es prácticamente constante).

**Recomendación.** Medir en `checkContentSize` el mismo contenido que se va a escribir (la cadena pretty), o reordenar para validar tras serializar en `RepoWriter.write()`. Alternativamente, dejar margen en el límite. Como mínimo, documentar la discrepancia.

#### `SubjectResolver.parseQuietly` fabrica `id=''` en subjects sin `id`: una tarea/evento pierde la asignatura en silencio
Categoría: correctness · Ficheros: `passport-core/src/main/java/com/passport/core/repo/SubjectResolver.java:64-80`

**Descripción.** `getString()` devuelve `""` cuando la clave falta, de modo que `parseQuietly` puede construir un `SubjectRecord` con `id=''` a partir de un fichero subject preexistente sin `id` (escrito por otra herramienta). `resolveOrCreate` devolvería `Resolved` con `id=''`, y como `EventRecord/SessionRecord.toJson()` omiten `subject_id` si `isBlank()` y `Validation` solo valida el UUID si no es blank, un `id=''` se "cuela" como "sin asignatura" silenciosamente. El caso más grave: una tarea exige asignatura, pero con un subject sin `id` se escribe sin ella.

**Impacto.** Ante un fichero subject sin `id`, una tarea/evento/sesión se escribe sin asignatura pese a haberla indicado, en silencio. Caso límite poco probable (PassPort y PASS siempre escriben `id`).

**Recomendación.** En `parseQuietly`, descartar (`return null`) si el `id` no es un UUID válido (`Uuids.isValid`) o el `name` es blank, en vez de fabricar un registro con campos vacíos.

#### `SpanishDateResolver`: "12 de la noche" se resuelve a 12:00 en vez de 00:00 (y falta "de la madrugada")
Categoría: correctness · Ficheros: `passport-core/src/main/java/com/passport/core/util/SpanishDateResolver.java:154`

**Descripción.** `findTime()` solo suma 12h cuando `hour<12` y el texto sigue con "de la tarde"/"de la noche". No contempla `hour==12`: "a las 12 de la noche" queda en 12:00 (mediodía) cuando debería ser 00:00. Tampoco reconoce "de la madrugada". Relacionado (menor): `dayOfMonth()` usa una regex de mes permisiva (`[a-z]+`) que puede casar fragmentos en frases multi-número, aunque está atenuada por la validación contra `MONTHS`.

**Impacto.** Eventos/tareas a medianoche expresados como "las 12 de la noche" se programan al mediodía (12h de desfase). Acotado por la confirmación humana, pero el usuario debe darse cuenta y corregir.

**Recomendación.** Tratar explícitamente `hour==12`: con "de la noche/madrugada" → 0; con "de la tarde" → 12. Añadir "de la madrugada" (0-5) y, opcionalmente, soporte am/pm. Limitar el grupo de mes a la alternancia explícita de `MONTHS.keySet()`. Cubrir con tests las franjas y el 12.

#### `splitDoubts`: la regex de "DUDAS:" puede partir el cuerpo de una nota IA por una línea legítima que empiece por "Dudas"
Categoría: correctness · Ficheros: `passport-core/src/main/java/com/passport/core/intent/LlmIntentExtractor.java:266`

**Descripción.** En modo ELABORATED, `splitDoubts()` busca con regex permisiva `(?im)^[ \t#*_>\-]*dudas\s*:?\s*(.*)$` (multilínea, case-insensitive, dos puntos opcionales) y usa `m.find()` (primera coincidencia). Esa regex casa también una línea del propio cuerpo que empiece por "Dudas" (p. ej. "Dudas frecuentes:"), partiendo el cuerpo en un punto equivocado. Entrada no confiable (salida del LLM) parseada heurísticamente.

**Impacto.** Notas IA cuyo contenido contenga una línea tipo "Dudas..." pueden quedar mal seccionadas. Poco frecuente y solo afecta a la presentación de la nota, sin corrupción ni seguridad.

**Recomendación.** Usar un marcador menos colisionable (exigir línea exactamente "DUDAS:" o un delimitador improbable) y/o separar solo a partir de la última coincidencia. Cubrir con un test de cuerpo que mencione "dudas".

#### `AsciiTextField` fuerza `singleLine=true`: editar cuerpos de nota largos (APUNTES/DUDAS) es penoso
Categoría: ux · Ficheros: `app/src/main/java/com/passport/app/ui/ascii/AsciiTextField.kt:45`, `app/src/main/java/com/passport/app/ui/screen/flow/SummaryScreen.kt:81-82`, `app/src/main/java/com/passport/app/ui/screen/manual/ManualScreen.kt:151-152`

**Descripción.** `AsciiTextField` fuerza `singleLine=true`. En el Resumen y en MANUAL, los campos APUNTES y DUDAS (cuerpo de la nota, que puede ser un párrafo redactado por la IA en modo "elaborar") se editan en una sola línea con scroll horizontal. Anotado como deuda aceptada en `JUEZ-DISCREPANCIAS`, pero para un producto público es una limitación de edición real, justo en la "red de seguridad humana" del diseño.

**Impacto.** Edición de notas largas penosa de cara al público; el valor se conserva y sube, pero la experiencia de revisión se degrada en el tipo más textual.

**Recomendación.** Permitir multilínea opcional en `AsciiTextField` (parámetro `singleLine: Boolean = true`) y usar `singleLine=false` para APUNTES/DUDAS, manteniendo la estética terminal. Bajo esfuerzo, mejora tangible.

#### `liveRegion` permanente sobre el botón de la bola en `AudioScreen` (TalkBack redundante)
Categoría: ux · Ficheros: `app/src/main/java/com/passport/app/ui/screen/audio/AudioScreen.kt:105`

**Descripción.** El contenedor de la bola declara a la vez `role=Role.Button`, `stateDescription`, `contentDescription` y `liveRegion=Polite` en el mismo nodo. Un `liveRegion` permanente sobre un botón cuyo `stateDescription` cambia (Grabando/Detenido) puede hacer que TalkBack reanuncie el nodo de forma redundante; el patrón habitual (y el usado en Historial/Manual) es separar el anuncio de estado en un nodo de texto dedicado.

**Impacto.** Posible verbosidad/duplicidad de anuncios en TalkBack al iniciar/detener grabación; accesibilidad menos pulida que en el resto de pantallas.

**Recomendación.** Quitar `liveRegion` del nodo botón y, si se quiere anunciar el cambio de estado, exponerlo en un `Text` de estado aparte con `liveRegion=Polite`, o confiar solo en `stateDescription`.

#### Sin `liveRegion` en los `StatusLine` de SESIÓN/REPO de AJUSTES: resultados async no anunciados por TalkBack
Categoría: ux · Ficheros: `app/src/main/java/com/passport/app/ui/screen/settings/SettingsScreen.kt:179,234,260`

**Descripción.** En AJUSTES, el resultado del login (`status`), del código de dispositivo (`userCodeInfo`) y de "probar conexión" (`probeStatus`) se pintan con `StatusLine` (Text plano) sin `liveRegion`. Estos textos cambian asíncronamente tras una acción; con TalkBack el usuario no recibe anuncio salvo que re-explore la pantalla. El WELCOME y las notas de Historial/Manual sí marcan su status como `liveRegion`, así que es inconsistente.

**Impacto.** Usuarios de TalkBack no se enteran del resultado del login o de la prueba de conexión en AJUSTES sin re-explorar; accesibilidad inconsistente con el resto de la app.

**Recomendación.** Añadir `Modifier.semantics { liveRegion = LiveRegionMode.Polite }` al `StatusLine` que muestra `status`/`probeStatus` (o a un wrapper), como ya se hace en `WelcomeScreen` y las notas.

#### Glifo literal "✗" en `ManualScreen` en vez de `Ascii.CROSS` (fuente única de glifos)
Categoría: coherence · Ficheros: `app/src/main/java/com/passport/app/ui/screen/manual/ManualScreen.kt:164`, `app/src/main/java/com/passport/app/ui/ascii/AsciiGlyphs.kt`

**Descripción.** `ManualScreen` escribe el error como `"✗ $it"` con el carácter literal en vez de `Ascii.CROSS`, a diferencia del resto de la app (Historial, Welcome, Settings, ErrorScreen) y del propio fichero, que sí usa `Ascii.TICK`. `estetica.md` §5 define `Ascii` como "fuente única de la que beben todos los componentes". (También: copias privadas de `copyToClipboard`/`openBrowser` en `LegacySettingsContent`, que desaparecen al borrar el código muerto.)

**Impacto.** Inconsistencia visual/de mantenimiento menor; arriesga divergencia si el vocabulario de glifos evoluciona (p. ej. a un glifo rasterizado).

**Recomendación.** Sustituir `"✗ $it"` por `"${Ascii.CROSS} $it"` en `ManualScreen`. Eliminar las copias privadas de `copyToClipboard`/`openBrowser`.

#### Boilerplate duplicado en Intent/History/Onboarding Service: carga de token, parseo owner/repo y excepciones de UI
Categoría: architecture · Ficheros: `app/src/main/java/com/passport/app/intent/IntentService.kt:51-62`, `app/src/main/java/com/passport/app/history/HistoryService.kt:25-33`, `app/src/main/java/com/passport/app/onboarding/OnboardingService.kt:30-53`

**Descripción.** `IntentService.apply`, `HistoryService.recent` y `OnboardingService` repiten el patrón `tokenStore.load() ?: throw ...` y `prefs.repo.trim().split("/")` con la misma validación. Cada servicio define su propia excepción casi idéntica (`IntentServiceException`/`HistoryServiceException`/`OnboardingServiceException`/`VoiceException`) con el mismo contrato. Además los mensajes de precondición divergen para la misma causa (sin sesión: "No has iniciado sesión con GitHub. Hazlo desde Ajustes." vs "Primero inicia sesión con GitHub.").

**Impacto.** Mantenibilidad media: cuando cambie el formato del repo o el wording, hay que tocar 3+ sitios y es fácil que diverjan (de hecho ya divergen los mensajes). No es un bug.

**Recomendación.** Extraer un helper compartido (`requireToken()`/`requireRepo()` o `SessionContext`) y una única excepción base `UserFacingException(message)` que reemplace las cuatro, con mensajes de precondición centralizados en constantes.

#### `onCallback` de Telegram hace `ack()` y deref de `getMessage()` antes de la allowlist
Categoría: security · Ficheros: `passport-bot/src/main/java/com/passport/bot/TelegramFrontend.java:218`

**Descripción.** En `onCallback` se hace `long chatId = query.getMessage().getChatId();` y luego `ack(query.getId());` **antes** de comprobar `auth.isAllowed(chatId)`. (1) El orden ideal es comprobar la allowlist primero (como `onText`/`onVoice`) y no trabajar para chats no autorizados; aquí se contesta el callback a cualquiera antes de filtrar. (2) `query.getMessage()` puede ser `MaybeInaccessibleMessage`/null para callbacks sobre mensajes antiguos, provocando NPE en `getChatId()`, atrapada por el try/catch pero rompiendo el flujo. Impacto real bajo: solo procesa callbacks quien tiene una intención pendiente (creada solo desde chats autorizados) y el bot es self-hosted.

**Impacto.** Self-hosted: riesgo práctico mínimo, pero inconsistencia con el resto del control de acceso y posible NPE silenciosa.

**Recomendación.** Mover `if (!auth.isAllowed(chatId)) return;` (y un guard de null sobre `getMessage()`) antes del `ack` y de cualquier acceso a `pending`.

#### Errores de parseo de `Config` del bot emiten stack trace crudo al arrancar
Categoría: ux · Ficheros: `passport-bot/src/main/java/com/passport/bot/Config.java:97-104`

**Descripción.** `ZoneId.of(...)`, `Double.parseDouble(...)`, `Integer.parseInt(...)` y `Long.parseLong(...)` sobre valores de entorno/`.env` lanzan excepciones unchecked con mensajes poco amables si el operador pone un valor mal formado. A diferencia de `require()`, que da un mensaje claro con la clave que falta, aquí se ve un stack trace genérico desde `Main`. Es fail-fast (correcto) pero poco diagnosticable.

**Impacto.** Solo afecta a la puesta en marcha del dev self-hosted; no es riesgo de seguridad ni de runtime tras arrancar. Empeora la experiencia de configuración.

**Recomendación.** Envolver los parseos en try/catch que relancen `IllegalStateException` indicando la clave y el valor inválido, en línea con `require()`/`optional()`.

#### `DotEnv` del bot busca `.env` subiendo hasta 3 niveles: posible carga de un `.env` inesperado
Categoría: security · Ficheros: `passport-bot/src/main/java/com/passport/bot/DotEnv.java:29`

**Descripción.** `DotEnv.load()` busca `.env` en el directorio actual y hasta 3 directorios por encima, devolviendo el primero que encuentra. Si el bot se ejecuta desde una subcarpeta dentro de un árbol que contiene otro `.env` (de otro proyecto en un padre compartido), podría cargar configuración no intencionada. La precedencia de variables de entorno reales mitiga parte del riesgo, y el run task fija `workingDir` a `rootProject.projectDir`.

**Impacto.** Self-hosted: bajo. Confusión de configuración o, en el peor caso, lectura de un `.env` de un proyecto vecino. No expone secretos a terceros, pero puede inyectar valores no deseados.

**Recomendación.** Limitar la búsqueda al directorio de trabajo (o a un único nivel), o exigir ruta explícita del `.env` vía variable de entorno. Como mínimo, loguear (sin valores) qué fichero `.env` se cargó.

#### `versionCode 1` / `versionName 0.1.0` sin estrategia de versionado documentada ni reutilización de la versión raíz
Categoría: release · Ficheros: `app/build.gradle:31-32`, `build.gradle:16-19`

**Descripción.** `app/build.gradle` fija `versionCode 1` y `versionName '0.1.0'`. `build.gradle` raíz define `version='0.1.0'` para `allprojects`, pero el módulo Android no lo reutiliza (los duplica a mano), así que pueden divergir. No hay auto-incremento ni nota en `estructura.md` sobre cómo se sube `versionCode` entre releases (Play exige `versionCode` estrictamente mayor en cada subida).

**Impacto.** Riesgo de subir a la tienda dos artefactos con el mismo `versionCode` (rechazo) o de desincronizar `versionName` del APK y la versión del proyecto. Fricción de release; percepción de inmadurez.

**Recomendación.** Centralizar la versión (derivar `versionName` de `rootProject.version`) y documentar la convención de bump de `versionCode` en `estructura.md`. Considerar leer `versionCode` de una propiedad o del nº de commits/tag para automatizarlo en CI.

---

### INFO

#### `DraftMapping`: eco de fecha "día completo" vs entrega a 23:59 (y dos sub-afirmaciones no aplicables)
Categoría: coherence · Ficheros: `app/src/main/java/com/passport/app/ui/state/DraftMapping.kt:67-94`, `app/src/main/java/com/passport/app/ui/screen/flow/SummaryScreen.kt:96`, `app/src/main/java/com/passport/app/ui/screen/manual/ManualScreen.kt:140`

**Descripción.** En una TAREA sin hora, el eco muestra "día completo" pero `toIntent` fija la entrega a 23:59 → el usuario ve una cosa y se guarda otra (deuda ya documentada en `JUEZ-DISCREPANCIAS`). Nota: las otras dos sub-afirmaciones originales (allDay re-derivado y ConfidenceBar al 100% en MANUAL) no aplican: `allDay == !hasTime()` es un invariante coherente entre núcleo y draft, y `ConfidenceBar` solo se renderiza en el flujo CHAT/VOZ, nunca en altas manuales.

**Impacto.** El usuario puede creer que una tarea es "día completo" cuando vence a las 23:59. No corrompe datos (el núcleo guarda 23:59 correctamente).

**Recomendación.** Para tareas sin hora, mostrar el eco como "23:59 (fin del día)" o un texto que coincida con lo guardado.

#### `slf4j-simple` sin configuración: logging por defecto INFO de JGit/OkHttp (sin token, pero ruidoso)
Categoría: release · Ficheros: `passport-bot/build.gradle:18`, `passport-bot/src/main/java/com/passport/bot/JGitGateway.java:38`

**Descripción.** Se incluye `slf4j-simple` sin `simplelogger.properties`; por defecto emite a nivel INFO y JGit/OkHttp pueden loguear operaciones de red y la URL del remoto. El token va en `UsernamePasswordCredentialsProvider` y no se incrusta en `repoUrl`, por lo que no se filtra el secreto.

**Impacto.** Sin filtración de secreto con el código actual. Riesgo latente si en el futuro se sube el nivel a DEBUG/TRACE o se incrustan credenciales en la URL del remoto.

**Recomendación.** Añadir un `simplelogger.properties` fijando el nivel (p. ej. WARN para `org.eclipse.jgit` y okhttp) y dejar constancia de no incrustar nunca el token en `SYNC_REPO_URL`.

#### `TextGenerator.generateJson(prompt, schema)` delega por defecto en la variante sin constrained decoding; el bot no pasa el esquema
Categoría: architecture · Ficheros: `passport-core/src/main/java/com/passport/core/intent/TextGenerator.java:23`, `passport-core/src/main/java/com/passport/core/intent/LlmIntentExtractor.java:82`, `passport-bot/src/main/java/com/passport/bot/OllamaTextGenerator.java:33`

**Descripción.** `LlmIntentExtractor.extract()` llama `gen.generateJson(prompt, CLASSIFICATION_SCHEMA)`, pero el contrato por defecto de `TextGenerator` ignora el `jsonSchema` y delega en `generateJson(prompt)`; `OllamaTextGenerator` solo implementa la variante de un argumento. La documentación es honesta al respecto (nombra a Ollama como fallback del parser), así que es coherencia arquitectónica intencional, no un defecto.

**Impacto.** Con modelos pequeños vía Ollama puede haber más fallos de clasificación que en la app Android (que sí usa LiteRT-LM con esquema), contenidos por la confirmación humana y el umbral de confianza. Sin impacto de seguridad ni de datos.

**Recomendación.** Opcional: si se quiere paridad, Ollama soporta `format: <json-schema>` en versiones recientes; podría implementarse el override. Documentar la decisión.

#### `probe()` expone los scopes reales del token y la privacidad del repo en la UI de diagnóstico (`LegacySettingsContent`)
Categoría: security · Ficheros: `app/src/main/java/com/passport/app/git/GitHubRestClient.kt:40-51`, `app/src/main/java/com/passport/app/ui/screen/settings/LegacySettingsContent.kt:193-200`

**Descripción.** `probe()` devuelve un string con el código HTTP, la cabecera `X-OAuth-Scopes` (los scopes reales del token) y `private`/`default_branch`, mostrado por `LegacySettingsContent`. No expone el token y es una función de diagnóstico autoinfligida por el propietario del dispositivo, así que el riesgo es informativo; pero es andamiaje de diagnóstico, no UX final.

**Impacto.** Mínimo: el usuario ve metadatos de su propio token/repo en su propio dispositivo. Relevante solo como recordatorio de que `LegacySettingsContent` es diagnóstico y no debería ser UX pública.

**Recomendación.** Confirmar que `LegacySettingsContent`/`probe` son andamiaje a retirar antes del release (recomendado: borrarlos). Si se mantiene, documentarlo como pantalla de diagnóstico.

#### `allowBackup=false` correcto; conviene documentarlo y fijar `dataExtractionRules`/`networkSecurityConfig` explícitos
Categoría: security · Ficheros: `app/src/main/AndroidManifest.xml:13`

**Descripción.** Verificación positiva: `android:allowBackup='false'` es la decisión correcta (el token es un blob AES/GCM cuya clave vive en el Keystore y no es exportable). El manifest solo declara INTERNET y RECORD_AUDIO (peligroso, solicitado en runtime); única Activity exported es `MainActivity` con `LAUNCHER`; no hay receivers/services/providers exported ni deep links; todas las URLs son HTTPS; el audio se graba a memoria con tope (~60 s) y se vacía en `stop()`.

**Impacto.** Ninguno negativo; la postura de permisos/backup/TLS es razonable para release. Riesgo residual: un futuro dev podría reactivar backup sin reglas y exponer SharedPreferences.

**Recomendación.** Mantener `allowBackup=false` con un comentario explicando el porqué. Opcionalmente añadir `android:dataExtractionRules` explícitas y un `networkSecurityConfig` con `cleartextTrafficPermitted=false` para blindar la intención frente a cambios futuros.

#### Verificaciones positivas del modelo de amenazas del token, del bot self-hosted y de las dependencias ancladas
Categoría: security · Ficheros: `app/src/main/java/com/passport/app/git/GitHubRestClient.kt:175-190`, `passport-bot/src/main/java/com/passport/bot/AudioDecoder.java:49`, `app/build.gradle:60-78`

**Descripción.** Conjunto de verificaciones positivas (no son defectos): (1) el token va solo en la cabecera `Authorization`, nunca en URL/cuerpo/logs/clipboard/Intent/crash; `redact(url)` limpia el prefijo `api.github.com` en los errores. (2) El bot invoca ffmpeg con `ProcessBuilder` y lista de argumentos fija (sin shell), con topes de duración/bytes, timeout con `destroyForcibly` y borrado del temporal; aplica allowlist de `chat_id` y exige confirmación humana antes de escribir; `ALLOWED_CHAT_IDS` no puede estar vacío. (3) Todas las deps de `:app` están ancladas a versión exacta. El modelo Gemma se carga de `getExternalFilesDir` sin verificación de hash.

**Impacto.** Ninguno material. Se documenta para cerrar las lentes de seguridad del token, del bot y de supply chain.

**Recomendación.** Mantener la disciplina actual. Endurecimientos opcionales: activar Gradle dependency verification (checksums); verificar un hash conocido del modelo Gemma antes de `Engine.initialize()` si se distribuye fuera de canales controlados; programar actualizaciones de okhttp/vosk/jna por CVEs.

#### `optInt()` devuelve 0 ante `planned_min` con unidades del LLM, perdiendo la duración pedida
Categoría: correctness · Ficheros: `passport-core/src/main/java/com/passport/core/intent/LlmIntentExtractor.java:342`

**Descripción.** `optInt()` hace `getAsInt()` y, ante excepción, retorna 0; `SessionWriter` trata `plannedMin<=0` como "usa el valor por defecto (50)". Matiz verificado: el caso decimal NO pierde la duración (Gson trunca `25.5` → 25); solo un string con unidades (`"25 min"`) lanza y cae a 50. Además el schema declara `planned_min` como `integer` y el camino on-device con constrained decoding fuerza un entero, así que el riesgo se limita a backends que ignoran el schema (p. ej. Ollama).

**Impacto.** En casos donde el LLM emite la duración como string con unidades, la sesión usa 50 min por defecto en vez de la pedida. UX menor, recuperable y editable.

**Recomendación.** Aceptar string numérico / extraer dígitos de strings; o, si se prefiere estricto, no cambiar nada. Informativo.

#### `IsoUtc.fromLocal` no contempla huecos/solapes de DST: una hora local inexistente se desplaza sin avisar
Categoría: correctness · Ficheros: `passport-core/src/main/java/com/passport/core/util/IsoUtc.java:44`

**Descripción.** `fromLocal()` hace `local.atZone(zone).toInstant()`. Si la hora local cae en el "hueco" del cambio de horario, `ZonedDateTime` aplica la resolución por defecto de java.time (desplaza según el offset), y en el solape de otoño elige el offset anterior. Es comportamiento estándar, no un bug, pero el resultado puede sorprender.

**Impacto.** En dos instantes muy concretos al año, un evento a una hora inexistente se guarda con 1h de desfase sin notificación. Impacto despreciable en la práctica.

**Recomendación.** Documentar el comportamiento; opcionalmente comprobar `zone.getRules().getTransition(local)` y avisar/ajustar. No bloqueante.

#### Mapa `pending` de Telegram sin TTL ni cota de tamaño
Categoría: correctness · Ficheros: `passport-bot/src/main/java/com/passport/bot/TelegramFrontend.java:67,135`

**Descripción.** `pending` (`ConcurrentHashMap<Long,Intent>`) guarda una intención por chat a la espera de confirmación; se elimina al confirmar/cancelar, pero una intención propuesta y nunca respondida queda en memoria indefinidamente. Al ser por `chatId`, una nueva propuesta sobrescribe la anterior, así que el crecimiento está acotado al número de chats de la allowlist (1-pocos).

**Impacto.** En un bot self-hosted de un usuario el impacto es despreciable. Se anota por completitud.

**Recomendación.** Opcional: añadir un TTL/limpieza de `pending` (timestamp por entrada y descarte de caducadas), o aceptar el comportamiento documentándolo. Prioridad baja.

#### `TokenStore` duplicado app vs bot (contrato equivalente, distinto tipo de retorno)
Categoría: architecture · Ficheros: `app/src/main/java/com/passport/app/auth/TokenStore.kt:10-19`, `passport-bot/src/main/java/com/passport/bot/auth/TokenStore.java`, `passport-core/src/main/java/com/passport/core/repo/GitGateway.java`

**Descripción.** Existen dos interfaces `TokenStore` con contrato equivalente pero distinto retorno (app: `String?`; bot: `Optional<String>`) y dos `GitHubDeviceAuth` (Java/bot, Kotlin/app). La duplicación de `GitHubDeviceAuth` está justificada (`java.net.http` no existe en Android) y documentada; la de `TokenStore` es trivial. No hay seam de token en el núcleo (correcto: el token es detalle de frontend; el core solo conoce `GitGateway`). La separación de capas es buena.

**Impacto.** Mínimo. Duplicación esperada entre dos frontends que no se comparten. El riesgo real sería que la lógica de Device Flow divergiera en correcciones (ver hallazgo de polling), no la mera existencia de dos clases.

**Recomendación.** Aceptar la duplicación de `GitHubDeviceAuth` (técnicamente necesaria) pero mantener su comportamiento sincronizado con una lista de casos de error compartida en docs. No merece la pena un módulo común para unificar `TokenStore`; documentarlo.

---

## Quick wins

Arreglos de bajo esfuerzo y alto valor:

- **Eliminar/gatear el logging inseguro** (`LiteRtTextGenerator` salida del LLM, `user_code` en `LegacySettingsContent`): borrar las líneas o envolverlas en `if (BuildConfig.DEBUG)` sin volcar contenido. [Cierra parte de un ALTO.]
- **Borrar el código muerto** `LegacySettingsContent.kt` y `PlaceholderScreen.kt`: elimina de un golpe el logging inseguro, el `probe()` que expone scopes, las copias duplicadas de `copyToClipboard`/`openBrowser` y dos rutas divergentes de auth/escritura. [Cierra 1 MEDIO + 2 INFO.]
- **Añadir el guard de contención del worktree** (`dest.normalize().startsWith(worktree)`) en `AndroidRestGateway.update()`: pocas líneas que neutralizan el path traversal (mientras se decide el tope de tamaño). [Mitiga un ALTO.]
- **Sustituir `"✗ $it"` por `"${Ascii.CROSS} $it"`** en `ManualScreen`. [Cierra 1 BAJO.]
- **Tratar `hour==12` y "de la madrugada"** en `SpanishDateResolver`: corrige el desfase de 12h de "las 12 de la noche". [Cierra 1 BAJO.]
- **Sanear `[`/`]`/`,` en `Sanitize.toTag()`** (o citar los elementos de la lista de tags): evita frontmatter YAML corrupto por comas en asignaturas. [Cierra 1 MEDIO.]
- **Añadir `liveRegion` a los `StatusLine` de AJUSTES** y **quitarlo del nodo botón de `AudioScreen`**: dos ajustes de accesibilidad triviales. [Cierra 2 BAJOS.]
- **Definir un `OkHttpClient` compartido con `callTimeout`** e inyectarlo a los tres clientes. [Mitiga buena parte de 1 MEDIO.]
- **Crear el adaptive icon + declarar `android:icon`/`roundIcon`**. [Cierra 1 BAJO de release.]
- **Distinguir `expired_token`/`access_denied`** en `pollOnce` y mapear a `Expired`/mensaje claro. [Mitiga parte de 1 MEDIO.]

## Plan sugerido

### Antes de publicar (bloqueantes y hardening de release imprescindible)
1. **Resolver la provisión del modelo Gemma** (descarga gestionada en AJUSTES con progreso+hash, o degradación honesta de VOZ/CHAT + ajuste del copy del welcome). [CRÍTICO]
2. **Versionar/aprovisionar el modelo Vosk** (Git LFS o descarga out-of-band) y corregir `estructura.md`/`build.gradle`/`.gitignore`; añadir check en CI. [CRÍTICO]
3. **Configuración de release**: `buildTypes` + `signingConfigs` (Play App Signing, credenciales gitignored), `proguard-rules.pro` con keep-rules para Gson/LiteRT-LM/Vosk/JNA, `-assumenosideeffects` para `Log`; probar `assembleRelease` end-to-end. [ALTO]
4. **Path traversal + tope de tamaño** en `AndroidRestGateway.update()`. [ALTO]
5. **Eliminar el logging de contenido del usuario y del `user_code`** (en gran parte cubierto al borrar el código muerto). [ALTO]
6. **Race de generación** en `FlowController` (token `gen` o cancelar el `Job` real). [ALTO]
7. **Fuga del micrófono** al rotar (`DisposableEffect`/lifecycle, `rememberSaveable`, parada dura del bucle). [ALTO]
8. **Borrar `LegacySettingsContent`/`PlaceholderScreen`** y hacer el **barrido de coherencia docs↔código** en el mismo commit. [MEDIO + 2 INFO]
9. **Provisión robusta del `client_id`** (campo inline en welcome o botón omitir + validación en CI) para evitar el callejón sin salida. [MEDIO]
10. **Quick wins** restantes que cierran BAJOS sin coste (glifo, accesibilidad, fecha 12 noche, tag YAML, icono).

### Siguiente iteración (hardening en profundidad y robustez)
- Migrar a **GitHub App fine-grained** (Contents: read/write sobre el repo seleccionado) en lugar de scope `repo`. [MEDIO]
- Endurecer el **Keystore**: `setUnlockedDeviceRequired(true)` y `clear()` selectivo. [MEDIO]
- **Serializar `apply()`** en `IntentService` (Mutex o worktree por UUID). [MEDIO]
- **OkHttp compartido con timeouts** y **materialización selectiva/paralela** de blobs. [MEDIO]
- **Polling del Device Flow** defensivo (`isSuccessful`, mapeo de errores, tope de reintentos). [MEDIO]
- **Revocar el `BOT_TOKEN`** de Telegram y mover secretos del dev a env del SO. [MEDIO]
- Robustez de parseo JSON, `tokenStore.load()` fuera del hilo de UI, `EngineHolder` close-tras-éxito, `MicRecorder.stop()` orden correcto, validación de tamaño pretty, `SubjectResolver` con UUID válido, asimetría TASK en el resumen, retry de transcripción/mensajes, errores de push redactados. [varios BAJOS]

### Opcional (calidad, internacionalización y completitud)
- **i18n** (extraer strings, `values-en/`) si se busca mercado fuera de es. [BAJO]
- **AAB/splits por ABI** y centralización del versionado. [BAJOS de release]
- Pulidos de correctness de muy baja probabilidad (`splitDoubts`, `optInt`, DST, `pending` con TTL, `Config` con mensajes amables, `DotEnv` acotado, `slf4j` config). [BAJOS / INFO]
- Endurecimientos defensivos de las verificaciones positivas (`dataExtractionRules`/`networkSecurityConfig` explícitos, dependency verification, hash del modelo). [INFO]

---

*Nota de proceso: se descartaron **0 falsos positivos** en la verificación; los 50 hallazgos de este informe están confirmados contra el código real.*
