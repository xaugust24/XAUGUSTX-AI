package com.xaugustx.ai.data

import android.content.Context

data class AppSettings(
    /** Prompt del modo activo segun [mode] (calculado en [systemPromptFor]). */
    val mode: String = ConversationMode.NORMAL.name,
    val promptNormal: String = ConversationMode.NORMAL.defaultSystemPrompt,
    val promptAmigo: String = ConversationMode.AMIGO.defaultSystemPrompt,
    val promptPsicologo: String = ConversationMode.PSICOLOGO.defaultSystemPrompt,
    val contextSize: Int = 2048,
    val maxNewTokens: Int = 512,
    val temperature: Float = 0.7f,
    val threads: Int = 0, // 0 = automatico (nucleos disponibles)
    val allowMeteredDownloads: Boolean = false,
    val activeModelFileName: String = "",
    /** Tema visual elegido; si nunca se eligio, MSN 2003 (historico). */
    val theme: String = AppTheme.MSN2003.name,
    /** Al autodetectar/importar: Mover por defecto (ver GgufTransferMode). */
    val ggufTransferMode: String = GgufTransferMode.MOVE.name,
) {
    val conversationMode: ConversationMode get() = ConversationMode.fromName(mode)

    val appTheme: AppTheme get() = AppTheme.fromName(theme)

    val transferMode: GgufTransferMode get() = GgufTransferMode.fromName(ggufTransferMode)

    fun systemPromptFor(mode: ConversationMode): String = when (mode) {
        ConversationMode.NORMAL -> promptNormal
        ConversationMode.AMIGO -> promptAmigo
        ConversationMode.PSICOLOGO -> promptPsicologo
    }

    /** Compat: prompt del modo guardado. */
    val systemPrompt: String get() = systemPromptFor(conversationMode)
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("xaugustx_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val defaults = AppSettings()
        // Migracion: la clave antigua `system_prompt` (unica) pasa a ser el prompt Normal.
        val legacySystem = prefs.getString("system_prompt", null)
        return AppSettings(
            mode = prefs.getString("mode", ConversationMode.NORMAL.name) ?: ConversationMode.NORMAL.name,
            promptNormal = prefs.getString("prompt_normal", null)
                ?: legacySystem ?: defaults.promptNormal,
            promptAmigo = prefs.getString("prompt_amigo", null) ?: defaults.promptAmigo,
            promptPsicologo = prefs.getString("prompt_psicologo", null) ?: defaults.promptPsicologo,
            contextSize = prefs.getInt("context_size", 2048),
            maxNewTokens = prefs.getInt("max_new_tokens", 512),
            temperature = prefs.getFloat("temperature", 0.7f),
            threads = prefs.getInt("threads", 0),
            allowMeteredDownloads = prefs.getBoolean("allow_metered", false),
            activeModelFileName = prefs.getString("active_model", "") ?: "",
            theme = prefs.getString("app_theme", null) ?: defaults.theme,
            ggufTransferMode = prefs.getString("gguf_transfer_mode", null) ?: defaults.ggufTransferMode,
        )
    }

    fun save(s: AppSettings) {
        prefs.edit()
            .putString("mode", s.mode)
            .putString("prompt_normal", s.promptNormal)
            .putString("prompt_amigo", s.promptAmigo)
            .putString("prompt_psicologo", s.promptPsicologo)
            .putString("system_prompt", s.promptNormal)
            .putInt("context_size", s.contextSize)
            .putInt("max_new_tokens", s.maxNewTokens)
            .putFloat("temperature", s.temperature)
            .putInt("threads", s.threads)
            .putBoolean("allow_metered", s.allowMeteredDownloads)
            .putString("active_model", s.activeModelFileName)
            .putString("app_theme", s.theme)
            .putString("gguf_transfer_mode", s.ggufTransferMode)
            .apply()
    }
}
