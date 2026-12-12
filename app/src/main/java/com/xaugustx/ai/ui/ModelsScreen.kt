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
import androidx.compose.material3.Text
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
import com.xaugustx.ai.data.CompatibilityEvaluator
import com.xaugustx.ai.data.GgufDiscovery
import com.xaugustx.ai.data.InstalledModel
import com.xaugustx.ai.data.ModelCatalog

@Composable
fun ModelsScreen(state: AppState) {
    val palette = LocalMsnPalette.current
    val d = state.device
    LaunchedEffect(Unit) { state.refreshDevice() }
    var confirmDelete by remember { mutableStateOf<InstalledModel?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) state.importModel(uri)
    }

    // Permiso minimo SOLO para consultar MediaStore en API<=32, y solo al
    // pulsar "Buscar GGUF". En API 33+ no existe equivalente granular para
    // .gguf genericos: no se pide nada amplio (nunca MANAGE_EXTERNAL_STORAGE)
    // y la busqueda degrada a carpetas propias + lo ya indexado visible.
    val context = LocalContext.current
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            state.scanForGguf(includeMediaStore = true)
        } else {
            state.scanForGguf(
                includeMediaStore = false,
                degradedReason = "permiso de lectura denegado; solo carpetas propias. El resto importalo con SAF."
            )
        }
    }
    fun startDiscoveryScan() {
        val needsPermission = GgufDiscovery.needsStoragePermissionForMediaStore(Build.VERSION.SDK_INT)
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        if (needsPermission && !granted) {
            storagePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else {
            state.scanForGguf(includeMediaStore = true)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Biblioteca / Selector de modelos", style = MaterialTheme.typography.titleLarge, color = palette.primaryDark)

        // --- Dispositivo y compatibilidad ---
        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Tu dispositivo", style = MaterialTheme.typography.titleMedium)
                Text("Equipo: ${d.manufacturer} ${d.model} · Android ${d.androidRelease} (API ${d.sdkInt})")
                Text("ABI: ${d.abis.joinToString(", ")}" + if (!d.hasSupportedAbi) "  ← NO soportada (se requiere arm64-v8a o x86_64)" else "")
                Text("RAM total: ${CompatibilityEvaluator.formatGb(d.totalRamBytes)} · Disponible aprox: ${CompatibilityEvaluator.formatGb(d.availableRamBytes)}")
                Text("Almacenamiento libre: ${CompatibilityEvaluator.formatGb(d.freeStorageBytes)}")
                Text("Nucleo(s) CPU visibles: ${d.cpuCores}")
                Text(
                    "Recomendacion orientativa (sin promesas de velocidad): " +
                        when {
                            d.totalRamBytes < 3L * 1024 * 1024 * 1024 -> "modelo <=1.5B-3B en Q4_K_M."
                            d.totalRamBytes < 6L * 1024 * 1024 * 1024 -> "Qwen2.5 3B Q4_K_M o Qwen3 4B Q4_K_M con contexto moderado."
                            d.totalRamBytes < 8L * 1024 * 1024 * 1024 -> "Qwen3 4B Q4_K_M."
                            else -> "Qwen3 4B Q4_K_M/Q5_K_M; Qwen2.5 7B Q4_K_M si hay >=8 GB."
                        },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // --- Motor ---
        MsnCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Motor de inferencia", style = MaterialTheme.typography.titleMedium)
                state.engines.forEach { e ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(e.displayName, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (e.isAvailable) "Disponible · " + if (e.isModelLoaded) "modelo cargado: ${e.loadedModelName}" else "sin modelo cargado"
                                else "No disponible: ${e.unavailableReason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (e.isAvailable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                            )
                        }
                        if (state.selectedEngine.id != e.id) {
                            MsnGlossButton(text = "Usar", onClick = { state.selectEngine(e) }, primary = false)
                        } else {
                            Text("Activo", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Text(
                    "Modelo activo: ${state.activeModel?.fileName ?: "ninguno"}" +
                        if (state.isLoadingModel) " · cargando…" else "",
                    style = MaterialTheme.typography.bodySmall
                )
                if (state.activeModel != null) {
                    MsnGlossButton(
                        text = "Descargar modelo de memoria",
                        onClick = { state.unloadActiveModel() },
                        primary = false
                    )
                }
            }
        }

        // --- Instalados ---
        Text("Modelos instalados en el dispositivo", style = MaterialTheme.typography.titleMedium)

        // --- Autodeteccion de .gguf ("buscar solito") ---
        MsnGlossButton(
            text = if (state.isScanningGguf) "Buscando GGUF en el dispositivo…" else "Buscar GGUF en el dispositivo",
            onClick = { startDiscoveryScan() },
            enabled = !state.isScanningGguf,
            modifier = Modifier.fillMaxWidth(),
            primary = true
        )
        Text(
            "Busca solo: las carpetas propias de la app y los .gguf que MediaStore tiene indexados " +
                "en este equipo. Cada archivo nuevo se registra con su SHA-256; si coincide con el " +
                "catalogo oficial (p. ej. Qwen3 4B Q4_K_M) queda verificado y usable SIN volver a " +
                "descargarlo, y si no coincide queda como importado sin verificar. Lo de fuera se lleva " +
                "a la carpeta privada de la app segun el ajuste de Configuracion (por defecto Mover: copia " +
                "verificada primero y original borrado solo despues; si el sistema no deja borrarlo queda " +
                "la copia y el original, con aviso), y lo ya presente no se duplica ni se mueve. " +
                "Limite honesto: con el almacenamiento con ambito de Android solo se puede autodetectar " +
                "lo propio o lo indexado por MediaStore; cualquier otro .gguf requiere el importador " +
                "SAF de abajo. En Android 13+ no se pide permiso amplio de archivos para esto.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )
        if (state.lastDiscoverySummary.isNotBlank()) {
            Text(
                state.lastDiscoverySummary,
                style = MaterialTheme.typography.bodySmall,
                color = palette.primaryDark
            )
        }
        if (state.installedModels.isEmpty()) {
            Text("Ninguno todavia. Busca en el dispositivo, descarga uno del catalogo oficial o importa un .gguf con el boton inferior.")
        }
        state.installedModels.filter { !it.isSplitPart }.forEach { m ->
            val verdict = CompatibilityEvaluator.evaluateLoad(
                m.sizeBytes, d.totalRamBytes, d.availableRamBytes, state.settings.contextSize
            )
            MsnCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(m.fileName, style = MaterialTheme.typography.titleSmall)
                    Text("Tamano: ${CompatibilityEvaluator.formatMb(m.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        when {
                            m.catalogId != null && m.verified && !m.sourceUrl.isNullOrBlank() -> "Catalogo: ${m.catalogId} · SHA-256 verificado en la descarga"
                            m.catalogId != null && m.verified -> "Catalogo: ${m.catalogId} · SHA-256 verificado (encontrado en el dispositivo, sin descarga)"
                            m.catalogId != null -> "Catalogo: ${m.catalogId} · SIN verificar (revisa su SHA)"
                            else -> "Importado localmente por SAF · origen no certificado por la app"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (m.sha256 != null) {
                        Text("SHA-256: ${m.sha256.take(24)}…", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "[${verdict.level.name}] ${verdict.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = when (verdict.level.name) {
                            "BLOCKED" -> MaterialTheme.colorScheme.error
                            "WARNING" -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (confirmDelete?.fileName == m.fileName) {
                        Text("¿Borrar este modelo del dispositivo? Esta accion no se puede deshacer.", color = MaterialTheme.colorScheme.error)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MsnGlossButton(
                                text = "Si, borrar",
                                onClick = { state.deleteModel(m); confirmDelete = null },
                                danger = true
                            )
                            MsnGlossButton(
                                text = "Cancelar",
                                onClick = { confirmDelete = null },
                                primary = false
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MsnGlossButton(
                                text = "Cargar",
                                onClick = { state.loadModel(m) },
                                enabled = !state.isLoadingModel && verdict.level.name != "BLOCKED",
                                primary = true
                            )
                            MsnGlossButton(
                                text = "Verificar SHA",
                                onClick = { state.verifyModel(m) },
                                primary = false
                            )
                            MsnGlossButton(
                                text = "Borrar",
                                onClick = { confirmDelete = m },
                                primary = false,
                                danger = true
                            )
                        }
                    }
                }
            }
        }
        MsnGlossButton(
            text = "Importar .gguf desde el dispositivo (SAF)",
            onClick = { importLauncher.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth(),
            primary = false
        )
        Text(
            "La importacion copia el archivo elegido por ti a la carpeta privada de la app " +
                "y calcula su SHA-256. No se ejecuta codigo del modelo (trust_remote_code prohibido).",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(4.dp))
        Text("Catalogo oficial (descarga solo tras tu accion expresa)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Fuentes fijadas en Hugging Face, organizacion Qwen. Cada archivo se verifica con " +
                "SHA-256 antes de quedar usable. Sin conexion no se descarga nada; el chat offline no se ve afectado.",
            style = MaterialTheme.typography.bodySmall
        )
        ModelCatalog.entries.forEach { entry ->
            val already = state.installedModels.any { it.catalogId == entry.id && it.verified }
            MsnCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${entry.displayName} — ${entry.license}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Repo: ${entry.repo.ifBlank { "—" }} · Cuantizacion: ${entry.quantLabel} · " +
                            "Tamano: ${if (entry.files.isEmpty()) "—" else CompatibilityEvaluator.formatMb(entry.totalSizeBytes)}" +
                            (if (entry.files.size > 1) " (${entry.files.size} archivos)" else "") +
                            " · RAM recomendada >= ${entry.recommendedMinRamGb} GB",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (entry.files.isNotEmpty()) {
                        Text(
                            "SHA-256: " + entry.files.joinToString(" · ") { it.sha256.take(16) + "…" },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (entry.notes.isNotBlank()) {
                        Text(entry.notes, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!entry.downloadable) {
                        Text(
                            "No ofrecido como descarga: ${entry.notOfferedReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (already) {
                        Text("Ya instalado y verificado en este dispositivo.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        val dlVerdict = CompatibilityEvaluator.evaluateDownload(entry.totalSizeBytes, d.freeStorageBytes)
                        Text(dlVerdict.message, style = MaterialTheme.typography.bodySmall)
                        if (dlVerdict.level.name != "BLOCKED") {
                            MsnGlossButton(
                                text = "Descargar y verificar (SHA-256)",
                                onClick = { state.downloadEntry(entry) },
                                primary = true
                            )
                        }
                    }
                }
            }
        }
    }
}
