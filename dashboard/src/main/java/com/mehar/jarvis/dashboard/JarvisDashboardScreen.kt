package com.mehar.jarvis.dashboard

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mehar.jarvis.browser.BrowserWorkspaceScreen
import com.mehar.jarvis.core.security.InMemoryOwnerSessionManager
import com.mehar.jarvis.core.security.OwnerSessionManager
import com.mehar.jarvis.dashboard.components.AssistantInputBar
import com.mehar.jarvis.dashboard.components.AssistantStatusCard
import com.mehar.jarvis.dashboard.components.BrowserWorkspaceEntry
import com.mehar.jarvis.dashboard.components.DashboardBottomNavigation
import com.mehar.jarvis.dashboard.components.DashboardDrawer
import com.mehar.jarvis.dashboard.components.DashboardNavRail
import com.mehar.jarvis.dashboard.components.DashboardTopBar
import com.mehar.jarvis.dashboard.components.JarvisOrbView
import com.mehar.jarvis.dashboard.components.NotificationPanel
import com.mehar.jarvis.dashboard.components.QuickActionCard
import com.mehar.jarvis.dashboard.components.SystemStatusCard
import com.mehar.jarvis.dashboard.components.VoiceWaveform
import com.mehar.jarvis.dashboard.screens.SecondaryRouteFoundationScreen
import com.mehar.jarvis.dashboard.theme.MeharColors
import com.mehar.jarvis.dashboard.theme.MeharJarvisTheme
import com.mehar.jarvis.dashboard.theme.neonGlassCard
import kotlinx.coroutines.launch

@Composable
fun JarvisDashboardScreen(
    viewModel: DashboardViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleVoiceInput()
        } else {
            viewModel.notifyMicrophonePermissionDenied()
        }
    }

    LaunchedEffect(uiState.statusNotice) {
        val msg = uiState.statusNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusNotice()
        }
    }

    BackHandler(enabled = uiState.currentRoute != DashboardRoute.DASHBOARD) {
        viewModel.navigateTo(DashboardRoute.DASHBOARD)
    }

    JarvisDashboardContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        ownerSessionManager = viewModel.ownerSessionManager,
        onSelectRoute = viewModel::navigateTo,
        onPromptChange = viewModel::updatePromptText,
        onSendPrompt = viewModel::submitPrompt,
        onMicClick = {
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.toggleVoiceInput()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    )
}

@Composable
fun JarvisDashboardContent(
    uiState: DashboardUiState,
    snackbarHostState: SnackbarHostState,
    ownerSessionManager: OwnerSessionManager,
    onSelectRoute: (DashboardRoute) -> Unit,
    onPromptChange: (String) -> Unit,
    onSendPrompt: () -> Unit,
    onMicClick: () -> Unit
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showNotifications by remember { mutableStateOf(false) }
    var browserFullscreen by remember { mutableStateOf(false) }

    BackHandler(enabled = browserFullscreen) {
        browserFullscreen = false
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MeharColors.CosmicBg, MeharColors.CosmicBgDeep)
                )
            )
    ) {
        val isTabletWide = maxWidth >= 840.dp
        val isLandscapePhone = !isTabletWide && maxHeight < 480.dp
        val isLandscapeWide = isLandscapePhone && maxWidth >= 600.dp

        when {
            isTabletWide -> {
                // 3-Column Tablet/Desktop Layout matching dashboard_reference.jpg
                Scaffold(
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        DashboardTopBar(
                            uiState = uiState,
                            showDrawerButton = false,
                            onOpenDrawer = {},
                            onOpenNotifications = { showNotifications = !showNotifications },
                            onOpenSettings = { onSelectRoute(DashboardRoute.SETTINGS) },
                            onOpenProfile = { onSelectRoute(DashboardRoute.MEMORY) }
                        )
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardDrawer(
                            uiState = uiState,
                            onSelectRoute = onSelectRoute,
                            modifier = Modifier
                                .width(230.dp)
                                .fillMaxHeight()
                                .neonGlassCard(18.dp)
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .neonGlassCard(18.dp)
                        ) {
                            MainRouteArea(
                                uiState = uiState,
                                isCompact = false,
                                ownerSessionManager = ownerSessionManager,
                                onSelectRoute = onSelectRoute,
                                onPromptChange = onPromptChange,
                                onSendPrompt = onSendPrompt,
                                onMicClick = onMicClick,
                                onToggleBrowserFullscreen = { browserFullscreen = true }
                            )
                        }

                        BrowserWorkspaceScreen(
                            modifier = Modifier
                                .weight(0.95f)
                                .fillMaxHeight(),
                            isFullscreen = false,
                            onToggleFullscreen = { browserFullscreen = true }
                        )
                    }
                }
            }

            isLandscapePhone -> {
                // Landscape phone: compact left navigation rail, optional 2-pane workspace on wide screens.
                Scaffold(
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        DashboardTopBar(
                            uiState = uiState,
                            showDrawerButton = false,
                            onOpenDrawer = {},
                            onOpenNotifications = { showNotifications = !showNotifications },
                            onOpenSettings = { onSelectRoute(DashboardRoute.SETTINGS) },
                            onOpenProfile = { onSelectRoute(DashboardRoute.MEMORY) }
                        )
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        DashboardNavRail(
                            currentRoute = uiState.currentRoute,
                            onSelectRoute = onSelectRoute
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            MainRouteArea(
                                uiState = uiState,
                                isCompact = true,
                                ownerSessionManager = ownerSessionManager,
                                onSelectRoute = onSelectRoute,
                                onPromptChange = onPromptChange,
                                onSendPrompt = onSendPrompt,
                                onMicClick = onMicClick,
                                onToggleBrowserFullscreen = { browserFullscreen = true }
                            )
                        }
                        if (isLandscapeWide && uiState.currentRoute != DashboardRoute.BROWSER) {
                            BrowserWorkspaceScreen(
                                modifier = Modifier
                                    .weight(0.9f)
                                    .fillMaxHeight()
                                    .padding(6.dp),
                                isFullscreen = false,
                                onToggleFullscreen = { browserFullscreen = true }
                            )
                        }
                    }
                }
            }

            else -> {
                // Mobile-first layout (360x640 through 412x915 portrait)
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(drawerContainerColor = MeharColors.CosmicBgDeep) {
                            DashboardDrawer(
                                uiState = uiState,
                                onSelectRoute = { route ->
                                    scope.launch { drawerState.close() }
                                    onSelectRoute(route)
                                }
                            )
                        }
                    }
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            DashboardTopBar(
                                uiState = uiState,
                                showDrawerButton = true,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenNotifications = { showNotifications = !showNotifications },
                                onOpenSettings = { onSelectRoute(DashboardRoute.SETTINGS) },
                                onOpenProfile = { onSelectRoute(DashboardRoute.MEMORY) }
                            )
                        },
                        bottomBar = {
                            DashboardBottomNavigation(
                                currentRoute = uiState.currentRoute,
                                onSelectRoute = onSelectRoute,
                                onOpenMore = { scope.launch { drawerState.open() } }
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .imePadding()
                        ) {
                            MainRouteArea(
                                uiState = uiState,
                                isCompact = true,
                                ownerSessionManager = ownerSessionManager,
                                onSelectRoute = onSelectRoute,
                                onPromptChange = onPromptChange,
                                onSendPrompt = onSendPrompt,
                                onMicClick = onMicClick,
                                onToggleBrowserFullscreen = { browserFullscreen = true }
                            )
                        }
                    }
                }
            }
        }

        if (browserFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MeharColors.CosmicBg)
                    .padding(6.dp)
            ) {
                BrowserWorkspaceScreen(
                    modifier = Modifier.fillMaxSize(),
                    isFullscreen = true,
                    onToggleFullscreen = { browserFullscreen = false },
                    onClosePanel = { browserFullscreen = false }
                )
            }
        }

        if (showNotifications) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x88000000))
                    .padding(16.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                NotificationPanel(
                    notifications = uiState.notifications,
                    onClose = { showNotifications = false }
                )
            }
        }
    }
}

@Composable
private fun MainRouteArea(
    uiState: DashboardUiState,
    isCompact: Boolean,
    ownerSessionManager: OwnerSessionManager,
    onSelectRoute: (DashboardRoute) -> Unit,
    onPromptChange: (String) -> Unit,
    onSendPrompt: () -> Unit,
    onMicClick: () -> Unit,
    onToggleBrowserFullscreen: () -> Unit
) {
    when (uiState.currentRoute) {
        DashboardRoute.DASHBOARD -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.hero_greeting),
                    color = MeharColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isCompact) 20.sp else 24.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    color = MeharColors.TextMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                JarvisOrbView(
                    orbState = uiState.orbState,
                    audioLevel = uiState.audioLevel,
                    onOrbClick = onMicClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isCompact) 210.dp else 260.dp)
                )

                VoiceWaveform(
                    orbState = uiState.orbState,
                    audioLevel = uiState.audioLevel,
                    onMicClick = onMicClick
                )

                AssistantInputBar(
                    value = uiState.promptText,
                    onValueChange = onPromptChange,
                    onOpenChatHistory = { onSelectRoute(DashboardRoute.MEMORY) },
                    onSend = onSendPrompt
                )

                AssistantStatusCard(
                    orbState = uiState.orbState,
                    isApiConfigured = uiState.isApiConfigured,
                    isVoiceAttached = uiState.isVoiceEngineAttached
                )

                if (uiState.isGeneratingReply) {
                    Text(
                        text = "Mehar Jarvis AI is thinking…",
                        color = MeharColors.NeonCyan,
                        fontSize = 12.sp
                    )
                }

                if (uiState.assistantReply.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neonGlassCard(16.dp)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Mehar Jarvis AI",
                            color = MeharColors.NeonCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = uiState.assistantReply,
                            color = MeharColors.TextPrimary,
                            fontSize = 13.sp
                        )
                    }
                }

                if (isCompact) {
                    BrowserWorkspaceEntry(
                        onOpenBrowser = { onSelectRoute(DashboardRoute.BROWSER) }
                    )
                }

                // Quick Action Grid (2x2)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionCard(
                        title = "Voice Core",
                        subtitle = "TTS + STT",
                        icon = Icons.Default.Mic,
                        onClick = { onSelectRoute(DashboardRoute.VOICE_ASSISTANT) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionCard(
                        title = "Live Vision",
                        subtitle = "Partial",
                        icon = Icons.Default.Visibility,
                        onClick = { onSelectRoute(DashboardRoute.LIVE_WORKSPACE) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionCard(
                        title = "Agents",
                        subtitle = "Backend",
                        icon = Icons.Default.Build,
                        onClick = { onSelectRoute(DashboardRoute.TOOLS_AND_AGENTS) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionCard(
                        title = "Owner Memory",
                        subtitle = if (uiState.isOwnerAuthenticated) "Unlocked" else "Locked",
                        icon = Icons.Default.Memory,
                        onClick = { onSelectRoute(DashboardRoute.MEMORY) },
                        modifier = Modifier.weight(1f)
                    )
                }

                SystemStatusCard(uiState = uiState)
            }
        }

        DashboardRoute.BROWSER -> {
            BrowserWorkspaceScreen(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                showHeaderControls = true,
                isFullscreen = false,
                onToggleFullscreen = onToggleBrowserFullscreen,
                onClosePanel = { onSelectRoute(DashboardRoute.DASHBOARD) }
            )
        }

        else -> {
            SecondaryRouteFoundationScreen(
                route = uiState.currentRoute,
                uiState = uiState,
                ownerSessionManager = ownerSessionManager,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Preview(name = "Phone 360x640", widthDp = 360, heightDp = 640, showBackground = true)
@Preview(name = "Phone 375x812", widthDp = 375, heightDp = 812, showBackground = true)
@Preview(name = "Phone 390x844", widthDp = 390, heightDp = 844, showBackground = true)
@Preview(name = "Phone 412x915", widthDp = 412, heightDp = 915, showBackground = true)
@Preview(name = "Tablet 1024x768", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
private fun JarvisDashboardResponsivePreview() {
    MeharJarvisTheme {
        JarvisDashboardContent(
            uiState = DashboardUiState(
                ramUsagePercent = 68,
                isNetworkOnline = true,
                networkLabel = "Online (Wi-Fi)"
            ),
            snackbarHostState = remember { SnackbarHostState() },
            ownerSessionManager = remember { InMemoryOwnerSessionManager("1234") },
            onSelectRoute = {},
            onPromptChange = {},
            onSendPrompt = {},
            onMicClick = {}
        )
    }
}
