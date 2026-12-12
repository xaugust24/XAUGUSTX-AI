package com.xaugustx.ai.data

import java.io.File

/** De donde sale un .gguf autodetectado (nunca de una descarga de la app). */
enum class DiscoveryOrigin {
    /** Carpeta privada de la app (`files/models`). */
    OWN_PRIVATE,

    /** Carpeta externa propia de la app (`getExternalFilesDir`, sin permisos). */
    OWN_EXTERNAL,

    /** Indexado por MediaStore en el volumen externo compartido. */
    MEDIASTORE
}

/** Un .gguf visto por el escanner, con su SHA-256 ya calculado. */
data class FoundGguf(
    val path: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val origin: DiscoveryOrigin,
)

/** Lo minimo de un modelo ya registrado en Biblioteca para deduplicar. */
data class ExistingGguf(
    val path: String,
    val sha256: String?,
    val sizeBytes: Long = -1L,
)

enum class RegistrationKind {
    /** SHA+tamano coinciden con una entrada fijada del catalogo: verificado. */
    REGISTER_VERIFIED,

    /** No coincide con el catalogo: importado local no verificado (como SAF). */
    REGISTER_IMPORTED,

    /** Ya estaba en Biblioteca (mismo SHA o misma ruta ya registrada con ese SHA). */
    SKIP_DUPLICATE
}

data class RegistrationDecision(
    val kind: RegistrationKind,
    val catalogId: String? = null,
    val catalogFileName: String? = null,
    val duplicateOfPath: String? = null,
)

data class CatalogMatch(
    val entryId: String,
    val fileName: String,
)

/**
 * Resultado completo de registrar un autodetectado: modelo en Biblioteca,
 * decision de catalogo/dedup y que paso con el archivo (movido/copiado/
 * ya estaba en destino; null si fue SKIP_DUPLICATE sin tocar archivos).
 */
data class DiscoveredRegistration(
    val model: InstalledModel,
    val decision: RegistrationDecision,
    val transfer: TransferOutcome?,
)

/**
 * Decisiones de autodeteccion (logica pura, sin Android: testeable en JVM).
 *
 * Reglas:
 * - Duplicado si el SHA-256 ya esta registrado (misma contenido, otra ruta)
 *   o si la ruta ya esta registrada CON ese mismo SHA.
 * - Si la ruta ya esta registrada pero sin SHA (o con otro SHA: el archivo
 *   cambio), se vuelve a registrar sobre la misma ruta rellenando el SHA.
 * - Verificado SOLO si SHA-256 y tamano coinciden con un archivo fijado del
 *   catalogo oficial. En cualquier otro caso: importado no verificado.
 *   Nunca se finge verificacion.
 */
object GgufDiscovery {

    fun isGgufName(name: String): Boolean = name.lowercase().endsWith(".gguf")

    /**
     * Permiso minimo para consultar MediaStore.Files de terceros:
     * `READ_EXTERNAL_STORAGE` solo existe como permiso efectivo hasta
     * API 32 (en el manifiesto va con maxSdkVersion=32). Desde API 33 no
     * hay permiso granular equivalente para .gguf genericos y la app NO
     * pide permisos amplios de medios ni MANAGE_EXTERNAL_STORAGE: la
     * consulta degrada a lo indexado/propio y el resto va por SAF.
     */
    fun needsStoragePermissionForMediaStore(sdkInt: Int): Boolean = sdkInt in 26..32

    fun catalogMatch(sha256: String, sizeBytes: Long): CatalogMatch? {
        if (!Sha256.isHex64(sha256.lowercase()) || sizeBytes <= 0L) return null
        for (entry in ModelCatalog.entries) {
            for (file in entry.files) {
                if (file.sha256.equals(sha256, ignoreCase = true) && file.sizeBytes == sizeBytes) {
                    return CatalogMatch(entryId = entry.id, fileName = file.fileName)
                }
            }
        }
        return null
    }

    private fun canonical(path: String): String =
        runCatching { File(path).canonicalPath }.getOrElse { File(path).absolutePath }

    fun decide(found: FoundGguf, existing: List<ExistingGguf>): RegistrationDecision {
        val foundPath = canonical(found.path)
        val foundSha = found.sha256.lowercase()

        // Mismo contenido ya registrado (aunque este en otra ruta/copia).
        existing.firstOrNull { !it.sha256.isNullOrBlank() && it.sha256.equals(foundSha, ignoreCase = true) }
            ?.let { return RegistrationDecision(RegistrationKind.SKIP_DUPLICATE, duplicateOfPath = it.path) }

        // Misma ruta: duplicado solo si ya estaba registrada con este SHA
        // (caso anterior). Si faltaba SHA o el archivo cambio, se re-registra.
        val samePath = existing.firstOrNull { canonical(it.path) == foundPath }
        val match = catalogMatch(foundSha, found.sizeBytes)
        return if (match != null) {
            RegistrationDecision(
                kind = RegistrationKind.REGISTER_VERIFIED,
                catalogId = match.entryId,
                catalogFileName = match.fileName,
                duplicateOfPath = samePath?.path,
            )
        } else {
            RegistrationDecision(
                kind = RegistrationKind.REGISTER_IMPORTED,
                duplicateOfPath = samePath?.path,
            )
        }
    }

    /**
     * Planifica un lote completo en orden, deduplicando tambien dentro del
     * propio lote (p. ej. el mismo .gguf visto en carpeta propia y en
     * MediaStore): lo ya decidido en este lote cuenta como existente.
     */
    fun plan(
        foundList: List<FoundGguf>,
        existing: List<ExistingGguf>,
    ): List<Pair<FoundGguf, RegistrationDecision>> {
        val virtual = existing.toMutableList()
        return foundList.map { found ->
            val decision = decide(found, virtual)
            if (decision.kind != RegistrationKind.SKIP_DUPLICATE) {
                virtual += ExistingGguf(path = found.path, sha256 = found.sha256, sizeBytes = found.sizeBytes)
            }
            found to decision
        }
    }
}
