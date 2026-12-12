package com.xaugustx.ai.agent

import com.xaugustx.ai.data.BogotaSources

/**
 * Procesador de UNA tarea de la cola (en serie; lo invoca el servicio en
 * segundo plano o, en tests, directamente). Puro respecto a Android: el
 * LLM local entra como lambda opcional y el MCP como interfaz.
 *
 * Ruta por tarea:
 *  - ORACLE solo si el usuario activo el interruptor de ESA tarea. No hay
 *    endpoint de inferencia Oracle configurado ni se inventa ninguno: la
 *    tarea queda PENDING_NODE con el motivo exacto.
 *  - LOCAL: LLM llama.cpp ya cargado solo si el governor dice que cabe;
 *    si no, plantilla offline determinista organizada desde las fuentes
 *    del registro (etiquetada como tal, sin fingir generacion IA).
 */
object AgentProcessor {

    const val PENDING_NODE_REASON: String =
        "Pendiente-de-nodo: no hay endpoint de inferencia Oracle configurado por el " +
        "propietario en la app y, por diseno, no se inventa ninguno. La tarea ORACLE " +
        "queda pendiente de que el nodo del propietario exponga su endpoint; nada de " +
        "esta tarea salio del telefono salvo, si estaba configurado, la consulta MCP."

    fun process(
        task: AgentTask,
        governorInput: GovernorInput,
        mcp: FuentesMcpClient,
        localLlm: ((prompt: String) -> String)? = null,
        oracleInferenceEndpoint: String? = null,
    ): AgentTask {
        val now = System.currentTimeMillis()
        val decision = AgentGovernor.decide(governorInput)
        if (decision.defer) {
            return task.copy(
                status = TaskStatus.DEFERRED.name,
                route = if (task.sendToOracle) TaskRoute.ORACLE.name else TaskRoute.LOCAL.name,
                governorReason = decision.reason,
                updatedMs = now,
            )
        }

        val calls = mutableListOf<McpCallEvidence>()
        val search = mcp.buscarFuentes(task.query)
        calls += McpCallEvidence(search.tool, search.paramsSummary, search.mode, search.resultSummary, now)

        val obtained = mutableListOf<com.xaugustx.ai.data.BogotaSource>()
        for (hit in search.sources.take(2)) {
            val got = mcp.obtenerFuente(hit.id)
            calls += McpCallEvidence(got.tool, got.paramsSummary, got.mode, got.resultSummary, now)
            got.source?.let { obtained += it }
        }
        val usedIds = obtained.map { it.id }
        val checklist = obtained.flatMap { it.checklist }.distinct()
        val primary = obtained.firstOrNull()
        val reminder = primary?.let { "Recordatorio en la app: ${it.nextStep}" } ?: ""

        if (task.sendToOracle && oracleInferenceEndpoint.isNullOrBlank()) {
            return task.copy(
                status = TaskStatus.PENDING_NODE.name,
                route = TaskRoute.ORACLE.name,
                governorReason = decision.reason,
                answer = PENDING_NODE_REASON,
                answerKind = "pendiente-de-nodo",
                checklist = checklist,
                nextStep = primary?.nextStep ?: "",
                citedSourceIds = usedIds,
                validatorVerdict = "NO APLICA",
                validatorReason = "Respuesta pendiente de nodo: no se presenta como hecho ni se valida como verificada.",
                revisionNote = "Sin revision de generacion: la tarea ORACLE no genero respuesta local; solo se consultaron las fuentes registradas.",
                mcpCalls = calls,
                reminderText = reminder,
                reminderCreated = primary != null,
                updatedMs = now,
            )
        }

        if (obtained.isEmpty()) {
            val answer = "No encontre una fuente oficial en el registro para esta consulta. " +
                "Prueba con terminos del tramite (por ejemplo: sisben, encuesta, cade)."
            val v = SourceValidator.validate(answer, usedIds)
            return task.copy(
                status = TaskStatus.DONE.name,
                route = TaskRoute.LOCAL.name,
                governorReason = decision.reason,
                answer = answer,
                answerKind = "sin-fuentes",
                checklist = emptyList(),
                nextStep = "Reformular la consulta con el nombre del tramite o entidad.",
                citedSourceIds = emptyList(),
                validatorVerdict = if (v.verified) "VERIFICADO" else "NO VERIFICADO",
                validatorReason = v.reason,
                revisionNote = "Sin fuentes del registro: no se inventa respuesta.",
                mcpCalls = calls,
                reminderText = "",
                reminderCreated = false,
                updatedMs = now,
            )
        }

        val llmText: String? = if (decision.canRunLocalLlm && localLlm != null && !task.sendToOracle) {
            runCatching { localLlm(buildLlmPrompt(task.query, obtained)) }.getOrNull()
        } else null

        val (answer, kind, revisionNote) = if (!llmText.isNullOrBlank()) {
            val cites = SourceValidator.extractCitations(llmText)
            val missingCites = usedIds.filter { it !in cites }
            if (missingCites.isNotEmpty()) {
                val appended = llmText.trim() + "\n\nFuentes: " +
                    missingCites.joinToString(" ") { SourceValidator.citationFor(it) }
                Triple(
                    appended, "llm-local",
                    "Revision aplicada: la salida del LLM no citaba todas las fuentes usadas; " +
                        "se anexaron las citas del registro [${missingCites.joinToString(", ")}] antes de validar.",
                )
            } else {
                Triple(llmText.trim(), "llm-local", "Sin revision necesaria: la respuesta ya citaba las fuentes usadas.")
            }
        } else {
            Triple(buildTemplateAnswer(task.query, obtained), "plantilla-offline",
                "Plantilla offline determinista organizada desde el registro de fuentes (sin generacion IA): ${decision.reason}")
        }

        val validation = SourceValidator.validate(answer, usedIds)
        return task.copy(
            status = TaskStatus.DONE.name,
            route = TaskRoute.LOCAL.name,
            governorReason = decision.reason,
            answer = answer,
            answerKind = kind,
            checklist = checklist,
            nextStep = primary?.nextStep ?: "",
            citedSourceIds = usedIds,
            validatorVerdict = if (validation.verified) "VERIFICADO" else "NO VERIFICADO",
            validatorReason = validation.reason,
            revisionNote = revisionNote,
            mcpCalls = calls,
            reminderText = reminder,
            reminderCreated = primary != null,
            updatedMs = now,
        )
    }

    fun buildLlmPrompt(query: String, sources: List<com.xaugustx.ai.data.BogotaSource>): String {
        val sb = StringBuilder()
        sb.append("Responde en espanol organizando SOLO la informacion de las fuentes siguientes. ")
            .append("Cita cada afirmacion con el formato [id · verif. fecha]. ")
            .append("Si algo no esta en las fuentes, dilo y no lo inventes.\n\n")
            .append("Consulta: ").append(query).append("\n\n")
        for (s in sources) {
            sb.append("FUENTE ").append(SourceValidator.citationFor(s.id)).append(" — ")
                .append(s.title).append(" (").append(s.entity).append(")\n")
                .append(s.summary).append("\nDocumentos/pasos segun la fuente:\n")
            s.checklist.forEach { sb.append("- ").append(it).append("\n") }
            sb.append("Siguiente paso segun la fuente: ").append(s.nextStep).append("\n\n")
        }
        return sb.toString()
    }

    fun buildTemplateAnswer(query: String, sources: List<com.xaugustx.ai.data.BogotaSource>): String {
        val sb = StringBuilder()
        sb.append("Con base en el registro de fuentes oficiales de Bogota:\n")
        for (s in sources) {
            sb.append("\n").append(s.title).append(" — ").append(s.entity)
                .append(" ").append(SourceValidator.citationFor(s.id)).append("\n")
                .append(s.summary).append("\nDocumentos y pasos:\n")
            s.checklist.forEach { item ->
                sb.append("- ").append(item).append(" ").append(SourceValidator.citationFor(s.id)).append("\n")
            }
            sb.append("Siguiente paso verificable: ").append(s.nextStep)
                .append(" ").append(SourceValidator.citationFor(s.id)).append("\n")
        }
        sb.append("\nConsulta registrada: \"").append(query.take(200)).append("\"")
        sb.append("\nFuentes: ").append(sources.joinToString(" ") { SourceValidator.citationFor(it.id) })
        sb.append(" (registro verificado el ").append(BogotaSources.VERIFIED_DATE).append(").")
        return sb.toString()
    }
}
