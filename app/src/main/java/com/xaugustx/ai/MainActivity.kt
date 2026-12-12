package com.xaugustx.ai

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.xaugustx.ai.data.ConversationMode
import com.xaugustx.ai.ui.AgentScreen
import com.xaugustx.ai.ui.AppState
import com.xaugustx.ai.ui.ChatScreen
import com.xaugustx.ai.ui.DownloadsScreen
import com.xaugustx.ai.ui.HistoryScreen
import com.xaugustx.ai.ui.ModelsScreen
import com.xaugustx.ai.ui.MsnAvatar
import com.xaugustx.ai.ui.LocalMsnPalette
import com.xaugustx.ai.ui.MsnCard
import com.xaugustx.ai.ui.MsnGlossButton
import com.xaugustx.ai.ui.MsnPalettes
import com.xaugustx.ai.ui.MsnTitleBar
import com.xaugustx.ai.ui.PrivacyScreen
import com.xaugustx.ai.ui.SettingsScreen
import com.xaugustx.ai.ui.msnColorScheme
import com.xaugustx.ai.ui.msnShapes
import com.xaugustx.ai.ui.msnTypography
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val glyph: String) {
    CHAT("Chat", ":-)"),
    AGENT("Agente-Oracle", "OR"),
    MODELS("Modelos", "MO"),
    DOWNLOADS("Descargas", "↓"),
    HISTORY("Historial", "≡"),
    SETTINGS("Ajustes", "AJ"),
    PRIVACY("Privacidad", "PR"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // El tema (MaterialTheme + paleta MSN) se aplica dentro de
            // XaugustxRoot leyendo el ajuste persistido: cambiar de tema en
            // Configuracion/menu lateral se aplica en vivo sin reiniciar.
            XaugustxRoot(onConnectivityEvent = { appStateRef?.refreshConnectivity() })
        }
    }

    override fun onResume() {
        super.onResume()
        appStateRef?.refreshConnectivity()
        appStateRef?.refreshDevice()
    }

    companion object {
        @Volatile
        var appStateRef: AppState? = null
    }
}

@Composable
private fun XaugustxRoot(onConnectivityEvent: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { AppState(context.applicationContext, scope) }
    var tab by remember { mutableStateOf(Tab.CHAT) }
    val snackbar = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val screenWidthDp = LocalConfiguration.current.screenWidthDp

    MainActivity.appStateRef = state

    DisposableEffect(Unit) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { onConnectivityEvent() }
            override fun onLost(network: Network) { onConnectivityEvent() }
            override fun onCapabilitiesChanged(network: Network, caps: android.net.NetworkCapabilities) {
                onConnectivityEvent()
            }
        }
        cm?.registerNetworkCallback(NetworkRequest.Builder().build(), cb)
        onDispose { try { cm?.unregisterNetworkCallback(cb) } catch (_: Exception) {} }
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    val palette = MsnPalettes.forTheme(state.settings.appTheme)
    MaterialTheme(
        colorScheme = msnColorScheme(palette),
        typography = msnTypography(),
        shapes = msnShapes(),
    ) {
        CompositionLocalProvider(LocalMsnPalette provides palette) {
    if (screenWidthDp >= 600) {
        // Pantalla ancha: panel lateral fijo a la izquierda (sin drawer ni
        // boton de menu: el titulo no lleva ningun control muerto).
        Row(Modifier.fillMaxSize().background(palette.paneBackground)) {
            MsnSidePanel(
                state = state,
                currentTab = tab,
                onSelectTab = { tab = it },
                onClose = null,
                modifier = Modifier.width(264.dp).fillMaxHeight()
            )
            AppContent(
                state = state,
                tab = tab,
                onTabChange = { tab = it },
                snackbar = snackbar,
                onMenuClick = null,
                modifier = Modifier.weight(1f)
            )
        }
    } else {
        // Movil: menu lateral tipo MSN abierto/cerrado con el boton de la
        // barra de titulo (sin gesto de arrastre que pelee con el chat).
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = false,
            drawerContent = {
                MsnSidePanel(
                    state = state,
                    currentTab = tab,
                    onSelectTab = { tab = it },
                    onClose = { scope.launch { drawerState.close() } },
                    modifier = Modifier.width(280.dp).fillMaxHeight()
                )
            }
        ) {
            AppContent(
                state = state,
                tab = tab,
                onTabChange = { tab = it },
                snackbar = snackbar,
                onMenuClick = { scope.launch { drawerState.open() } },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
        }
    }
}

@Composable
private fun AppContent(
    state: AppState,
    tab: Tab,
    onTabChange: (Tab) -> Unit,
    snackbar: SnackbarHostState,
    onMenuClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMsnPalette.current
    val modelLoaded = state.selectedEngine.isModelLoaded && !state.isLoadingModel
    Scaffold(
        modifier = modifier,
        containerColor = palette.paneBackground,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            MsnTitleBar(
                title = "XAUGUSTX AI :-)",
                subtitle = when {
                    state.isLoadingModel -> "Cargando modelo (local)…"
                    state.activeModel != null -> state.activeModel?.fileName ?: ""
                    else -> "Sin modelo cargado · 100 % local/offline"
                },
                presenceReady = modelLoaded,
                presenceLabel = if (modelLoaded) "Listo local" else "Sin modelo",
                onMenuClick = onMenuClick
            )
        }
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize().background(palette.paneBackground)) {
            if (state.errorMessage != null || state.statusMessage != null) {
                MsnCard(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    containerColor = if (state.errorMessage != null)
                        palette.warnBackground
                    else
                        palette.okBackground
                ) {
                    Text(
                        text = state.errorMessage ?: state.statusMessage ?: "",
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.errorMessage != null) palette.warnText else palette.textMain
                    )
                }
            }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    Tab.CHAT -> ChatScreen(state)
                    Tab.AGENT -> AgentScreen(state)
                    Tab.MODELS -> ModelsScreen(state)
                    Tab.DOWNLOADS -> DownloadsScreen(state) { onTabChange(Tab.MODELS) }
                    Tab.HISTORY -> HistoryScreen(state) { onTabChange(Tab.CHAT) }
                    Tab.SETTINGS -> SettingsScreen(state)
                    Tab.PRIVACY -> PrivacyScreen(state)
                }
            }
        }
    }
}

/**
 * Panel lateral estilo MSN 2003: cabecera con el contacto (modelo activo +
 * presencia), navegacion principal a las mismas seis pantallas y acceso
 * rapido (funcional, el mismo control de AppState) a Normal/Amigo/Psicologo.
 * Los controles del chat no viven aqui: siguen en la caja de escritura.
 */
@Composable
private fun MsnSidePanel(
    state: AppState,
    currentTab: Tab,
    onSelectTab: (Tab) -> Unit,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMsnPalette.current
    val modelReady = state.selectedEngine.isModelLoaded && !state.isLoadingModel
    val presenceLabel = when {
        state.isLoadingModel -> "Cargando modelo…"
        modelReady -> "Listo local (sin conexion) :-)"
        else -> "Sin modelo cargado"
    }
    Column(
        modifier
            .background(palette.sideBackground)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                        "Motor: ${state.selectedEngine.displayName} · Modo: ${state.currentMode.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }

        Text("Ir a:", style = MaterialTheme.typography.titleSmall, color = palette.primaryDark)
        Tab.values().forEach { t ->
            MsnGlossButton(
                text = "${t.glyph}  ${t.label}",
                onClick = {
                    onSelectTab(t)
                    onClose?.invoke()
                },
                modifier = Modifier.fillMaxWidth(),
                primary = currentTab == t
            )
        }

        Text(
            "Modo de conversacion",
            style = MaterialTheme.typography.titleSmall,
            color = palette.primaryDark
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConversationMode.entries.forEach { mode ->
                MsnGlossButton(
                    text = mode.shortLabel,
                    onClick = { state.selectChatMode(mode) },
                    modifier = Modifier.weight(1f),
                    enabled = !state.isGenerating,
                    primary = state.currentMode == mode
                )
            }
        }
        Text(
            state.currentMode.description,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )

        // Tema visual: acceso rapido (el mismo ajuste persistido de Configuracion).
        Text("Tema", style = MaterialTheme.typography.titleSmall, color = palette.primaryDark)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.xaugustx.ai.data.AppTheme.entries.forEach { theme ->
                MsnGlossButton(
                    text = theme.label,
                    onClick = { state.setAppTheme(theme) },
                    modifier = Modifier.weight(1f),
                    primary = state.settings.appTheme == theme
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            "100 % local/offline: con el modelo cargado, el chat no necesita internet.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )
    }
}
