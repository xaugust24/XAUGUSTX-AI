package com.xaugustx.ai.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xaugustx.ai.data.AppSettings
import com.xaugustx.ai.data.ChatMessage
import com.xaugustx.ai.data.ChatTemplate
import com.xaugustx.ai.data.CatalogEntry
import com.xaugustx.ai.data.CompatibilityEvaluator
import com.xaugustx.ai.data.Conversation
import com.xaugustx.ai.data.ConversationMode
import com.xaugustx.ai.data.CrisisSignals
import com.xaugustx.ai.data.DeviceInfo
import com.xaugustx.ai.data.DeviceInfoReader
import com.xaugustx.ai.data.DiscoveryOrigin
import com.xaugustx.ai.data.GgufScanner
import com.xaugustx.ai.data.HistoryStore
import com.xaugustx.ai.data.InstalledModel
import com.xaugustx.ai.data.ModelStore
import com.xaugustx.ai.data.RegistrationKind
import com.xaugustx.ai.data.SettingsStore
import com.xaugustx.ai.data.Sha256
import com.xaugustx.ai.engine.InferenceEngine
import com.xaugustx.ai.engine.LlamaCppEngine
import com.xaugustx.ai.engine.LiteRtLmEngine
import com.xaugustx.ai.engine.LoadResult
import com.xaugustx.ai.net.DownloadState
import com.xaugustx.ai.net.ModelDownloader
import com.xaugustx.ai.voice.AndroidVoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Estado unico de la app (sin librerias extra de navegacion/DI).
 * Todo el trabajo pesado (descarga, SHA, inferencia) va en Dispatchers.IO.
 */
class AppState(private val appContext: Context, private val scope: CoroutineScope) {

    private val settingsStore = SettingsStore(appContext)
    val modelStore = ModelStore(appContext)
    private val historyStore = HistoryStore(File(appContext.filesDir, "history.json"))
    private val downloader = ModelDownloader(modelStore.modelsDir)

    // Item 30: cola persistente del Agente-Oracle + configuracion OCI/MCP.
    val agentTaskStore = com.xaugustx.ai.data.AgentTaskStore(appContext.filesDir)
    val agentSettingsStore = com.xaugustx.ai.data.AgentSettingsStore(appContext)
    var agentTasks by mutableStateOf<List<com.xaugustx.ai.agent.AgentTask>>(emptyList())
        private set
    var agentConfig by mutableStateOf(agentSettingsStore.load())
        private set
    /** Tick para que la pantalla Agente-Oracle repinte estado del servicio/cola. */
    var agentServiceTick by mutableStateOf(0)
        private set
    var oracleCheckMessage by mutableStateOf<String?>(null)
        private set

    val llamaEngine = LlamaCppEngine()
    val liteRtEngine = LiteRtLmEngine()
    val engines: List<InferenceEngine> = listOf(llamaEngine, liteRtEngine)
    var selectedEngine by mutableStateOf<InferenceEngine>(llamaEngine)

    /** Motor de voz offline (TTS/STT del sistema Android en espanol). */
    val voiceEngine = AndroidVoiceEngine(appContext)

    /** Modo de la conversacion en curso (etiqueta el historial). */
    var currentMode by mutableStateOf(ConversationMode.NORMAL)
        private set

    /** true cuando el ultimo mensaje del usuario activa la guia de crisis local. */
    var crisisDetected by mutableStateOf(false)
        private set

    /** Incrementa cuando cambia la disponibilidad TTS/STT (init asincrono del sistema). */
    var voiceTick by mutableStateOf(0)
        private set

    var isListening by mutableStateOf(false)
        private set
    var isSpeaking by mutableStateOf(false)
        private set

    var settings by mutableStateOf(settingsStore.load())
        private set
    var device by mutableStateOf(DeviceInfoReader.read(appContext))
        private set
    var installedModels by mutableStateOf<List<InstalledModel>>(emptyList())
        private set
    var conversations by mutableStateOf<List<Conversation>>(emptyList())
        private set

    /** Autodeteccion de .gguf en curso (arranque o boton en Biblioteca). */
    var isScanningGguf by mutableStateOf(false)
        private set

    /** Resumen legible de la ultima busqueda de .gguf (para Biblioteca). */
    var lastDiscoverySummary by mutableStateOf("")
        private set

    var downloadState by mutableStateOf<DownloadState>(DownloadState.Idle)
        private set
    var isOnline by mutableStateOf(false)
        private set
    var isMetered by mutableStateOf(false)
        private set

    var statusMessage by mutableStateOf<String?>(null)
    var errorMessage by mutableStateOf<String?>(null)

    var activeModel: InstalledModel? by mutableStateOf(null)
        private set
    var isLoadingModel by mutableStateOf(false)
        private set
    var isGenerating by mutableStateOf(false)
        private set

    // Conversacion en curso (persistida en el primer mensaje).
    var currentConversationId by mutableStateOf<String?>(null)
        private set
    val currentMessages = mutableStateListOf<ChatMessage>()
    var currentModelFileName by mutableStateOf("")
        private set

    init {
        refreshModels()
        conversations = historyStore.loadAll()
        agentTasks = agentTaskStore.loadTasks()
        refreshConnectivity()
        currentMode = settings.conversationMode
        // TextToSpeech se inicializa de forma asincrona: refrescar la UI al estar listo.
        scope.launch {
            repeat(12) {
                delay(500)
                val was = voiceEngine.isTtsReady
                voiceEngine.refreshTtsState()
                if (voiceEngine.isTtsReady != was) voiceTick++
            }
        }
        // Autodeteccion silenciosa al arrancar ("buscar solito"): escanea
        // las carpetas propias y, si el sistema ya lo permite sin prompt,
        // MediaStore. Sin prompt al arrancar: el permiso (API<=32) solo se
        // pide cuando el usuario pulsa "Buscar GGUF" en Biblioteca.
        scope.launch {
            scanForGgufInternal(includeMediaStore = true, announce = false)
        }
    }

    // ---------------- Modo de conversacion ----------------

    fun selectChatMode(mode: ConversationMode) {
        clearBanners()
        if (isGenerating) {
            errorMessage = "Espera a que termine la generacion actual para cambiar de modo."
            return
        }
        stopSpeaking()
        currentMode = mode
        crisisDetected = false
        settings = settings.copy(mode = mode.name)
        settingsStore.save(settings)
        if (currentMessages.isNotEmpty()) {
            // La conversacion anterior queda guardada con su propia etiqueta de modo.
            currentConversationId = null
            currentMessages.clear()
            currentModelFileName = activeModel?.fileName ?: ""
            statusMessage = "Modo ${mode.label}. Nueva conversacion (la anterior quedo en Historial con su modo)."
        } else {
            statusMessage = "Modo ${mode.label}: ${mode.description}"
        }
    }

    fun dismissCrisis() {
        crisisDetected = false
    }

    // ---------------- Voz offline ----------------

    fun refreshVoiceState() {
        voiceEngine.refreshTtsState()
        voiceTick++
    }

    fun speak(text: String) {
        refreshVoiceState()
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!voiceEngine.isTtsReady) {
            errorMessage = "Lectura de voz no disponible: ${voiceEngine.ttsUnavailableReason}"
            return
        }
        isSpeaking = true
        voiceEngine.speak(clean) { err ->
            isSpeaking = false
            errorMessage = err
        }
        // TextToSpeech no expone fin fiable aqui; el boton Detener para la lectura.
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
        isSpeaking = false
    }

    fun startDictation(onText: (String) -> Unit) {
        clearBanners()
        if (!voiceEngine.isSttAvailable) {
            errorMessage = "Dictado no disponible: ${voiceEngine.sttUnavailableReason}"
            return
        }
        isListening = true
        voiceEngine.startListening(
            onResult = { text ->
                isListening = false
                onText(text)
            },
            onError = { err ->
                isListening = false
                errorMessage = err
            }
        )
    }

    fun stopDictation() {
        voiceEngine.stopListening()
        isListening = false
    }

    fun clearBanners() {
        statusMessage = null
        errorMessage = null
    }

    fun refreshDevice() {
        device = DeviceInfoReader.read(appContext)
    }

    fun refreshModels() {
        installedModels = modelStore.listInstalled()
        val activeName = settings.activeModelFileName
        if (activeName.isNotBlank() && activeModel == null) {
            activeModel = installedModels.firstOrNull { it.fileName == activeName }
        }
        if (activeModel != null && installedModels.none { it.fileName == activeModel!!.fileName }) {
            activeModel = null
        }
    }

    fun refreshConnectivity() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = net?.let { cm.getNetworkCapabilities(it) }
        isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        // NET_CAPABILITY_METERED no esta en el SDK de compilacion de esta config;
        // se deriva de forma conservadora: red sin NOT_METERED = medida.
        isMetered = isOnline &&
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
    }

    fun saveSettings(s: AppSettings) {
        settings = s
        settingsStore.save(s)
        statusMessage = "Configuracion guardada."
    }

    fun selectEngine(e: InferenceEngine) {
        if (selectedEngine.isModelLoaded) selectedEngine.unloadModel()
        selectedEngine = e
        if (e.isAvailable) {
            statusMessage = "Motor seleccionado: ${e.displayName}"
        } else {
            errorMessage = "${e.displayName} no disponible: ${e.unavailableReason}"
        }
    }

    // ---------------- Modelos ----------------

    fun loadModel(model: InstalledModel) {
        clearBanners()
        refreshDevice()
        if (!device.hasSupportedAbi) {
            errorMessage = "ABI no soportada (${device.primaryAbi}). Esta version trae " +
                "llama.cpp para arm64-v8a y x86_64."
            return
        }
        val verdict = CompatibilityEvaluator.evaluateLoad(
            modelSizeBytes = model.sizeBytes,
            totalRamBytes = device.totalRamBytes,
            availableRamBytes = device.availableRamBytes,
            contextSize = settings.contextSize,
        )
        if (verdict.level.name == "BLOCKED") {
            errorMessage = verdict.message
            return
        }
        if (verdict.level.name == "WARNING") {
            statusMessage = verdict.message
        }
        if (!selectedEngine.isAvailable) {
            errorMessage = "Motor no disponible: ${selectedEngine.unavailableReason}"
            return
        }
        isLoadingModel = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                selectedEngine.loadModel(model.file, settings.contextSize, settings.threads)
            }
            isLoadingModel = false
            when (result) {
                is LoadResult.Ok -> {
                    activeModel = model
                    currentModelFileName = model.fileName
                    saveSettings(settings.copy(activeModelFileName = model.fileName))
                    statusMessage = "Modelo cargado: ${model.fileName} (${verdict.message})"
                }
                is LoadResult.Error -> errorMessage = result.message
            }
        }
    }

    fun unloadActiveModel() {
        selectedEngine.unloadModel()
        activeModel = null
        saveSettings(settings.copy(activeModelFileName = ""))
        statusMessage = "Modelo descargado de memoria."
    }

    fun deleteModel(model: InstalledModel) {
        if (activeModel?.fileName == model.fileName && selectedEngine.isModelLoaded) {
            selectedEngine.unloadModel()
            activeModel = null
        }
        val ok = modelStore.delete(model)
        refreshModels()
        if (ok) statusMessage = "Modelo borrado: ${model.fileName}" else errorMessage = "No se pudo borrar ${model.fileName}"
    }

    fun verifyModel(model: InstalledModel) {
        clearBanners()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val sha = Sha256.ofFile(model.file)
                Triple(sha, model.sha256, sha.equals(model.sha256, ignoreCase = true))
            }
            statusMessage = if (result.third && result.second != null) {
                "SHA-256 OK (${model.fileName}): ${result.first.take(16)}… coincide con el registrado."
            } else if (result.second == null) {
                "SHA-256 calculado (${model.fileName}): ${result.first} (sin hash registrado previo)."
            } else {
                "SHA-256 NO coincide (${model.fileName}). Registrado: ${result.second}, calculado: ${result.first}."
            }
        }
    }

    fun importModel(uri: Uri) {
        clearBanners()
        scope.launch {
            try {
                val (imported, transfer) = withContext(Dispatchers.IO) {
                    modelStore.importFromUri(appContext, uri, settings.transferMode)
                }
                refreshModels()
                val transferText = when {
                    transfer.moved -> "Movido a la carpeta privada (original borrado tras verificar la copia)."
                    transfer.retainedReason == "delete_failed" ->
                        "Copia guardada y verificada; sin permiso para borrar el original (conservado)."
                    else -> "Copiado a la carpeta privada (original conservado)."
                }
                val originText = if (imported.verified) {
                    "SHA-256 coincide con el catalogo oficial (${imported.catalogId}): verificado."
                } else {
                    "Origen local no certificado por la app (importado sin verificar)."
                }
                statusMessage = "Modelo importado: ${imported.fileName} (${CompatibilityEvaluator.formatMb(imported.sizeBytes)}). " +
                    "SHA-256 registrado: ${imported.sha256?.take(16)}… $originText $transferText"
            } catch (e: Exception) {
                errorMessage = "Error al importar: ${e.message}"
            }
        }
    }

    /** Cambia el tema visual al instante y lo persiste (configuracion). */
    fun setAppTheme(theme: com.xaugustx.ai.data.AppTheme) {
        if (settings.appTheme == theme) return
        settings = settings.copy(theme = theme.name)
        settingsStore.save(settings)
        statusMessage = "Tema: ${theme.label}."
    }

    /**
     * Busqueda manual de .gguf ("Buscar GGUF en el dispositivo"): carpetas
     * propias siempre; MediaStore solo si [includeMediaStore]. Lo que ya
     * esta en Biblioteca no se duplica; lo que coincide con el catalogo se
     * marca verificado SIN descargar; el resto queda importado no verificado.
     */
    fun scanForGguf(includeMediaStore: Boolean = true, degradedReason: String? = null) {
        scope.launch {
            scanForGgufInternal(
                includeMediaStore = includeMediaStore,
                announce = true,
                degradedReason = degradedReason,
            )
        }
    }

    private suspend fun scanForGgufInternal(
        includeMediaStore: Boolean,
        announce: Boolean,
        degradedReason: String? = null,
    ) {
        if (isScanningGguf) return
        isScanningGguf = true
        try {
            val summary = withContext(Dispatchers.IO) {
                data class Source(val file: File, val origin: DiscoveryOrigin, val mediaUri: Uri?)
                val sources = mutableListOf<Source>()
                sources += GgufScanner.ownFolderFiles(appContext).map { (f, o) -> Source(f, o, null) }
                var mediaNote: String? = degradedReason
                if (includeMediaStore) {
                    val media = GgufScanner.mediaStoreFiles(appContext)
                    sources += media.hits.map { Source(it.file, DiscoveryOrigin.MEDIASTORE, it.uri) }
                    if (media.degradedReason != null) mediaNote = media.degradedReason
                }
                // Deduplicar fuentes que apuntan al mismo archivo fisico.
                val distinct = LinkedHashMap<String, Source>()
                for (src in sources) {
                    val key = runCatching { src.file.canonicalPath }.getOrElse { src.file.absolutePath }
                    // Si la misma ruta viene tambien por MediaStore, conservar su Uri.
                    val prev = distinct[key]
                    if (prev == null || (prev.mediaUri == null && src.mediaUri != null)) distinct[key] = src
                }

                var found = 0
                var verified = 0
                var imported = 0
                var skipped = 0
                var moved = 0
                var copied = 0
                var retainedOriginal = 0
                var errors = 0
                var firstError: String? = null
                for (src in distinct.values) {
                    try {
                        val result = modelStore.registerDiscoveredFile(
                            source = src.file,
                            origin = src.origin,
                            mode = settings.transferMode,
                            mediaUri = src.mediaUri,
                        )
                        found++
                        when (result.decision.kind) {
                            RegistrationKind.REGISTER_VERIFIED -> verified++
                            RegistrationKind.REGISTER_IMPORTED -> imported++
                            RegistrationKind.SKIP_DUPLICATE -> skipped++
                        }
                        val transfer = result.transfer
                        if (transfer != null) {
                            when {
                                transfer.moved -> moved++
                                transfer.retainedReason == "delete_failed" -> {
                                    copied++
                                    retainedOriginal++
                                }
                                transfer.copied -> copied++
                            }
                        }
                    } catch (e: Exception) {
                        errors++
                        if (firstError == null) firstError = "${src.file.name}: ${e.message}"
                    }
                }
                buildString {
                    append("Busqueda de GGUF: ")
                    append("$found encontrado(s) · ")
                    append("$verified verificado(s) del catalogo · ")
                    append("$imported importado(s) sin verificar · ")
                    append("$skipped ya estaban en Biblioteca · ")
                    append("$moved movido(s) a la app · $copied copiado(s)")
                    if (retainedOriginal > 0) {
                        append(" · $retainedOriginal con copia guardada y original conservado (sin permiso para mover)")
                    }
                    if (errors > 0) append(" · $errors con error (original intacto" + (firstError?.let { ": $it" } ?: "") + ")")
                    if (mediaNote != null) append(" · MediaStore degradado: $mediaNote")
                }
            }
            refreshModels()
            lastDiscoverySummary = summary
            if (announce) {
                clearBanners()
                statusMessage = summary
            }
        } catch (e: Exception) {
            lastDiscoverySummary = "Error al buscar GGUF: ${e.message}"
            if (announce) {
                clearBanners()
                errorMessage = "Error al buscar GGUF: ${e.message}"
            }
        } finally {
            isScanningGguf = false
        }
    }

    fun downloadEntry(entry: CatalogEntry) {
        clearBanners()
        refreshDevice()
        refreshConnectivity()
        if (!entry.downloadable) {
            errorMessage = entry.notOfferedReason ?: "Entrada no descargable."
            return
        }
        if (!isOnline) {
            errorMessage = "Sin conexion a internet. La descarga de modelos la necesita; el chat no."
            return
        }
        if (isMetered && !settings.allowMeteredDownloads) {
            errorMessage = "Red de pago detectada. Activa 'Permitir descargas en red de pago' " +
                "en Configuracion si aceptas el coste, o usa Wi-Fi."
            return
        }
        val verdict = CompatibilityEvaluator.evaluateDownload(entry.totalSizeBytes, device.freeStorageBytes)
        if (verdict.level.name == "BLOCKED") {
            errorMessage = verdict.message
            return
        }
        statusMessage = verdict.message
        scope.launch {
            try {
                val primary = withContext(Dispatchers.IO) {
                    downloader.downloadEntry(entry.id, entry.files) { st ->
                        scope.launch(Dispatchers.Main) { downloadState = st }
                    }
                }
                // Metadato con el SHA por archivo verificado dentro del downloader.
                // Para splits guardamos el SHA de la parte primaria y la lista completa en el texto.
                modelStore.writeMeta(
                    primary,
                    catalogId = entry.id,
                    sha256 = entry.files.first().sha256,
                    sourceUrl = entry.files.first().url,
                    verified = true,
                )
                entry.files.drop(1).forEach { cf ->
                    val f = File(modelStore.modelsDir, cf.fileName)
                    if (f.isFile) modelStore.writeMeta(f, entry.id, cf.sha256, cf.url, true)
                }
                downloadState = DownloadState.Done(entry.id, "Descargado y verificado (SHA-256): ${primary.name}")
                refreshModels()
                statusMessage = "Modelo descargado y verificado: ${primary.name}. " +
                    "Ya es usable offline; pulsa Cargar en Biblioteca."
            } catch (e: ModelDownloader.CancelledException) {
                downloadState = DownloadState.Cancelled
                statusMessage = "Descarga cancelada. El archivo temporal fue borrado."
            } catch (e: Exception) {
                downloadState = DownloadState.Failed(entry.id, e.message ?: "Error de descarga")
                errorMessage = "Error de descarga: ${e.message}"
            }
        }
    }

    fun cancelDownload() {
        downloader.cancel()
    }

    // ---------------- Chat / historial ----------------

    fun newChat() {
        stopSpeaking()
        currentConversationId = null
        currentMessages.clear()
        crisisDetected = false
        currentModelFileName = activeModel?.fileName ?: ""
        clearBanners()
    }

    fun openConversation(id: String) {
        val c = conversations.firstOrNull { it.id == id } ?: return
        currentConversationId = c.id
        currentMessages.clear()
        currentMessages.addAll(c.messages)
        currentModelFileName = c.modelFileName
        currentMode = c.conversationMode
        crisisDetected = false
        settings = settings.copy(mode = c.conversationMode.name)
        settingsStore.save(settings)
        clearBanners()
    }

    fun deleteConversation(id: String) {
        conversations = historyStore.delete(id, conversations)
        if (currentConversationId == id) newChat()
        statusMessage = "Conversacion borrada."
    }

    fun clearAllHistory() {
        historyStore.clearAll()
        conversations = emptyList()
        newChat()
        statusMessage = "Historial local borrado por completo."
    }

    fun stopGeneration() {
        selectedEngine.stopGeneration()
    }

    fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || isGenerating) return
        clearBanners()
        if (!selectedEngine.isModelLoaded) {
            errorMessage = "No hay ningun modelo cargado. Ve a Biblioteca, descarga o importa " +
                "un .gguf y pulsa Cargar. XAUGUSTX AI no simula respuestas sin modelo."
            return
        }
        val userMsg = ChatMessage("user", trimmed)
        currentMessages.add(userMsg)
        // Guia de crisis local (sin IA ni red): visible en la UI aunque el modelo responda.
        crisisDetected = CrisisSignals.detectsRisk(trimmed)

        val convId = currentConversationId ?: UUID.randomUUID().toString()
        currentConversationId = convId
        val modelName = activeModel?.fileName ?: currentModelFileName
        currentModelFileName = modelName

        val prompt = ChatTemplate.formatQwenChatMl(
            settings.systemPromptFor(currentMode),
            currentMessages.toList(),
        )

        val assistantIndex = currentMessages.size
        currentMessages.add(ChatMessage("assistant", ""))
        isGenerating = true
        val acc = StringBuilder()

        scope.launch {
            try {
                val full = withContext(Dispatchers.IO) {
                    selectedEngine.generate(prompt, settings.maxNewTokens, settings.temperature) { token ->
                        acc.append(token)
                        scope.launch(Dispatchers.Main) {
                            if (assistantIndex < currentMessages.size) {
                                currentMessages[assistantIndex] =
                                    currentMessages[assistantIndex].copy(content = acc.toString())
                            }
                        }
                    }
                }
                val finalText = if (full.isNotBlank()) full else acc.toString()
                if (assistantIndex < currentMessages.size) {
                    currentMessages[assistantIndex] =
                        currentMessages[assistantIndex].copy(content = finalText)
                }
                persistCurrentConversation(convId, modelName)
            } catch (e: Exception) {
                val err = "Error de inferencia (${selectedEngine.displayName}): ${e.message}"
                if (assistantIndex < currentMessages.size) {
                    currentMessages[assistantIndex] = currentMessages[assistantIndex].copy(content = err)
                }
                errorMessage = err
                persistCurrentConversation(convId, modelName)
            } finally {
                isGenerating = false
            }
        }
    }

    private fun persistCurrentConversation(convId: String, modelName: String) {
        val existing = conversations.firstOrNull { it.id == convId }
        val title = existing?.title?.takeIf { it.isNotBlank() && it != "Conversacion" }
            ?: currentMessages.firstOrNull { it.role == "user" }?.content?.take(48)
            ?: "Conversacion"
        val conv = Conversation(
            id = convId,
            title = title,
            modelFileName = modelName,
            mode = currentMode.name,
            messages = currentMessages.toMutableList(),
            createdAtMs = existing?.createdAtMs ?: System.currentTimeMillis(),
            updatedAtMs = System.currentTimeMillis(),
        )
        conversations = historyStore.upsert(conv, conversations)
    }

    // ---------------- Agente-Oracle (item 30) ----------------

    val lastAgentTask: com.xaugustx.ai.agent.AgentTask?
        get() = agentTasks.maxByOrNull { it.createdMs }

    fun refreshAgentQueue() {
        agentTasks = agentTaskStore.loadTasks()
        agentConfig = agentSettingsStore.load()
        agentServiceTick++
    }

    fun enqueueAgentTask(query: String, sendToOracle: Boolean, isDemo: Boolean) {
        clearBanners()
        val clean = query.trim()
        if (clean.isEmpty()) {
            errorMessage = "Escribe una consulta o usa la tarea demo."
            return
        }
        val task = com.xaugustx.ai.agent.AgentTask(
            title = if (isDemo) "Demo Bogota: encuesta Sisbén IV (ficticio)" else "Tarea: ${clean.take(42)}",
            query = clean,
            isDemo = isDemo,
            sendToOracle = sendToOracle,
            route = if (sendToOracle) {
                com.xaugustx.ai.agent.TaskRoute.ORACLE.name
            } else {
                com.xaugustx.ai.agent.TaskRoute.LOCAL.name
            },
        )
        agentTasks = agentTaskStore.upsert(task)
        statusMessage = if (sendToOracle) {
            "Tarea encolada con ruta ORACLE (interruptor activo solo para esta tarea). " +
                "Sin endpoint de inferencia configurado quedara pendiente-de-nodo; nada se inventa."
        } else {
            "Tarea encolada con ruta LOCAL. Nada sale del telefono. Inicia el servicio en Agente-Oracle para procesarla en segundo plano."
        }
    }

    fun startAgentService() {
        clearBanners()
        refreshDevice()
        com.xaugustx.ai.agent.AgentForegroundService.start(appContext)
        agentServiceTick++
        statusMessage = "Servicio en segundo plano iniciado (notificacion permanente visible). " +
            "Procesa la cola en serie con governor de RAM."
    }

    fun stopAgentService() {
        com.xaugustx.ai.agent.AgentForegroundService.stop(appContext)
        agentServiceTick++
        statusMessage = "Servicio en segundo plano detenido. La cola persistida queda en el telefono."
    }

    fun saveAgentConfig(config: com.xaugustx.ai.oracle.OracleConfig) {
        agentSettingsStore.save(config)
        agentConfig = agentSettingsStore.load()
        oracleCheckMessage = null
        statusMessage = "Configuracion Agente-Oracle guardada (solo referencias locales; ninguna clave en claro)."
    }

    /**
     * Importa la clave .pem elegida por el usuario (SAF) SOLO como referencia
     * privada en files/. Su contenido nunca se muestra, registra ni commitea.
     */
    fun importOracleKey(uri: Uri) {
        clearBanners()
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val dest = File(appContext.filesDir, com.xaugustx.ai.oracle.OracleAndroidClient.PRIVATE_KEY_FILE_NAME)
                    val input = appContext.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("No se pudo abrir el .pem elegido.")
                    input.use { ins -> dest.outputStream().use { out -> ins.copyTo(out) } }
                    dest.length()
                }
                saveAgentConfig(
                    agentConfig.copy(
                        privateKeyRef = com.xaugustx.ai.oracle.OracleAndroidClient.PRIVATE_KEY_FILE_NAME
                    )
                )
                statusMessage = "Clave OCI importada como referencia privada en la app ($bytes bytes). " +
                    "Su contenido nunca aparece en pantalla ni en registros."
            } catch (e: Exception) {
                errorMessage = "Error al importar la clave OCI: ${e.message}"
            }
        }
    }

    /** GET OCI firmado de solo lectura, solo si hay credenciales reales configuradas. */
    fun verifyOracleReadOnly() {
        clearBanners()
        oracleCheckMessage = "Verificando OCI (GET firmado, solo lectura)..."
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                com.xaugustx.ai.oracle.OracleAndroidClient.getInstancesReadOnly(appContext, agentConfig)
            }
            oracleCheckMessage = "[${result.status}] ${result.message}"
            if (result.ok) statusMessage = oracleCheckMessage else errorMessage = oracleCheckMessage
        }
    }
}
