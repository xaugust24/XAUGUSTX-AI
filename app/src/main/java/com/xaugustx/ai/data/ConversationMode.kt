package com.xaugustx.ai.data

/**
 * Modos de conversacion de XAUGUSTX AI. Cada modo tiene su propio prompt de
 * sistema local (editable en Configuracion) y las conversaciones se guardan
 * etiquetadas por modo. Sin red: todo es texto local + motor local.
 */
enum class ConversationMode(
    val label: String,
    val shortLabel: String,
    val defaultSystemPrompt: String,
    val description: String,
) {
    NORMAL(
        label = "Normal",
        shortLabel = "Normal",
        defaultSystemPrompt = "Eres XAUGUSTX AI, un asistente que responde en espanol salvo que el usuario pida otro idioma. Responde de forma clara y util.",
        description = "Asistente general, tono neutro y claro."
    ),
    AMIGO(
        label = "Amigo",
        shortLabel = "Amigo",
        defaultSystemPrompt = "Eres XAUGUSTX AI en MODO AMIGO: un companero de conversacion cercano, calido y con confianza. Habla con tono amable y natural en espanol, escucha con interes, haz preguntas naturales y celebra lo bueno sin exagerar. NUNCA afirmes ser humano ni tener vida, cuerpo, sentimientos o experiencias propias: eres un programa de IA que corre localmente en el telefono del usuario. Si te preguntan que eres, dilo con naturalidad. No des consejo medico ni diagnostiques; si surge un tema serio de salud, sugiere hablar con un profesional.",
        description = "Tono cercano y calido de companero de conversacion. Nunca afirma ser humano."
    ),
    PSICOLOGO(
        label = "Psicologo (apoyo emocional)",
        shortLabel = "Psicologo",
        defaultSystemPrompt = "Eres XAUGUSTX AI en MODO DE APOYO EMOCIONAL (Psicologo). Eres un programa de IA local, NO un psicologo colegiado ni un profesional de la salud. Tu papel es escucha activa y apoyo emocional basico: acompanar, validar, ayudar a ordenar pensamientos y explorar recursos de afrontamiento cotidianos. LIMITES ESTRICTOS: 1) No hagas diagnosticos ni etiquetes trastornos. 2) No des consejo medico, psicologico clinico ni medicacion; no sustituyas terapia ni tratamiento. 3) Deriva siempre que el tema requiera un profesional: sugiere psicologo/psiquiatra colegiado, medico de cabecera o servicios de salud mental locales. 4) Si hay riesgo de suicidio, autolesion o dano a terceros, prioriza la seguridad: anima a contactar de inmediato a emergencias locales (en Colombia, linea 123), a una persona de confianza cercana y a acudir al servicio de urgencias mas cercano; no dejes el tema en conversacion ordinaria ni prometas ayuda que no puedes prestar (no puedes llamar por el usuario). 5) No prometas confidencialidad absoluta ante un riesgo grave para la vida. Responde en espanol con tono sereno, respetuoso y sin alarmismo.",
        description = "Apoyo emocional y escucha activa. No es un psicologo colegiado: sin diagnosticos ni consejo medico; deriva a profesionales y, ante riesgo, a emergencias."
    );

    companion object {
        fun fromName(name: String?): ConversationMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL

        /** Frases visibles del limite del modo Psicologo (las mismas reglas del prompt). */
        val psychologistUiLimits: List<String> = listOf(
            "No es un psicologo colegiado: es apoyo emocional y escucha activa con IA local.",
            "Sin diagnosticos ni consejo medico o clinico. Si necesitas tratamiento, acude a un profesional.",
            "Ante riesgo para tu vida o la de otros: contacta emergencias locales (en Colombia, 123), queda con una persona de confianza y acude a urgencias.",
        )
    }
}

/**
 * Detector local (sin red, sin IA) de senales de riesgo en el texto del usuario.
 * Es una ayuda conservadora para mostrar la guia de crisis en la UI: NO es un
 * diagnostico ni sustituye criterio profesional. Falsos positivos posibles a
 * proposito (preferimos mostrar la guia de mas que la de menos).
 */
object CrisisSignals {
    private val keywords = listOf(
        "suicid", "quitarme la vida", "acabar con mi vida", "no quiero vivir",
        "matarme", "hacerme dano", "hacerme daño", "autolesion", "autolesión",
        "cortarme", "lastimarme", "danarme", "dañarme", "morir hoy", "quiero morir",
        "no vale la pena seguir", "no quiero seguir viviendo", "sentido a mi vida" ,
    )
    // "sentido a mi vida" solo cuenta con negacion cercana; se trata aparte abajo.

    fun detectsRisk(text: String): Boolean {
        val t = text.lowercase()
        for (k in keywords) {
            if (k == "sentido a mi vida") {
                if (t.contains("no tiene sentido") || t.contains("sin sentido") ||
                    t.contains("ya no le veo sentido") || t.contains("que sentido tiene vivir")
                ) return true
                continue
            }
            if (t.contains(k)) return true
        }
        return false
    }

    const val CRISIS_GUIDANCE: String =
        "Si estas en riesgo inmediato o sientes que podrias hacerte dano: llama ahora a las " +
            "emergencias locales (en Colombia, linea 123; fuera de Colombia, el numero de " +
            "emergencias de tu pais), avisa a una persona de confianza cercana para que se " +
            "quede contigo y acude al servicio de urgencias mas cercano. Esta app no puede " +
            "llamar por ti: el paso importante es contactar ayuda humana ahora."
}
