package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.ThemeMode
import com.example.data.model.DistroTemplate
import com.example.ui.components.FileEditorDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.ArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DistroWorkspaceScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.TuxBoxTheme
import com.example.ui.viewmodel.TuxBoxViewModel

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_CATALOG = "catalog"
private const val ROUTE_TERMINAL = "terminal"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_WORKSPACE = "workspace/{distroId}/{tabIndex}"

private data class NavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TuxBoxApp()
        }
    }
}

@Composable
fun TuxBoxApp(viewModel: TuxBoxViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val distros by viewModel.distros.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeTerminalId by viewModel.activeTerminalDistroId.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val fileBrowser by viewModel.fileBrowser.collectAsStateWithLifecycle()

    val strings = if (settings.language == AppLanguage.ARABIC) ArabicStrings else EnglishStrings
    val layoutDirection = if (settings.language == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr
    val isDark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    var preselectedTemplate by remember { mutableStateOf<DistroTemplate?>(null) }

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalLayoutDirection provides layoutDirection
    ) {
        TuxBoxTheme(darkTheme = isDark) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route

            val navItems = listOf(
                NavItem(
                    route = ROUTE_DASHBOARD,
                    label = strings.navDashboard,
                    selectedIcon = Icons.Filled.Dns,
                    unselectedIcon = Icons.Outlined.Dns
                ),
                NavItem(
                    route = ROUTE_CATALOG,
                    label = strings.navCatalog,
                    selectedIcon = Icons.Filled.Explore,
                    unselectedIcon = Icons.Outlined.Explore
                ),
                NavItem(
                    route = ROUTE_TERMINAL,
                    label = strings.navTerminal,
                    selectedIcon = Icons.Filled.Terminal,
                    unselectedIcon = Icons.Outlined.Terminal,
                    badgeCount = sessions.size
                ),
                NavItem(
                    route = ROUTE_SETTINGS,
                    label = strings.navSettings,
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings
                )
            )

            fun navigateTopLevel(route: String) {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            val showTopLevelNav = currentRoute in listOf(
                ROUTE_DASHBOARD,
                ROUTE_CATALOG,
                ROUTE_TERMINAL,
                ROUTE_SETTINGS
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 720.dp && showTopLevelNav

                Scaffold(
                    contentWindowInsets = WindowInsets.navigationBars,
                    bottomBar = {
                        if (showTopLevelNav && !useRail) {
                            NavigationBar {
                                navItems.forEach { item ->
                                    val selected = currentRoute == item.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(item.route) },
                                        icon = {
                                            if (item.badgeCount > 0) {
                                                BadgedBox(badge = { Badge { Text("${item.badgeCount}") } }) {
                                                    Icon(
                                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                        contentDescription = item.label
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            }
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag("nav_${item.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        if (useRail) {
                            NavigationRail {
                                navItems.forEach { item ->
                                    val selected = currentRoute == item.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label) }
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_DASHBOARD,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(ROUTE_DASHBOARD) {
                                DashboardScreen(
                                    distros = distros,
                                    telemetry = telemetry,
                                    onNavigateCatalog = { navigateTopLevel(ROUTE_CATALOG) },
                                    onQuickDeployTemplate = { tpl ->
                                        preselectedTemplate = tpl
                                        navigateTopLevel(ROUTE_CATALOG)
                                    },
                                    onStartDistro = { instance ->
                                        viewModel.startDistro(instance.id, openTerminalAfter = true) {
                                            navigateTopLevel(ROUTE_TERMINAL)
                                        }
                                    },
                                    onStopDistro = { instance -> viewModel.stopDistro(instance.id) },
                                    onOpenTerminal = { instance ->
                                        viewModel.attachTerminalSession(instance)
                                        navigateTopLevel(ROUTE_TERMINAL)
                                    },
                                    onOpenWorkspace = { instance, tab ->
                                        navController.navigate("workspace/${instance.id}/$tab")
                                    }
                                )
                            }

                            composable(ROUTE_CATALOG) {
                                CatalogScreen(
                                    telemetry = telemetry,
                                    preselectedTemplate = preselectedTemplate,
                                    onClearPreselected = { preselectedTemplate = null },
                                    onCreateDistro = { tpl, name, host, user, ram, cores, storage, initCmd ->
                                        viewModel.createAndOptionalBoot(
                                            template = tpl,
                                            instanceName = name,
                                            hostname = host,
                                            username = user,
                                            ramLimitMb = ram,
                                            cpuCores = cores,
                                            storageLimitMb = storage,
                                            initCommand = initCmd,
                                            autoBoot = true,
                                            onCreated = {
                                                navigateTopLevel(ROUTE_TERMINAL)
                                            }
                                        )
                                    }
                                )
                            }

                            composable(ROUTE_TERMINAL) {
                                TerminalScreen(
                                    distros = distros,
                                    sessions = sessions,
                                    activeDistroId = activeTerminalId,
                                    fontSizeSp = settings.terminalFontSizeSp,
                                    onSelectSession = { viewModel.selectActiveTerminal(it) },
                                    onExecuteCommand = { id, cmd -> viewModel.executeCommand(id, cmd) },
                                    onClearTerminal = { viewModel.clearTerminal(it) },
                                    onAutocomplete = { id, input -> viewModel.autocompleteInput(id, input) },
                                    onStopDistro = { viewModel.stopDistro(it) },
                                    onGoToDashboard = { navigateTopLevel(ROUTE_DASHBOARD) }
                                )
                            }

                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    telemetry = telemetry,
                                    onSelectLanguage = { viewModel.setLanguage(it) },
                                    onSelectTheme = { viewModel.setThemeMode(it) },
                                    onChangeFontSize = { viewModel.setTerminalFontSize(it) }
                                )
                            }

                            composable(
                                route = ROUTE_WORKSPACE,
                                arguments = listOf(
                                    navArgument("distroId") { type = NavType.StringType },
                                    navArgument("tabIndex") { type = NavType.IntType }
                                )
                            ) { entry ->
                                val distroId = entry.arguments?.getString("distroId").orEmpty()
                                val tabIndex = entry.arguments?.getInt("tabIndex") ?: 0
                                val instance by viewModel.observeDistro(distroId).collectAsStateWithLifecycle(initialValue = null)
                                val packages by viewModel.observePackages(distroId).collectAsStateWithLifecycle(initialValue = emptyList())

                                DistroWorkspaceScreen(
                                    instance = instance,
                                    initialTab = tabIndex,
                                    installedPackages = packages,
                                    fileBrowser = fileBrowser,
                                    maxHostCores = telemetry.cpuCores,
                                    usedDiskKb = viewModel.getUsedDiskKb(distroId),
                                    onBack = { navController.popBackStack() },
                                    onStartDistro = {
                                        viewModel.startDistro(distroId, openTerminalAfter = true) {
                                            navigateTopLevel(ROUTE_TERMINAL)
                                        }
                                    },
                                    onStopDistro = { viewModel.stopDistro(distroId) },
                                    onOpenTerminal = {
                                        instance?.let {
                                            viewModel.attachTerminalSession(it)
                                            navigateTopLevel(ROUTE_TERMINAL)
                                        }
                                    },
                                    onUpdateConfig = { name, host, ram, cores, storage, initCmd ->
                                        viewModel.updateDistroConfig(distroId, name, host, ram, cores, storage, initCmd)
                                    },
                                    onResetRootFs = { viewModel.resetRootFs(distroId) },
                                    onDeleteDistro = { viewModel.deleteDistro(distroId) },
                                    onLoadDirectory = { path -> viewModel.loadDirectory(distroId, path) },
                                    onOpenFile = { path -> viewModel.openFileEditor(distroId, path) },
                                    onCreateFile = { dir, name -> viewModel.createFileInBrowser(distroId, dir, name) },
                                    onCreateFolder = { dir, name -> viewModel.createFolderInBrowser(distroId, dir, name) },
                                    onDeleteEntry = { dir, path -> viewModel.deleteEntryInBrowser(distroId, dir, path) },
                                    onInstallPackage = { pkg -> viewModel.installPackage(distroId, pkg) },
                                    onRemovePackage = { pkg -> viewModel.removePackage(distroId, pkg) }
                                )
                            }
                        }
                    }
                }
            }

            val currentEditor = editorState
            if (currentEditor != null) {
                FileEditorDialog(
                    state = currentEditor,
                    onContentChange = { viewModel.updateEditorContent(it) },
                    onSave = { viewModel.saveEditorFile() },
                    onDismiss = { viewModel.closeEditor() }
                )
            }
        }
    }
}
