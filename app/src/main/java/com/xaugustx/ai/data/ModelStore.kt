package com.xaugustx.ai.data

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class InstalledModel(
    val file: File,
    val catalogId: String?,
    val sha256: String?,
    val sourceUrl: String?,
    val verified: Boolean,
    val sizeBytes: Long,
) {
    val fileName: String get() = file.name
    val isSplitPart: Boolean get() = file.name.contains("-of-") && !file.name.contains("-00001-of-")
}

/**
 * Administrador de modelos en `files/models/`.
 * - Descargados del catalogo: metadato JSON lateral con SHA esperado/verificado.
 * - Importados por SAF / autodetectados: copia (o movimiento verificado)
 *   a la carpeta privada + SHA-256 calculado. Solo se marca verificado del
 *   catalogo si el SHA-256 coincide con una entrada fijada.
 * Nada se marca utilizable si es del catalogo y el SHA no coincide.
 */
class ModelStore(private val appContext: Context) {
    val modelsDir: File = File(appContext.filesDir, "models").apply { mkdirs() }

    fun listInstalled(): List<InstalledModel> {
        if (!modelsDir.exists()) return emptyList()
        return modelsDir.listFiles()
            ?.filter { it.isFile && it.name.lowercase().endsWith(".gguf") }
            ?.map { f ->
                val meta = metaFile(f)
                var catalogId: String? = null
                var sha: String? = null
                var src: String? = null
                var verified = false
                if (meta.isFile) {
                    try {
                        val o = JSONObject(meta.readText())
                        catalogId = o.optString("catalogId").ifBlank { null }
                        sha = o.optString("sha256").ifBlank { null }
                        src = o.optString("sourceUrl").ifBlank { null }
                        verified = o.optBoolean("verified", false)
                    } catch (_: Exception) {
                    }
                }
                InstalledModel(f, catalogId, sha, src, verified, f.length())
            }
            ?.sortedBy { it.fileName.lowercase() }
            ?: emptyList()
    }

    fun metaFile(model: File): File = File(modelsDir, model.name + ".json")

    fun writeMeta(model: File, catalogId: String?, sha256: String?, sourceUrl: String?, verified: Boolean) {
        val o = JSONObject()
        o.put("catalogId", catalogId ?: "")
        o.put("sha256", sha256 ?: "")
        o.put("sourceUrl", sourceUrl ?: "")
        o.put("verified", verified)
        metaFile(model).writeText(o.toString())
    }

    /** Borra el .gguf y su metadato. Devuelve true si borro al menos el principal. */
    fun delete(model: InstalledModel): Boolean {
        val meta = metaFile(model.file)
        val hadMeta = meta.exists()
        if (hadMeta) meta.delete()
        // Si es la primera parte de un split, borrar tambien el resto de partes.
        val base = splitBase(model.fileName)
        modelsDir.listFiles()?.filter {
            it.name.startsWith(base) && (it.name.endsWith(".gguf") || it.name.endsWith(".gguf.json"))
        }?.forEach { it.delete() }
        return !model.file.exists()
    }

    fun splitBase(fileName: String): String {
        val idx = fileName.indexOf("-0000")
        return if (idx >= 0) fileName.substring(0, idx) else fileName.removeSuffix(".gguf")
    }

    private fun uniqueDestFile(targetName: String): File {
        var dest = File(modelsDir, targetName)
        var n = 1
        while (dest.exists()) {
            dest = File(modelsDir, targetName.removeSuffix(".gguf") + "-$n.gguf")
            n++
        }
        return dest
    }

    /**
     * Borrado del origen tras una copia verificada, segun de donde salio:
     * - Carpetas propias (privada/externa de la app): borrado directo.
     * - MediaStore: DocumentsContract.deleteDocument sobre su Uri (via del
     *   sistema; si el sistema lo deniega devuelve false y el llamante
     *   conserva copia verificada + original con aviso). El dialogo de
     *   confirmacion createDeleteRequest (API 30+) requiere flujo con
     *   Activity y queda pendiente de prueba en dispositivo real.
     */
    private fun deleteSourceByOrigin(source: File, origin: DiscoveryOrigin, mediaUri: Uri?): Boolean {
        return when (origin) {
            DiscoveryOrigin.OWN_PRIVATE, DiscoveryOrigin.OWN_EXTERNAL ->
                runCatching { source.delete() }.getOrDefault(false) && !source.exists()
            DiscoveryOrigin.MEDIASTORE -> {
                val uri = mediaUri ?: return false
                runCatching {
                    DocumentsContract.deleteDocument(appContext.contentResolver, uri)
                }.getOrDefault(false)
            }
        }
    }

    /**
     * Importa un .gguf elegido por el usuario (SAF) segun el ajuste
     * mover/copiar: escribe a `.part` calculando el SHA-256 durante la
     * copia, renombra a `.gguf` solo al terminar sin error y, en modo
     * Mover, intenta borrar el documento origen (deleteDocument; si el
     * grant no lo permite, la copia queda y el original tambien).
     * Si el SHA coincide con el catalogo fijado se registra como verificado
     * de esa entrada; en caso contrario, importado no verificado.
     */
    fun importFromUri(
        context: Context,
        uri: Uri,
        mode: GgufTransferMode = GgufTransferMode.MOVE,
    ): Pair<InstalledModel, TransferOutcome> {
        var displayName = "modelo-importado.gguf"
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && !c.getString(idx).isNullOrBlank()) displayName = c.getString(idx)
            }
        }
        val safe = File(displayName).name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetName = if (safe.lowercase().endsWith(".gguf")) safe else "$safe.gguf"
        val dest = uniqueDestFile(targetName)
        val part = File(modelsDir, dest.name + ".part")

        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se pudo abrir el archivo elegido.")
        val md = MessageDigest.getInstance("SHA-256")
        var copied = 0L
        try {
            input.use { ins ->
                part.outputStream().use { out ->
                    val buf = ByteArray(1024 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        md.update(buf, 0, n)
                        out.write(buf, 0, n)
                        copied += n
                    }
                }
            }
        } catch (e: Exception) {
            runCatching { part.delete() }
            throw IllegalStateException("Copia incompleta al importar ${dest.name}: ${e.message}", e)
        }
        val sha = md.digest().joinToString("") { "%02x".format(it) }
        if (copied <= 0L || !part.renameTo(dest)) {
            runCatching { part.delete() }
            throw IllegalStateException("No se pudo guardar ${dest.name} en la carpeta privada (copia vacia o renombre fallido).")
        }

        val match = GgufDiscovery.catalogMatch(sha, copied)
        val verified = match != null
        writeMeta(
            dest,
            catalogId = match?.entryId,
            sha256 = sha,
            sourceUrl = "",
            verified = verified,
        )
        val model = InstalledModel(dest, match?.entryId, sha, null, verified, dest.length())

        var moved = false
        var sourceDeleted = false
        var retainedReason: String? = "copy_mode"
        if (mode == GgufTransferMode.MOVE) {
            val deleted = runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            }.getOrDefault(false)
            if (deleted) {
                moved = true
                sourceDeleted = true
                retainedReason = null
            } else {
                retainedReason = "delete_failed"
            }
        }
        val outcome = TransferOutcome(
            destFile = dest,
            sha256 = sha,
            mode = mode,
            copied = true,
            moved = moved,
            sourceDeleted = sourceDeleted,
            retainedReason = retainedReason,
        )
        return model to outcome
    }

    /**
     * Registra un .gguf autodetectado (carpeta propia o MediaStore) segun
     * el ajuste mover/copiar, sin volver a descargarlo:
     * - Ya en `files/models` con SHA registrado y mismo tamano: SKIP sin
     *   recalcular (ni copiar ni mover).
     * - Ya en `files/models` sin SHA o con contenido cambiado: se
     *   re-registra en su sitio rellenando el SHA (ni copiar ni mover).
     * - Desde fuera: transferencia segura a `.part` con SHA durante la
     *   copia; tamano y SHA destino deben coincidir con el origen antes
     *   del renombre; el origen solo se borra despues, en modo Mover y
     *   con exito. Si la verificacion falla, GgufTransferException deja
     *   el original intacto y sin .part huerfano.
     * - Verificado solo si SHA+tamano coinciden con el catalogo fijado;
     *   en caso contrario importado no verificado. Nunca se finge.
     */
    fun registerDiscoveredFile(
        source: File,
        origin: DiscoveryOrigin,
        mode: GgufTransferMode = GgufTransferMode.MOVE,
        mediaUri: Uri? = null,
    ): DiscoveredRegistration {
        val existing = listInstalled()
        val sourceCanonical = runCatching { source.canonicalPath }.getOrElse { source.absolutePath }

        // Ruta rapida: ya registrado en su sitio con SHA y tamano actuales.
        val samePathExisting = existing.firstOrNull { m ->
            runCatching { m.file.canonicalPath }.getOrElse { m.file.absolutePath } == sourceCanonical
        }
        if (samePathExisting != null &&
            !samePathExisting.sha256.isNullOrBlank() &&
            samePathExisting.sizeBytes == source.length()
        ) {
            return DiscoveredRegistration(
                model = samePathExisting,
                decision = RegistrationDecision(
                    kind = RegistrationKind.SKIP_DUPLICATE,
                    catalogId = samePathExisting.catalogId,
                    duplicateOfPath = samePathExisting.file.absolutePath,
                ),
                transfer = null,
            )
        }

        val sha = Sha256.ofFile(source)
        val found = FoundGguf(
            path = source.absolutePath,
            fileName = source.name,
            sizeBytes = source.length(),
            sha256 = sha,
            origin = origin,
        )
        val decision = GgufDiscovery.decide(
            found,
            existing.map { ExistingGguf(it.file.absolutePath, it.sha256, it.sizeBytes) }
        )
        if (decision.kind == RegistrationKind.SKIP_DUPLICATE) {
            val dup = existing.firstOrNull { it.file.absolutePath == decision.duplicateOfPath }
                ?: existing.firstOrNull { it.sha256.equals(sha, ignoreCase = true) }
                ?: throw IllegalStateException("Duplicado sin modelo existente localizable: ${source.name}")
            return DiscoveredRegistration(model = dup, decision = decision, transfer = null)
        }

        val verified = decision.kind == RegistrationKind.REGISTER_VERIFIED
        val inModelsDir = runCatching { source.canonicalFile.parentFile?.canonicalPath }
            .getOrNull() == runCatching { modelsDir.canonicalPath }.getOrNull()

        if (inModelsDir) {
            // Ya esta en destino: ni copiar ni mover, solo registrar/verificar.
            writeMeta(source, catalogId = decision.catalogId, sha256 = sha, sourceUrl = "", verified = verified)
            val model = InstalledModel(source, decision.catalogId, sha, null, verified, source.length())
            val transfer = TransferOutcome(
                destFile = source,
                sha256 = sha,
                mode = mode,
                copied = false,
                moved = false,
                sourceDeleted = false,
                retainedReason = "already_in_dest",
            )
            return DiscoveredRegistration(model, decision, transfer)
        }

        val free = runCatching { StatFs(modelsDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
        if (free < source.length()) {
            throw IllegalStateException(
                "Sin espacio en la carpeta privada para llevar ${source.name} " +
                    "(${source.length()} bytes necesarios). Original conservado intacto."
            )
        }
        val safe = source.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetName = if (safe.lowercase().endsWith(".gguf")) safe else "$safe.gguf"
        val dest = uniqueDestFile(targetName)

        val transfer = GgufTransfer.execute(
            source = source,
            destFile = dest,
            sourceSha256 = sha,
            mode = mode,
            deleteSource = { f -> deleteSourceByOrigin(f, origin, mediaUri) },
        )
        writeMeta(dest, catalogId = decision.catalogId, sha256 = sha, sourceUrl = "", verified = verified)
        val model = InstalledModel(dest, decision.catalogId, sha, null, verified, dest.length())
        return DiscoveredRegistration(model, decision, transfer)
    }
}

/** Formato ChatML de Qwen2.5/Qwen3 (funcion pura, testeable). */
object ChatTemplate {
    fun formatQwenChatMl(systemPrompt: String, messages: List<ChatMessage>): String {
        val sb = StringBuilder()
        if (systemPrompt.isNotBlank()) {
            sb.append("<|im_start|>system\n").append(systemPrompt.trim()).append("<|im_end|>\n")
        }
        for (m in messages) {
            if (m.role == "system") continue
            sb.append("<|im_start|>").append(m.role).append("\n")
                .append(m.content).append("<|im_end|>\n")
        }
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }
}
