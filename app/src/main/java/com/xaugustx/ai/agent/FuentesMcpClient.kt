package com.xaugustx.ai.agent

import com.xaugustx.ai.data.BogotaSource
import com.xaugustx.ai.data.BogotaSources

/**
 * Cliente MCP de fuentes de Bogota (item 30, requisito MCP funcional).
 *
 * El servidor MCP canonico vive en el repo (`mcp/fuentes_bogota_mcp.py`,
 * Python stdio) y expone las mismas dos tools. En el telefono Android no
 * se puede lanzar un interprete Python stdio sin incrustarlo, asi que el
 * flujo real es:
 *  - si el propietario configuro un endpoint HTTPS del nodo MCP, las tools
 *    se invocan por JSON-RPC sobre HTTPS ([HttpFuentesMcpClient]);
 *  - si no, se ejecuta el registro embebido espejo ([EmbeddedFuentesMcpClient]),
 *    100 % offline, y la tarea registra en su evidencia que tool se invoco,
 *    con que parametros y que devolvio (mode="embebido").
 * Nunca hay un boton MCP decorativo: toda tarea pasa por estas tools.
 */
data class McpToolResult(
    val tool: String,
    val paramsSummary: String,
    val mode: String,
    val resultSummary: String,
    val sources: List<BogotaSource> = emptyList(),
    val source: BogotaSource? = null,
    val error: String? = null,
)

interface FuentesMcpClient {
    fun buscarFuentes(query: String): McpToolResult
    fun obtenerFuente(id: String): McpToolResult
}

/** Ejecucion embebida offline del mismo registro que sirve el MCP Python. */
class EmbeddedFuentesMcpClient : FuentesMcpClient {

    override fun buscarFuentes(query: String): McpToolResult {
        val found = BogotaSources.buscar(query)
        return McpToolResult(
            tool = "buscar_fuentes",
            paramsSummary = "query=\"${query.take(80)}\"",
            mode = "embebido",
            resultSummary = if (found.isEmpty()) "0 fuentes" else found.joinToString(", ") { it.id },
            sources = found,
        )
    }

    override fun obtenerFuente(id: String): McpToolResult {
        val src = BogotaSources.obtener(id)
        return McpToolResult(
            tool = "obtener_fuente",
            paramsSummary = "id=\"$id\"",
            mode = "embebido",
            resultSummary = src?.let { "${it.id} (${it.entity})" } ?: "no encontrada: $id",
            source = src,
            error = if (src == null) "fuente no encontrada: $id" else null,
        )
    }
}
