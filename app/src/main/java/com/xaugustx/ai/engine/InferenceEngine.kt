package com.xaugustx.ai.engine

import java.io.File

/** Resultado de carga de un modelo en un motor concreto. */
sealed class LoadResult {
    data object Ok : LoadResult()
    data class Error(val message: String) : LoadResult()
}

/**
 * Interfaz comun de inferencia local.
 *
 * Contrato de honestidad: ninguna implementacion puede simular respuestas.
 * Si el motor no esta disponible o el modelo no cargo, [generate] debe fallar
 * con un error claro y la UI debe mostrarlo (nunca texto inventado).
 *
 * [prompt] llega ya formateado por la capa de chat (ChatML de Qwen); el motor
 * tokeniza, decodifica y devuelve tokens en streaming via [onToken]
 * (bloqueante: llamar fuera del hilo principal).
 */
interface InferenceEngine {
    val id: String
    val displayName: String
    val isAvailable: Boolean

    /** Motivo exacto si no esta disponible (para la UI de Privacidad/Estado). */
    val unavailableReason: String?

    val isModelLoaded: Boolean
    val loadedModelName: String?

    fun loadModel(modelFile: File, contextSize: Int, threads: Int): LoadResult

    fun unloadModel()

    /** Genera hasta [maxNewTokens]; invoca [onToken] por fragmento. Devuelve el texto completo. */
    fun generate(
        prompt: String,
        maxNewTokens: Int,
        temperature: Float,
        onToken: (String) -> Unit,
    ): String

    fun stopGeneration()
}
