package com.xaugustx.ai.agent

import com.xaugustx.ai.data.CompatibilityEvaluator

/**
 * Governor honesto de la cola del Agente-Oracle (item 30). Logica pura:
 * decide con RAM simulada/real si una tarea puede usar el LLM local ya
 * cargado, debe usar la plantilla offline ligera desde fuentes, o debe
 * diferirse. NUNCA fuerza concurrencia: la cola se procesa en serie, una
 * tarea a la vez, y cada decision queda explicada en texto para la UI.
 */
data class GovernorInput(
    val freeRamBytes: Long,
    val totalRamBytes: Long,
    /** Tamanio del .gguf cargado, o 0 si no hay modelo cargado. */
    val modelSizeBytes: Long = 0L,
    val modelLoaded: Boolean = false,
    val batteryPercent: Int? = null,
    /** Etiqueta termica del sistema ("none", "light", "moderate", "severe", ...). */
    val thermalStatus: String = "desconocida",
    val pendingCount: Int = 0,
)

data class GovernorDecision(
    val estimatedRamBytes: Long,
    val canRunLocalLlm: Boolean,
    val canRunOfflineTemplate: Boolean,
    val defer: Boolean,
    val reason: String,
)

object AgentGovernor {

    /** Minimo de RAM libre para la plantilla offline (decenas de MB bastan). */
    const val MIN_FREE_FOR_TEMPLATE_BYTES: Long = 256L * 1024 * 1024

    private val THERMAL_BLOCKING = setOf("moderate", "severe", "critical", "emergency", "shutdown")

    fun decide(input: GovernorInput): GovernorDecision {
        val estLlm = if (input.modelSizeBytes > 0) {
            CompatibilityEvaluator.estimateRamBytes(input.modelSizeBytes, 2048)
        } else {
            0L
        }
        val estTemplate = 32L * 1024 * 1024
        val thermal = input.thermalStatus.lowercase()
        val thermalHot = THERMAL_BLOCKING.any { thermal.contains(it) }
        val batteryLow = input.batteryPercent != null && input.batteryPercent < 15

        if (thermalHot) {
            return GovernorDecision(
                estimatedRamBytes = estLlm,
                canRunLocalLlm = false,
                canRunOfflineTemplate = false,
                defer = true,
                reason = "Estado termico '${input.thermalStatus}': se difiere la tarea para proteger el equipo gama baja (sin forzar concurrencia).",
            )
        }
        if (input.freeRamBytes < MIN_FREE_FOR_TEMPLATE_BYTES) {
            return GovernorDecision(
                estimatedRamBytes = estLlm,
                canRunLocalLlm = false,
                canRunOfflineTemplate = false,
                defer = true,
                reason = "RAM libre muy baja (~${CompatibilityEvaluator.formatMb(input.freeRamBytes)}; " +
                    "minimo ${CompatibilityEvaluator.formatMb(MIN_FREE_FOR_TEMPLATE_BYTES)}): la tarea queda en cola, en serie, hasta que haya margen.",
            )
        }
        if (batteryLow) {
            return GovernorDecision(
                estimatedRamBytes = estLlm,
                canRunLocalLlm = false,
                canRunOfflineTemplate = true,
                defer = false,
                reason = "Bateria baja (${input.batteryPercent}%): no se carga el LLM local; se usa la plantilla offline ligera desde fuentes (sin red).",
            )
        }
        val canLlm = input.modelLoaded && input.modelSizeBytes > 0 && input.freeRamBytes >= estLlm
        return if (canLlm) {
            GovernorDecision(
                estLlm, canRunLocalLlm = true, canRunOfflineTemplate = true, defer = false,
                reason = "RAM libre ~${CompatibilityEvaluator.formatGb(input.freeRamBytes)} >= estimado LLM " +
                    "~${CompatibilityEvaluator.formatGb(estLlm)}: puede correr el modelo local ya cargado, en serie (1 tarea a la vez).",
            )
        } else if (input.modelLoaded && input.modelSizeBytes > 0) {
            GovernorDecision(
                estLlm, canRunLocalLlm = false, canRunOfflineTemplate = true, defer = false,
                reason = "RAM libre ~${CompatibilityEvaluator.formatGb(input.freeRamBytes)} < estimado LLM " +
                    "~${CompatibilityEvaluator.formatGb(estLlm)}: no se fuerza la inferencia local; se organiza la respuesta con la plantilla offline desde fuentes.",
            )
        } else {
            GovernorDecision(
                estTemplate, canRunLocalLlm = false, canRunOfflineTemplate = true, defer = false,
                reason = "Sin modelo local cargado: el coordinador gama baja no carga IA pesada; usa la plantilla offline ligera desde el registro de fuentes (sin red).",
            )
        }
    }
}
