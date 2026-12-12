package com.xaugustx.ai.agent

import com.xaugustx.ai.data.BogotaSources

/**
 * Validador local de citas (item 30, "IA con criterio"). Logica pura.
 *
 * Una respuesta solo se muestra como VERIFICADO si cita, con el formato
 * `[id-fuente · verif. AAAA-MM-DD]`, al menos una fuente del registro y
 * todas las citas corresponden a fuentes reales usadas por la tarea.
 * En cualquier otro caso la UI debe mostrar NO VERIFICADO: nunca se
 * presenta una afirmacion sin fuente citada como hecho.
 */
data class CitationValidation(
    val verified: Boolean,
    val citedIds: List<String>,
    val reason: String,
)

object SourceValidator {

    // Formato de cita: [sisben-sdp-metodologia-4 · verif. 2026-12-12]
    private val CITATION = Regex("""\[([a-z0-9][a-z0-9\-]*)\s*·\s*verif\.\s*\d{4}-\d{2}-\d{2}\]""")

    fun extractCitations(answer: String): List<String> =
        CITATION.findAll(answer).map { it.groupValues[1] }.toList()

    fun citationFor(sourceId: String): String {
        val src = BogotaSources.byId(sourceId)
        val date = src?.verifiedDate ?: BogotaSources.VERIFIED_DATE
        return "[$sourceId · verif. $date]"
    }

    fun validate(answer: String, usedSourceIds: List<String>): CitationValidation {
        val cited = extractCitations(answer)
        if (cited.isEmpty()) {
            return CitationValidation(
                false, emptyList(),
                "NO VERIFICADO: la respuesta no cita ninguna fuente del registro (falta [id · verif. fecha]).",
            )
        }
        val unknown = cited.filter { BogotaSources.byId(it) == null }
        if (unknown.isNotEmpty()) {
            return CitationValidation(
                false, cited,
                "NO VERIFICADO: cita fuente(s) fuera del registro: ${unknown.joinToString(", ")}.",
            )
        }
        val notUsed = cited.filter { it !in usedSourceIds }
        if (notUsed.isNotEmpty()) {
            return CitationValidation(
                false, cited,
                "NO VERIFICADO: cita fuente(s) no usadas por esta tarea: ${notUsed.joinToString(", ")}.",
            )
        }
        return CitationValidation(
            true, cited.distinct(),
            "VERIFICADO: ${cited.distinct().size} cita(s) del registro, todas usadas por la tarea.",
        )
    }
}
