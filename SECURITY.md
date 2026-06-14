# Política de seguridad

PassPort maneja credenciales (token de GitHub) y datos personales (notas, tareas, audio), así que
nos tomamos los fallos de seguridad en serio.

## Reportar una vulnerabilidad

- **No** abras un issue público para vulnerabilidades.
- Usa **GitHub Security Advisories**: pestaña *Security* → *Report a vulnerability* (privado), o
- escribe al mantenedor a través de su perfil de GitHub ([@J4iva](https://github.com/J4iva)).

Incluye, si puedes: versión/commit afectado, pasos para reproducir, impacto y una propuesta de
mitigación. Intentaremos acusar recibo en un plazo razonable y coordinar la divulgación una vez haya
arreglo.

## Alcance

Especialmente interesados en: manejo del token (cifrado/Keystore), el flujo OAuth Device Flow, la
materialización del árbol remoto (path traversal / tamaño), la interpretación on-device como entrada
no confiable, y la configuración de firma/build de release. El **bot de Telegram** es self-hosted y
queda fuera del alcance del producto distribuido (su seguridad depende del operador).

## Postura actual

- Token cifrado con AES-256/GCM; clave no exportable del Android Keystore. `allowBackup=false`.
- TLS en todas las llamadas de red; el token viaja solo en cabecera `Authorization`, nunca en logs.
- Contenido del usuario procesado **100% on-device** (LLM y STT locales).
- Rutas del repo remoto normalizadas y confinadas al worktree, con topes de tamaño.
- Build de release con R8 (ofuscación + eliminación de `Log.*`).

Una revisión de seguridad/estructura detallada está en [`INFORME-REVISION.md`](INFORME-REVISION.md).
