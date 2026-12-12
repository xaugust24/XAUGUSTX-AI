package com.xaugustx.ai.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.xaugustx.ai.MainActivity
import com.xaugustx.ai.data.AgentSettingsStore
import com.xaugustx.ai.data.AgentTaskStore
import com.xaugustx.ai.data.ChatMessage
import com.xaugustx.ai.data.ChatTemplate
import com.xaugustx.ai.data.ConversationMode
import com.xaugustx.ai.data.DeviceInfoReader

/**
 * Servicio en primer plano VISIBLE del coordinador gama baja (item 30).
 * Solo lo inicia la accion explicita del usuario en la pantalla
 * Agente-Oracle; lleva notificacion permanente, tipo dataSync declarado
 * para Android 14/15 y wakelock parcial con timeout. Procesa la cola
 * persistente EN SERIE (un hilo, una tarea a la vez) aplicando el
 * governor: con RAM baja difiere/serializa y lo explica, nunca fuerza
 * concurrencia ni carga IA pesada si no cabe.
 */
class AgentForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile private var stopped: Boolean = false
    private var worker: Thread? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Agente XAUGUSTX (segundo plano)", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat(buildNotification(lastStatusText.ifBlank { "Coordinador listo: en espera de tareas (en serie)." }))
        acquireWakeLock()
        if (worker?.isAlive != true) {
            stopped = false
            worker = Thread({ runLoop() }, "xaugustx-agent-queue").apply { isDaemon = true; start() }
        }
        lastStatusText = "Servicio iniciado por el usuario. Procesando la cola en serie."
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopped = true
        isRunning = false
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
        wakeLock = null
        worker?.interrupt()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "xaugustx:agente-oracle").apply {
                setReferenceCounted(false)
                acquire(WAKELOCK_TIMEOUT_MS)
            }
        } catch (_: Exception) {
            // Sin wakelock el servicio sigue visible; el governor difiere si hace falta.
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("XAUGUSTX AI — Agente en segundo plano")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openApp)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun updateNotification(text: String) {
        lastStatusText = text
        try {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification(text))
        } catch (_: Exception) {
        }
    }

    private fun runLoop() {
        val appState = MainActivity.appStateRef
        val store = appState?.agentTaskStore ?: AgentTaskStore(filesDir)
        val settingsStore = appState?.agentSettingsStore ?: AgentSettingsStore(applicationContext)
        while (!stopped) {
            try {
                val tasks = store.loadTasks()
                val next = tasks.firstOrNull {
                    it.status == TaskStatus.QUEUED.name || it.status == TaskStatus.DEFERRED.name
                }
                if (next == null) {
                    Thread.sleep(2_000)
                    continue
                }
                updateNotification("Procesando: ${next.title}")
                val running = next.copy(
                    status = TaskStatus.RUNNING.name,
                    updatedMs = System.currentTimeMillis(),
                )
                store.upsert(running)

                val device = DeviceInfoReader.read(applicationContext)
                val engine = appState?.selectedEngine
                val modelLoaded = engine?.isModelLoaded == true
                val modelSize = appState?.activeModel?.sizeBytes ?: 0L
                val governorInput = GovernorInput(
                    freeRamBytes = device.availableRamBytes,
                    totalRamBytes = device.totalRamBytes,
                    modelSizeBytes = modelSize,
                    modelLoaded = modelLoaded,
                    batteryPercent = device.batteryPercent,
                    thermalStatus = device.thermalStatus,
                    pendingCount = tasks.count { !it.isFinished },
                )
                val oracleConfig = settingsStore.load()
                val mcp: FuentesMcpClient = if (oracleConfig.mcpEndpointUrl.trim().startsWith("https://")) {
                    HttpFuentesMcpClient(oracleConfig.mcpEndpointUrl.trim())
                } else {
                    EmbeddedFuentesMcpClient()
                }
                val localLlm: ((String) -> String)? = if (modelLoaded && engine != null && appState != null) {
                    { prompt ->
                        val chatml = ChatTemplate.formatQwenChatMl(
                            appState.settings.systemPromptFor(ConversationMode.NORMAL),
                            listOf(ChatMessage("user", prompt)),
                        )
                        engine.generate(chatml, 512, 0.7f) { }
                    }
                } else null

                val result = AgentProcessor.process(
                    task = running,
                    governorInput = governorInput,
                    mcp = mcp,
                    localLlm = localLlm,
                    oracleInferenceEndpoint = null,
                )
                store.upsert(result)
                if (result.reminderCreated || result.reminderText.isNotBlank()) {
                    store.ensureReminder(result)
                }
                appState?.refreshAgentQueue()
                updateNotification(
                    when (result.status) {
                        TaskStatus.DONE.name -> "Ultima tarea completada (${result.route}). Detener desde la app."
                        TaskStatus.PENDING_NODE.name -> "Tarea ORACLE pendiente-de-nodo (sin endpoint configurado)."
                        TaskStatus.DEFERRED.name -> "Tarea diferida por governor: ${result.governorReason.take(70)}"
                        else -> "Cola procesada (${result.status})."
                    }
                )
                if (result.status == TaskStatus.DEFERRED.name) Thread.sleep(5_000)
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                lastStatusText = "Error en la cola: ${e.message}"
                try { Thread.sleep(2_000) } catch (_: InterruptedException) { break }
            }
        }
    }

    companion object {
        const val CHANNEL_ID: String = "xaugustx_agent"
        const val NOTIFICATION_ID: Int = 30
        private const val WAKELOCK_TIMEOUT_MS: Long = 15 * 60 * 1000L

        @Volatile var isRunning: Boolean = false
        @Volatile var lastStatusText: String = ""

        fun start(context: Context) {
            val intent = Intent(context, AgentForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AgentForegroundService::class.java))
        }
    }
}
