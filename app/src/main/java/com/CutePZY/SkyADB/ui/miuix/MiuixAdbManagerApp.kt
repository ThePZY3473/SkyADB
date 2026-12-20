package com.CutePZY.SkyADB.ui.miuix

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AiViewModel
import com.CutePZY.SkyADB.ui.device.DeviceViewModel
import com.CutePZY.SkyADB.ui.files.DeviceFilesLaunchIntent
import com.CutePZY.SkyADB.ui.miuix.ai.AiScreen as MiuixAiScreen
import com.CutePZY.SkyADB.ui.miuix.ai.AiSettingsScreen as MiuixAiSettingsScreen
import com.CutePZY.SkyADB.ui.miuix.apps.AppsScreen
import com.CutePZY.SkyADB.ui.miuix.camera.CameraScreen
import com.CutePZY.SkyADB.ui.miuix.components.AppIcons
import com.CutePZY.SkyADB.ui.miuix.device.DeviceScreen
import com.CutePZY.SkyADB.ui.miuix.diagnostics.DiagnosticLogScreen
import com.CutePZY.SkyADB.ui.miuix.discovery.DeviceDiscoveryScreen
import com.CutePZY.SkyADB.ui.miuix.docs.UserGuideScreen
import com.CutePZY.SkyADB.ui.miuix.download.OnlineDownloadScreen
import com.CutePZY.SkyADB.ui.miuix.files.DeviceFilesScreen
import com.CutePZY.SkyADB.ui.miuix.files.FileTransferScreen
import com.CutePZY.SkyADB.ui.miuix.files.UploadScreen
import com.CutePZY.SkyADB.ui.miuix.gallery.MediaGalleryScreen
import com.CutePZY.SkyADB.ui.miuix.home.HomeScreen
import com.CutePZY.SkyADB.ui.miuix.install.InstallApkScreen
import com.CutePZY.SkyADB.ui.miuix.localapps.LocalAppsScreen
import com.CutePZY.SkyADB.ui.miuix.logs.SystemLogScreen
import com.CutePZY.SkyADB.ui.miuix.mirror.MirrorScreen
import com.CutePZY.SkyADB.ui.miuix.pairing.PairingScreen
import com.CutePZY.SkyADB.ui.miuix.remote.RemoteControlScreen
import com.CutePZY.SkyADB.ui.miuix.screenshot.ScreenshotScreen
import com.CutePZY.SkyADB.ui.miuix.settings.SettingsScreen
import com.CutePZY.SkyADB.ui.miuix.shell.ShellScreen
import com.CutePZY.SkyADB.ui.miuix.status.StatusScreen
import com.CutePZY.SkyADB.ui.miuix.storage.StorageOverviewScreen
import com.CutePZY.SkyADB.ui.miuix.watch.WatchScreen
import com.CutePZY.SkyADB.ui.shell.ShellMode
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDisplayMode
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Serializable
private data class MiuixRoute(val name: String) : NavKey

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiuixTabBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    // 输入法展开时先由系统处理返回键收起键盘，不切换底栏标签。
    NavigationBackHandler(state = state, isBackEnabled = enabled && !WindowInsets.isImeVisible, onBackCompleted = onBack)
}

/**
 * Miuix 界面根入口：与默认的 Material3 版 [com.CutePZY.SkyADB.ui.AdbManagerApp] 并存，
 * 路由、参数与功能保持一致，只是导航与页面组件改用 Miuix。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MiuixAdbManagerApp() {
    val stack = rememberNavBackStack<MiuixRoute>(MiuixRoute(RootRoute))
    var selectedTab by rememberSaveable { mutableStateOf(TabHome) }
    val current = (stack.lastOrNull() as? MiuixRoute)?.name ?: RootRoute
    val showBottomBar = current == RootRoute
    val aiListState: LazyListState = rememberLazyListState()
    val aiFollowsBottom = rememberSaveable { mutableStateOf(true) }
    var aiVisited by rememberSaveable { mutableStateOf(selectedTab == TabAi) }
    val sharedAiViewModel: AiViewModel? = if (aiVisited) viewModel<AiViewModel>() else null
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val pageFocusRequester = remember { FocusRequester() }
    val activity = LocalActivity.current
    val deviceViewModel: DeviceViewModel = viewModel()

    val systemBarBackground = when (current) {
        MirrorRoute -> Color.Black
        FilesRoute -> MiuixTheme.colorScheme.surface
        else -> MiuixTheme.colorScheme.background
    }
    val lightSystemBarIcons = current != MirrorRoute && MiuixTheme.colorScheme.background.luminance() > 0.5f
    SideEffect {
        activity?.window?.let { window ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
            window.decorView.setBackgroundColor(systemBarBackground.toArgb())
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = lightSystemBarIcons
                isAppearanceLightNavigationBars = lightSystemBarIcons
            }
        }
    }

    var homeHost by rememberSaveable { mutableStateOf("") }
    var homePort by rememberSaveable { mutableStateOf("") }
    var pairingHost by rememberSaveable { mutableStateOf("") }
    var pairingPort by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(current, selectedTab) {
        focusManager.clearFocus(force = true)
        pageFocusRequester.requestFocus()
        keyboard?.hide()
    }

    fun navigate(route: String) {
        val key = MiuixRoute(route)
        val index = stack.indexOf(key)
        if (index >= 0) {
            while (stack.lastIndex > index) stack.removeAt(stack.lastIndex)
        } else {
            stack.add(key)
        }
    }

    fun back() {
        val topRoute = (stack.lastOrNull() as? MiuixRoute)?.name
        if (topRoute == RootRoute) {
            if (selectedTab == TabHome) activity?.finish() else selectedTab = TabHome
        } else if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        }
    }

    fun selectTab(route: String) {
        if (route == TabAi) aiVisited = true
        selectedTab = route
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    MiuixTabBackHandler(showBottomBar && selectedTab != TabHome) { selectedTab = TabHome }

    val bottomNavigationHeight = 64.dp
    Scaffold(
        modifier = Modifier.focusRequester(pageFocusRequester).focusable(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MiuixTheme.colorScheme.background,
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(120)),
            ) {
                NavigationBar(
                    color = MiuixTheme.colorScheme.background,
                    showDivider = false,
                    mode = NavigationBarDisplayMode.IconAndText,
                ) {
                    bottomDestinations.forEach { destination ->
                        NavigationBarItem(
                            modifier = Modifier.height(bottomNavigationHeight),
                            selected = selectedTab == destination.route,
                            onClick = { selectTab(destination.route) },
                            icon = destination.icon,
                            label = stringResource(destination.labelRes),
                        )
                    }
                }
            }
        },
    ) { _ ->
        val systemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val rootBottomPadding = bottomNavigationHeight + systemBottom
        Box(Modifier.fillMaxSize()) {
            if (aiVisited) {
                val chatVisible = selectedTab == TabAi && current == RootRoute
                val chatAlpha by animateFloatAsState(
                    targetValue = if (chatVisible) 1f else 0f,
                    animationSpec = tween(220),
                    label = "ai-chat-tab",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(if (chatVisible) 1f else -1f)
                        .alpha(chatAlpha)
                        .then(if (!chatVisible) Modifier.clearAndSetSemantics {} else Modifier)
                        .windowInsetsPadding(
                            if (chatVisible) WindowInsets.ime.union(WindowInsets(bottom = rootBottomPadding))
                            else WindowInsets(bottom = rootBottomPadding)
                        )
                        .background(MiuixTheme.colorScheme.background)
                ) {
                    MiuixAiScreen(
                        viewModel = checkNotNull(sharedAiViewModel),
                        onSettingsClick = { navigate(AiSettingsRoute) },
                        listState = aiListState,
                        followState = aiFollowsBottom,
                        visible = chatVisible,
                    )
                }
            }
            NavDisplay(
                backStack = stack,
                onBack = ::back,
                modifier = Modifier.fillMaxSize(),
                transition = PageTransition,
                effects = NavDisplayEffects(enableCornerClip = false, dimAmount = 0f),
            ) {
                entry<MiuixRoute> { route ->
                    val pageModifier = Modifier.fillMaxSize().background(
                        when (route.name) {
                            MirrorRoute -> Color.Black
                            FilesRoute -> MiuixTheme.colorScheme.surface
                            RootRoute -> Color.Transparent
                            else -> MiuixTheme.colorScheme.background
                        },
                    ).then(
                        if (route.name != RootRoute && route.name != MirrorRoute) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier
                        },
                    )
                    Box(pageModifier) {
                        when (route.name) {
                            RootRoute -> Crossfade(
                                targetState = selectedTab,
                                animationSpec = tween(220),
                                modifier = Modifier.fillMaxSize(),
                                label = "miuix-bottom-tab",
                            ) { tab ->
                                Box(
                                    Modifier.fillMaxSize()
                                        .padding(bottom = rootBottomPadding)
                                        .background(MiuixTheme.colorScheme.background),
                                ) {
                                    when (tab) {
                                        TabAi -> Unit
                                        TabHome -> HomeScreen(
                                            bottomPadding = 0.dp,
                                            onPairingClick = { navigate(PairingRoute) },
                                            onDiscoveryClick = { navigate(DiscoveryRoute) },
                                            discoveredHost = homeHost,
                                            discoveredPort = homePort,
                                            onDiscoveredEndpointConsumed = {
                                                homeHost = ""
                                                homePort = ""
                                            },
                                        )
                                        TabDevice -> DeviceScreen(
                                            bottomPadding = 0.dp,
                                            onMirrorClick = { navigate(MirrorRoute) },
                                            onWatchClick = { navigate(WatchRoute) },
                                            onAppsClick = { navigate(AppsRoute) },
                                            onLocalAppsClick = { navigate(LocalAppsRoute) },
                                            onCameraClick = { navigate(CameraRoute) },
                                            onGalleryClick = { navigate(GalleryRoute) },
                                            onInstallClick = { navigate(InstallRoute) },
                                            onDownloadClick = { navigate(DownloadRoute) },
                                            onFilesClick = { navigate(FilesRoute) },
                                            onUploadClick = { navigate(UploadRoute) },
                                            onPullClick = { navigate(DeviceFilesRoute) },
                                            onStorageOverviewClick = { navigate(StorageOverviewRoute) },
                                            onAdb5555Click = { port -> deviceViewModel.enableAdbTcpPort(port) },
                                            onScreenshotClick = { navigate(ScreenshotRoute) },
                                            onRemoteClick = { navigate(RemoteRoute) },
                                            onStatusClick = { navigate(StatusRoute) },
                                            onLogsClick = { navigate(LogsRoute) },
                                            onShellClick = { navigate(ShellRoute) },
                                            onAdbShellClick = { navigate(AdbShellRoute) },
                                            viewModel = deviceViewModel,
                                        )
                                        else -> SettingsScreen(
                                            bottomPadding = 0.dp,
                                            onDiagnosticsClick = { navigate(DiagnosticsRoute) },
                                            onUserGuideClick = { navigate(GuideRoute) },
                                        )
                                    }
                                }
                            }
                            PairingRoute -> PairingScreen(
                                bottomPadding = 0.dp,
                                onBackClick = ::back,
                                onContinueToConnect = { host, port ->
                                    homeHost = host
                                    homePort = port?.toString().orEmpty()
                                    selectTab(TabHome)
                                },
                                discoveredHost = pairingHost,
                                discoveredPort = pairingPort,
                                onDiscoveredEndpointConsumed = {
                                    pairingHost = ""
                                    pairingPort = ""
                                },
                            )
                            DiscoveryRoute -> DeviceDiscoveryScreen(
                                bottomPadding = 0.dp,
                                onBackClick = ::back,
                                onUseEndpoint = { host, port ->
                                    if ((stack.getOrNull(stack.lastIndex - 1) as? MiuixRoute)?.name == PairingRoute) {
                                        pairingHost = host
                                        pairingPort = port.toString()
                                    } else {
                                        homeHost = host
                                        homePort = port.toString()
                                    }
                                    back()
                                },
                                onPairEndpoint = { host, port ->
                                    pairingHost = host
                                    pairingPort = port.toString()
                                    navigate(PairingRoute)
                                },
                            )
                            ShellRoute -> ShellScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            AdbShellRoute -> ShellScreen(
                                bottomPadding = 0.dp,
                                onBackClick = ::back,
                                mode = ShellMode.AdbHost,
                            )
                            AppsRoute -> AppsScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            LocalAppsRoute -> LocalAppsScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            DownloadRoute -> OnlineDownloadScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            InstallRoute -> InstallApkScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            FilesRoute -> FileTransferScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            DeviceFilesRoute -> DeviceFilesScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            UploadRoute -> UploadScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            StorageOverviewRoute -> StorageOverviewScreen(
                                bottomPadding = 0.dp,
                                onBackClick = ::back,
                                onOpenCategory = { path ->
                                    DeviceFilesLaunchIntent.request(path)
                                    navigate(DeviceFilesRoute)
                                },
                            )
                            ScreenshotRoute -> ScreenshotScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            RemoteRoute -> RemoteControlScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            MirrorRoute -> MirrorScreen(onBackClick = ::back)
                            WatchRoute -> WatchScreen(onBackClick = ::back)
                            StatusRoute -> StatusScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            CameraRoute -> CameraScreen(onBackClick = ::back)
                            GalleryRoute -> MediaGalleryScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            LogsRoute -> SystemLogScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            DiagnosticsRoute -> DiagnosticLogScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            GuideRoute -> UserGuideScreen(bottomPadding = 0.dp, onBackClick = ::back)
                            AiSettingsRoute -> MiuixAiSettingsScreen(
                                viewModel = checkNotNull(sharedAiViewModel),
                                onDismiss = ::back,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val bottomDestinations = listOf(
    MiuixBottomDestination(TabHome, R.string.nav_devices, AppIcons.Device),
    MiuixBottomDestination(TabDevice, R.string.nav_details, MiuixIcons.GridView),
    MiuixBottomDestination(TabAi, R.string.ai_nav, MiuixIcons.Messages),
    MiuixBottomDestination(TabSettings, R.string.nav_settings, MiuixIcons.Settings),
)

private data class MiuixBottomDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

private const val RootRoute = "root"
private const val TabHome = "tab_home"
private const val TabDevice = "tab_device"
private const val TabAi = "tab_ai"
private const val TabSettings = "tab_settings"
private const val PairingRoute = "pairing"
private const val DiscoveryRoute = "discovery"
private const val ShellRoute = "shell"
private const val AdbShellRoute = "adb_shell"
private const val AppsRoute = "apps"
private const val LocalAppsRoute = "local_apps"
private const val DownloadRoute = "download"
private const val InstallRoute = "install"
private const val FilesRoute = "files"
private const val DeviceFilesRoute = "device_files"
private const val UploadRoute = "upload"
private const val StorageOverviewRoute = "storage_overview"
private const val ScreenshotRoute = "screenshot"
private const val RemoteRoute = "remote"
private const val MirrorRoute = "mirror"
private const val WatchRoute = "watch"
private const val StatusRoute = "status"
private const val CameraRoute = "camera"
private const val GalleryRoute = "gallery"
private const val LogsRoute = "logs"
private const val DiagnosticsRoute = "diagnostics"
private const val GuideRoute = "guide"
private const val AiSettingsRoute = "ai_settings"

private val PageTransition = object : NavTransition by NavTransitions.MiuixDefault {
    override val motion = NavMotion(
        commit = NavSettleSpec.Spring(stiffness = 600f),
        cancel = NavSettleSpec.Spring(stiffness = 600f),
        programmatic = (NavMotion.Default.programmatic as NavSettleSpec.Tween).copy(durationMillis = 220),
    )
}
