# PassPort

Convierte lenguaje natural (texto o **voz**) en **tareas**, **eventos**, **sesiones de estudio** y
**notas de clase** para PASS —la agenda académica de la que PassPort es el compañero móvil—,
sincronizadas a través de un repo de GitHub. Toda la interpretación con IA ocurre **on-device**:
el contenido no sale de tu dispositivo.

El producto principal es una **app Android** (Compose, estética terminal) con un LLM pequeño
(**Gemma-3n E2B** vía LiteRT-LM) y **STT** (Vosk) corriendo localmente. El **bot de Telegram** es
un frontend opcional self-hosted del mismo núcleo.

**Stack:** Kotlin 2.2 · Jetpack Compose (Material 3) · núcleo Java 17 sin dependencias de Android ·
LiteRT-LM + Gemma-3n E2B · Vosk · GitHub Git Data API · GPL-3.0.

<!-- ==========================================================================
     CAPTURAS — PENDIENTES (Jaime).
     Deja los ficheros en docs/img/ (ver docs/img/README.md para qué grabar) y
     borra la apertura de comentario de arriba y el cierre de abajo.

![Flujo completo: voz -> transcripcion -> propuesta -> tarea creada](docs/img/voz-a-tarea.gif)

| Chat | Confirmacion | Modelos |
|---|---|---|
| ![Chat](docs/img/chat.png) | ![Resumen](docs/img/resumen.png) | ![Modelos](docs/img/modelos.png) |

     ========================================================================== -->

> Arquitectura completa y decisiones de diseño: [`estructura.md`](estructura.md).
> Contrato del formato del repo de sync (fuente de verdad): `passport-integration.md`.

## Componentes

- **`app/`** — app Android (Kotlin + Compose). Login con GitHub (Device Flow), token cifrado en
  Android Keystore, interpretación con Gemma on-device, notas de voz con Vosk, push a GitHub vía la
  Git Data API. Es lo que se destina a publicación.
- **`passport-core/`** — núcleo en Java (sin Android): modelo de datos, router de intención,
  resolutor de fechas determinista, validación y escritura al repo. Lo reutilizan app y bot.
- **`passport-bot/`** — bot de Telegram (self-hosted) que usa Ollama como backend de IA. Opcional.

El núcleo es **Java 17 puro** (`record`s y jerarquías `sealed`, sin Android ni Telegram en el
classpath), así que las mismas clases que interpretan una frase en el móvil corren **sin cambios**
en el bot de escritorio: solo se inyecta un backend de IA distinto (LiteRT-LM on-device en la app,
Ollama en el bot) detrás de la misma interfaz `TextGenerator`.

## Cómo funciona (y por qué el LLM no puede hacer daño)

```
voz ──Vosk (offline)──> texto ──┐
                                ├──> Gemma-3n E2B (on-device, LiteRT-LM)
texto escrito ──────────────────┘        │  tool-calling = constrained decoding
                                         ▼
                              JSON de intención (solo DATOS)
                                         │
                     passport-core: parseo + validación + fechas
                                         ▼
                    el CÓDIGO construye rutas, UUID y ficheros
                                         │
                          confirmación explícita del usuario
                                         ▼
                     commit + push (GitHub Git Data API) → PASS
```

La decisión de diseño que sostiene todo lo demás: **el LLM se trata como una entrada no
confiable**. Emite únicamente campos de datos en un JSON de intención —nunca rutas, nombres de
fichero ni identificadores— y esa salida se restringe con **tool-calling** (*constrained decoding*),
así que no puede salirse del esquema. Después, `passport-core` la parsea y la valida; si el JSON no
cuadra, falla y pide reformular en vez de inventar. Las rutas del repo, los UUID y el contenido
final los construye el código determinista, y las fechas en español (*"el martes que viene a las
nueve"*) las resuelve un `SpanishDateResolver` sin IA de por medio. Nada se escribe sin que el
usuario confirme antes lo que va a subirse.

## Requisitos

- **JDK 17+** (Temurin/OpenJDK).
- **Android SDK** (para `app/`): define `sdk.dir` en `local.properties` (lo genera Android Studio).
- Una **OAuth App de GitHub** con **Device Flow** habilitado:
  [github.com/settings/developers](https://github.com/settings/developers) → New OAuth App →
  *Enable Device Flow* → copia el **Client ID** (es público) a `local.properties`
  (`github.clientId=...`). Ver [`local.properties.example`](local.properties.example).
- *(Solo para el bot)* **Ollama** con un modelo Gemma (`ollama pull gemma2:2b`), un **bot de
  Telegram** ([@BotFather](https://t.me/BotFather)) y, para notas de voz, **ffmpeg** en el PATH.

## Compilar y probar

```bash
./gradlew :passport-core:test     # tests del núcleo (JUnit 5)
./gradlew :passport-bot:test      # tests del bot
./gradlew :app:assembleDebug      # APK de debug
./gradlew :app:assembleRelease    # APK/AAB de release (R8 + firma; ver "Firma")
```

También se abre tal cual en **Android Studio** (*Open* sobre la raíz del repo): el proyecto Gradle
es multi-módulo y el módulo ejecutable es `:app`.

Los tests (**12 clases**, JUnit 5) cubren la parte determinista y crítica: los `record`s del modelo
y sus invariantes, los cuatro *writers* (tarea/evento/nota/sesión) contra un `FakeGitGateway`, la
validación y el resolutor de fechas en español. La lógica probada es la que decide **qué se escribe
en tu repo**; la salida del LLM entra en esos tests como dato de entrada, no como fuente de verdad.

> **Modelos de IA.** El build **descarga automáticamente** el modelo de voz Vosk (~40 MB,
> Apache-2.0) a `app/src/main/assets/model-es` si falta (task `fetchVoskModel`), así que un clon
> limpio compila un APK con voz funcional. El modelo del LLM (Gemma, varios GB) **no** va en el APK:
> la app lo descarga en el primer uso (Bienvenida / Ajustes → Modelo IA), con verificación de
> SHA-256. Aloja tú el `.litertlm` y configura su URL/hash en `local.properties`.

## Configuración (seguridad)

Los secretos **nunca** van en el código ni en git. Están todos en `.gitignore`:

- **`local.properties`** — `sdk.dir`, `github.clientId` (público), URLs/hashes de los modelos.
  Plantilla: [`local.properties.example`](local.properties.example).
- **`keystore.properties`** — credenciales de firma de release. Plantilla:
  [`keystore.properties.example`](keystore.properties.example).
- **`.env`** — config del bot (`BOT_TOKEN`, `ALLOWED_CHAT_IDS`). El bot es self-hosted; la allowlist
  de `chat_id` es **obligatoria** (un bot abierto deja que cualquiera escriba en tu PASS).

### Firma del APK de release

`app/build.gradle` lee las credenciales de firma de `keystore.properties` (o de variables de
entorno `PASSPORT_KEYSTORE_FILE`/`PASSPORT_STORE_PASSWORD`/`PASSPORT_KEY_ALIAS`/`PASSPORT_KEY_PASSWORD`).
Si no hay credenciales, el release cae a la firma *debug* (útil para probar, **no** para publicar).
Para Google Play se recomienda **Play App Signing**. Crea tu keystore con `keytool` (ver la
plantilla) y nunca lo subas a git (`*.jks`/`*.keystore` están ignorados).

## Ejecutar el bot (opcional, self-hosted)

```bash
ollama pull gemma2:2b
# Exporta la config (ver .env.example) y lanza:
./gradlew :passport-bot:run
```

Escribes (o envías una nota de voz) → Gemma propone qué crear → el bot pide **confirmación** → al
confirmar, escribe el `.json`/`.md` correspondiente y hace commit+push. PASS lo importa en su
siguiente sync.

## Estado

Fase 6 — la app Android es el producto principal. El núcleo cubre los 4 tipos del doc
(tarea/evento/nota/sesión), notas redactadas por IA, resolutor de fechas determinista y notas de
voz (STT). La app añade login, modelos on-device gestionados, historial y una UI Compose en estética
terminal. Hoja de ruta y detalle de fases en `roadmap.md` y [`estructura.md`](estructura.md).

## Seguridad

El proyecto pasó una **revisión de seguridad y estructura multi-agente** documentada al completo en
[`INFORME-REVISION.md`](INFORME-REVISION.md): 103 hallazgos brutos → **50 confirmados** tras
verificación adversarial uno a uno, con **0 falsos positivos** (2 críticos, 5 altos, 10 medios,
23 bajos, 10 informativos). Los **2 críticos y los 5 altos están cerrados**, cada uno con su arreglo
descrito en el informe —entre ellos un *path traversal* al materializar el árbol remoto, el logging
de contenido del usuario, una *race* de generación en el flujo y una fuga del micrófono al rotar—.
El resto del catálogo (medios/bajos/info) sigue abierto y listado ahí mismo, sin maquillar.

Política de divulgación responsable en [`SECURITY.md`](SECURITY.md). Resumen de postura: token
cifrado (AES-256/GCM, clave no exportable del Keystore), `allowBackup=false`, TLS en todas las
llamadas, dependencias ancladas, secretos fuera de git, contenido de usuario procesado 100%
on-device.

## Licencia

PassPort es software libre bajo la **GNU General Public License v3.0** (GPL-3.0). Ver
[`LICENSE`](LICENSE). Puedes usar, estudiar, modificar y redistribuir el código; los trabajos
derivados que distribuyas deben publicarse también bajo GPL-3.0.

```
Copyright (C) 2026 Jaime García Ruiz y colaboradores de PassPort

Este programa es software libre: puedes redistribuirlo y/o modificarlo bajo los términos de la
GNU General Public License publicada por la Free Software Foundation, en su versión 3.
Se distribuye SIN NINGUNA GARANTÍA. Consulta la GNU GPL para más detalles.
```
