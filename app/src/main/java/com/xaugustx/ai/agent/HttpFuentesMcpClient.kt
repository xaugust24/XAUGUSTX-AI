package com.xaugustx.ai.agent

import com.xaugustx.ai.data.BogotaSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cliente MCP remoto opcional: JSON-RPC 2.0 tools/call sobre HTTPS al
 * endpoint del nodo configurado por el propietario (p. ej. un puente HTTP
 * al servidor stdio `mcp/fuentes_bogota_mcp.py`). Solo HTTPS, solo si el
 * propietario configuro la URL; nunca se inventa un endpoint.
 * Sin telemetria: una peticion por tool invocada, con timeout.
 */
class HttpFuentesMcpClient(private val endpointUrl: String) : FuentesMcpClient {

    override fun buscarFuentes(query: String): McpToolResult {
        val parsed = callTool("buscar_fuentes", JSONObject().put("query", query))
        return McpToolResult(
            tool = "buscar_fuentes",
            paramsSummary = "query=\"${query.take(80)}\"",
            mode = "http-remoto",
            resultSummary = parsed?.let {
                (it.optJSONArray("fuentes") ?: JSONArray()).let { a -> List(a.length()) { i -> a.optString(i) } }
                    .joinToString(", ")
            } ?: "error de endpoint MCP",
            sources = parsed?.optJSONArray("detalle")?.let { a ->
                List(a.length()) { i -> sourceFromJson(a.getJSONObject(i)) }
            } ?: emptyList(),
            error = parsed?.optString("error")?.ifBlank { null },
        )
    }

    override fun obtenerFuente(id: String): McpToolResult {
        val parsed = callTool("obtener_fuente", JSONObject().put("id", id))
        val src = parsed?.optJSONObject("fuente")?.let { sourceFromJson(it) }
        return McpToolResult(
            tool = "obtener_fuente",
            paramsSummary = "id=\"$id\"",
            mode = "http-remoto",
            resultSummary = src?.let { "${it.id} (${it.entity})" } ?: "error/no encontrada: $id",
            source = src,
            error = parsed?.optString("error")?.ifBlank { null } ?: if (src == null) "sin fuente del endpoint" else null,
        )
    }

    private fun sourceFromJson(o: JSONObject): BogotaSource {
        fun strList(key: String): List<String> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return List(a.length()) { a.optString(it) }
        }
        return BogotaSource(
            id = o.optString("id"), title = o.optString("title"), entity = o.optString("entity"),
            url = o.optString("url"), publishedDate = o.optString("publishedDate"),
            verifiedDate = o.optString("verifiedDate"), summary = o.optString("summary"),
            checklist = strList("checklist"), nextStep = o.optString("nextStep"),
            keywords = strList("keywords"),
        )
    }

    /** Devuelve el payload de la tool (objeto dentro de content[0].text) o null si fallo. */
    private fun callTool(name: String, arguments: JSONObject): JSONObject? {
        if (!endpointUrl.startsWith("https://")) return null
        val body = JSONObject()
            .put("jsonrpc", "2.0").put("id", 1).put("method", "tools/call")
            .put("params", JSONObject().put("name", name).put("arguments", arguments))
            .toString()
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val text = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.readText() ?: return null
            val root = JSONObject(text)
            val content = root.optJSONObject("result")?.optJSONArray("content") ?: return null
            val first = content.optJSONObject(0) ?: return null
            JSONObject(first.optString("text"))
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
}
