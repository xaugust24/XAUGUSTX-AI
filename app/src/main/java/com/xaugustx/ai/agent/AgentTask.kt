package com.xaugustx.ai.agent

import java.util.UUID

/**
 * Tarea de la cola persistente del Agente-Oracle (item 30).
 * Ruta explicita por tarea: LOCAL (defecto) u ORACLE (solo si el usuario
 * activa el interruptor de esa tarea; por defecto OFF, nada sale del
 * telefono). La evidencia MCP y la validacion de citas viajan con la tarea.
 */
enum class TaskStatus(val label: String) {
    QUEUED("En cola"),
    RUNNING("Procesando"),
    DONE("Completada"),
    DEFERRED("Diferida (governor)"),
    PENDING_NODE("Pendiente-de-nodo"),
    FAILED("Fallida"),
}

enum class TaskRoute(val label: String) {
    LOCAL("LOCAL"),
    ORACLE("ORACLE"),
}

data class McpCallEvidence(
    val tool: String,
    /** Resumen de parametros (sin secretos; la consulta del usuario es del propio usuario). */
    val paramsSummary: String,
    /** "embebido" (registro local offline) | "http-remoto" (endpoint configurado). */
    val mode: String,
    val resultSummary: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class AgentTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val query: String,
    val isDemo: Boolean = false,
    /** Interruptor por tarea: solo true si el usuario lo activo para ESTA tarea. */
    val sendToOracle: Boolean = false,
    val route: String = TaskRoute.LOCAL.name,
    val status: String = TaskStatus.QUEUED.name,
    val createdMs: Long = System.currentTimeMillis(),
    val updatedMs: Long = System.currentTimeMillis(),
    val governorReason: String = "",
    val answer: String = "",
    /** Aporte/revision de la IA o plantilla: "llm-local" | "plantilla-offline" | "pendiente-de-nodo". */
    val answerKind: String = "",
    val checklist: List<String> = emptyList(),
    val nextStep: String = "",
    val citedSourceIds: List<String> = emptyList(),
    val validatorVerdict: String = "",
    val validatorReason: String = "",
    val revisionNote: String = "",
    val mcpCalls: List<McpCallEvidence> = emptyList(),
    val reminderText: String = "",
    /** true si ya se creo el recordatorio local en la app (files/agent_reminders.json). */
    val reminderCreated: Boolean = false,
) {
    val taskStatus: TaskStatus get() = runCatching { TaskStatus.valueOf(status) }.getOrDefault(TaskStatus.QUEUED)
    val isFinished: Boolean get() = status in setOf(TaskStatus.DONE.name, TaskStatus.PENDING_NODE.name, TaskStatus.FAILED.name)
}

data class AgentReminder(
    val id: String = UUID.randomUUID().toString(),
    val taskId: String,
    val text: String,
    val createdMs: Long = System.currentTimeMillis(),
)
