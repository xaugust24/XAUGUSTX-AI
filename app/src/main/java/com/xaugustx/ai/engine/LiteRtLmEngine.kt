package com.xaugustx.ai.engine

import java.io.File

/**
 * LiteRT-LM: NO integrado en esta version.
 *
 * Existe la interfaz y la entrada en la UI como pendiente explicito, pero no
 * hay ruta verificada y compatible (runtime + artefactos .litertlm firmados y
 * reproducibles en esta maquina) para afirmar inferencia real con LiteRT-LM.
 * Por eso [isAvailable] es false y [generate] lanza un error claro: jamas
 * produce respuestas simuladas.
 */
class LiteRtLmEngine : InferenceEngine {
    override val id: String = "litert-lm"
    override val displayName: String = "LiteRT-LM (pendiente, no integrado)"
    override val isAvailable: Boolean = false
    override val unavailableReason: String =
        "LiteRT-LM no esta integrado: sin artefactos verificables compatibles en esta " +
            "version. Usar el motor llama.cpp GGUF. (Pendiente explicito del informe.)"
    override val isModelLoaded: Boolean = false
    override val loadedModelName: String? = null

    override fun loadModel(modelFile: File, contextSize: Int, threads: Int): LoadResult =
        LoadResult.Error(unavailableReason)

    override fun unloadModel() {}

    override fun generate(
        prompt: String,
        maxNewTokens: Int,
        temperature: Float,
        onToken: (String) -> Unit,
    ): String = throw IllegalStateException("Motor LiteRT-LM no disponible: $unavailableReason")

    override fun stopGeneration() {}
}
