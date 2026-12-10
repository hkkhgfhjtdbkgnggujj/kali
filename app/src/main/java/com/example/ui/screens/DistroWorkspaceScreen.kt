package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.DistroInstanceEntity
import com.example.data.local.DistroStatus
import com.example.data.local.InstalledPackageEntity
import com.example.data.model.LinuxPackageCatalog
import com.example.ui.components.DistroAvatarBadge
import com.example.ui.components.StatusPill
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TerminalColors
import com.example.ui.viewmodel.FileBrowserState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DistroWorkspaceScreen(
    instance: DistroInstanceEntity?,
    initialTab: Int,
    installedPackages: List<InstalledPackageEntity>,
    fileBrowser: FileBrowserState,
    maxHostCores: Int,
    usedDiskKb: Long,
    onBack: () -> Unit,
    onStartDistro: () -> Unit,
    onStopDistro: () -> Unit,
    onOpenTerminal: () -> Unit,
    onUpdateConfig: (String, String, Int, Int, Int, String) -> Unit,
    onResetRootFs: () -> Unit,
    onDeleteDistro: () -> Unit,
    onLoadDirectory: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateFile: (String, String) -> Unit,
    onCreateFolder: (String, String) -> Unit,
    onDeleteEntry: (String, String) -> Unit,
    onInstallPackage: (String) -> Unit,
    onRemovePackage: (String) -> Unit
) {
    BackHandler { onBack() }

    val strings = LocalAppStrings.current
    if (instance == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    var selectedTab by remember(instance.id, initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    LaunchedEffect(instance.id, selectedTab) {
        if (selectedTab == 1 && fileBrowser.distroId != instance.id) {
            val home = if (instance.username == "root") "/root" else "/home/${instance.username}"
            onLoadDirectory(home)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DistroAvatarBadge(
                            badgeCode = instance.badgeCode,
                            accentColor = Color(instance.accentHex),
                            status = instance.statusEnum,
                            size = 38.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = instance.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${instance.distroName} ${instance.version}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("workspace_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(strings.tabDistroOverview) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(strings.tabFiles) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(strings.tabPackages) }
                )
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (selectedTab) {
                    0 -> DistroOverviewTab(
                        instance = instance,
                        maxHostCores = maxHostCores,
                        usedDiskKb = usedDiskKb,
                        onStart = onStartDistro,
                        onStop = onStopDistro,
                        onOpenTerminal = onOpenTerminal,
                        onUpdateConfig = onUpdateConfig,
                        onResetRootFs = onResetRootFs,
                        onDeleteDistro = {
                            onDeleteDistro()
                            onBack()
                        }
                    )
                    1 -> DistroFilesTab(
                        fileBrowser = fileBrowser,
                        onNavigateDir = onLoadDirectory,
                        onOpenFile = onOpenFile,
                        onCreateFile = { name -> onCreateFile(fileBrowser.currentPath, name) },
                        onCreateFolder = { name -> onCreateFolder(fileBrowser.currentPath, name) },
                        onDeleteEntry = { path -> onDeleteEntry(fileBrowser.currentPath, path) }
                    )
                    2 -> DistroPackagesTab(
                        packageManager = instance.packageManager,
                        installedPackages = installedPackages,
                        onInstall = onInstallPackage,
                        onRemove = onRemovePackage
                    )
                }
            }
        }
    }
}

@Composable
private fun DistroOverviewTab(
    instance: DistroInstanceEntity,
    maxHostCores: Int,
    usedDiskKb: Long,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenTerminal: () -> Unit,
    onUpdateConfig: (String, String, Int, Int, Int, String) -> Unit,
    onResetRootFs: () -> Unit,
    onDeleteDistro: () -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember(instance.id) { mutableStateOf(instance.name) }
    var hostname by remember(instance.id) { mutableStateOf(instance.hostname) }
    var ramMb by remember(instance.id) { mutableFloatStateOf(instance.ramLimitMb.toFloat()) }
    var cpuCores by remember(instance.id) { mutableIntStateOf(instance.cpuCores) }
    var storageMb by remember(instance.id) { mutableFloatStateOf(instance.storageLimitMb.toFloat()) }
    var initCmd by remember(instance.id) { mutableStateOf(instance.initCommand) }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .widthIn(max = 780.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(status = instance.statusEnum)
                    Text(
                        text = "RootFS: $usedDiskKb KB / ${instance.storageLimitMb} MB",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (instance.statusEnum == DistroStatus.RUNNING) {
                        Button(onClick = onOpenTerminal, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.terminalAction)
                        }
                        FilledTonalButton(
                            onClick = onStop,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.stopAction)
                        }
                    } else {
                        Button(onClick = onStart, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.startAction)
                        }
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.instanceNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hostname,
                    onValueChange = { hostname = it },
                    label = { Text(strings.hostnameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.ramAllocationLabel, style = MaterialTheme.typography.labelLarge)
                    Text("${ramMb.roundToInt()} ${strings.mbUnit}", fontFamily = JetBrainsMonoFontFamily)
                }
                Slider(
                    value = ramMb,
                    onValueChange = { ramMb = (it / 128f).roundToInt() * 128f },
                    valueRange = 256f..4096f
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.cpuCoresLabel, style = MaterialTheme.typography.labelLarge)
                    Text("$cpuCores / $maxHostCores", fontFamily = JetBrainsMonoFontFamily)
                }
                Slider(
                    value = cpuCores.toFloat(),
                    onValueChange = { cpuCores = it.roundToInt().coerceIn(1, maxHostCores) },
                    valueRange = 1f..maxHostCores.toFloat().coerceAtLeast(1f)
                )

                OutlinedTextField(
                    value = initCmd,
                    onValueChange = { initCmd = it },
                    label = { Text(strings.initScriptLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        onUpdateConfig(
                            name,
                            hostname,
                            ramMb.roundToInt(),
                            cpuCores,
                            storageMb.roundToInt(),
                            initCmd
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.save)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { showResetConfirm = true },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.resetRootFsAction, maxLines = 1)
            }
            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.deleteAction, maxLines = 1)
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.confirmDeleteTitle) },
            text = { Text(strings.confirmDeleteMessage) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteDistro()
                }) {
                    Text(strings.deleteAction, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(strings.confirmResetTitle) },
            text = { Text(strings.confirmResetMessage) },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetRootFs()
                }) {
                    Text(strings.resetRootFsAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun DistroFilesTab(
    fileBrowser: FileBrowserState,
    onNavigateDir: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteEntry: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var creatingType by remember { mutableStateOf<String?>(null) }
    var newEntryName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .widthIn(max = 840.dp)
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val parent = fileBrowser.currentPath.substringBeforeLast("/").ifEmpty { "/" }
                        onNavigateDir(parent)
                    },
                    enabled = fileBrowser.currentPath != "/"
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Up")
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = fileBrowser.currentPath,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                IconButton(onClick = { creatingType = "file"; newEntryName = "" }) {
                    Icon(Icons.Filled.NoteAdd, contentDescription = strings.newFile, tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { creatingType = "folder"; newEntryName = "" }) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = strings.newFolder, tint = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (fileBrowser.entries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.emptyDirectory, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(fileBrowser.entries, key = { it.virtualPath }) { entry ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (entry.isDirectory) onNavigateDir(entry.virtualPath)
                                else onOpenFile(entry.virtualPath)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${entry.permissions} • ${if (entry.isDirectory) "${entry.sizeBytes} items" else "${entry.sizeBytes} B"}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteEntry(entry.virtualPath) }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = strings.deleteAction,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (creatingType != null) {
        AlertDialog(
            onDismissRequest = { creatingType = null },
            title = { Text(if (creatingType == "file") strings.newFile else strings.newFolder) },
            text = {
                OutlinedTextField(
                    value = newEntryName,
                    onValueChange = { newEntryName = it },
                    placeholder = { Text(strings.fileNameHint) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (creatingType == "file") onCreateFile(newEntryName) else onCreateFolder(newEntryName)
                    creatingType = null
                }) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { creatingType = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun DistroPackagesTab(
    packageManager: String,
    installedPackages: List<InstalledPackageEntity>,
    onInstall: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    var query by remember { mutableStateOf("") }
    val installedSet = remember(installedPackages) { installedPackages.map { it.packageName }.toSet() }
    val filtered = remember(query) {
        if (query.isBlank()) LinuxPackageCatalog.packages
        else LinuxPackageCatalog.packages.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.category.contains(query, ignoreCase = true) ||
                it.descriptionEn.contains(query, ignoreCase = true) ||
                it.descriptionAr.contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .widthIn(max = 840.dp)
            .fillMaxSize()
            .padding(16.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text(strings.searchPackagesHint) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "${strings.packagesSubtitle} (${packageManager.uppercase()})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(filtered, key = { it.name }) { pkg ->
                val isInstalled = pkg.name in installedSet
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isInstalled) TerminalColors.Green.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = pkg.name,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${pkg.version} • ${pkg.sizeKb} KB",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isArabic) pkg.descriptionAr else pkg.descriptionEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        if (isInstalled) {
                            if (pkg.isCore) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = strings.installedBadge,
                                    tint = TerminalColors.Green
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { onRemove(pkg.name) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(strings.removePkg)
                                }
                            }
                        } else {
                            Button(
                                onClick = { onInstall(pkg.name) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.installPkg)
                            }
                        }
                    }
                }
            }
        }
    }
}
