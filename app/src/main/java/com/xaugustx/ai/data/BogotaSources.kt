package com.xaugustx.ai.data

import java.text.Normalizer

/**
 * Registro de fuentes oficiales de Bogota para el Agente-Oracle (item 30).
 *
 * Cada URL se verifico POR RED en esta corrida el 2026-12-12 (HTTP 200,
 * dominios .gov.co oficiales): nada de URLs inventadas. El mismo registro
 * existe en `mcp/fuentes_bogota.json` (servidor MCP Python stdio del repo);
 * este objeto Kotlin es su espejo embebido para que el flujo en el telefono
 * funcione offline. Logica pura: testeable en JVM sin Android ni red.
 */
data class BogotaSource(
    val id: String,
    val title: String,
    val entity: String,
    val url: String,
    /** Fecha de publicacion/actualizacion visible en la pagina (si consta). */
    val publishedDate: String,
    /** Fecha en que se verifico la URL por red en esta corrida. */
    val verifiedDate: String,
    val summary: String,
    /** Checklist de documentos/pasos TAL COMO consta en la fuente. */
    val checklist: List<String>,
    val nextStep: String,
    val keywords: List<String>,
)

object BogotaSources {

    const val VERIFIED_DATE: String = "2026-12-12"

    val all: List<BogotaSource> = listOf(
        BogotaSource(
            id = "sisben-sdp-metodologia-4",
            title = "Sisben Metodologia IV",
            entity = "Secretaria Distrital de Planeacion (SDP), Alcaldia de Bogota",
            url = "https://www.sdp.gov.co/gestion-estudios-estrategicos/sisben/metodologia-4",
            publishedDate = "sin fecha visible en la pagina",
            verifiedDate = VERIFIED_DATE,
            summary = "La SDP coordina en Bogota los operativos de encuesta Sisbén IV, " +
                "conforma y actualiza la base y la remite al DNP. La solicitud de primera " +
                "vez puede registrarse en linea o en la Red CADE; estar registrado exige " +
                "la visita donde se aplica la encuesta.",
            checklist = listOf(
                "Documento de identidad vigente de todos los integrantes del hogar (en presencial: fisico del jefe de hogar y copias legibles de los demas).",
                "Copia de un recibo de servicio publico de luz o agua para validar la direccion de la vivienda.",
                "Datos de contacto: correo electronico y telefonos.",
                "Solicitud virtual de primera vez en sisbensol.sdp.gov.co, o presencial en un punto de la Red CADE.",
                "La unica manera de estar registrado es la visita en la que se aplica la encuesta.",
            ),
            nextStep = "Registrar la solicitud (virtual en sisbensol.sdp.gov.co o presencial en Red CADE) y esperar la visita donde se aplica la encuesta.",
            keywords = listOf("sisben", "encuesta", "planeacion", "sdp", "cade", "hogar", "clasificacion", "subsidio"),
        ),
        BogotaSource(
            id = "sisben-bogota-2025-salud",
            title = "Solicita tu encuesta Sisbén IV y asegura tu afiliacion al sistema de salud",
            entity = "Secretaria Distrital de Salud / bogota.gov.co (Alcaldia de Bogota)",
            url = "https://bogota.gov.co/mi-ciudad/salud/encuesta-sisben-en-bogota-2025-y-afiliacion-al-sistema-de-salud",
            publishedDate = "2025-02-17",
            verifiedDate = VERIFIED_DATE,
            summary = "El tramite de encuesta Sisbén IV es gratuito y no requiere intermediarios. " +
                "La solicitud puede hacerse virtual (sdp.gov.co, boton Sisbén, pestana Consultas, " +
                "'Solicite aqui la encuesta SISBÉN IV', enlace directo sisbensol.sdp.gov.co) o presencial.",
            checklist = listOf(
                "Tramite gratuito, sin intermediarios.",
                "Virtual: ingresar a sdp.gov.co, boton Sisbén, pestana Consultas, 'Solicite aqui la encuesta SISBÉN IV' (enlace directo: sisbensol.sdp.gov.co).",
                "Incluir datos de identificacion de los integrantes del hogar y de la vivienda que habitan.",
                "Al terminar el procedimiento virtual, el registro queda confirmado.",
                "Presencial: tambien puede realizarse en los puntos de atencion establecidos.",
            ),
            nextStep = "Entra a sisbensol.sdp.gov.co y registra la solicitud con los datos del hogar; guarda la confirmacion del registro.",
            keywords = listOf("sisben", "salud", "afiliacion", "encuesta", "virtual", "gratuito", "sisbensol"),
        ),
        BogotaSource(
            id = "sisben-bogota-2024-actualiza",
            title = "Actualiza la encuesta del Sisbén IV y mantén tu afiliacion al sistema de salud",
            entity = "Secretaria Distrital de Salud / bogota.gov.co (Alcaldia de Bogota)",
            url = "https://bogota.gov.co/mi-ciudad/salud/actualiza-encuesta-del-sisben-y-manten-afiliacion-en-salud-en-bogota",
            publishedDate = "2024-05-06",
            verifiedDate = VERIFIED_DATE,
            summary = "Si aun no has sido encuestado, la encuesta se solicita en el CADE o SuperCADE " +
                "mas cercano presentando documento de identidad (preferiblemente del jefe de hogar) " +
                "y un recibo de servicio publico del lugar de residencia.",
            checklist = listOf(
                "Documento de identidad, preferiblemente el del jefe de hogar.",
                "Un recibo de servicio publico del lugar de residencia.",
                "Solicitarla en el punto de atencion de la Secretaria Distrital de Planeacion - encuesta Sisbén - en el CADE o SuperCADE mas cercano a la residencia.",
                "Informacion: Linea de Servicio a la Ciudadania (601) 3295090.",
            ),
            nextStep = "Acercarte al CADE o SuperCADE mas cercano con documento de identidad y un recibo de servicio publico de tu residencia.",
            keywords = listOf("sisben", "actualizar", "cade", "supercade", "salud", "afiliacion", "linea 195", "3295090"),
        ),
        BogotaSource(
            id = "sisben-sol-sdp-registro",
            title = "Registro Solicitudes SISBÉN IV",
            entity = "Secretaria Distrital de Planeacion (SDP), Alcaldia de Bogota",
            url = "https://sisbensol.sdp.gov.co/",
            publishedDate = "sin fecha visible en la pagina",
            verifiedDate = VERIFIED_DATE,
            summary = "Portal oficial de registro de solicitudes de nueva encuesta Sisbén en Bogota: " +
                "se registran los datos para la solicitud de visita (integrantes del hogar, direccion " +
                "de la vivienda en Bogota y datos de contacto).",
            checklist = listOf(
                "Cedula original y fotocopia legible del documento de identidad de todos los integrantes del hogar.",
                "Direccion de la vivienda en Bogota y datos de contacto (telefono).",
                "El registro en linea pide la solicitud de visita; la encuesta se aplica en la visita.",
            ),
            nextStep = "Completa el registro de solicitud en sisbensol.sdp.gov.co y conserva tus documentos para la visita del encuestador.",
            keywords = listOf("sisben", "registro", "solicitud", "visita", "sisbensol", "encuesta"),
        ),
    )

    fun byId(id: String): BogotaSource? = all.firstOrNull { it.id == id }

    /** Normaliza para busqueda: minusculas, sin acentos, espacios colapsados. */
    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Tool MCP `buscar_fuentes`: puntua cada fuente por coincidencia de
     * palabras de la consulta contra titulo/resumen/palabras clave/checklist.
     * Devuelve las fuentes con puntaje > 0 ordenadas por puntaje (empates por id).
     */
    fun buscar(query: String): List<BogotaSource> {
        val q = normalize(query)
        if (q.isBlank()) return emptyList()
        val words = q.split(" ").filter { it.length >= 3 }
        if (words.isEmpty()) return emptyList()
        return all.mapNotNull { src ->
            val haystack = normalize(
                listOf(src.id, src.title, src.entity, src.summary, src.keywords.joinToString(" "), src.checklist.joinToString(" ")).joinToString(" ")
            )
            var score = 0
            for (w in words) {
                if (haystack.contains(w)) score++
                if (normalize(src.keywords.joinToString(" ")).contains(w)) score += 2
                if (normalize(src.title).contains(w)) score += 2
            }
            if (score > 0) src to score else null
        }.sortedWith(compareByDescending<Pair<BogotaSource, Int>> { it.second }.thenBy { it.first.id })
            .map { it.first }
    }

    /** Tool MCP `obtener_fuente`: fuente completa por id, o null si no existe. */
    fun obtener(id: String): BogotaSource? = byId(id.trim())

    /** Integridad del registro: campos obligatorios, URL oficial https .gov.co y fecha ISO. */
    fun integrityErrors(): List<String> {
        val errors = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (s in all) {
            if (!seen.add(s.id)) errors += "id duplicado: ${s.id}"
            if (s.title.isBlank()) errors += "${s.id}: titulo vacio"
            if (s.entity.isBlank()) errors += "${s.id}: entidad vacia"
            if (!s.url.startsWith("https://")) errors += "${s.id}: url no https"
            val host = s.url.removePrefix("https://").substringBefore("/")
            if (!host.endsWith(".gov.co")) errors += "${s.id}: host no oficial .gov.co ($host)"
            if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(s.verifiedDate)) errors += "${s.id}: verifiedDate no ISO"
            if (s.summary.isBlank()) errors += "${s.id}: resumen vacio"
            if (s.checklist.isEmpty() || s.checklist.any { it.isBlank() }) errors += "${s.id}: checklist vacio o con items vacios"
            if (s.nextStep.isBlank()) errors += "${s.id}: nextStep vacio"
            if (s.keywords.isEmpty()) errors += "${s.id}: sin keywords"
        }
        return errors
    }

    /** Caso demo ficticio (datos inventados, etiquetados como demo en la UI). */
    const val DEMO_USER_LABEL: String = "Usuaria ficticia (demo): Maria, 38, Bogota, telefono gama baja"
    const val DEMO_QUERY: String =
        "Hola, soy de Bogota y necesito solicitar la encuesta Sisbén IV para mi hogar. " +
        "Que documentos necesito y donde puedo pedir la visita? Tengo un telefono gama baja."
}
