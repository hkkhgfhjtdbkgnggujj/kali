package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DistroCatalog
import com.example.data.model.DistroTemplate
import com.example.data.model.HostTelemetry
import com.example.ui.components.DistroAvatarBadge
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CatalogScreen(
    telemetry: HostTelemetry,
    preselectedTemplate: DistroTemplate? = null,
    onClearPreselected: () -> Unit = {},
    onCreateDistro: (
        template: DistroTemplate,
        instanceName: String,
        hostname: String,
        username: String,
        ramMb: Int,
        cpuCores: Int,
        storageMb: Int,
        initCommand: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var configuringTemplate by remember(preselectedTemplate) { mutableStateOf(preselectedTemplate) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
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
                    top = innerPadding.calculateTopPadding() + 16.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column {
                        Text(
                            text = strings.catalogTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.catalogSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(DistroCatalog.templates, key = { it.id }) { tpl ->
                    DistroCatalogCard(
                        template = tpl,
                        onSelect = { configuringTemplate = tpl }
                    )
                }
            }
        }
    }

    val activeTemplate = configuringTemplate
    if (activeTemplate != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                configuringTemplate = null
                onClearPreselected()
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            ConfigureNewDistroSheetContent(
                template = activeTemplate,
                maxHostCores = telemetry.cpuCores,
                maxHostRamMb = telemetry.totalRamMb.toInt().coerceIn(512, 8192),
                onCancel = {
                    configuringTemplate = null
                    onClearPreselected()
                },
                onCreate = { name, host, user, ram, cores, storage, initCmd ->
                    configuringTemplate = null
                    onClearPreselected()
                    onCreateDistro(activeTemplate, name, host, user, ram, cores, storage, initCmd)
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DistroCatalogCard(
    template: DistroTemplate,
    onSelect: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DistroAvatarBadge(
                    badgeCode = template.badgeCode,
                    accentColor = template.accentColor,
                    size = 56.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${template.name} ${template.version}",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "${template.codename} • ${template.packageManager.uppercase()} • ${if (isArabic) template.categoryAr else template.categoryEn}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = template.accentColor
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = if (isArabic) template.descriptionAr else template.descriptionEn,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                template.defaultPackages.forEach { pkg ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = pkg,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onSelect,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("install_template_${template.id}"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.installDistroCta)
            }
        }
    }
}

@Composable
private fun ConfigureNewDistroSheetContent(
    template: DistroTemplate,
    maxHostCores: Int,
    maxHostRamMb: Int,
    onCancel: () -> Unit,
    onCreate: (String, String, String, Int, Int, Int, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var instanceName by remember { mutableStateOf("${template.name} ${template.version}") }
    var hostname by remember { mutableStateOf(template.defaultHostname) }
    var username by remember { mutableStateOf(template.defaultUsername) }
    var ramMb by remember { mutableFloatStateOf(template.recommendedRamMb.toFloat().coerceAtMost(maxHostRamMb.toFloat())) }
    var cpuCores by remember { mutableIntStateOf(2.coerceAtMost(maxHostCores)) }
    var storageMb by remember { mutableFloatStateOf(template.minStorageMb.toFloat()) }
    var initCommand by remember { mutableStateOf("neofetch") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DistroAvatarBadge(badgeCode = template.badgeCode, accentColor = template.accentColor, size = 46.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(strings.createInstanceTitle, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${template.name} ${template.version} (${template.packageManager})",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = template.accentColor
                )
            }
        }

        OutlinedTextField(
            value = instanceName,
            onValueChange = { instanceName = it },
            label = { Text(strings.instanceNameLabel) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_instance_name")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = hostname,
                onValueChange = { hostname = it },
                label = { Text(strings.hostnameLabel) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(strings.usernameLabel) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(strings.ramAllocationLabel, style = MaterialTheme.typography.labelLarge)
                Text(
                    "${ramMb.roundToInt()} ${strings.mbUnit}",
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = ramMb,
                onValueChange = { ramMb = (it / 128f).roundToInt() * 128f },
                valueRange = 256f..maxHostRamMb.toFloat().coerceAtLeast(512f)
            )
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(strings.cpuCoresLabel, style = MaterialTheme.typography.labelLarge)
                Text(
                    "$cpuCores / $maxHostCores",
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..maxHostCores.coerceAtMost(8)).filter { it == 1 || it == 2 || it == 4 || it == maxHostCores }.distinct().forEach { count ->
                    SuggestionChip(
                        onClick = { cpuCores = count },
                        label = {
                            Text(
                                text = "${count}C",
                                fontWeight = if (cpuCores == count) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(strings.storageQuotaLabel, style = MaterialTheme.typography.labelLarge)
                Text(
                    "${storageMb.roundToInt()} ${strings.mbUnit}",
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = storageMb,
                onValueChange = { storageMb = (it / 256f).roundToInt() * 256f },
                valueRange = 512f..8192f
            )
        }

        OutlinedTextField(
            value = initCommand,
            onValueChange = { initCommand = it },
            label = { Text(strings.initScriptLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(strings.cancel)
            }
            Button(
                onClick = {
                    onCreate(
                        instanceName,
                        hostname,
                        username,
                        ramMb.roundToInt(),
                        cpuCores,
                        storageMb.roundToInt(),
                        initCommand
                    )
                },
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("confirm_create_distro"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.createAndBoot)
            }
        }
    }
}
