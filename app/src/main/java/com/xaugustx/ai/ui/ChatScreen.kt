package com.xaugustx.ai.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.xaugustx.ai.data.CompatibilityEvaluator
import com.xaugustx.ai.data.ConversationMode
import com.xaugustx.ai.data.CrisisSignals

@Composable
fun ChatScreen(state: AppState) {
    val palette = LocalMsnPalette.current
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    // El permiso de microfono se pide SOLO aqui, al pulsar dictar.
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            state.startDictation { text ->
                input = if (input.isBlank()) text else input.trimEnd() + " " + text
            }
        } else {
            state.errorMessage =
                "Permiso de microfono denegado: el dictado queda deshabilitado. Puedes escribir el mensaje."
        }
    }

    LaunchedEffect(state.currentMessages.size) {
        if (state.currentMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.currentMessages.lastIndex)
        }
    }
    LaunchedEffect(state.voiceTick) {
        state.refreshVoiceState()
        @Suppress("UNUSED_EXPRESSION")
        state.voiceTick
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("XAUGUSTX AI — Chat local", style = MaterialTheme.typography.titleLarge, color = palette.primaryDark)
        Spacer(Modifier.height(6.dp))

        // ---- Contacto MSN del modelo: avatar, presencia y estado local ----
        val engineForHeader = state.selectedEngine
        val modelReady = engineForHeader.isModelLoaded && !state.isLoadingModel
        val presenceLabel = when {
            state.isLoadingModel -> "Cargando modelo…"
            modelReady -> "Listo local (sin conexion) :-)"
            else -> "Sin modelo cargado"
        }
        MsnCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                MsnAvatar(presenceReady = modelReady, presenceDescription = presenceLabel)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.activeModel?.fileName ?: "Sin modelo cargado",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textMain,
                        maxLines = 2
                    )
                    Text(
                        presenceLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (modelReady) palette.presenceGreenDark else palette.textMuted
                    )
                    Text(
                        "Motor: ${engineForHeader.displayName} · " +
                            if (engineForHeader.isModelLoaded) "cargado" else "sin cargar" +
                            " · " + if (state.isOnline) (if (state.isMetered) "online (red de pago)" else "online") else "offline" +
                            " · Modo: ${state.currentMode.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // ---- Selector de modo (Normal / Amigo / Psicologo) ----
        Text("Modo de conversacion", style = MaterialTheme.typography.titleSmall, color = palette.primaryDark)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConversationMode.entries.forEach { mode ->
                if (state.currentMode == mode) {
                    MsnGlossButton(
                        text = mode.shortLabel,
                        onClick = {},
                        modifier = Modifier.weight(1f),
                        enabled = true,
                        primary = true
                    )
                } else {
                    MsnGlossButton(
                        text = mode.shortLabel,
                        onClick = { state.selectChatMode(mode) },
                        modifier = Modifier.weight(1f),
                        enabled = !state.isGenerating,
                        primary = false
                    )
                }
            }
        }
        Text(state.currentMode.description, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        Spacer(Modifier.height(4.dp))

        // ---- Limites visibles del modo Psicologo (siempre visibles en ese modo) ----
        if (state.currentMode == ConversationMode.PSICOLOGO) {
            MsnCard(
                Modifier.fillMaxWidth(),
                containerColor = palette.warnBackground
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text("Modo Psicologo — limites importantes", style = MaterialTheme.typography.titleSmall, color = palette.warnText)
                    ConversationMode.psychologistUiLimits.forEach { line ->
                        Text("• $line", style = MaterialTheme.typography.bodySmall, color = palette.warnText)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        // ---- Guia de crisis (detector local, cualquier modo) ----
        if (state.crisisDetected) {
            MsnCard(
                Modifier.fillMaxWidth(),
                containerColor = palette.warnBackground
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text("Guia de crisis — ayuda inmediata", style = MaterialTheme.typography.titleSmall, color = palette.warnText)
                    Text(CrisisSignals.CRISIS_GUIDANCE, style = MaterialTheme.typography.bodySmall, color = palette.warnText)
                    Spacer(Modifier.height(6.dp))
                    MsnGlossButton(
                        text = "Entendido, cerrar aviso",
                        onClick = { state.dismissCrisis() },
                        primary = false
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (!engineForHeader.isAvailable) {
            Text(
                "Motor no disponible: ${engineForHeader.unavailableReason}",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        // Estado de voz (nunca simulado: si no hay, se explica)
        @Suppress("UNUSED_EXPRESSION")
        state.voiceTick
        Text(
            "Voz: " + when {
                state.voiceEngine.isTtsReady && state.voiceEngine.isSttAvailable ->
                    "lectura y dictado del sistema disponibles (dictado se pide sin conexion; depende del equipo)"
                state.voiceEngine.isTtsReady ->
                    "lectura disponible · dictado no disponible (${state.voiceEngine.sttUnavailableReason})"
                state.voiceEngine.isSttAvailable ->
                    "dictado disponible · lectura no disponible (${state.voiceEngine.ttsUnavailableReason})"
                else ->
                    "no disponible en este equipo (lectura: ${state.voiceEngine.ttsUnavailableReason} · dictado: ${state.voiceEngine.sttUnavailableReason})"
            },
            style = MaterialTheme.typography.bodySmall
        )
        if (state.currentMessages.isEmpty()) {
            MsnCard(
                Modifier.fillMaxWidth(),
                containerColor = palette.infoBackground
            ) {
                Text(
                    "Sin modelo no hay respuestas inventadas: descarga o importa un " +
                        ".gguf en Biblioteca y pulsa Cargar. Tras cargarlo, el chat " +
                        "funciona sin internet y nada sale del dispositivo. :-)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textMain,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(8.dp))

        // Historial estilo MSN: nick coloreado + "dice:", usuario a la derecha.
        MsnCard(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.currentMessages) { msg ->
                    val isUser = msg.role == "user"
                    Box(Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (isUser) palette.userBubble else palette.cardPale,
                            border = BorderStroke(
                                1.dp,
                                if (isUser) palette.userBubbleBorder else palette.border
                            ),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .align(if (isUser) Alignment.CenterEnd else Alignment.CenterStart)
                                .fillMaxWidth(if (isUser) 0.88f else 0.96f)
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(
                                    if (isUser) "Tu dice:" else "XAUGUSTX AI dice:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isUser) palette.presenceGreenDark else palette.nickAssistant,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!isUser) {
                                    Text(
                                        "${state.currentMode.shortLabel} · ${state.currentModelFileName.ifBlank { "sin modelo" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textMuted
                                    )
                                }
                                if (msg.content.isBlank() && state.isGenerating) {
                                    Text("Generando…", style = MaterialTheme.typography.bodyMedium, color = palette.textMain)
                                } else {
                                    Text(msg.content, style = MaterialTheme.typography.bodyMedium, color = palette.textMain)
                                }
                                if (msg.role == "assistant" && msg.content.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MsnGlossButton(
                                            text = "Escuchar",
                                            onClick = { state.speak(msg.content) },
                                            enabled = state.voiceEngine.isTtsReady && !state.isGenerating,
                                            primary = false
                                        )
                                        if (state.isSpeaking) {
                                            MsnGlossButton(
                                                text = "Detener voz",
                                                onClick = { state.stopSpeaking() },
                                                primary = false
                                            )
                                        }
                                    }
                                    if (!state.voiceEngine.isTtsReady) {
                                        Text(
                                            "Lectura no disponible: ${state.voiceEngine.ttsUnavailableReason}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Escribe tu mensaje") },
                    placeholder = { Text("Pregunta algo al modelo local…") },
                    maxLines = 4,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = palette.inputBackground,
                        unfocusedContainerColor = palette.inputBackground,
                        focusedIndicatorColor = palette.primary,
                        unfocusedIndicatorColor = palette.borderDark
                    )
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MsnGlossButton(
                        text = if (state.isGenerating) "Generando…" else "Enviar",
                        onClick = {
                            val t = input
                            input = ""
                            state.sendMessage(t)
                        },
                        enabled = input.isNotBlank() && !state.isGenerating,
                        modifier = Modifier.weight(1f),
                        primary = true
                    )
                    // Microfono: pide RECORD_AUDIO solo en este momento.
                    MsnGlossButton(
                        text = if (state.isListening) "Escuchando… (tocar para parar)" else "Dictar",
                        onClick = {
                            if (state.isListening) {
                                state.stopDictation()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    state.startDictation { text ->
                                        input = if (input.isBlank()) text else input.trimEnd() + " " + text
                                    }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        enabled = state.voiceEngine.isSttAvailable && !state.isGenerating,
                        modifier = Modifier.weight(1f),
                        primary = false
                    )
                    if (state.isGenerating) {
                        MsnGlossButton(
                            text = "Detener",
                            onClick = { state.stopGeneration() },
                            primary = false
                        )
                    }
                    MsnGlossButton(
                        text = "Nuevo chat",
                        onClick = { state.newChat() },
                        modifier = Modifier.weight(1f),
                        primary = false
                    )
                }
                if (!state.voiceEngine.isSttAvailable) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Dictado deshabilitado: ${state.voiceEngine.sttUnavailableReason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tokens max: ${state.settings.maxNewTokens} · Contexto: ${state.settings.contextSize} · " +
                        "Temperatura: ${"%.1f".format(state.settings.temperature)} · " +
                        "RAM libre aprox: ${CompatibilityEvaluator.formatGb(state.device.availableRamBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            }
        }
    }
}
