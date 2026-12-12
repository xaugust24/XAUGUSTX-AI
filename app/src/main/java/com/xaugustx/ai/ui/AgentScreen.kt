package com.xaugustx.ai.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.xaugustx.ai.agent.AgentForegroundService
import com.xaugustx.ai.data.BogotaSources
import com.xaugustx.ai.data.CompatibilityEvaluator
import com.xaugustx.ai.oracle.OracleAndroidClient
import com.xaugustx.ai.oracle.OracleConfig
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtTs(ts: Long): String =
    if (ts <= 0L) "—" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

@Composable
fun AgentScreen(state: AppState) {
    val palette = LocalMsnPalette.current
    val context = LocalContext.current

    var query by remember { mutableStateOf(BogotaSources.DEMO_QUERY) }
    var sendToOracle by remember { mutableStateOf(false) }
    var showResultDetail by remember { mutableStateOf(false) }

    var tenancy by remember(state.agentConfig.tenancyOcid) { mutableStateOf(state.agentConfig.tenancyOcid) }
    var userOcid by remember(state.agentConfig.userOcid) { mutableStateOf(state.agentConfig.userOcid) }
    var region by remember(state.agentConfig.region) { mutableStateOf(state.agentConfig.region) }
    var fingerprint by remember(state.agentConfig.fingerprint) { mutableStateOf(state.agentConfig.fingerprint) }
    var keyRef by remember(state.agentConfig.privateKeyRef) { mutableStateOf(state.agentConfig.privateKeyRef) }
    var mcpEndpoint by remember(state.agentConfig.mcpEndpointUrl) { mutableStateOf(state.agentConfig.mcpEndpointUrl) }

    // Refresco periodico mientras esta pantalla esta visible (perfil, servicio, cola).
    LaunchedEffect(Unit) {
        while (true) {
            state.refreshAgentQueue()
            state.refreshDevice()
            delay(2000)
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    state.agentServiceTick
    val serviceRunning = AgentForegroundService.isRunning
    val oracleCheck = remember(state.agentConfig, state.agentServiceTick) {
        OracleAndroidClient.configCheck(context, state.agentConfig)
    }
    val lastTask = state.lastAgentTask

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            state.startAgentService()
        } else {
            state.errorMessage = "Sin permiso de notificaciones el servicio en primer plano no puede mostrar su aviso visible; no se inicia."
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            state.startDictation { text -> query = if (query.isBlank()) text else query.trimEnd() + " " + text }
        } else {
            state.errorMessage = "Permiso de microfono denegado: escribe la consulta."
        }
    }
    val pemLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) state.importOracleKey(uri) }

    @Composable
    fun fieldColors() = TextFieldDefaults.colors(
        focusedContainerColor = palette.inputBackground,
        unfocusedContainerColor = palette.inputBackground,
        focusedIndicatorColor = palette.primary,
        unfocusedIndicatorColor = palette.borderDark,
    )

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Agente-Oracle (segundo plano)", style = MaterialTheme.typography.titleLarge, color = palette.primaryDark)
        Text(
            "Coordinador ligero para telefono gama baja, SIN IA local pesada por defecto: " +
                "este telefono encola y organiza; el musculo remoto es el nodo Oracle Always Free " +
                "del propietario (cuando este configurado). Ruta por tarea: LOCAL u ORACLE " +
                "(interruptor por tarea, por defecto OFF: sin activarlo, nada sale del telefono).",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Caso demo ficticio: ${BogotaSources.DEMO_USER_LABEL}. Datos inventados; las fuentes son oficiales reales verificadas el ${BogotaSources.VERIFIED_DATE}.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )

        // ---- Perfil del dispositivo ----
        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Perfil de este dispositivo", style = MaterialTheme.typography.titleMedium)
                Text("Equipo: ${state.device.manufacturer} ${state.device.model} · Android ${state.device.androidRelease} (API ${state.device.sdkInt})")
                Text("RAM total: ${CompatibilityEvaluator.formatGb(state.device.totalRamBytes)} · RAM libre: ${CompatibilityEvaluator.formatGb(state.device.availableRamBytes)}")
                Text("Almacenamiento libre: ${CompatibilityEvaluator.formatGb(state.device.freeStorageBytes)} · Nucleos: ${state.device.cpuCores}")
                Text("ABI: ${state.device.abis.joinToString(", ").ifBlank { state.device.primaryAbi }}")
                Text("Bateria: ${state.device.batteryPercent?.let { "$it %" } ?: "sin dato"} · Estado termico: ${state.device.thermalStatus}")
                Text(
                    "Modelo local cargado: ${if (state.selectedEngine.isModelLoaded) state.activeModel?.fileName ?: "si" else "no (ruta local usara plantilla offline desde fuentes)"}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // ---- Servicio en segundo plano ----
        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Servicio en segundo plano", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (serviceRunning) "Estado: EN MARCHA (notificacion permanente visible)."
                    else "Estado: detenido."
                )
                if (AgentForegroundService.lastStatusText.isNotBlank()) {
                    Text(AgentForegroundService.lastStatusText, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                }
                Text(
                    "ForegroundService visible, iniciado solo por tu accion, wakelock parcial con timeout, " +
                        "procesa la cola en serie con governor honesto de RAM (si no cabe, difiere o usa plantilla ligera y lo explica).",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MsnGlossButton(
                        text = "Iniciar servicio",
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 33) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) state.startAgentService() else notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                state.startAgentService()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !serviceRunning,
                    )
                    MsnGlossButton(
                        text = "Detener servicio",
                        onClick = { state.stopAgentService() },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        enabled = serviceRunning,
                    )
                }
            }
        }

        // ---- Nueva tarea ----
        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Nueva tarea (demo prellenada)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                    label = { Text("Consulta de la usuaria ficticia (demo)") },
                    colors = fieldColors(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Enviar a Oracle (nodo remoto) solo esta tarea",
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = sendToOracle, onCheckedChange = { sendToOracle = it })
                }
                Text(
                    if (sendToOracle) "ORACLE activo para esta tarea: sin endpoint de inferencia configurado quedara pendiente-de-nodo (no se inventa ninguno)."
                    else "LOCAL: nada sale del telefono (LLM local solo si el governor dice que cabe; si no, plantilla offline desde fuentes).",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MsnGlossButton(
                        text = "Encolar tarea demo",
                        onClick = { state.enqueueAgentTask(query, sendToOracle, isDemo = true) },
                        modifier = Modifier.weight(1f),
                    )
                    MsnGlossButton(
                        text = if (state.isListening) "Escuchando…" else "Dictar",
                        onClick = {
                            if (state.isListening) {
                                state.stopDictation()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    state.startDictation { text -> query = if (query.isBlank()) text else query.trimEnd() + " " + text }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        enabled = state.voiceEngine.isSttAvailable,
                    )
                }
                if (!state.voiceEngine.isSttAvailable) {
                    Text("Dictado no disponible: ${state.voiceEngine.sttUnavailableReason}", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                }
                MsnGlossButton(
                    text = "Abrir resultado",
                    onClick = { showResultDetail = true },
                    modifier = Modifier.fillMaxWidth(),
                    primary = false,
                    enabled = lastTask != null,
                )
            }
        }

        // ---- Cola ----
        Text("Cola persistente local (files/agent_queue.json)", style = MaterialTheme.typography.titleMedium, color = palette.primaryDark)
        if (state.agentTasks.isEmpty()) {
            Text("Sin tareas todavia. Encola la demo e inicia el servicio.")
        }
        state.agentTasks.forEach { t ->
            MsnCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Ruta: ${t.route} · Estado: ${t.taskStatus.label} · ${fmtTs(t.createdMs)}" +
                            if (t.isDemo) " · DEMO (datos ficticios)" else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (t.validatorVerdict.isNotBlank()) {
                        Text("Validacion: ${t.validatorVerdict}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // ---- Resultado de la ultima tarea ----
        if (lastTask != null) {
            MsnCard(
                Modifier.fillMaxWidth(),
                containerColor = if (lastTask.validatorVerdict == "VERIFICADO") palette.okBackground else palette.card,
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Resultado de la ultima tarea", style = MaterialTheme.typography.titleMedium)
                    Text("${lastTask.title} · Ruta ${lastTask.route} · ${lastTask.taskStatus.label} · ${fmtTs(lastTask.updatedMs)}")
                    if (lastTask.governorReason.isNotBlank()) {
                        Text("Governor (RAM): ${lastTask.governorReason}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (lastTask.answer.isNotBlank()) {
                        Text("Aporte (${lastTask.answerKind.ifBlank { "sin generar" }}):", style = MaterialTheme.typography.titleSmall)
                        Text(lastTask.answer, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (lastTask.validatorVerdict.isNotBlank()) {
                        Text("Revision aplicada: ${lastTask.revisionNote}", style = MaterialTheme.typography.bodySmall)
                        Text("Validador de citas: ${lastTask.validatorVerdict} — ${lastTask.validatorReason}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (showResultDetail) {
                        if (lastTask.checklist.isNotEmpty()) {
                            Text("Checklist verificable (segun las fuentes):", style = MaterialTheme.typography.titleSmall)
                            lastTask.checklist.forEach { item -> Text("• $item", style = MaterialTheme.typography.bodyMedium) }
                        }
                        if (lastTask.nextStep.isNotBlank()) {
                            Text("Siguiente paso: ${lastTask.nextStep}", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (lastTask.citedSourceIds.isNotEmpty()) {
                            Text("Fuentes usadas:", style = MaterialTheme.typography.titleSmall)
                            lastTask.citedSourceIds.forEach { id ->
                                val src = BogotaSources.byId(id)
                                if (src != null) {
                                    Text("• [${src.id} · verif. ${src.verifiedDate}] ${src.title} — ${src.entity}\n  ${src.url}", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Text("• $id (fuera del registro)", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (lastTask.mcpCalls.isNotEmpty()) {
                            Text("MCP usado de verdad (evidencia por tarea):", style = MaterialTheme.typography.titleSmall)
                            lastTask.mcpCalls.forEach { c ->
                                Text("• ${c.tool}(${c.paramsSummary}) [${c.mode}] -> ${c.resultSummary}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (lastTask.reminderText.isNotBlank()) {
                            Text(
                                if (lastTask.reminderCreated) "Recordatorio creado en la app: ${lastTask.reminderText}"
                                else "Recordatorio: ${lastTask.reminderText}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        Text("Pulsa «Abrir resultado» para el detalle completo (checklist, fuentes, MCP y recordatorio).", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                    }
                }
            }
        }

        // ---- Configuracion Oracle + MCP ----
        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Nodo Oracle (solo lectura, nunca aprovisiona)", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (oracleCheck.ok) "Estado: configurado."
                    else "Estado: sin_configurar — faltan: ${oracleCheck.missingLabels.joinToString(", ")}.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                oracleCheck.checks.forEach { c ->
                    Text("• ${c.label}: ${if (c.present) "presente" else "FALTA"}${if (c.detail.isNotBlank()) " (${c.detail})" else ""}", style = MaterialTheme.typography.bodySmall)
                }
                @Composable
                fun cfgField(label: String, value: String, onChange: (String) -> Unit) {
                    OutlinedTextField(
                        value = value, onValueChange = onChange,
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(label) }, colors = fieldColors(),
                    )
                }
                cfgField("Tenancy OCID", tenancy) { tenancy = it }
                cfgField("User OCID", userOcid) { userOcid = it }
                cfgField("Region OCI (p. ej. sa-saopaulo-1)", region) { region = it }
                cfgField("Fingerprint de la clave", fingerprint) { fingerprint = it }
                cfgField("Ruta clave .pem en la app (referencia, sin contenido)", keyRef) { keyRef = it }
                cfgField("Endpoint HTTPS MCP de fuentes (opcional, nodo del propietario)", mcpEndpoint) { mcpEndpoint = it }
                Text(
                    "La clave privada se importa solo como referencia en el almacenamiento privado de la app; " +
                        "jamas aparece en pantalla, logs ni en el repositorio. El GET real solo ocurre si pulsas verificar con credenciales reales.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MsnGlossButton(
                        text = "Guardar configuracion",
                        onClick = {
                            state.saveAgentConfig(
                                OracleConfig(
                                    tenancyOcid = tenancy, userOcid = userOcid, region = region,
                                    fingerprint = fingerprint, privateKeyRef = keyRef,
                                    mcpEndpointUrl = mcpEndpoint,
                                )
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    MsnGlossButton(
                        text = "Importar clave .pem",
                        onClick = { pemLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                    )
                }
                MsnGlossButton(
                    text = "Verificar OCI (GET firmado, solo lectura)",
                    onClick = { state.verifyOracleReadOnly() },
                    modifier = Modifier.fillMaxWidth(),
                    primary = false,
                )
                if (state.oracleCheckMessage != null) {
                    Text(state.oracleCheckMessage ?: "", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "MCP: sin endpoint configurado, las tools buscar_fuentes/obtener_fuente corren embebidas offline " +
                        "sobre el mismo registro que sirve el servidor Python stdio del repo (mcp/fuentes_bogota_mcp.py); " +
                        "con endpoint HTTPS configurado, la app lo invoca por JSON-RPC y la evidencia queda en cada tarea.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Red: ninguna salvo (a) GET OCI firmado solo si hay credenciales tuyas, " +
                "(b) endpoint MCP solo si lo configuras y la tarea va por ORACLE/MCP remoto, " +
                "(c) las descargas de catalogo ya existentes. Cola y recordatorios: solo en este telefono.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
        )
    }
}
