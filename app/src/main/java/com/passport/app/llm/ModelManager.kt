package com.passport.app.llm

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.passport.app.AppPrefs
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Gestiona la descarga y la instalación de los modelos de IA ([ModelCatalog]). Usa el
 * **DownloadManager** del sistema (sobrevive a que la app pase a segundo plano o se cierre —
 * imprescindible para un fichero de varios GB; muestra notificación de progreso del sistema) y
 * descarga a un `.part` que se VERIFICA por SHA-256 antes de renombrarlo al nombre final. Así una
 * descarga corrupta/incompleta nunca queda como modelo "instalado".
 *
 * Seguridad: la URL es del dev (BuildConfig, HTTPS); el SHA-256 evita instalar un fichero manipulado.
 */
class ModelManager(context: Context) {
    private val app = context.applicationContext
    private val prefs = AppPrefs(app)
    private val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    /** Modelo instalado y presente en disco, o null. */
    fun installedModel(): ModelSpec? {
        val spec = ModelCatalog.byId(prefs.installedModelId) ?: return null
        return if (spec.file(app).exists()) spec else null
    }

    fun isInstalled(spec: ModelSpec): Boolean =
        prefs.installedModelId == spec.id && spec.file(app).exists()

    /** Bytes libres en el almacenamiento externo de la app. */
    fun usableBytes(): Long = app.getExternalFilesDir(null)?.usableSpace ?: 0L

    /** ¿Hay espacio para [spec] (con 10% de margen)? Si no se conoce el tamaño, no bloquea. */
    fun hasSpaceFor(spec: ModelSpec): Boolean =
        spec.sizeBytes <= 0L || usableBytes() > spec.sizeBytes + spec.sizeBytes / 10

    /** Encola la descarga de [spec] y devuelve el id de DownloadManager (persistido para reanudar). */
    fun startDownload(spec: ModelSpec, allowMobile: Boolean): Long {
        File(app.getExternalFilesDir(null), spec.filename + PART).delete() // limpia restos previos
        val req = DownloadManager.Request(Uri.parse(spec.url)).apply {
            setTitle("PassPort · modelo de IA")
            setDescription(spec.displayName)
            setDestinationInExternalFilesDir(app, null, spec.filename + PART)
            setAllowedNetworkTypes(
                if (allowMobile) DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE
                else DownloadManager.Request.NETWORK_WIFI,
            )
            setAllowedOverMetered(allowMobile)
            setAllowedOverRoaming(false)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
        }
        val id = dm.enqueue(req)
        prefs.pendingDownloadId = id
        prefs.pendingModelId = spec.id
        return id
    }

    data class Progress(val status: Int, val reason: Int, val downloaded: Long, val total: Long)

    /** Estado actual de la descarga [id] según DownloadManager, o null si ya no existe. */
    fun query(id: Long): Progress? {
        dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (c == null || !c.moveToFirst()) return null
            return Progress(
                status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                downloaded = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
            )
        }
    }

    /**
     * Tras una descarga SUCCESSFUL: verifica el SHA-256 del `.part` (si está configurado) y, si pasa,
     * lo renombra al nombre final y marca el modelo como instalado. Devuelve null si OK, o un mensaje
     * de error apto para el usuario. Trabaja en IO (el hash de varios GB tarda unos segundos).
     */
    suspend fun finalize(spec: ModelSpec): String? = withContext(Dispatchers.IO + NonCancellable) {
        // NonCancellable: una vez empieza la verificación/instalación, TERMINA aunque el composable que
        // la lanzó se disponga (swipe del pager, rotación). El estado se persiste en prefs (fuente de
        // verdad), no en el composable. Idempotente: si ya quedó instalado, re-entrar no da error.
        if (isInstalled(spec)) { clearPending(); return@withContext null }
        val part = File(app.getExternalFilesDir(null), spec.filename + PART)
        if (!part.exists()) return@withContext "La descarga no se completó. Inténtalo de nuevo."
        if (spec.sha256.isNotBlank()) {
            val actual = sha256Of(part)
            if (!actual.equals(spec.sha256, ignoreCase = true)) {
                part.delete()
                return@withContext "El modelo descargado no es válido (verificación fallida). Reintenta."
            }
        }
        val dest = spec.file(app)
        dest.delete()
        if (!part.renameTo(dest)) {
            part.delete()
            return@withContext "No se pudo guardar el modelo. Comprueba el espacio libre."
        }
        prefs.installedModelId = spec.id
        clearPending()
        null
    }

    /** Cancela y borra una descarga en curso (DownloadManager borra también su fichero parcial). */
    fun cancel(id: Long) {
        dm.remove(id)
        prefs.pendingDownloadId = -1L
        prefs.pendingModelId = null
    }

    /** Limpia la descarga pendiente: purga el registro de DownloadManager (y su `.part` residual). */
    private fun clearPending() {
        val id = prefs.pendingDownloadId
        if (id >= 0L) dm.remove(id)
        prefs.pendingDownloadId = -1L
        prefs.pendingModelId = null
    }

    /** Borra el modelo instalado (y cualquier `.part`) para liberar espacio. */
    fun delete(spec: ModelSpec) {
        spec.file(app).delete()
        File(app.getExternalFilesDir(null), spec.filename + PART).delete()
        if (prefs.installedModelId == spec.id) prefs.installedModelId = null
    }

    private fun sha256Of(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val PART = ".part"
    }
}
