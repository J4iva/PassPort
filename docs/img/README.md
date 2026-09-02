# Capturas del README

Sitio para las capturas y el GIF que enlaza el `README.md`. Los enlaces ya están escritos
en el README dentro de un bloque comentado (`<!-- CAPTURAS ... -->`): al dejar aquí los
ficheros con estos nombres, basta con quitar las marcas de comentario.

| Fichero | Qué debe mostrar |
|---|---|
| `voz-a-tarea.gif` | El flujo completo: mantener pulsado para grabar → transcripción Vosk → propuesta de Gemma → confirmación → tarea creada. Es la captura importante: demuestra el producto en una imagen. |
| `chat.png` | La vía CHAT con la estética terminal, con una intención ya resuelta en pantalla. |
| `resumen.png` | La pantalla de confirmación (SummaryScreen): lo que se va a escribir en el repo antes de confirmar. |
| `modelos.png` | Ajustes → Modelo IA: descarga con progreso y verificación SHA-256. |

Recomendaciones:

- **GIF**: grábalo con `adb shell screenrecord` o con la grabadora del móvil y conviértelo
  con `ffmpeg -i in.mp4 -vf "fps=12,scale=360:-1:flags=lanczos" -loop 0 voz-a-tarea.gif`.
  Objetivo: **menos de 5 MB** y menos de 20 s (GitHub no reproduce GIFs pesados con gracia).
- **PNG**: ancho de 360–420 px basta; el README los muestra a tamaño reducido.
- Usa datos de ejemplo, **no** contenido personal real: las capturas quedan públicas y en el
  historial de git para siempre.
