package com.xaugustx.ai.data

/**
 * Tema visual elegido por el usuario (persistido en AppSettings).
 * Si nunca se eligio (null/vacio/desconocido), el tema es MSN 2003,
 * el historico de la app: la vuelta a ese default es deliberada.
 */
enum class AppTheme(val label: String) {
    MSN2003("MSN 2003"),
    VISTA_DARK("Vista Dark MSN");

    companion object {
        fun fromName(name: String?): AppTheme =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MSN2003
    }
}
