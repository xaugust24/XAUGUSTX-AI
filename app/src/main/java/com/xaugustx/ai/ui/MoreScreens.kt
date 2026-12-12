package com.xaugustx.ai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xaugustx.ai.data.CompatibilityEvaluator
import com.xaugustx.ai.engine.LlamaCppEngine
import com.xaugustx.ai.net.DownloadState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtDate(ts: Long): String =
    if (ts <= 0L) "—" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

@Composable
fun DownloadsScreen(state: AppState, goToModels: () -> Unit) {
    val palette = LocalMsnPalette.current
    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Descargas", style = MaterialTheme.typography.titleLarge, color = palette.primaryDark)
        Text(
            "Internet solo se usa aqui, y solo para descargar modelos de las fuentes " +
                "oficiales fijadas (Hugging Face, organizacion Qwen) tras tu accion expresa. " +
                "Cada archivo llega a un temporal .part y solo se acepta tras verificar " +
                "tamano y SHA-256; si algo no coincide se borra y nunca queda usable.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Estado de red: " + when {
                !state.isOnline -> "offline (sin conexion)"
                state.isMetered -> "online en red de pago"
                else -> "online (Wi-Fi / sin limite detectado)"
            }
        )

        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Descarga actual", style = MaterialTheme.typography.titleMedium)
                when (val ds = state.downloadState) {
                    is DownloadState.Idle -> Text("Ninguna descarga en curso.")
                    is DownloadState.Running -> {
                        val pct = if (ds.totalBytes > 0) ds.downloadedBytes.toFloat() / ds.totalBytes else 0f
                        Text("${ds.fileName}: ${CompatibilityEvaluator.formatMb(ds.downloadedBytes)} / ${CompatibilityEvaluator.formatMb(ds.totalBytes)} (${(pct * 100).toInt()}%)")
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier.fillMaxWidth(),
                            color = palette.primary,
                            trackColor = palette.paneBackground
                        )
                        MsnGlossButton(
                            text = "Cancelar descarga",
                            onClick = { state.cancelDownload() },
                            primary = false,
                            danger = true
                        )
                    }
                    is DownloadState.Verifying -> Text("Verificando SHA-256 de ${ds.fileName}… (no se ejecuta nada hasta que coincida)")
                    is DownloadState.Done -> Text(ds.message)
                    is DownloadState.Failed -> Text("Error: ${ds.message}", color = MaterialTheme.colorScheme.error)
                    is DownloadState.Cancelled -> Text("Descarga cancelada; el temporal fue borrado.")
                }
            }
        }

        Text("Descargados en este dispositivo (verificados)", style = MaterialTheme.typography.titleMedium)
        val verified = state.installedModels.filter { it.catalogId != null && it.verified }
        if (verified.isEmpty()) {
            Text("Ninguno todavia. Elige un modelo en Biblioteca.")
        }
        verified.forEach { m ->
            MsnCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(m.fileName, style = MaterialTheme.typography.titleSmall)
                    Text("Catalogo: ${m.catalogId} · ${CompatibilityEvaluator.formatMb(m.sizeBytes)} · SHA verificado", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        MsnGlossButton(
            text = "Ir a Biblioteca para descargar / cargar",
            onClick = goToModels,
            modifier = Modifier.fillMaxWidth(),
            primary = true
        )
        Text(
            "Nota: la descarga continua mientras la app esta en primer plano. Si la cierras, " +
                "se descartan los temporales .part (nada queda a medias marcado como usable) y " +
                "puedes reanudar la descarga desde Biblioteca.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun HistoryScreen(state: AppState, goToChat: () -> Unit) {
    val palette = LocalMsnPalette.current
    var confirmClear by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Historial (solo en este dispositivo)", style = MaterialTheme.typography.titleLarge, color = palette.primaryDark)
        Text(
            "Las conversaciones se guardan unicamente en el almacenamiento interno de la app, " +
            "sin copia en la nube, sin backup del sistema (allowBackup=false) y sin enviarse a ningun servidor.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (state.conversations.isEmpty()) {
            Text("No hay conversaciones guardadas todavia.")
        }
        state.conversations.forEach { c ->
            MsnCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(c.title + "  ·  [" + c.modeLabel + "]", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${c.messages.size} mensajes · Modelo: ${c.modelFileName.ifBlank { "—" }} · Actualizada: ${fmtDate(c.updatedAtMs)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MsnGlossButton(
                            text = "Abrir",
                            onClick = { state.openConversation(c.id); goToChat() },
                            primary = true
                        )
                        MsnGlossButton(
                            text = "Borrar",
                            onClick = { state.deleteConversation(c.id) },
                            primary = false,
                            danger = true
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        if (confirmClear) {
            Text("¿Borrar TODO el historial local? No se puede deshacer.", color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MsnGlossButton(
                    text = "Si, borrar todo",
                    onClick = { state.clearAllHistory(); confirmClear = false },
                    danger = true
                )
                MsnGlossButton(
                    text = "Cancelar",
                    onClick = { confirmClear = false },
                    primary = false
                )
            }
        } else if (state.conversations.isNotEmpty()) {
            MsnGlossButton(
                text = "Borrar todo el historial",
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth(),
                primary = false,
                danger = true
            )
        }
    }
}

@Composable
fun SettingsScreen(state: AppState) {
    val palette = LocalMsnPalette.current
    var sysNormal by remember(state.settings.promptNormal) { mutableStateOf(state.settings.promptNormal) }
    var sysAmigo by remember(state.settings.promptAmigo) { mutableStateOf(state.settings.promptAmigo) }
    var sysPsicologo by remember(state.settings.promptPsicologo) { mutableStateOf(state.settings.promptPsicologo) }
    var ctx by remember { mutableStateOf(state.settings.contextSize.toFloat()) }
    var maxTok by remember { mutableStateOf(state.settings.maxNewTokens.toFloat()) }
    var temp by remember { mutableStateOf(state.settings.temperature) }
    var threads by remember { mutableStateOf(state.settings.threads.toFloat()) }
    var metered by remember { mutableStateOf(state.settings.allowMeteredDownloads) }
    var selectedTheme by remember(state.settings.theme) { mutableStateOf(state.settings.appTheme) }
    var selectedTransfer by remember(state.settings.ggufTransferMode) { mutableStateOf(state.settings.transferMode) }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Configuracion", style = MaterialTheme.typography.titleLarge, color = palette.primaryDark)

        // --- Tema visual (se aplica al guardar; en el menu lateral, al instante) ---
        Text("Tema visual", style = MaterialTheme.typography.titleSmall, color = palette.primaryDark)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.xaugustx.ai.data.AppTheme.entries.forEach { theme ->
                MsnGlossButton(
                    text = theme.label,
                    onClick = { selectedTheme = theme },
                    modifier = Modifier.weight(1f),
                    primary = selectedTheme == theme
                )
            }
        }
        Text(
            "MSN 2003 es el tema claro historico (por defecto si nunca eliges). " +
                "Vista Dark MSN es el tema oscuro tipo Windows Vista/Aero. El cambio se guarda al pulsar " +
                "\"Guardar configuracion\" (o al instante desde el menu lateral) y se aplica sin reiniciar.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )

        // --- Al encontrar un GGUF: mover o copiar ---
        Text("Al encontrar un GGUF en el dispositivo", style = MaterialTheme.typography.titleSmall, color = palette.primaryDark)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.xaugustx.ai.data.GgufTransferMode.entries.forEach { mode ->
                MsnGlossButton(
                    text = mode.label,
                    onClick = { selectedTransfer = mode },
                    modifier = Modifier.weight(1f),
                    primary = selectedTransfer == mode
                )
            }
        }
        Text(
            "Por defecto, Mover: copia verificada a la carpeta privada (temporal .part + SHA-256) y solo " +
                "entonces borra el original. Si el sistema no deja borrarlo (MediaStore/SAF), queda la copia " +
                "verificada y el original, con aviso. Copiar conserva siempre el original. Lo que ya esta en " +
                "la carpeta de la app no se copia ni se mueve: solo se registra/verifica.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )

        Text("Prompt del sistema — Normal (solo local, se inyecta como mensaje system de Qwen)", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = sysNormal, onValueChange = { sysNormal = it },
            modifier = Modifier.fillMaxWidth(), maxLines = 4,
            label = { Text("Prompt Normal") },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = palette.inputBackground,
                unfocusedContainerColor = palette.inputBackground,
                focusedIndicatorColor = palette.primary,
                unfocusedIndicatorColor = palette.borderDark
            )
        )
        Text("Prompt del sistema — Amigo (no debe afirmar ser humano)", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = sysAmigo, onValueChange = { sysAmigo = it },
            modifier = Modifier.fillMaxWidth(), maxLines = 5,
            label = { Text("Prompt Amigo") },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = palette.inputBackground,
                unfocusedContainerColor = palette.inputBackground,
                focusedIndicatorColor = palette.primary,
                unfocusedIndicatorColor = palette.borderDark
            )
        )
        Text(
            "Prompt del sistema — Psicologo (apoyo emocional). Si lo editas, conserva los limites: " +
                "no es un psicologo colegiado, sin diagnosticos ni consejo medico, derivacion a profesionales y guia de crisis ante riesgo.",
            style = MaterialTheme.typography.titleSmall
        )
        OutlinedTextField(
            value = sysPsicologo, onValueChange = { sysPsicologo = it },
            modifier = Modifier.fillMaxWidth(), maxLines = 7,
            label = { Text("Prompt Psicologo (apoyo emocional)") },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = palette.inputBackground,
                unfocusedContainerColor = palette.inputBackground,
                focusedIndicatorColor = palette.primary,
                unfocusedIndicatorColor = palette.borderDark
            )
        )

        Text("Tamano de contexto: ${ctx.toInt()} tokens (toy modelos grandes; mas contexto = mas RAM)", style = MaterialTheme.typography.titleSmall)
        Slider(value = ctx, onValueChange = { ctx = it }, valueRange = 512f..8192f, steps = 6)
        Text("512 · 1024 · 2048 · 3072 · 4096 · 6144 · 8192", style = MaterialTheme.typography.bodySmall)

        Text("Maximo tokens por respuesta: ${maxTok.toInt()}", style = MaterialTheme.typography.titleSmall)
        Slider(value = maxTok, onValueChange = { maxTok = it }, valueRange = 64f..2048f, steps = 24)

        Text("Temperatura: ${"%.2f".format(temp)} (0 = mas determinista)", style = MaterialTheme.typography.titleSmall)
        Slider(value = temp, onValueChange = { temp = it }, valueRange = 0f..1.5f)

        Text("Hilos de inferencia: ${if (threads.toInt() == 0) "automatico (nucleos: ${state.device.cpuCores})" else threads.toInt().toString()}", style = MaterialTheme.typography.titleSmall)
        Slider(value = threads, onValueChange = { threads = it }, valueRange = 0f..8f, steps = 7)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Permitir descargas en red de pago (datos moviles)", modifier = Modifier.weight(1f))
            Switch(checked = metered, onCheckedChange = { metered = it })
        }
        if (metered) {
            Text("Aceptas posible coste de datos solo al pulsar Descargar en Biblioteca.", style = MaterialTheme.typography.bodySmall)
        }

        MsnGlossButton(
            text = "Guardar configuracion",
            onClick = {
                state.saveSettings(
                    state.settings.copy(
                        promptNormal = sysNormal,
                        promptAmigo = sysAmigo,
                        promptPsicologo = sysPsicologo,
                        contextSize = ctx.toInt(),
                        maxNewTokens = maxTok.toInt(),
                        temperature = temp,
                        threads = threads.toInt(),
                        allowMeteredDownloads = metered,
                        theme = selectedTheme.name,
                        ggufTransferMode = selectedTransfer.name,
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
            primary = true
        )

        Text(
            "Nota: cambiar contexto/hilos surte efecto la proxima vez que cargues el modelo " +
                "(Biblioteca → Descargar modelo de memoria → Cargar).",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun PrivacyScreen(state: AppState) {
    val palette = LocalMsnPalette.current
    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Privacidad y seguridad", style = MaterialTheme.typography.titleLarge, color = palette.primaryDark)

        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Que hace esta app (y que NO hace)", style = MaterialTheme.typography.titleMedium)
                Bullet("Las conversaciones y el historial viven SOLO en este dispositivo (almacenamiento interno privado).")
                Bullet("La inferencia es 100 % local con llama.cpp sobre archivos .gguf. Sin internet, el chat sigue funcionando con el modelo ya instalado.")
                Bullet("No hay telemetria, analitica, publicidad ni cuentas.")
                Bullet("No se accede a wallets, claves, semillas ni credenciales. No se recopilan archivos personales: la importacion usa el selector del sistema (SAF) solo cuando tu eliges un archivo.")
                Bullet("No se ejecuta codigo remoto ni scripts de repositorios de modelos. trust_remote_code esta prohibido en esta app.")
                Bullet("Un modelo .gguf es solo datos/pesos: la app nunca deriva codigo ejecutable desde un modelo.")
            }
        }

        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Componente con red (unico)", style = MaterialTheme.typography.titleMedium)
                Bullet("ModelDownloader: descarga HTTPS exclusivamente desde las URLs fijadas del catalogo (huggingface.co, organizacion Qwen, y su CDN). Hosts no permitidos en redirecciones = rechazo.")
                Bullet("Cada descarga se verifica (tamano + SHA-256) antes de renombrar el .part a .gguf usable. Si no coincide, se borra.")
                Bullet("Sin conexiones ocultas en segundo plano: la red solo se toca cuando pulsas Descargar (y para mostrar online/offline con ACCESS_NETWORK_STATE).")
            }
        }

        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Permisos (minimos)", style = MaterialTheme.typography.titleMedium)
                Bullet("INTERNET: solo descargas de modelos del catalogo oficial.")
                Bullet("ACCESS_NETWORK_STATE: solo para indicar online/offline y protegerte en redes de pago.")
                Bullet("RECORD_AUDIO: solo se pide al pulsar Dictar en el chat (dictado del sistema). Sin esa accion, nada se graba.")
                Bullet("READ_EXTERNAL_STORAGE (solo Android 12 o anterior, API<=32; en el manifiesto con maxSdkVersion=32): solo se pide al pulsar \"Buscar GGUF en el dispositivo\" en Biblioteca, para consultar MediaStore buscando .gguf ya indexados. Si lo deniegas, la busqueda degrada a las carpetas propias de la app y el resto se importa con SAF. Nunca se pide MANAGE_EXTERNAL_STORAGE ni permiso amplio de archivos; en Android 13+ ni siquiera se declara.")
                Bullet("Ningun permiso de contactos, ubicacion, camara, SMS ni almacenamiento amplio.")
                Bullet("Agente-Oracle (pantalla propia): FOREGROUND_SERVICE + FOREGROUND_SERVICE_DATA_SYNC + WAKE_LOCK solo existen para el servicio visible que TU inicias en esa pantalla (notificacion permanente, tipo dataSync Android 14/15, wakelock parcial con timeout); POST_NOTIFICATIONS se pide en tiempo de ejecucion solo al pulsar Iniciar. Sin tu accion, el servicio no arranca ni hay trabajo en segundo plano.")
                Bullet("Red del Agente-Oracle: ninguna por defecto. Solo (a) GET OCI firmado de solo lectura si configuraste tus credenciales OCI, (b) endpoint MCP HTTPS solo si lo configuras, (c) ruta ORACLE por tarea solo con su interruptor activo. La cola, los recordatorios y el registro de fuentes viven en el telefono; la clave OCI .pem solo se referencia en el almacenamiento privado y nunca se muestra ni se registra.")
            }
        }

        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Estado de motores en este dispositivo", style = MaterialTheme.typography.titleMedium)
                state.engines.forEach { e ->
                    Text(
                        "• ${e.displayName}: " + if (e.isAvailable) "disponible" + if (e.isModelLoaded) " (modelo: ${e.loadedModelName})" else " (sin modelo cargado)"
                        else "NO disponible — ${e.unavailableReason}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text("llama.cpp fijado: ${LlamaCppEngine.LLAMA_CPP_VERSION}", style = MaterialTheme.typography.bodySmall)
                Text("LiteRT-LM: pendiente explicito (sin ruta verificable integrada; ver README). No se simula su salida.", style = MaterialTheme.typography.bodySmall)
                @Suppress("UNUSED_EXPRESSION")
                state.voiceTick
                Text(
                    "Voz offline (sistema Android): lectura " +
                        if (state.voiceEngine.isTtsReady) "disponible en espanol" else "NO disponible (${state.voiceEngine.ttsUnavailableReason})" +
                        " · dictado " +
                        if (state.voiceEngine.isSttAvailable) "disponible (se solicita modo sin conexion EXTRA_PREFER_OFFLINE; algunos equipos pueden exigir red de su servicio: requiere prueba en dispositivo)"
                        else "NO disponible (${state.voiceEngine.sttUnavailableReason})",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Modo Psicologo: es apoyo emocional con IA local, NO un psicologo colegiado. " +
                    "Sin diagnosticos ni consejo medico; deriva a profesionales. " +
                    "Whisper.cpp NO integrado en esta version (ver README: encajaria solo con modelo de voz autorizado y build propio).",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Red ahora: " + if (state.isOnline) "online" else "offline (el chat local no depende de la red)", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Dispositivo: RAM ${CompatibilityEvaluator.formatGb(state.device.totalRamBytes)} · " +
                        "ABI ${state.device.primaryAbi} · Libre ${CompatibilityEvaluator.formatGb(state.device.freeStorageBytes)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Text(
            "Auditoria completa de dependencias, permisos y red: ver SECURITY_AUDIT.md en el proyecto " +
                "(XAUGUSTX-AI). Las conversaciones nunca salen del dispositivo en esta version.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun Bullet(text: String) {
    Text("• $text", style = MaterialTheme.typography.bodyMedium)
}
