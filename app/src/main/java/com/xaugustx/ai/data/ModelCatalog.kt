package com.xaugustx.ai.data

/**
 * Catalogo de modelos candidatos.
 *
 * Fuentes fijadas: SOLO repositorios GGUF oficiales de la organizacion Qwen en
 * Hugging Face. Los SHA-256 son el `X-Linked-ETag` (OID LFS) devuelto por
 * `https://huggingface.co/<repo>/resolve/main/<archivo>` en una peticion HEAD
 * de verificacion (2026-12-11, sin descargar el modelo). La app vuelve a
 * calcular el SHA-256 del archivo descargado y lo compara antes de usarlo.
 *
 * Entradas no ofrecidas: evaluadas y descartadas como descarga remota en esta
 * version (ver `notOfferedReason`). No se inventan URLs para ellas: solo se
 * pueden importar localmente por SAF si el propietario aporta el .gguf.
 */
data class CatalogFile(
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
)

data class CatalogEntry(
    val id: String,
    val displayName: String,
    val family: String,
    val paramsLabel: String,
    val repo: String,
    val repoCommit: String,
    val license: String,
    val recommendedMinRamGb: Double,
    val quantLabel: String,
    val files: List<CatalogFile>,
    val downloadable: Boolean,
    val notOfferedReason: String? = null,
    val notes: String = "",
) {
    val totalSizeBytes: Long get() = files.sumOf { it.sizeBytes }
    val primaryFileName: String get() = files.firstOrNull()?.fileName ?: ""
}

object ModelCatalog {

    private fun qwenResolve(repo: String, file: String) =
        "https://huggingface.co/$repo/resolve/main/$file"

    val entries: List<CatalogEntry> = listOf(
        CatalogEntry(
            id = "qwen3-4b-q4_k_m",
            displayName = "Qwen3 4B (Q4_K_M)",
            family = "Qwen",
            paramsLabel = "4B",
            repo = "Qwen/Qwen3-4B-GGUF",
            repoCommit = "bc640142c66e1fdd12af0bd68f40445458f3869b",
            license = "Apache-2.0",
            recommendedMinRamGb = 6.0,
            quantLabel = "Q4_K_M",
            files = listOf(
                CatalogFile(
                    fileName = "Qwen3-4B-Q4_K_M.gguf",
                    url = qwenResolve("Qwen/Qwen3-4B-GGUF", "Qwen3-4B-Q4_K_M.gguf"),
                    sizeBytes = 2_497_280_256L,
                    sha256 = "7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5",
                )
            ),
            downloadable = true,
            notes = "Modelo inicial recomendado: el mas ligero de los candidatos " +
                "grandes del propietario. Un solo archivo GGUF, chat template " +
                "ChatML de Qwen3, licencia Apache-2.0. El id. de Ollama " +
                "`qwen3:4b` (2,5 GB) corresponde a esta misma clase de cuantizacion."
        ),
        CatalogEntry(
            id = "qwen3-4b-q5_k_m",
            displayName = "Qwen3 4B (Q5_K_M)",
            family = "Qwen",
            paramsLabel = "4B",
            repo = "Qwen/Qwen3-4B-GGUF",
            repoCommit = "bc640142c66e1fdd12af0bd68f40445458f3869b",
            license = "Apache-2.0",
            recommendedMinRamGb = 8.0,
            quantLabel = "Q5_K_M",
            files = listOf(
                CatalogFile(
                    fileName = "Qwen3-4B-Q5_K_M.gguf",
                    url = qwenResolve("Qwen/Qwen3-4B-GGUF", "Qwen3-4B-Q5_K_M.gguf"),
                    sizeBytes = 2_889_513_184L,
                    sha256 = "aca596860e8cb40af6539e3f2ea40df305f42515deac56d49c08d39a02e6533f",
                )
            ),
            downloadable = true,
            notes = "Mismo modelo con mas calidad por byte; exige mas RAM."
        ),
        CatalogEntry(
            id = "qwen3-4b-q8_0",
            displayName = "Qwen3 4B (Q8_0)",
            family = "Qwen",
            paramsLabel = "4B",
            repo = "Qwen/Qwen3-4B-GGUF",
            repoCommit = "bc640142c66e1fdd12af0bd68f40445458f3869b",
            license = "Apache-2.0",
            recommendedMinRamGb = 8.0,
            quantLabel = "Q8_0",
            files = listOf(
                CatalogFile(
                    fileName = "Qwen3-4B-Q8_0.gguf",
                    url = qwenResolve("Qwen/Qwen3-4B-GGUF", "Qwen3-4B-Q8_0.gguf"),
                    sizeBytes = 4_280_404_704L,
                    sha256 = "8c2f07f26af9747e41988551106f149b03eb9b5cb6df636027b6bf6278473300",
                )
            ),
            downloadable = true,
            notes = "Casi sin perdida frente a FP16, pero 4,3 GB: reservado a " +
                "dispositivos con >=8 GB de RAM y espacio de sobra."
        ),
        CatalogEntry(
            id = "qwen2.5-7b-q4_k_m",
            displayName = "Qwen2.5 7B Instruct (Q4_K_M, 2 partes)",
            family = "Qwen",
            paramsLabel = "7B",
            repo = "Qwen/Qwen2.5-7B-Instruct-GGUF",
            repoCommit = "bb5d59e06d9551d752d08b292a50eb208b07ab1f",
            license = "Apache-2.0",
            recommendedMinRamGb = 8.0,
            quantLabel = "Q4_K_M",
            files = listOf(
                CatalogFile(
                    fileName = "qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf",
                    url = qwenResolve(
                        "Qwen/Qwen2.5-7B-Instruct-GGUF",
                        "qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf"
                    ),
                    sizeBytes = 3_993_201_344L,
                    sha256 = "dfce12e3862a5283ccfb88221b48480e58745165de856439950d0f22590580db",
                ),
                CatalogFile(
                    fileName = "qwen2.5-7b-instruct-q4_k_m-00002-of-00002.gguf",
                    url = qwenResolve(
                        "Qwen/Qwen2.5-7B-Instruct-GGUF",
                        "qwen2.5-7b-instruct-q4_k_m-00002-of-00002.gguf"
                    ),
                    sizeBytes = 689_872_288L,
                    sha256 = "539cf93f78e887edea1c04e2d7d8cdaca9d01dae9c9025bcb8accbe29df3d72a",
                )
            ),
            downloadable = true,
            notes = "Corresponde al `qwen2.5:7b` de Ollama del propietario (4,7 GB). " +
                "GGUF dividido en 2 archivos: llama.cpp carga la primera parte " +
                "si ambas estan en la misma carpeta. Verificar SHA de CADA parte."
        ),
        CatalogEntry(
            id = "qwen2.5-3b-q4_k_m",
            displayName = "Qwen2.5 3B Instruct (Q4_K_M)",
            family = "Qwen",
            paramsLabel = "3B",
            repo = "Qwen/Qwen2.5-3B-Instruct-GGUF",
            repoCommit = "7dabda4d13d513e3e842b20f0d435c732f172cbe",
            license = "Qwen (segun tarjeta del repo: other)",
            recommendedMinRamGb = 4.0,
            quantLabel = "Q4_K_M",
            files = listOf(
                CatalogFile(
                    fileName = "qwen2.5-3b-instruct-q4_k_m.gguf",
                    url = qwenResolve(
                        "Qwen/Qwen2.5-3B-Instruct-GGUF",
                        "qwen2.5-3b-instruct-q4_k_m.gguf"
                    ),
                    sizeBytes = 2_104_932_768L,
                    sha256 = "626b4a6678b86442240e33df819e00132d3ba7dddfe1cdc4fbb18e0a9615c62d",
                )
            ),
            downloadable = true,
            notes = "Alternativa mas pequena que Qwen3-4B para RAM limitada."
        ),
        CatalogEntry(
            id = "qwen2.5-1.5b-q4_k_m",
            displayName = "Qwen2.5 1.5B Instruct (Q4_K_M)",
            family = "Qwen",
            paramsLabel = "1.5B",
            repo = "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
            repoCommit = "91cad51170dc346986eccefdc2dd33a9da36ead9",
            license = "Apache-2.0",
            recommendedMinRamGb = 3.0,
            quantLabel = "Q4_K_M",
            files = listOf(
                CatalogFile(
                    fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
                    url = qwenResolve(
                        "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
                        "qwen2.5-1.5b-instruct-q4_k_m.gguf"
                    ),
                    sizeBytes = 1_117_320_736L,
                    sha256 = "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e",
                )
            ),
            downloadable = true,
            notes = "El mas ligero del catalogo Qwen: util para probar el flujo " +
                "completo descarga->verificacion->inferencia en gama baja."
        ),
        // ---- Evaluados del catalogo del propietario (ollama list), NO ofrecidos como descarga ----
        CatalogEntry(
            id = "deepseek-r1-8b-evaluado",
            displayName = "DeepSeek R1 8B (catalogo Ollama del propietario)",
            family = "DeepSeek",
            paramsLabel = "8B (Ollama)",
            repo = "deepseek-ai/DeepSeek-R1-Distill-Qwen-7B (comprobado)",
            repoCommit = "",
            license = "MIT (segun tarjeta)",
            recommendedMinRamGb = 8.0,
            quantLabel = "GGUF no publicado en ese repo",
            files = emptyList(),
            downloadable = false,
            notOfferedReason = "El repo oficial comprobado " +
                "(deepseek-ai/DeepSeek-R1-Distill-Qwen-7B) no contiene archivos " +
                ".gguf en su listado de Hugging Face, y el tamano Ollama " +
                "(5,2 GB) no identifica un archivo GGUF oficial concreto. " +
                "No se inventa una fuente de terceros: solo importacion local " +
                "por SAF si el propietario aporta un .gguf verificado.",
            notes = "Aunque existiera, 7-8B Q4 exige tipicamente >=8 GB de RAM."
        ),
        CatalogEntry(
            id = "gemma-2b-evaluado",
            displayName = "Gemma 2B (catalogo Ollama del propietario)",
            family = "Google Gemma",
            paramsLabel = "2B (Ollama)",
            repo = "google/gemma-2-2b-it (comprobado)",
            repoCommit = "",
            license = "Gemma Terms (repo con acceso manual/gated)",
            recommendedMinRamGb = 4.0,
            quantLabel = "GGUF no publicado en ese repo",
            files = emptyList(),
            downloadable = false,
            notOfferedReason = "El repo oficial google/gemma-2-2b-it es de acceso " +
                "manual (gated) y no publica .gguf; requiere aceptar condiciones " +
                "y token. Sin eso no hay descarga oficial fijable. Solo " +
                "importacion local por SAF de un .gguf aportado por el propietario.",
            notes = "El `gemma:2b` de Ollama (1,7 GB) no es una fuente fijable " +
                "para esta app sin autorizacion/condiciones de Google."
        ),
        CatalogEntry(
            id = "mi_amigo-evaluado",
            displayName = "mi_amigo:latest (personalizado del propietario)",
            family = "Personalizado",
            paramsLabel = "Desconocido (4,7 GB en Ollama)",
            repo = "",
            repoCommit = "",
            license = "Desconocida",
            recommendedMinRamGb = 8.0,
            quantLabel = "Desconocida",
            files = emptyList(),
            downloadable = false,
            notOfferedReason = "Modelo personalizado sin repositorio ni licencia " +
                "publicos identificables. Procedencia no verificable: no se " +
                "ofrece descarga. Solo cabe importarlo localmente por SAF si " +
                "el propietario dispone del .gguf (la app calcula su SHA-256 " +
                "y lo registra, pero no puede certificar su origen).",
            notes = ""
        ),
    )

    fun byId(id: String): CatalogEntry? = entries.firstOrNull { it.id == id }

    /** Hosts HTTPS permitidos para descargas del catalogo (incl. CDN de HF). */
    val allowedDownloadHosts = setOf(
        "huggingface.co",
        "cdn-lfs.huggingface.co",
        "cdn-lfs-us-1.huggingface.co",
        "us.aws.cdn.hf.co",
        "eu.aws.cdn.hf.co",
    )
}
