package com.xaugustx.ai.data

import java.io.File
import java.security.MessageDigest

/**
 * Al autodetectar/importar un GGUF externo: moverlo a la carpeta privada
 * de la app (borrando el original SOLO tras verificar la copia) o copiarlo
 * conservando el original. El valor por defecto historico es Mover
 * (ahorra duplicar GBs en el dispositivo del propietario).
 */
enum class GgufTransferMode(val label: String) {
    MOVE("Mover (borrar original)"),
    COPY("Copiar (conservar original)");

    companion object {
        fun fromName(name: String?): GgufTransferMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MOVE
    }
}

/** Fallo de copia/verificacion: el original queda intacto y el .part se borra. */
class GgufTransferException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Resultado de llevar un archivo a su destino final en `files/models`.
 * @param copied se escribio y verifico una copia en destino.
 * @param moved la copia quedo verificada Y el original se borro (modo Mover).
 * @param retainedReason si el original se conservo en modo Mover (p. ej.
 *        "delete_failed": permiso denegado) o "already_in_dest" si el
 *        archivo ya estaba en destino y no hubo ni copia ni borrado.
 */
data class TransferOutcome(
    val destFile: File,
    val sha256: String,
    val mode: GgufTransferMode,
    val copied: Boolean,
    val moved: Boolean,
    val sourceDeleted: Boolean,
    val retainedReason: String? = null,
)

/** Copia un origen a un .part calculando tamano y SHA-256 durante la copia. */
fun interface GgufCopyStream {
    fun copy(source: File, part: File): Pair<Long, String>
}

/**
 * Transferencia segura de un GGUF (logica pura java.io, testeable en JVM
 * con directorios temporales y streams falsos):
 * 1. Copia a `.part` calculando el SHA-256 de lo escrito.
 * 2. Verifica tamano y que el SHA escrito == SHA del origen (inyectado por
 *    el llamante, que lo calculo del archivo origen). Si no coincide:
 *    borra el .part, lanza y NUNCA toca el origen.
 * 3. Solo entonces renombra `.part` -> `.gguf` definitivo.
 * 4. Solo en modo Mover y tras el renombre, intenta borrar el origen con
 *    el borrador inyectado (segun origen: directo en carpetas propias,
 *    DocumentsContract en MediaStore/SAF). Si el borrado falla, la copia
 *    verificada se queda y el original tambien (moved=false).
 * Si origen y destino son el mismo archivo canonico, no copia ni borra.
 */
object GgufTransfer {

    val defaultCopyStream = GgufCopyStream { source, part ->
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        source.inputStream().use { input ->
            part.outputStream().use { output ->
                val buf = ByteArray(1024 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                    output.write(buf, 0, n)
                    total += n
                }
            }
        }
        total to md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun canonical(f: File): String =
        runCatching { f.canonicalPath }.getOrElse { f.absolutePath }

    fun execute(
        source: File,
        destFile: File,
        sourceSha256: String,
        mode: GgufTransferMode,
        deleteSource: (File) -> Boolean,
        copyStream: GgufCopyStream = defaultCopyStream,
    ): TransferOutcome {
        val sourceSha = sourceSha256.lowercase()
        require(source.isFile) { "Origen no legible: ${source.absolutePath}" }
        require(Sha256.isHex64(sourceSha)) { "SHA-256 de origen invalido" }

        if (canonical(source) == canonical(destFile)) {
            return TransferOutcome(
                destFile = source,
                sha256 = sourceSha,
                mode = mode,
                copied = false,
                moved = false,
                sourceDeleted = false,
                retainedReason = "already_in_dest",
            )
        }
        require(!destFile.exists()) { "El destino ya existe: ${destFile.name}" }

        val dir = destFile.parentFile ?: throw GgufTransferException("Destino sin carpeta: ${destFile.path}")
        if (!dir.exists()) dir.mkdirs()
        val part = File(dir, destFile.name + ".part")

        var copiedSize: Long
        var copiedSha: String
        try {
            val (size, sha) = copyStream.copy(source, part)
            copiedSize = size
            copiedSha = sha.lowercase()
        } catch (e: Exception) {
            runCatching { part.delete() }
            throw GgufTransferException("Copia incompleta de ${source.name}: ${e.message}", e)
        }

        if (copiedSize != source.length() || copiedSha != sourceSha) {
            runCatching { part.delete() }
            throw GgufTransferException(
                "Verificacion fallida al copiar ${source.name}: " +
                    "origen ${source.length()} bytes SHA $sourceSha, " +
                    "destino $copiedSize bytes SHA $copiedSha. Original conservado intacto."
            )
        }

        if (!part.renameTo(destFile)) {
            runCatching { part.delete() }
            throw GgufTransferException("No se pudo renombrar el temporal de ${destFile.name}. Original conservado intacto.")
        }

        if (mode == GgufTransferMode.COPY) {
            return TransferOutcome(
                destFile = destFile,
                sha256 = copiedSha,
                mode = mode,
                copied = true,
                moved = false,
                sourceDeleted = false,
                retainedReason = "copy_mode",
            )
        }

        val deleted = runCatching { deleteSource(source) }.getOrDefault(false)
        return if (deleted && !source.exists()) {
            TransferOutcome(
                destFile = destFile,
                sha256 = copiedSha,
                mode = mode,
                copied = true,
                moved = true,
                sourceDeleted = true,
            )
        } else {
            TransferOutcome(
                destFile = destFile,
                sha256 = copiedSha,
                mode = mode,
                copied = true,
                moved = false,
                sourceDeleted = false,
                retainedReason = "delete_failed",
            )
        }
    }
}
