package com.xaugustx.ai.engine

import java.io.File

/**
 * Motor llama.cpp real via JNI/NDK (`.so` = libxaugustx_llama.so, ver
 * app/src/main/cpp/xaugustx_jni.cpp y CMakeLists.txt).
 *
 * Si la libreria nativa no cargo (p. ej. ABI no soportada), [isAvailable] es
 * false con el motivo exacto capturado de System.loadLibrary, y toda
 * generacion falla con error: nunca se simulan respuestas.
 */
class LlamaCppEngine : InferenceEngine {

    override val id: String = "llama.cpp"
    override val displayName: String = "llama.cpp (GGUF, JNI/NDK)"

    private val nativeLoadError: String? = try {
        System.loadLibrary("xaugustx_llama")
        null
    } catch (t: Throwable) {
        t.message ?: t.toString()
    }

    override val isAvailable: Boolean = nativeLoadError == null
    override val unavailableReason: String? =
        nativeLoadError?.let { "No se pudo cargar libxaugustx_llama.so: $it" }

    @Volatile
    override var isModelLoaded: Boolean = false
        private set

    @Volatile
    override var loadedModelName: String? = null
        private set

    @Synchronized
    override fun loadModel(modelFile: File, contextSize: Int, threads: Int): LoadResult {
        if (!isAvailable) return LoadResult.Error(unavailableReason ?: "Motor nativo no disponible")
        unloadModelInternal()
        val ctx = contextSize.coerceIn(512, 16384)
        val thr = if (threads > 0) threads else Runtime.getRuntime().availableProcessors().coerceIn(1, 8)
        val rc = nativeLoadModel(modelFile.absolutePath, ctx, thr)
        if (rc != 0) {
            isModelLoaded = false
            loadedModelName = null
            return LoadResult.Error(
                "llama.cpp no pudo cargar ${modelFile.name} (rc=$rc). " +
                    "Revisa compatibilidad RAM/ABI y que el .gguf no este corrupto " +
                    "(si vino del catalogo, verifica su SHA-256 en Biblioteca)."
            )
        }
        isModelLoaded = true
        loadedModelName = modelFile.name
        return LoadResult.Ok
    }

    @Synchronized
    override fun unloadModel() {
        unloadModelInternal()
        isModelLoaded = false
        loadedModelName = null
    }

    private fun unloadModelInternal() {
        if (isAvailable && isModelLoaded) {
            try {
                nativeUnloadModel()
            } catch (_: Throwable) {
            }
        }
    }

    override fun generate(
        prompt: String,
        maxNewTokens: Int,
        temperature: Float,
        onToken: (String) -> Unit,
    ): String {
        if (!isAvailable) throw IllegalStateException(unavailableReason ?: "Motor nativo no disponible")
        if (!isModelLoaded) throw IllegalStateException("Ningun modelo cargado en llama.cpp")
        val cb = object : TokenCallback {
            override fun onToken(text: String) {
                onToken(text)
            }
        }
        return nativeGenerate(prompt, maxNewTokens.coerceIn(1, 8192), temperature.toDouble(), cb)
            ?: throw IllegalStateException("llama.cpp devolvio null durante la generacion")
    }

    override fun stopGeneration() {
        if (isAvailable) {
            try {
                nativeStop()
            } catch (_: Throwable) {
            }
        }
    }

    // ---- JNI (implementado en xaugustx_jni.cpp) ----
    private external fun nativeLoadModel(path: String, nCtx: Int, nThreads: Int): Int
    private external fun nativeUnloadModel()
    private external fun nativeGenerate(
        prompt: String,
        maxNewTokens: Int,
        temperature: Double,
        callback: TokenCallback,
    ): String?
    private external fun nativeStop()

    interface TokenCallback {
        fun onToken(text: String)
    }

    companion object {
        /** Version de llama.cpp fijada en el build (ver third_party/README). */
        const val LLAMA_CPP_VERSION: String = "v1.1.1 (commit 1579b02545274244eb159d204218d8dfab37baf0)"
    }
}
