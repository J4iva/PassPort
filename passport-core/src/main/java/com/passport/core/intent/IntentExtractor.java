package com.passport.core.intent;

import com.passport.core.model.Intent;

/**
 * Convierte texto libre del usuario en una {@link Intent} estructurada y validada.
 *
 * <p>Implementaciones: Fase 1 → Gemma local vía Ollama; Fase 2 → Gemma on-device
 * (MediaPipe) en la app Android. El contrato es el mismo, así que el resto del
 * núcleo no cambia entre fases.
 *
 * <p>Seguridad (§8.2): el implementador DEBE devolver únicamente campos de datos;
 * jamás rutas, nombres de fichero ni UUID. Esos los genera el código del núcleo.
 */
public interface IntentExtractor {

    /**
     * @param userText texto del usuario (no confiable).
     * @return intención estructurada con su confianza.
     * @throws IntentException si no se puede obtener una intención válida.
     */
    Intent extract(String userText) throws IntentException;
}
