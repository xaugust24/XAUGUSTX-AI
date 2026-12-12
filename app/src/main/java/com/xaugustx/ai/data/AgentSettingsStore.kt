package com.xaugustx.ai.data

import android.content.Context
import com.xaugustx.ai.oracle.OracleConfig

/**
 * Ajustes del Agente-Oracle en SharedPreferences privadas
 * (`xaugustx_agent`). Guarda solo referencias: OCIDs/huella/región/
 * endpoint MCP y la RUTA de la clave .pem (nunca su contenido).
 * Sin backup (allowBackup=false a nivel de app).
 */
class AgentSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("xaugustx_agent", Context.MODE_PRIVATE)

    fun load(): OracleConfig = OracleConfig(
        tenancyOcid = prefs.getString("tenancy_ocid", "") ?: "",
        userOcid = prefs.getString("user_ocid", "") ?: "",
        region = prefs.getString("region", "") ?: "",
        fingerprint = prefs.getString("fingerprint", "") ?: "",
        privateKeyRef = prefs.getString("private_key_ref", "") ?: "",
        mcpEndpointUrl = prefs.getString("mcp_endpoint", "") ?: "",
    )

    fun save(config: OracleConfig) {
        prefs.edit()
            .putString("tenancy_ocid", config.tenancyOcid.trim())
            .putString("user_ocid", config.userOcid.trim())
            .putString("region", config.region.trim())
            .putString("fingerprint", config.fingerprint.trim())
            .putString("private_key_ref", config.privateKeyRef.trim())
            .putString("mcp_endpoint", config.mcpEndpointUrl.trim())
            .apply()
    }
}
