package com.xaugustx.ai.net

import com.xaugustx.ai.data.CatalogFile
import com.xaugustx.ai.data.ModelCatalog
import com.xaugustx.ai.data.Sha256
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

sealed class DownloadState {
    data object Idle : DownloadState()
    data class Running(val fileName: String, val downloadedBytes: Long, val totalBytes: Long, val entryId: String) : DownloadState()
    data class Verifying(val fileName: String, val entryId: String) : DownloadState()
    data class Done(val entryId: String, val message: String) : DownloadState()
    data class Failed(val entryId: String, val message: String) : DownloadState()
    data object Cancelled : DownloadState()
}

/**
 * Descarga HTTPS SOLO desde fuentes fijadas del catalogo.
 *
 * Garantias:
 * - URL debe estar en el catalogo (no hay entrada libre de URL).
 * - Host inicial y redirects validados contra [ModelCatalog.allowedDownloadHosts].
 * - Descarga a `.part` y SOLO tras verificar tamano + SHA-256 se renombra a .gguf.
 * - Si el SHA no coincide, el archivo se borra y se reporta error: nunca usable.
 * - Sin telemetria, sin reintentos ocultos en segundo plano: corre solo cuando
 *   el usuario pulsa Descargar, en primer plano de la app.
 */
class ModelDownloader(private val modelsDir: File) {

    private val cancelled = AtomicBoolean(false)

    fun cancel() {
        cancelled.set(true)
    }

    /**
     * Descarga (bloqueante: llamar en IO) todos los archivos de una entrada.
     * Llama a [onState] con el progreso. Devuelve el archivo primario (.gguf).
     */
    fun downloadEntry(
        entryId: String,
        files: List<CatalogFile>,
        onState: (DownloadState) -> Unit,
    ): File {
        cancelled.set(false)
        var primary: File? = null
        for (cf in files) {
            val dest = File(modelsDir, cf.fileName)
            primary = downloadOne(entryId, cf, dest, onState)
        }
        return primary ?: throw IOException("Sin archivos en la entrada $entryId")
    }

    private fun downloadOne(
        entryId: String,
        cf: CatalogFile,
        dest: File,
        onState: (DownloadState) -> Unit,
    ): File {
        require(cf.url.startsWith("https://")) { "URL no HTTPS rechazada: ${cf.fileName}" }
        val part = File(modelsDir, cf.fileName + ".part")
        if (part.exists()) part.delete()

        val conn = (URL(cf.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            instanceFollowRedirects = false // redirects validados a mano
            setRequestProperty("User-Agent", "XAUGUSTX-AI/1.0 (Android; model downloader)")
            setRequestProperty("Accept", "application/octet-stream")
        }
        try {
            var hops = 0
            var current = cf.url
            var finalConn: HttpURLConnection = conn
            while (true) {
                val code = finalConn.responseCode
                if (code in 300..399) {
                    val loc = finalConn.getHeaderField("Location")
                        ?: throw IOException("Redireccion sin Location (${cf.fileName})")
                    hops++
                    if (hops > 5) throw IOException("Demasiadas redirecciones (${cf.fileName})")
                    val host = URL(loc).host
                    if (host !in ModelCatalog.allowedDownloadHosts) {
                        throw IOException("Redireccion a host no permitido: $host")
                    }
                    if (!loc.startsWith("https://")) throw IOException("Redireccion no HTTPS rechazada")
                    current = loc
                    finalConn.disconnect()
                    finalConn = (URL(current).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 30_000
                        readTimeout = 120_000
                        instanceFollowRedirects = false
                        setRequestProperty("User-Agent", "XAUGUSTX-AI/1.0 (Android; model downloader)")
                    }
                    continue
                }
                if (code != 200) throw IOException("HTTP $code al descargar ${cf.fileName}")
                break
            }

            val total = finalConn.contentLengthLong.takeIf { it > 0 } ?: cf.sizeBytes
            var downloaded = 0L
            finalConn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        if (cancelled.get()) throw CancelledException()
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        if ((downloaded and 0xFFFFF) == 0L || downloaded == total) {
                            onState(DownloadState.Running(cf.fileName, downloaded, total, entryId))
                        }
                    }
                }
            }
        } catch (e: CancelledException) {
            part.delete()
            throw e
        } catch (e: Exception) {
            part.delete()
            throw e
        } finally {
            conn.disconnect()
        }

        if (cancelled.get()) {
            part.delete()
            throw CancelledException()
        }

        onState(DownloadState.Verifying(cf.fileName, entryId))
        val actualSize = part.length()
        if (actualSize != cf.sizeBytes) {
            part.delete()
            throw IOException(
                "Tamano incorrecto en ${cf.fileName}: esperado ${cf.sizeBytes}, recibido $actualSize. Archivo descartado."
            )
        }
        val actualSha = Sha256.ofFile(part)
        if (!actualSha.equals(cf.sha256, ignoreCase = true)) {
            part.delete()
            throw IOException(
                "SHA-256 no coincide en ${cf.fileName}: esperado ${cf.sha256}, calculado $actualSha. Archivo descartado, no usable."
            )
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) {
            part.copyTo(dest, overwrite = true)
            part.delete()
        }
        return dest
    }

    class CancelledException : IOException("Descarga cancelada por el usuario")
}
