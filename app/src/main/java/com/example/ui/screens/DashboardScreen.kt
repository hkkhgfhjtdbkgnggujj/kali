package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DistroInstanceEntity
import com.example.data.local.DistroStatus
import com.example.data.model.DistroCatalog
import com.example.data.model.DistroTemplate
import com.example.data.model.HostTelemetry
import com.example.ui.components.DistroAvatarBadge
import com.example.ui.components.ResourceMeterBar
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryChip
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TerminalColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    distros: List<DistroInstanceEntity>,
    telemetry: HostTelemetry,
    onNavigateCatalog: () -> Unit,
    onQuickDeployTemplate: (DistroTemplate) -> Unit,
    onStartDistro: (DistroInstanceEntity) -> Unit,
    onStopDistro: (DistroInstanceEntity) -> Unit,
    onOpenTerminal: (DistroInstanceEntity) -> Unit,
    onOpenWorkspace: (DistroInstanceEntity, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val runningCount = distros.count { it.statusEnum == DistroStatus.RUNNING }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateCatalog,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_distro")
            ) {
                Icon(Icons.Filled.Add, contentDescription = strings.deployNewDistro)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 12.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    HeroHeaderCard(
                        runningCount = runningCount,
                        totalCount = distros.size,
                        telemetry = telemetry,
                        onDeployClick = onNavigateCatalog
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryChip(
                            icon = Icons.Outlined.DeveloperBoard,
                            label = strings.hostKernelLabel,
                            value = telemetry.kernelRelease.substringBefore("-"),
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryChip(
                            icon = Icons.Filled.Memory,
                            label = strings.deviceRamLabel,
                            value = "${telemetry.availableRamMb}/${telemetry.totalRamMb} MB",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.myDistrosTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${telemetry.architecture} • ${telemetry.cpuCores} ${strings.coresUnit}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (distros.isEmpty()) {
                    item {
                        EmptyDistroWorkspaceCard(
                            onBrowseCatalog = onNavigateCatalog,
                            onQuickDeployTemplate = onQuickDeployTemplate
                        )
                    }
                } else {
                    items(distros, key = { it.id }) { instance ->
                        DistroInstanceCard(
                            instance = instance,
                            onStart = { onStartDistro(instance) },
                            onStop = { onStopDistro(instance) },
                            onOpenTerminal = { onOpenTerminal(instance) },
                            onOpenFiles = { onOpenWorkspace(instance, 1) },
                            onOpenPackages = { onOpenWorkspace(instance, 2) },
                            onOpenOverview = { onOpenWorkspace(instance, 0) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroHeaderCard(
    runningCount: Int,
    totalCount: Int,
    telemetry: HostTelemetry,
    onDeployClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_linux_hero_banner_1796898802207),
                contentDescription = strings.heroTitle,
                modifier = Modifier
                    .matchParentSize(),
                contentScale = ContentScale.Crop,
                alpha = 0.34f
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC0B0E14),
                                Color(0xEE0B0E14)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "TuxBox • ${telemetry.androidVersion}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "$runningCount/$totalCount ${strings.runningCountLabel}",
                        fontFamily = SpaceGroteskFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (runningCount > 0) TerminalColors.Green else Color(0xFF94A3B8)
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = strings.heroTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color(0xFFF8FAFC)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.heroSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCBD5E1)
                )

                Spacer(Modifier.height(14.dp))
                ResourceMeterBar(
                    label = strings.deviceStorageLabel,
                    detail = "${"%.1f".format(Locale.US, telemetry.freeStorageGb)} GB free",
                    fraction = if (telemetry.totalStorageGb > 0f) {
                        (telemetry.totalStorageGb - telemetry.freeStorageGb) / telemetry.totalStorageGb
                    } else 0.4f,
                    color = MaterialTheme.colorScheme.secondary
                )

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onDeployClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("hero_deploy_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.deployNewDistro)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyDistroWorkspaceCard(
    onBrowseCatalog: () -> Unit,
    onQuickDeployTemplate: (DistroTemplate) -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = strings.emptyDistrosTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = strings.emptyDistrosSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DistroCatalog.templates.take(4).forEach { tpl ->
                    AssistChip(
                        onClick = { onQuickDeployTemplate(tpl) },
                        label = {
                            Text(
                                text = "+ ${tpl.name} ${tpl.version}",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("quick_deploy_${tpl.id}")
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            FilledTonalButton(
                onClick = onBrowseCatalog,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_browse_distros_button")
            ) {
                Text(strings.browseDistrosCta)
            }
        }
    }
}

@Composable
private fun DistroInstanceCard(
    instance: DistroInstanceEntity,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenPackages: () -> Unit,
    onOpenOverview: () -> Unit
) {
    val strings = LocalAppStrings.current
    val accent = Color(instance.accentHex)
    val isRunning = instance.statusEnum == DistroStatus.RUNNING

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isRunning) 1.5.dp else 1.dp,
            color = if (isRunning) accent.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isRunning) 4.dp else 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DistroAvatarBadge(
                    badgeCode = instance.badgeCode,
                    accentColor = accent,
                    status = instance.statusEnum
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = instance.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${instance.distroName} ${instance.version} • ${instance.username}@${instance.hostname}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(status = instance.statusEnum)
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SpecItem("RAM", "${instance.ramLimitMb} MB")
                SpecItem("vCPU", "${instance.cpuCores}x")
                SpecItem("PKG", instance.packageManager)
                SpecItem("ARCH", instance.architecture)
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRunning) {
                    Button(
                        onClick = onOpenTerminal,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_terminal_${instance.id}"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.terminalAction, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onStop,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("stop_distro_${instance.id}")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = strings.stopAction, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.stopAction, maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = onStart,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_distro_${instance.id}"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.startAction, maxLines = 1)
                    }
                }

                IconButton(
                    onClick = onOpenFiles,
                    modifier = Modifier.testTag("files_distro_${instance.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = strings.filesAction,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                IconButton(
                    onClick = onOpenPackages,
                    modifier = Modifier.testTag("packages_distro_${instance.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Inventory2,
                        contentDescription = strings.packagesAction,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
                IconButton(
                    onClick = onOpenOverview,
                    modifier = Modifier.testTag("config_distro_${instance.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = strings.configureAction,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = SpaceGroteskFontFamily,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
