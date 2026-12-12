package com.xaugustx.ai.data

import java.io.File
import java.security.MessageDigest

/** SHA-256 en streaming (sin cargar el archivo entero en memoria). */
object Sha256 {
    fun ofFile(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun isHex64(s: String): Boolean =
        s.length == 64 && s.all { it in '0'..'9' || it in 'a'..'f' }
}

enum class CompatibilityLevel { OK, WARNING, BLOCKED }

data class CompatibilityVerdict(
    val level: CompatibilityLevel,
    val message: String,
    val estimatedRamBytes: Long,
    val recommendedQuantHint: String,
)

/**
 * Evaluacion de compatibilidad ANTES de descargar/cargar. Logica pura
 * (sin Android) para poder testearla en JVM.
 *
 * Estimacion conservadora: pesos (tamano del .gguf) + sobrecoste de runtime
 * y cache KV (~35 % del tamano de pesos, acotado). No promete rendimiento:
 * solo impide cargas imposibles con un mensaje claro.
 */
object CompatibilityEvaluator {

    fun estimateRamBytes(modelSizeBytes: Long, contextSize: Int = 2048): Long {
        val weights = modelSizeBytes
        val overhead = (modelSizeBytes * 0.20).toLong()
        // KV aproximado: escala con el contexto; cota simple y conservadora.
        val kv = (contextSize.toLong() * 256L * 1024L).coerceAtMost(600L * 1024 * 1024)
        return weights + overhead + kv
    }

    fun evaluateLoad(
        modelSizeBytes: Long,
        totalRamBytes: Long,
        availableRamBytes: Long,
        contextSize: Int = 2048,
    ): CompatibilityVerdict {
        val est = estimateRamBytes(modelSizeBytes, contextSize)
        return when {
            totalRamBytes <= 0L ->
                CompatibilityVerdict(
                    CompatibilityLevel.BLOCKED,
                    "No se pudo leer la RAM total del dispositivo; no se carga el modelo por seguridad.",
                    est, recommendedQuant(modelSizeBytes)
                )
            est > totalRamBytes ->
                CompatibilityVerdict(
                    CompatibilityLevel.BLOCKED,
                    "Modelo imposible en este dispositivo: necesita ~${formatGb(est)} de RAM " +
                        "estimada y el dispositivo tiene ${formatGb(totalRamBytes)} en total. " +
                        "Elige una cuantizacion menor (Q4_K_M) o un modelo mas pequeno.",
                    est, recommendedQuant(modelSizeBytes)
                )
            availableRamBytes in 1..est ->
                CompatibilityVerdict(
                    CompatibilityLevel.WARNING,
                    "Riesgo de falta de memoria: estimado ~${formatGb(est)}, " +
                        "disponible ahora ~${formatGb(availableRamBytes)}. " +
                        "Cierra otras apps o reduce el contexto en Configuracion.",
                    est, recommendedQuant(modelSizeBytes)
                )
            else ->
                CompatibilityVerdict(
                    CompatibilityLevel.OK,
                    "Compatible: estimado ~${formatGb(est)} de RAM frente a " +
                        "${formatGb(totalRamBytes)} totales (${formatGb(availableRamBytes)} disponibles).",
                    est, recommendedQuant(modelSizeBytes)
                )
        }
    }

    fun evaluateDownload(
        neededBytes: Long,
        freeStorageBytes: Long,
    ): CompatibilityVerdict {
        val withMargin = neededBytes + 100L * 1024 * 1024
        return if (freeStorageBytes < withMargin) {
            CompatibilityVerdict(
                CompatibilityLevel.BLOCKED,
                "Espacio insuficiente: descarga ~${formatGb(neededBytes)} (+100 MB de margen) " +
                    "y hay ${formatGb(freeStorageBytes)} libres. Libera espacio o elige otro modelo.",
                neededBytes, ""
            )
        } else {
            CompatibilityVerdict(
                CompatibilityLevel.OK,
                "Espacio suficiente: ~${formatGb(neededBytes)} necesarios, " +
                    "${formatGb(freeStorageBytes)} libres.",
                neededBytes, ""
            )
        }
    }

    /** Sugerencia de cuantizacion segun RAM total (sin prometer rendimiento). */
    fun recommendedQuant(modelSizeBytes: Long): String {
        val gb = modelSizeBytes / (1024.0 * 1024 * 1024)
        return when {
            gb <= 1.5 -> "Q4_K_M o Q5_K_M si hay >=4 GB de RAM"
            gb <= 3.0 -> "Q4_K_M (equilibrio tamano/calidad)"
            else -> "Q4_K_M; Q8_0 solo con >=8 GB de RAM"
        }
    }

    fun formatGb(bytes: Long): String = "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    fun formatMb(bytes: Long): String = "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
