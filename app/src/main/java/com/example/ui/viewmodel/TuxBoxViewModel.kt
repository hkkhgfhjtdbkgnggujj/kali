package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DistroInstanceEntity
import com.example.data.local.DistroRepository
import com.example.data.local.DistroStatus
import com.example.data.local.InstalledPackageEntity
import com.example.data.local.SettingsRepository
import com.example.data.local.ThemeMode
import com.example.data.local.TuxBoxDatabase
import com.example.data.local.UserSettings
import com.example.data.model.DistroTemplate
import com.example.data.model.HostTelemetry
import com.example.data.model.HostTelemetryProvider
import com.example.engine.LinuxShellEngine
import com.example.engine.OutputTone
import com.example.engine.RootFsManager
import com.example.engine.ShellOutputLine
import com.example.engine.ShellSideEffect
import com.example.engine.VirtualFileEntry
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TerminalSessionState(
    val distroId: String,
    val cwd: String,
    val env: Map<String, String>,
    val lines: List<ShellOutputLine>,
    val commandHistory: List<String> = emptyList(),
    val isExecuting: Boolean = false
)

data class FileEditorState(
    val distroId: String,
    val virtualPath: String,
    val content: String,
    val savedNoticeVisible: Boolean = false
)

data class FileBrowserState(
    val distroId: String = "",
    val currentPath: String = "/",
    val entries: List<VirtualFileEntry> = emptyList()
)

class TuxBoxViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val db = TuxBoxDatabase.getInstance(context)
    private val rootFs = RootFsManager(context)
    private val repository = DistroRepository(context, db, rootFs)
    private val shellEngine = LinuxShellEngine(context, rootFs)
    private val settingsRepo = SettingsRepository(context)

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val distros: StateFlow<List<DistroInstanceEntity>> = repository.observeDistros()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _telemetry = MutableStateFlow(HostTelemetryProvider.read(context))
    val telemetry: StateFlow<HostTelemetry> = _telemetry.asStateFlow()

    private val _sessions = MutableStateFlow<Map<String, TerminalSessionState>>(emptyMap())
    val sessions: StateFlow<Map<String, TerminalSessionState>> = _sessions.asStateFlow()

    private val _activeTerminalDistroId = MutableStateFlow<String?>(null)
    val activeTerminalDistroId: StateFlow<String?> = _activeTerminalDistroId.asStateFlow()

    private val _editorState = MutableStateFlow<FileEditorState?>(null)
    val editorState: StateFlow<FileEditorState?> = _editorState.asStateFlow()

    private val _fileBrowser = MutableStateFlow(FileBrowserState())
    val fileBrowser: StateFlow<FileBrowserState> = _fileBrowser.asStateFlow()

    fun refreshTelemetry() {
        _telemetry.value = HostTelemetryProvider.read(context)
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepo.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setTerminalFontSize(sizeSp: Float) {
        viewModelScope.launch { settingsRepo.setTerminalFontSize(sizeSp) }
    }

    fun observeDistro(distroId: String) = repository.observeDistro(distroId)

    fun observePackages(distroId: String) = repository.observePackages(distroId)

    fun createAndOptionalBoot(
        template: DistroTemplate,
        instanceName: String,
        hostname: String,
        username: String,
        ramLimitMb: Int,
        cpuCores: Int,
        storageLimitMb: Int,
        initCommand: String,
        autoBoot: Boolean = true,
        onCreated: (DistroInstanceEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            val instance = withContext(Dispatchers.IO) {
                repository.createDistro(
                    template = template,
                    instanceName = instanceName,
                    hostname = hostname,
                    username = username,
                    ramLimitMb = ramLimitMb,
                    cpuCores = cpuCores,
                    storageLimitMb = storageLimitMb,
                    initCommand = initCommand,
                    autoBoot = autoBoot
                )
            }
            if (autoBoot) {
                attachTerminalSession(instance)
            }
            refreshTelemetry()
            onCreated(instance)
        }
    }

    fun startDistro(distroId: String, openTerminalAfter: Boolean = false, onReady: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.startDistro(distroId) }
            val instance = withContext(Dispatchers.IO) { repository.getDistro(distroId) }
            if (instance != null && openTerminalAfter) {
                attachTerminalSession(instance)
                onReady()
            }
            refreshTelemetry()
        }
    }

    fun stopDistro(distroId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.stopDistro(distroId) }
            _sessions.update { it - distroId }
            if (_activeTerminalDistroId.value == distroId) {
                _activeTerminalDistroId.value = _sessions.value.keys.firstOrNull()
            }
            refreshTelemetry()
        }
    }

    fun attachTerminalSession(instance: DistroInstanceEntity) {
        viewModelScope.launch {
            if (instance.statusEnum != DistroStatus.RUNNING) {
                withContext(Dispatchers.IO) { repository.startDistro(instance.id) }
            }
            val existing = _sessions.value[instance.id]
            if (existing == null) {
                val env = shellEngine.defaultEnv(instance)
                val home = env["HOME"] ?: "/home/${instance.username}"
                val history = withContext(Dispatchers.IO) { repository.getHistoryCommands(instance.id) }
                val motd = withContext(Dispatchers.IO) {
                    rootFs.readText(instance.id, "/etc/motd").getOrElse {
                        "Welcome to ${instance.distroName} ${instance.version}"
                    }
                }
                val bootLines = mutableListOf(
                    ShellOutputLine("[init] Starting ${instance.distroName} ${instance.version} (${instance.architecture})...", OutputTone.INFO),
                    ShellOutputLine("[init] Mounted RootFS at / (allocated ${instance.ramLimitMb} MB RAM, ${instance.cpuCores} vCPU)", OutputTone.SUCCESS)
                )
                motd.trimEnd().lines().forEach { bootLines += ShellOutputLine(it, OutputTone.NORMAL) }
                val newSession = TerminalSessionState(
                    distroId = instance.id,
                    cwd = home,
                    env = env,
                    lines = bootLines,
                    commandHistory = history
                )
                _sessions.update { it + (instance.id to newSession) }

                if (instance.initCommand.isNotBlank()) {
                    executeCommand(instance.id, instance.initCommand)
                }
            }
            _activeTerminalDistroId.value = instance.id
        }
    }

    fun selectActiveTerminal(distroId: String) {
        _activeTerminalDistroId.value = distroId
    }

    fun executeCommand(distroId: String, rawCommand: String) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            val instance = withContext(Dispatchers.IO) { repository.getDistro(distroId) } ?: return@launch
            val session = _sessions.value[distroId] ?: return@launch

            val promptChar = if (instance.username == "root") "#" else "$"
            val promptLine = ShellOutputLine(
                "${instance.username}@${instance.hostname}:${session.cwd}$promptChar $trimmed",
                OutputTone.PROMPT
            )

            _sessions.update { map ->
                val cur = map[distroId] ?: return@update map
                map + (distroId to cur.copy(
                    lines = (cur.lines + promptLine).takeLast(400),
                    commandHistory = (cur.commandHistory + trimmed).takeLast(100),
                    isExecuting = true
                ))
            }

            withContext(Dispatchers.IO) { repository.recordCommand(distroId, trimmed) }
            val pkgs = withContext(Dispatchers.IO) { repository.getPackages(distroId) }

            val result = shellEngine.execute(
                rawCommand = trimmed,
                instance = instance,
                cwd = session.cwd,
                env = session.env,
                installedPackages = pkgs,
                history = session.commandHistory + trimmed
            )

            var shouldClear = false
            var shouldStop = false
            result.sideEffects.forEach { effect ->
                when (effect) {
                    ShellSideEffect.ClearScreen -> shouldClear = true
                    is ShellSideEffect.OpenEditor -> openFileEditor(distroId, effect.virtualPath)
                    is ShellSideEffect.InstallPackage -> {
                        withContext(Dispatchers.IO) { repository.installPackage(distroId, effect.packageName) }
                    }
                    is ShellSideEffect.RemovePackage -> {
                        withContext(Dispatchers.IO) { repository.removePackage(distroId, effect.packageName) }
                    }
                    ShellSideEffect.StopSession -> shouldStop = true
                }
            }

            if (shouldStop) {
                stopDistro(distroId)
                return@launch
            }

            _sessions.update { map ->
                val cur = map[distroId] ?: return@update map
                val updatedLines = if (shouldClear) {
                    emptyList()
                } else {
                    (cur.lines + result.lines).takeLast(400)
                }
                map + (distroId to cur.copy(
                    cwd = result.newCwd,
                    env = result.updatedEnv,
                    lines = updatedLines,
                    isExecuting = false
                ))
            }

            if (_fileBrowser.value.distroId == distroId) {
                loadDirectory(distroId, _fileBrowser.value.currentPath)
            }
        }
    }

    fun clearTerminal(distroId: String) {
        _sessions.update { map ->
            val cur = map[distroId] ?: return@update map
            map + (distroId to cur.copy(lines = emptyList()))
        }
    }

    fun autocompleteInput(distroId: String, currentInput: String): String {
        val session = _sessions.value[distroId] ?: return currentInput
        return shellEngine.autocomplete(distroId, session.cwd, currentInput)
    }

    fun updateDistroConfig(
        id: String,
        name: String,
        hostname: String,
        ramLimitMb: Int,
        cpuCores: Int,
        storageLimitMb: Int,
        initCommand: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig(id, name, hostname, ramLimitMb, cpuCores, storageLimitMb, initCommand)
        }
    }

    fun resetRootFs(distroId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.resetRootFs(distroId) }
            if (_fileBrowser.value.distroId == distroId) {
                loadDirectory(distroId, "/")
            }
        }
    }

    fun deleteDistro(distroId: String) {
        viewModelScope.launch {
            _sessions.update { it - distroId }
            if (_activeTerminalDistroId.value == distroId) {
                _activeTerminalDistroId.value = _sessions.value.keys.firstOrNull()
            }
            withContext(Dispatchers.IO) { repository.deleteDistro(distroId) }
        }
    }

    fun installPackage(distroId: String, packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.installPackage(distroId, packageName)
        }
    }

    fun removePackage(distroId: String, packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removePackage(distroId, packageName)
        }
    }

    fun loadDirectory(distroId: String, virtualPath: String) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                rootFs.listEntries(distroId, virtualPath)
            }
            _fileBrowser.value = FileBrowserState(
                distroId = distroId,
                currentPath = virtualPath,
                entries = entries
            )
        }
    }

    fun createFileInBrowser(distroId: String, dirPath: String, name: String) {
        val clean = name.trim().replace("/", "")
        if (clean.isEmpty()) return
        val fullPath = if (dirPath == "/") "/$clean" else "${dirPath.trimEnd('/')}/$clean"
        viewModelScope.launch {
            withContext(Dispatchers.IO) { rootFs.writeText(distroId, fullPath, "") }
            loadDirectory(distroId, dirPath)
        }
    }

    fun createFolderInBrowser(distroId: String, dirPath: String, name: String) {
        val clean = name.trim().replace("/", "")
        if (clean.isEmpty()) return
        val fullPath = if (dirPath == "/") "/$clean" else "${dirPath.trimEnd('/')}/$clean"
        viewModelScope.launch {
            withContext(Dispatchers.IO) { rootFs.createDirectory(distroId, fullPath) }
            loadDirectory(distroId, dirPath)
        }
    }

    fun deleteEntryInBrowser(distroId: String, dirPath: String, entryPath: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { rootFs.deleteEntry(distroId, entryPath) }
            loadDirectory(distroId, dirPath)
        }
    }

    fun openFileEditor(distroId: String, virtualPath: String) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                rootFs.readText(distroId, virtualPath).getOrDefault("")
            }
            _editorState.value = FileEditorState(
                distroId = distroId,
                virtualPath = virtualPath,
                content = content
            )
        }
    }

    fun updateEditorContent(newContent: String) {
        _editorState.update { it?.copy(content = newContent, savedNoticeVisible = false) }
    }

    fun saveEditorFile() {
        val cur = _editorState.value ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                rootFs.writeText(cur.distroId, cur.virtualPath, cur.content)
            }
            _editorState.update { it?.copy(savedNoticeVisible = true) }
            if (_fileBrowser.value.distroId == cur.distroId) {
                loadDirectory(cur.distroId, _fileBrowser.value.currentPath)
            }
        }
    }

    fun closeEditor() {
        _editorState.value = null
    }

    fun getUsedDiskKb(distroId: String): Long =
        (rootFs.calculateUsedBytes(distroId) / 1024L).coerceAtLeast(12L)
}
