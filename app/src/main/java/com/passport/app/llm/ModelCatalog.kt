package com.passport.app.llm

import android.content.Context
import com.passport.app.BuildConfig
import java.io.File

/**
 * Un modelo de IA descargable en runtime (no va en el APK por tamaño). La URL la aloja el dev y se
 * inyecta vía [BuildConfig] desde `local.properties` (no versionado); [sha256] verifica la
 * integridad tras la descarga; [sizeBytes] permite comprobar el espacio libre.
 *
 * [configured] exige **URL https + SHA-256**: descargar un binario de varios GB que se carga en un
 * runtime de inferencia SIN canal cifrado y SIN verificación de integridad sería inseguro, así que
 * si falta cualquiera de los dos el modelo se considera no disponible (la UI muestra "descarga no
 * configurada" y MANUAL sigue funcionando).
 */
data class ModelSpec(
    val id: String,
    val displayName: String,
    val tagline: String,
    val approxSize: String,
    val filename: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
) {
    val configured: Boolean get() = url.startsWith("https://") && sha256.isNotBlank()

    /** Fichero final del modelo en almacenamiento externo de la app. */
    fun file(context: Context): File = File(context.getExternalFilesDir(null), filename)
}

/**
 * Catálogo de modelos. [LITE] (Gemma 3 1B, ~0,5 GB) es el **predeterminado**: ligero, descarga rápida
 * y alojable gratis en un Release de GitHub. [E2B] (completo, ~3 GB, mejor calidad) es la opción
 * avanzada y necesita hosting propio en CDN (no cabe en un Release de GitHub; ver local.properties.example).
 */
object ModelCatalog {
    val E2B = ModelSpec(
        id = "e2b",
        displayName = "Gemma-3n E2B · completo",
        tagline = "mejor calidad · más grande, tarda más",
        approxSize = "~3 GB",
        filename = "gemma-3n-E2B-it-int4.litertlm",
        url = BuildConfig.GEMMA_E2B_URL,
        sha256 = BuildConfig.GEMMA_E2B_SHA256,
        sizeBytes = BuildConfig.GEMMA_E2B_BYTES,
    )
    val LITE = ModelSpec(
        id = "lite",
        displayName = "Gemma 3 1B · lite",
        tagline = "más ligero y rápido · menos preciso",
        approxSize = "~0,5 GB",
        filename = "gemma3-1b-it-int4.litertlm",
        url = BuildConfig.GEMMA_LITE_URL,
        sha256 = BuildConfig.GEMMA_LITE_SHA256,
        sizeBytes = BuildConfig.GEMMA_LITE_BYTES,
    )

    /** LITE primero = opción por defecto en el selector (ver KDoc). */
    val all: List<ModelSpec> = listOf(LITE, E2B)

    fun byId(id: String?): ModelSpec? = all.firstOrNull { it.id == id }
}
