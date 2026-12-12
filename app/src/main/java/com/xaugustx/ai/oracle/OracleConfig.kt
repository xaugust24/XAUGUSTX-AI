package com.xaugustx.ai.oracle

/**
 * Configuracion OCI del nodo Oracle Always Free del propietario.
 * Portada conceptual de AgentHub (`agenthub/nodes.py`: OCI_FIELDS +
 * oracle_config_check): chequeo SIN red de campos obligatorios.
 * La clave privada se referencia (ruta en almacenamiento privado de la
 * app); su contenido nunca va a logs, UI ni al repo.
 */
data class OracleConfig(
    val tenancyOcid: String = "",
    val userOcid: String = "",
    val region: String = "",
    val fingerprint: String = "",
    /** Referencia (ruta) a la clave .pem en files/ de la app; nunca el contenido. */
    val privateKeyRef: String = "",
    /** Endpoint HTTPS opcional del servidor MCP de fuentes (solo si el propietario lo configura). */
    val mcpEndpointUrl: String = "",
) {
    fun fieldValue(field: String): String = when (field) {
        "tenancy_ocid" -> tenancyOcid
        "user_ocid" -> userOcid
        "region" -> region
        "fingerprint" -> fingerprint
        "private_key_path" -> privateKeyRef
        else -> ""
    }
}

data class OracleFieldCheck(val field: String, val label: String, val present: Boolean, val detail: String = "")

data class OracleCheckResult(
    val ok: Boolean,
    /** "sin_configurar" | "configurado" (mismos terminos que AgentHub). */
    val status: String,
    val message: String,
    val missingFields: List<String>,
    val missingLabels: List<String>,
    val checks: List<OracleFieldCheck>,
)

object OracleConfigCheck {

    val FIELDS: List<String> = listOf("tenancy_ocid", "user_ocid", "region", "fingerprint", "private_key_path")

    val LABELS: Map<String, String> = mapOf(
        "tenancy_ocid" to "Tenancy OCID",
        "user_ocid" to "User OCID",
        "region" to "Region (home)",
        "fingerprint" to "Fingerprint",
        "private_key_path" to "Ruta a la clave privada OCI (.pem)",
    )

    fun missingFields(config: OracleConfig): List<String> =
        FIELDS.filter { config.fieldValue(it).isBlank() }

    /** Chequeo sin red. [keyExists] lo evalua el llamador (Android) sin leer el contenido. */
    fun check(config: OracleConfig, keyExists: Boolean): OracleCheckResult {
        val missing = missingFields(config).toMutableList()
        val checks = FIELDS.map { f ->
            val present = f !in missing
            val detail = if (f == "private_key_path" && present) {
                if (keyExists) "existe" else "la ruta no existe en este equipo"
            } else ""
            OracleFieldCheck(f, LABELS.getValue(f), present, detail)
        }
        if (missing.isNotEmpty()) {
            return OracleCheckResult(
                ok = false, status = "sin_configurar",
                message = "Sin configurar: faltan ${missing.joinToString(", ") { LABELS.getValue(it) }}.",
                missingFields = missing,
                missingLabels = missing.map { LABELS.getValue(it) },
                checks = checks,
            )
        }
        if (!keyExists) {
            return OracleCheckResult(
                ok = false, status = "sin_configurar",
                message = "Sin configurar: la ruta de clave privada OCI indicada no existe en este equipo.",
                missingFields = listOf("private_key_path"),
                missingLabels = listOf(LABELS.getValue("private_key_path")),
                checks = checks,
            )
        }
        return OracleCheckResult(
            ok = true, status = "configurado",
            message = "Configuracion OCI completa (tenancy, usuario, region, fingerprint y clave).",
            missingFields = emptyList(), missingLabels = emptyList(), checks = checks,
        )
    }
}
