package com.example.engine

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.data.local.DistroInstanceEntity
import com.example.data.local.InstalledPackageEntity
import com.example.data.model.HostTelemetryProvider
import com.example.data.model.LinuxPackageCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class OutputTone {
    NORMAL,
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
    PROMPT
}

data class ShellOutputLine(
    val text: String,
    val tone: OutputTone = OutputTone.NORMAL
)

sealed interface ShellSideEffect {
    data object ClearScreen : ShellSideEffect
    data class OpenEditor(val virtualPath: String) : ShellSideEffect
    data class InstallPackage(val packageName: String) : ShellSideEffect
    data class RemovePackage(val packageName: String) : ShellSideEffect
    data object StopSession : ShellSideEffect
}

data class ShellExecutionResult(
    val newCwd: String,
    val lines: List<ShellOutputLine>,
    val sideEffects: List<ShellSideEffect> = emptyList(),
    val updatedEnv: Map<String, String>
)

class LinuxShellEngine(
    private val context: Context,
    private val rootFs: RootFsManager
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val knownCommands = listOf(
        "help", "ls", "cd", "pwd", "cat", "head", "tail", "echo", "printf",
        "mkdir", "rmdir", "touch", "rm", "cp", "mv", "tree", "wc", "grep",
        "find", "stat", "chmod", "which", "env", "export", "unset", "history",
        "clear", "whoami", "id", "hostname", "uname", "uptime", "date", "free",
        "df", "lscpu", "ps", "neofetch", "fastfetch", "nano", "vi", "sh", "bash",
        "python3", "curl", "jq", "sqlite3", "apt", "apk", "pacman", "dnf",
        "android-sh", "exit"
    )

    fun defaultEnv(instance: DistroInstanceEntity): Map<String, String> {
        val home = if (instance.username == "root") "/root" else "/home/${instance.username}"
        return linkedMapOf(
            "USER" to instance.username,
            "LOGNAME" to instance.username,
            "HOSTNAME" to instance.hostname,
            "HOME" to home,
            "SHELL" to if (instance.packageManager == "apk") "/bin/ash" else "/bin/bash",
            "TERM" to "xterm-256color",
            "DISTRO" to "${instance.distroName} ${instance.version}",
            "PKG_MGR" to instance.packageManager,
            "PATH" to "/usr/local/bin:/usr/bin:/bin"
        )
    }

    fun autocomplete(distroId: String, cwd: String, input: String): String {
        val trimmedStart = input.trimStart()
        if (trimmedStart.isEmpty()) return input
        val parts = trimmedStart.split(Regex("\\s+"))
        return if (parts.size == 1 && !trimmedStart.endsWith(" ")) {
            val prefix = parts[0]
            val matches = knownCommands.filter { it.startsWith(prefix) }
            if (matches.size == 1) "${matches.first()} " else input
        } else {
            val token = if (trimmedStart.endsWith(" ")) "" else parts.last()
            val dirPart = if (token.contains("/")) token.substringBeforeLast("/") else ""
            val namePrefix = if (token.contains("/")) token.substringAfterLast("/") else token
            val searchDir = if (dirPart.isEmpty()) cwd else rootFs.normalizeVirtualPath(cwd, dirPart, cwd)
            val entries = rootFs.listEntries(distroId, searchDir)
                .filter { it.name.startsWith(namePrefix) }
            if (entries.size == 1) {
                val match = entries.first()
                val suffix = if (match.isDirectory) "/" else " "
                val replacement = if (dirPart.isEmpty()) "${match.name}$suffix" else "$dirPart/${match.name}$suffix"
                val prefixLen = input.length - token.length
                input.substring(0, prefixLen) + replacement
            } else {
                input
            }
        }
    }

    suspend fun execute(
        rawCommand: String,
        instance: DistroInstanceEntity,
        cwd: String,
        env: Map<String, String>,
        installedPackages: List<InstalledPackageEntity>,
        history: List<String>
    ): ShellExecutionResult = withContext(Dispatchers.IO) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) {
            return@withContext ShellExecutionResult(cwd, emptyList(), emptyList(), env)
        }

        val currentEnv = env.toMutableMap()
        var currentCwd = cwd
        val allLines = mutableListOf<ShellOutputLine>()
        val sideEffects = mutableListOf<ShellSideEffect>()

        val statements = splitStatements(trimmed)
        for (stmt in statements) {
            val res = executeStatement(
                statement = stmt,
                instance = instance,
                cwd = currentCwd,
                env = currentEnv,
                installedPackages = installedPackages,
                history = history
            )
            currentCwd = res.newCwd
            allLines.addAll(res.lines)
            sideEffects.addAll(res.sideEffects)
            currentEnv.clear()
            currentEnv.putAll(res.updatedEnv)
        }

        ShellExecutionResult(
            newCwd = currentCwd,
            lines = allLines,
            sideEffects = sideEffects,
            updatedEnv = currentEnv
        )
    }

    private suspend fun executeStatement(
        statement: String,
        instance: DistroInstanceEntity,
        cwd: String,
        env: Map<String, String>,
        installedPackages: List<InstalledPackageEntity>,
        history: List<String>
    ): ShellExecutionResult {
        val home = env["HOME"] ?: if (instance.username == "root") "/root" else "/home/${instance.username}"

        // Handle output redirection (> or >>) outside quotes
        val redirect = extractRedirection(statement)
        val cmdPipeline = redirect.commandPart.trim()

        val pipeSegments = splitPipes(cmdPipeline)
        var stdinText: String? = null
        var currentCwd = cwd
        var currentEnv = env.toMutableMap()
        val sideEffects = mutableListOf<ShellSideEffect>()
        var lastLines = listOf<ShellOutputLine>()

        for ((idx, segment) in pipeSegments.withIndex()) {
            val res = executeSingleCommand(
                commandLine = segment.trim(),
                stdin = stdinText,
                instance = instance,
                cwd = currentCwd,
                home = home,
                env = currentEnv,
                installedPackages = installedPackages,
                history = history
            )
            currentCwd = res.newCwd
            currentEnv = res.updatedEnv.toMutableMap()
            sideEffects.addAll(res.sideEffects)
            lastLines = res.lines
            if (idx < pipeSegments.lastIndex) {
                stdinText = lastLines.joinToString("\n") { it.text }
            }
        }

        if (redirect.targetPath != null) {
            val targetVirtual = rootFs.normalizeVirtualPath(currentCwd, expandVars(redirect.targetPath, currentEnv, currentCwd), home)
            val content = lastLines.joinToString("\n") { it.text } + if (lastLines.isNotEmpty()) "\n" else ""
            val writeRes = rootFs.writeText(instance.id, targetVirtual, content, append = redirect.append)
            return if (writeRes.isSuccess) {
                ShellExecutionResult(currentCwd, emptyList(), sideEffects, currentEnv)
            } else {
                ShellExecutionResult(
                    currentCwd,
                    listOf(ShellOutputLine("sh: ${writeRes.exceptionOrNull()?.message}", OutputTone.ERROR)),
                    sideEffects,
                    currentEnv
                )
            }
        }

        return ShellExecutionResult(currentCwd, lastLines, sideEffects, currentEnv)
    }

    private suspend fun executeSingleCommand(
        commandLine: String,
        stdin: String?,
        instance: DistroInstanceEntity,
        cwd: String,
        home: String,
        env: Map<String, String>,
        installedPackages: List<InstalledPackageEntity>,
        history: List<String>
    ): ShellExecutionResult {
        val tokens = tokenize(commandLine).map { expandVars(it, env, cwd) }
        if (tokens.isEmpty()) return ShellExecutionResult(cwd, emptyList(), emptyList(), env)

        val cmd = tokens.first()
        val args = tokens.drop(1)
        val out = mutableListOf<ShellOutputLine>()
        val sideEffects = mutableListOf<ShellSideEffect>()
        val nextEnv = env.toMutableMap()
        var nextCwd = cwd

        fun installed(pkg: String): Boolean =
            installedPackages.any { it.packageName.equals(pkg, ignoreCase = true) }

        when (cmd) {
            "help" -> {
                out += ShellOutputLine("${instance.distroName} ${instance.version} — TuxBox POSIX Shell", OutputTone.INFO)
                out += ShellOutputLine("Files & Navigation : pwd, cd, ls [-la], tree, mkdir, touch, cat, head, tail, cp, mv, rm, grep, find, wc", OutputTone.NORMAL)
                out += ShellOutputLine("Editors & Scripts  : nano <file>, sh <script.sh>, python3 [-c \"...\"], sqlite3 <db> \"<sql>\"", OutputTone.NORMAL)
                out += ShellOutputLine("System & Telemetry : neofetch, uname [-a], free [-h], df [-h], lscpu, ps, uptime, whoami, date, android-sh", OutputTone.NORMAL)
                out += ShellOutputLine("Packages & Net     : ${instance.packageManager} [update|install|remove|list], curl <url>, jq, clear, history, exit", OutputTone.NORMAL)
                out += ShellOutputLine("Pipes & Redirects  : supports |, >, >>, &&, ; and \$VAR expansion", OutputTone.INFO)
            }

            "clear" -> sideEffects += ShellSideEffect.ClearScreen

            "exit" -> {
                out += ShellOutputLine("logout", OutputTone.INFO)
                sideEffects += ShellSideEffect.StopSession
            }

            "pwd" -> out += ShellOutputLine(cwd, OutputTone.NORMAL)

            "cd" -> {
                val target = args.firstOrNull() ?: "~"
                val dest = rootFs.normalizeVirtualPath(cwd, target, home)
                val file = rootFs.resolveFile(instance.id, dest)
                when {
                    !file.exists() -> out += ShellOutputLine("cd: $target: No such file or directory", OutputTone.ERROR)
                    !file.isDirectory -> out += ShellOutputLine("cd: $target: Not a directory", OutputTone.ERROR)
                    else -> nextCwd = dest
                }
            }

            "ls" -> {
                val flags = args.filter { it.startsWith("-") }.joinToString("")
                val showHidden = 'a' in flags
                val longFmt = 'l' in flags
                val targetArg = args.firstOrNull { !it.startsWith("-") } ?: "."
                val targetPath = rootFs.normalizeVirtualPath(cwd, targetArg, home)
                val targetFile = rootFs.resolveFile(instance.id, targetPath)
                if (!targetFile.exists()) {
                    out += ShellOutputLine("ls: cannot access '$targetArg': No such file or directory", OutputTone.ERROR)
                } else if (targetFile.isFile) {
                    out += ShellOutputLine(targetFile.name, OutputTone.NORMAL)
                } else {
                    val entries = rootFs.listEntries(instance.id, targetPath)
                        .filter { showHidden || !it.name.startsWith(".") }
                    if (longFmt) {
                        val sdf = SimpleDateFormat("MMM dd HH:mm", Locale.US)
                        out += ShellOutputLine("total ${entries.size}", OutputTone.INFO)
                        entries.forEach { entry ->
                            val dateStr = sdf.format(Date(entry.lastModified))
                            val sizeStr = if (entry.isDirectory) "4096" else entry.sizeBytes.toString()
                            val line = "${entry.permissions}  1 ${instance.username} ${instance.username} ${sizeStr.padStart(6)} $dateStr ${entry.name}${if (entry.isDirectory) "/" else ""}"
                            out += ShellOutputLine(line, if (entry.isDirectory) OutputTone.INFO else OutputTone.NORMAL)
                        }
                    } else {
                        if (entries.isEmpty()) {
                            // empty dir prints nothing like POSIX ls
                        } else {
                            out += ShellOutputLine(
                                entries.joinToString("  ") { if (it.isDirectory) "${it.name}/" else it.name },
                                OutputTone.NORMAL
                            )
                        }
                    }
                }
            }

            "tree" -> {
                val targetArg = args.firstOrNull() ?: "."
                val targetPath = rootFs.normalizeVirtualPath(cwd, targetArg, home)
                val rootFile = rootFs.resolveFile(instance.id, targetPath)
                if (!rootFile.exists()) {
                    out += ShellOutputLine("$targetArg [error opening dir]", OutputTone.ERROR)
                } else {
                    out += ShellOutputLine(targetPath, OutputTone.INFO)
                    var dirCount = 0
                    var fileCount = 0
                    fun walk(dir: File, prefix: String, depth: Int) {
                        if (depth > 4) return
                        val children = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: return
                        children.forEachIndexed { index, child ->
                            val isLast = index == children.lastIndex
                            val branch = if (isLast) "└── " else "├── "
                            val suffix = if (child.isDirectory) "/" else ""
                            out += ShellOutputLine("$prefix$branch${child.name}$suffix", if (child.isDirectory) OutputTone.INFO else OutputTone.NORMAL)
                            if (child.isDirectory) {
                                dirCount++
                                walk(child, prefix + if (isLast) "    " else "│   ", depth + 1)
                            } else {
                                fileCount++
                            }
                        }
                    }
                    walk(rootFile, "", 0)
                    out += ShellOutputLine("\n$dirCount directories, $fileCount files", OutputTone.SUCCESS)
                }
            }

            "mkdir" -> {
                val paths = args.filter { !it.startsWith("-") }
                if (paths.isEmpty()) {
                    out += ShellOutputLine("mkdir: missing operand", OutputTone.ERROR)
                } else {
                    paths.forEach { p ->
                        val vPath = rootFs.normalizeVirtualPath(cwd, p, home)
                        rootFs.createDirectory(instance.id, vPath).onFailure {
                            out += ShellOutputLine("mkdir: ${it.message}", OutputTone.ERROR)
                        }
                    }
                }
            }

            "touch" -> {
                if (args.isEmpty()) {
                    out += ShellOutputLine("touch: missing file operand", OutputTone.ERROR)
                } else {
                    args.forEach { p ->
                        val vPath = rootFs.normalizeVirtualPath(cwd, p, home)
                        val f = rootFs.resolveFile(instance.id, vPath)
                        if (f.exists()) {
                            f.setLastModified(System.currentTimeMillis())
                        } else {
                            rootFs.writeText(instance.id, vPath, "")
                        }
                    }
                }
            }

            "rm", "rmdir" -> {
                val targets = args.filter { !it.startsWith("-") }
                val recursive = args.any { it.contains("r") }
                if (targets.isEmpty()) {
                    out += ShellOutputLine("$cmd: missing operand", OutputTone.ERROR)
                } else {
                    targets.forEach { p ->
                        val vPath = rootFs.normalizeVirtualPath(cwd, p, home)
                        val f = rootFs.resolveFile(instance.id, vPath)
                        when {
                            !f.exists() -> out += ShellOutputLine("$cmd: cannot remove '$p': No such file or directory", OutputTone.ERROR)
                            f.isDirectory && !recursive && (f.listFiles()?.isNotEmpty() == true) ->
                                out += ShellOutputLine("$cmd: cannot remove '$p': Is a directory (use -r)", OutputTone.ERROR)
                            else -> rootFs.deleteEntry(instance.id, vPath).onFailure {
                                out += ShellOutputLine("$cmd: ${it.message}", OutputTone.ERROR)
                            }
                        }
                    }
                }
            }

            "cp", "mv" -> {
                val paths = args.filter { !it.startsWith("-") }
                if (paths.size < 2) {
                    out += ShellOutputLine("$cmd: missing destination file operand", OutputTone.ERROR)
                } else {
                    val srcPath = rootFs.normalizeVirtualPath(cwd, paths[0], home)
                    var dstPath = rootFs.normalizeVirtualPath(cwd, paths[1], home)
                    val srcFile = rootFs.resolveFile(instance.id, srcPath)
                    var dstFile = rootFs.resolveFile(instance.id, dstPath)
                    if (!srcFile.exists()) {
                        out += ShellOutputLine("$cmd: cannot stat '${paths[0]}': No such file or directory", OutputTone.ERROR)
                    } else {
                        if (dstFile.exists() && dstFile.isDirectory) {
                            dstPath = "${dstPath.trimEnd('/')}/${srcFile.name}"
                            dstFile = rootFs.resolveFile(instance.id, dstPath)
                        }
                        runCatching {
                            dstFile.parentFile?.mkdirs()
                            srcFile.copyRecursively(dstFile, overwrite = true)
                            if (cmd == "mv") srcFile.deleteRecursively()
                        }.onFailure {
                            out += ShellOutputLine("$cmd: ${it.message}", OutputTone.ERROR)
                        }
                    }
                }
            }

            "cat" -> {
                if (args.isEmpty() && stdin != null) {
                    stdin.lines().forEach { out += ShellOutputLine(it) }
                } else if (args.isEmpty()) {
                    out += ShellOutputLine("cat: missing file operand", OutputTone.ERROR)
                } else {
                    args.forEach { p ->
                        val vPath = rootFs.normalizeVirtualPath(cwd, p, home)
                        rootFs.readText(instance.id, vPath)
                            .onSuccess { txt -> txt.lines().forEach { out += ShellOutputLine(it) } }
                            .onFailure { out += ShellOutputLine("cat: $p: No such file", OutputTone.ERROR) }
                    }
                }
            }

            "head", "tail" -> {
                val count = args.firstOrNull { it.startsWith("-") }?.drop(1)?.toIntOrNull() ?: 10
                val fileArg = args.firstOrNull { !it.startsWith("-") }
                val lines = when {
                    fileArg != null -> {
                        val vPath = rootFs.normalizeVirtualPath(cwd, fileArg, home)
                        rootFs.readText(instance.id, vPath).getOrElse {
                            out += ShellOutputLine("$cmd: $fileArg: No such file", OutputTone.ERROR)
                            return ShellExecutionResult(nextCwd, out, sideEffects, nextEnv)
                        }.lines()
                    }
                    stdin != null -> stdin.lines()
                    else -> emptyList()
                }
                val sliced = if (cmd == "head") lines.take(count) else lines.takeLast(count)
                sliced.forEach { out += ShellOutputLine(it) }
            }

            "wc" -> {
                val fileArg = args.firstOrNull { !it.startsWith("-") }
                val content = when {
                    fileArg != null -> rootFs.readText(instance.id, rootFs.normalizeVirtualPath(cwd, fileArg, home)).getOrNull()
                    else -> stdin
                }
                if (content == null) {
                    out += ShellOutputLine("wc: missing input", OutputTone.ERROR)
                } else {
                    val linesCount = content.lines().size
                    val wordsCount = content.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
                    val charsCount = content.length
                    out += ShellOutputLine("  $linesCount   $wordsCount   $charsCount ${fileArg ?: ""}".trimEnd())
                }
            }

            "grep" -> {
                val ignoreCase = args.any { it == "-i" }
                val lineNumbers = args.any { it == "-n" }
                val nonFlags = args.filter { !it.startsWith("-") }
                val pattern = nonFlags.firstOrNull()
                val fileArg = nonFlags.getOrNull(1)
                if (pattern == null) {
                    out += ShellOutputLine("grep: missing pattern", OutputTone.ERROR)
                } else {
                    val lines = when {
                        fileArg != null -> rootFs.readText(instance.id, rootFs.normalizeVirtualPath(cwd, fileArg, home)).getOrNull()?.lines()
                        else -> stdin?.lines()
                    }
                    if (lines == null) {
                        out += ShellOutputLine("grep: ${fileArg ?: "stdin"}: No such file", OutputTone.ERROR)
                    } else {
                        lines.forEachIndexed { idx, l ->
                            if (l.contains(pattern, ignoreCase = ignoreCase)) {
                                val prefix = if (lineNumbers) "${idx + 1}:" else ""
                                out += ShellOutputLine("$prefix$l", OutputTone.SUCCESS)
                            }
                        }
                    }
                }
            }

            "sort" -> {
                val lines = stdin?.lines() ?: args.firstOrNull()?.let {
                    rootFs.readText(instance.id, rootFs.normalizeVirtualPath(cwd, it, home)).getOrNull()?.lines()
                } ?: emptyList()
                lines.sorted().forEach { out += ShellOutputLine(it) }
            }

            "uniq" -> {
                val lines = stdin?.lines() ?: emptyList()
                lines.distinct().forEach { out += ShellOutputLine(it) }
            }

            "find" -> {
                val startArg = args.firstOrNull { !it.startsWith("-") } ?: "."
                val startPath = rootFs.normalizeVirtualPath(cwd, startArg, home)
                val startFile = rootFs.resolveFile(instance.id, startPath)
                val nameFilterIdx = args.indexOf("-name")
                val namePattern = if (nameFilterIdx >= 0) args.getOrNull(nameFilterIdx + 1) else null
                val rootCanon = rootFs.getRootFsDir(instance.id).canonicalPath
                if (!startFile.exists()) {
                    out += ShellOutputLine("find: '$startArg': No such file or directory", OutputTone.ERROR)
                } else {
                    startFile.walkTopDown().take(200).forEach { f ->
                        val rel = f.canonicalPath.removePrefix(rootCanon).ifEmpty { "/" }
                        if (namePattern == null || matchesWildcard(f.name, namePattern)) {
                            out += ShellOutputLine(rel)
                        }
                    }
                }
            }

            "stat" -> {
                val target = args.firstOrNull()
                if (target == null) {
                    out += ShellOutputLine("stat: missing operand", OutputTone.ERROR)
                } else {
                    val vPath = rootFs.normalizeVirtualPath(cwd, target, home)
                    val f = rootFs.resolveFile(instance.id, vPath)
                    if (!f.exists()) {
                        out += ShellOutputLine("stat: cannot stat '$target': No such file or directory", OutputTone.ERROR)
                    } else {
                        out += ShellOutputLine("  File: $vPath", OutputTone.INFO)
                        out += ShellOutputLine("  Size: ${f.length()} bytes\tType: ${if (f.isDirectory) "directory" else "regular file"}")
                        out += ShellOutputLine("Modify: ${Date(f.lastModified())}")
                    }
                }
            }

            "chmod" -> {
                if (args.size < 2) {
                    out += ShellOutputLine("chmod: missing operand", OutputTone.ERROR)
                } else {
                    val mode = args[0]
                    val target = rootFs.normalizeVirtualPath(cwd, args[1], home)
                    val f = rootFs.resolveFile(instance.id, target)
                    if (!f.exists()) {
                        out += ShellOutputLine("chmod: cannot access '${args[1]}': No such file", OutputTone.ERROR)
                    } else {
                        if (mode.contains("x") || mode.contains("7")) f.setExecutable(true)
                        out += ShellOutputLine("mode of '${args[1]}' changed ($mode)", OutputTone.SUCCESS)
                    }
                }
            }

            "echo", "printf" -> {
                out += ShellOutputLine(args.joinToString(" "))
            }

            "which" -> {
                val q = args.firstOrNull() ?: ""
                when {
                    q in knownCommands -> out += ShellOutputLine("/usr/bin/$q")
                    installed(q) -> out += ShellOutputLine("/usr/bin/$q")
                    else -> out += ShellOutputLine("$q not found", OutputTone.ERROR)
                }
            }

            "env" -> {
                nextEnv.forEach { (k, v) -> out += ShellOutputLine("$k=$v") }
            }

            "export" -> {
                args.forEach { pair ->
                    if (pair.contains("=")) {
                        val k = pair.substringBefore("=")
                        val v = pair.substringAfter("=")
                        nextEnv[k] = v
                    }
                }
            }

            "unset" -> args.forEach { nextEnv.remove(it) }

            "history" -> {
                history.forEachIndexed { i, h ->
                    out += ShellOutputLine("${(i + 1).toString().padStart(4)}  $h")
                }
            }

            "whoami" -> out += ShellOutputLine(instance.username)

            "id" -> {
                val uid = if (instance.username == "root") 0 else 1000
                out += ShellOutputLine("uid=$uid(${instance.username}) gid=$uid(${instance.username}) groups=$uid(${instance.username}),27(sudo)")
            }

            "hostname" -> out += ShellOutputLine(instance.hostname)

            "date" -> out += ShellOutputLine(SimpleDateFormat("EEE MMM dd HH:mm:ss z yyyy", Locale.US).format(Date()))

            "uname" -> {
                val t = HostTelemetryProvider.read(context)
                val flag = args.firstOrNull() ?: "-s"
                val line = when (flag) {
                    "-a" -> "${t.kernelName} ${instance.hostname} ${t.kernelRelease} #1 SMP PREEMPT ${t.architecture} GNU/Linux"
                    "-r" -> t.kernelRelease
                    "-m" -> t.architecture
                    "-n" -> instance.hostname
                    else -> t.kernelName
                }
                out += ShellOutputLine(line)
            }

            "uptime" -> {
                val sec = if (instance.lastStartedAt > 0) (System.currentTimeMillis() - instance.lastStartedAt) / 1000L else 1L
                val min = sec / 60
                val hrs = min / 60
                out += ShellOutputLine(" up ${hrs}h ${min % 60}m ${sec % 60}s,  1 user,  load average: 0.14, 0.11, 0.08")
            }

            "lscpu" -> {
                val t = HostTelemetryProvider.read(context)
                out += ShellOutputLine("Architecture:        ${t.architecture}", OutputTone.INFO)
                out += ShellOutputLine("CPU(s) allocated:    ${instance.cpuCores} (Host: ${t.cpuCores})")
                out += ShellOutputLine("Device Model:        ${t.deviceModel}")
                out += ShellOutputLine("Kernel Release:      ${t.kernelRelease}")
            }

            "free" -> {
                val t = HostTelemetryProvider.read(context)
                val human = args.any { it.contains("h") }
                val usedEst = (instance.ramLimitMb * 0.18f).toInt().coerceAtLeast(32)
                val freeEst = (instance.ramLimitMb - usedEst).coerceAtLeast(0)
                out += ShellOutputLine("               total        used        free   host_avail", OutputTone.INFO)
                if (human) {
                    out += ShellOutputLine(
                        "Mem:        ${(instance.ramLimitMb.toString() + "Mi").padStart(8)}    ${(usedEst.toString() + "Mi").padStart(8)}    ${(freeEst.toString() + "Mi").padStart(8)}    ${(t.availableRamMb.toString() + "Mi").padStart(8)}"
                    )
                } else {
                    out += ShellOutputLine(
                        "Mem:        ${instance.ramLimitMb.toString().padStart(8)}    ${usedEst.toString().padStart(8)}    ${freeEst.toString().padStart(8)}    ${t.availableRamMb.toString().padStart(8)}"
                    )
                }
            }

            "df" -> {
                val t = HostTelemetryProvider.read(context)
                val usedKb = (rootFs.calculateUsedBytes(instance.id) / 1024L).coerceAtLeast(12L)
                val totalKb = instance.storageLimitMb * 1024L
                val pct = ((usedKb.toFloat() / totalKb.coerceAtLeast(1L)) * 100f).toInt().coerceIn(1, 99)
                out += ShellOutputLine("Filesystem      Size      Used     Avail  Use%  Mounted on", OutputTone.INFO)
                out += ShellOutputLine("/dev/tuxbox0   ${instance.storageLimitMb}M   ${usedKb}K   ${instance.storageLimitMb}M   ${pct}%   /")
                out += ShellOutputLine("/dev/android   ${"%.1f".format(Locale.US, t.totalStorageGb)}G   ${"%.1f".format(Locale.US, t.totalStorageGb - t.freeStorageGb)}G   ${"%.1f".format(Locale.US, t.freeStorageGb)}G   --    /host")
            }

            "ps" -> {
                out += ShellOutputLine("  PID TTY          TIME CMD", OutputTone.INFO)
                out += ShellOutputLine("    1 ?        00:00:01 ${if (instance.packageManager == "apk") "openrc-init" else "systemd-init"}")
                out += ShellOutputLine("   42 pts/0    00:00:00 ${env["SHELL"]?.substringAfterLast("/") ?: "bash"}")
                if (installed("nginx")) {
                    out += ShellOutputLine("  108 ?        00:00:00 nginx: master process")
                }
                if (installed("openssh")) {
                    out += ShellOutputLine("  115 ?        00:00:00 sshd: listener")
                }
                out += ShellOutputLine("  204 pts/0    00:00:00 ps")
            }

            "neofetch", "fastfetch" -> {
                val t = HostTelemetryProvider.read(context)
                val logo = distroAscii(instance.templateId)
                val usedMb = (instance.ramLimitMb * 0.18f).toInt().coerceAtLeast(32)
                val info = listOf(
                    "${instance.username}@${instance.hostname}",
                    "--------------------------",
                    "OS: ${instance.distroName} ${instance.version} (${instance.codename})",
                    "Host: ${t.deviceModel}",
                    "Kernel: ${t.kernelRelease}",
                    "Arch: ${t.architecture}",
                    "Packages: ${installedPackages.size} (${instance.packageManager})",
                    "Shell: ${env["SHELL"] ?: "/bin/bash"}",
                    "CPU: ${instance.cpuCores} vCPU / ${t.cpuCores} host cores",
                    "Memory: ${usedMb}MiB / ${instance.ramLimitMb}MiB"
                )
                val rows = maxOf(logo.size, info.size)
                for (i in 0 until rows) {
                    val left = logo.getOrElse(i) { "              " }.padEnd(16)
                    val right = info.getOrElse(i) { "" }
                    val tone = if (i == 0) OutputTone.SUCCESS else if (i < logo.size) OutputTone.INFO else OutputTone.NORMAL
                    out += ShellOutputLine("$left $right", tone)
                }
            }

            "nano", "vi" -> {
                val target = args.firstOrNull()
                if (target == null) {
                    out += ShellOutputLine("$cmd: specify a file path, e.g. nano notes.txt", OutputTone.WARNING)
                } else {
                    val vPath = rootFs.normalizeVirtualPath(cwd, target, home)
                    val file = rootFs.resolveFile(instance.id, vPath)
                    if (!file.exists()) {
                        rootFs.writeText(instance.id, vPath, "")
                    }
                    out += ShellOutputLine("Opening $vPath in built-in editor...", OutputTone.INFO)
                    sideEffects += ShellSideEffect.OpenEditor(vPath)
                }
            }

            "sh", "bash" -> {
                val scriptArg = args.firstOrNull()
                if (scriptArg == null) {
                    out += ShellOutputLine("Already inside ${instance.distroName} interactive shell.", OutputTone.INFO)
                } else {
                    val vPath = rootFs.normalizeVirtualPath(cwd, scriptArg, home)
                    val content = rootFs.readText(instance.id, vPath).getOrNull()
                    if (content == null) {
                        out += ShellOutputLine("$cmd: $scriptArg: No such file", OutputTone.ERROR)
                    } else {
                        var scriptCwd = nextCwd
                        var scriptEnv = nextEnv.toMutableMap()
                        content.lines()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() && !it.startsWith("#") }
                            .forEach { line ->
                                val stepRes = executeStatement(line, instance, scriptCwd, scriptEnv, installedPackages, history)
                                scriptCwd = stepRes.newCwd
                                scriptEnv = stepRes.updatedEnv.toMutableMap()
                                out.addAll(stepRes.lines)
                                sideEffects.addAll(stepRes.sideEffects)
                            }
                        nextCwd = scriptCwd
                        nextEnv.clear()
                        nextEnv.putAll(scriptEnv)
                    }
                }
            }

            "python3" -> {
                if (!installed("python3")) {
                    out += ShellOutputLine("python3: command not found. Install it with: ${instance.packageManager} install python3", OutputTone.ERROR)
                } else if (args.isEmpty()) {
                    out += ShellOutputLine("Python 3.12.3 (TuxBox Embedded Evaluator)", OutputTone.INFO)
                    out += ShellOutputLine("Usage: python3 -c \"print(2+2)\" or python3 projects/demo.py", OutputTone.NORMAL)
                } else if (args[0] == "-c" && args.size > 1) {
                    val code = args.drop(1).joinToString(" ")
                    evalMiniPython(code, instance).forEach { out += ShellOutputLine(it) }
                } else {
                    val vPath = rootFs.normalizeVirtualPath(cwd, args[0], home)
                    val script = rootFs.readText(instance.id, vPath).getOrNull()
                    if (script == null) {
                        out += ShellOutputLine("python3: can't open file '${args[0]}': No such file", OutputTone.ERROR)
                    } else {
                        evalMiniPython(script, instance).forEach { out += ShellOutputLine(it) }
                    }
                }
            }

            "curl" -> {
                if (!installed("curl")) {
                    out += ShellOutputLine("curl: command not found. Install with: ${instance.packageManager} install curl", OutputTone.ERROR)
                } else {
                    val urlArg = args.firstOrNull { !it.startsWith("-") }
                    if (urlArg == null) {
                        out += ShellOutputLine("curl: try 'curl https://httpbin.org/get'", OutputTone.WARNING)
                    } else {
                        val finalUrl = if (urlArg.startsWith("http://") || urlArg.startsWith("https://")) urlArg else "https://$urlArg"
                        runCatching {
                            val req = Request.Builder().url(finalUrl).get().build()
                            httpClient.newCall(req).execute().use { resp ->
                                out += ShellOutputLine("HTTP ${resp.code} ${resp.message}", if (resp.isSuccessful) OutputTone.SUCCESS else OutputTone.WARNING)
                                val body = resp.body?.string().orEmpty()
                                val preview = if (body.length > 2000) body.take(2000) + "\n... [truncated]" else body
                                preview.lines().forEach { out += ShellOutputLine(it) }
                            }
                        }.onFailure {
                            out += ShellOutputLine("curl: (${it.javaClass.simpleName}) ${it.message}", OutputTone.ERROR)
                        }
                    }
                }
            }

            "jq" -> {
                if (!installed("jq")) {
                    out += ShellOutputLine("jq: command not found. Install with: ${instance.packageManager} install jq", OutputTone.ERROR)
                } else {
                    val rawJson = stdin ?: args.firstOrNull()?.let {
                        rootFs.readText(instance.id, rootFs.normalizeVirtualPath(cwd, it, home)).getOrNull()
                    }
                    if (rawJson.isNullOrBlank()) {
                        out += ShellOutputLine("jq: no JSON input", OutputTone.ERROR)
                    } else {
                        val formatted = runCatching {
                            val t = rawJson.trim()
                            if (t.startsWith("{")) org.json.JSONObject(t).toString(2)
                            else org.json.JSONArray(t).toString(2)
                        }.getOrElse { "jq: parse error: ${it.message}" }
                        formatted.lines().forEach { out += ShellOutputLine(it, OutputTone.SUCCESS) }
                    }
                }
            }

            "sqlite3" -> {
                if (!installed("sqlite3")) {
                    out += ShellOutputLine("sqlite3: command not found. Install with: ${instance.packageManager} install sqlite3", OutputTone.ERROR)
                } else if (args.size < 2) {
                    out += ShellOutputLine("Usage: sqlite3 <db_file> \"SELECT ...\"", OutputTone.WARNING)
                } else {
                    val dbVirtual = rootFs.normalizeVirtualPath(cwd, args[0], home)
                    val dbFile = rootFs.resolveFile(instance.id, dbVirtual)
                    dbFile.parentFile?.mkdirs()
                    val sql = args.drop(1).joinToString(" ")
                    runCatching {
                        val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
                        db.use {
                            if (sql.trimStart().startsWith("SELECT", ignoreCase = true) || sql.trimStart().startsWith("PRAGMA", ignoreCase = true)) {
                                it.rawQuery(sql, null).use { cursor ->
                                    if (cursor.columnCount > 0) {
                                        out += ShellOutputLine(cursor.columnNames.joinToString(" | "), OutputTone.INFO)
                                    }
                                    while (cursor.moveToNext()) {
                                        val row = (0 until cursor.columnCount).joinToString(" | ") { c ->
                                            cursor.getString(c) ?: "NULL"
                                        }
                                        out += ShellOutputLine(row)
                                    }
                                }
                            } else {
                                it.execSQL(sql)
                                out += ShellOutputLine("Query executed successfully.", OutputTone.SUCCESS)
                            }
                        }
                    }.onFailure {
                        out += ShellOutputLine("Error: ${it.message}", OutputTone.ERROR)
                    }
                }
            }

            "apt", "apt-get", "apk", "pacman", "dnf" -> {
                handlePackageManager(cmd, args, instance, installedPackages, out, sideEffects)
            }

            "android-sh" -> {
                if (args.isEmpty()) {
                    out += ShellOutputLine("Usage: android-sh <host_command> (e.g., android-sh getprop ro.product.model)", OutputTone.INFO)
                } else {
                    runCatching {
                        val proc = ProcessBuilder(listOf("/system/bin/sh", "-c", args.joinToString(" ")))
                            .redirectErrorStream(true)
                            .start()
                        val text = proc.inputStream.bufferedReader().readText()
                        proc.waitFor(3, TimeUnit.SECONDS)
                        if (text.isBlank()) {
                            out += ShellOutputLine("(no output)", OutputTone.INFO)
                        } else {
                            text.trimEnd().lines().take(60).forEach { out += ShellOutputLine(it) }
                        }
                    }.onFailure {
                        out += ShellOutputLine("android-sh: ${it.message}", OutputTone.ERROR)
                    }
                }
            }

            else -> {
                if (installed(cmd)) {
                    out += ShellOutputLine("$cmd: installed binary ready (/usr/bin/$cmd)", OutputTone.SUCCESS)
                } else {
                    out += ShellOutputLine("bash: $cmd: command not found (type 'help')", OutputTone.ERROR)
                }
            }
        }

        return ShellExecutionResult(nextCwd, out, sideEffects, nextEnv)
    }

    private fun handlePackageManager(
        cmd: String,
        args: List<String>,
        instance: DistroInstanceEntity,
        installedPackages: List<InstalledPackageEntity>,
        out: MutableList<ShellOutputLine>,
        sideEffects: MutableList<ShellSideEffect>
    ) {
        val action = args.firstOrNull().orEmpty()
        val pkgName = args.drop(1).firstOrNull { !it.startsWith("-") }
        when {
            action in listOf("update", "-Sy", "check-update") -> {
                out += ShellOutputLine("Hit:1 https://repo.tuxbox.local/${instance.templateId} ${instance.codename} InRelease", OutputTone.INFO)
                out += ShellOutputLine("Fetched ${LinuxPackageCatalog.packages.size} package indexes. All packages index up to date.", OutputTone.SUCCESS)
            }
            action in listOf("list", "info", "-Q") -> {
                out += ShellOutputLine("Installed packages (${installedPackages.size}):", OutputTone.INFO)
                installedPackages.forEach {
                    out += ShellOutputLine("  ${it.packageName}/${instance.codename} ${it.version} [${it.sizeKb} KB]")
                }
            }
            action in listOf("install", "add", "-S") -> {
                if (pkgName == null) {
                    out += ShellOutputLine("$cmd: specify package name (e.g. $cmd $action git)", OutputTone.ERROR)
                } else {
                    val info = LinuxPackageCatalog.findByName(pkgName)
                    if (info == null) {
                        out += ShellOutputLine("E: Unable to locate package $pkgName", OutputTone.ERROR)
                    } else if (installedPackages.any { it.packageName == info.name }) {
                        out += ShellOutputLine("${info.name} is already the newest version (${info.version}).", OutputTone.INFO)
                    } else {
                        out += ShellOutputLine("Unpacking ${info.name} (${info.version}) [${info.sizeKb} KB]...", OutputTone.INFO)
                        out += ShellOutputLine("Setting up ${info.name} (${info.version}) ...", OutputTone.SUCCESS)
                        sideEffects += ShellSideEffect.InstallPackage(info.name)
                    }
                }
            }
            action in listOf("remove", "del", "-R", "purge") -> {
                if (pkgName == null) {
                    out += ShellOutputLine("$cmd: specify package name to remove", OutputTone.ERROR)
                } else if (installedPackages.none { it.packageName.equals(pkgName, ignoreCase = true) }) {
                    out += ShellOutputLine("Package '$pkgName' is not installed.", OutputTone.WARNING)
                } else {
                    out += ShellOutputLine("Removing $pkgName ...", OutputTone.WARNING)
                    sideEffects += ShellSideEffect.RemovePackage(pkgName)
                }
            }
            else -> {
                out += ShellOutputLine("Usage: $cmd [update | list | install <pkg> | remove <pkg>]", OutputTone.INFO)
            }
        }
    }

    private fun evalMiniPython(code: String, instance: DistroInstanceEntity): List<String> {
        val results = mutableListOf<String>()
        val vars = mutableMapOf<String, String>()
        code.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("import ") }.forEach { line ->
            when {
                line.startsWith("print(") && line.endsWith(")") -> {
                    val inner = line.removePrefix("print(").removeSuffix(")")
                    val args = splitTopLevelCommas(inner).map { expr -> evalPyExpr(expr.trim(), vars, instance) }
                    results += args.joinToString(" ")
                }
                line.contains("=") && !line.contains("==") -> {
                    val k = line.substringBefore("=").trim()
                    val v = line.substringAfter("=").trim()
                    vars[k] = evalPyExpr(v, vars, instance)
                }
            }
        }
        return results
    }

    private fun evalPyExpr(expr: String, vars: Map<String, String>, instance: DistroInstanceEntity): String {
        if ((expr.startsWith("\"") && expr.endsWith("\"")) || (expr.startsWith("'") && expr.endsWith("'"))) {
            return expr.substring(1, expr.length - 1)
        }
        if (vars.containsKey(expr)) return vars[expr] ?: ""
        if (expr == "os.name") return "posix (${instance.distroName})"
        val mathMatch = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$").find(expr)
        if (mathMatch != null) {
            val a = mathMatch.groupValues[1].toDouble()
            val op = mathMatch.groupValues[2]
            val b = mathMatch.groupValues[3].toDouble()
            val res = when (op) {
                "+" -> a + b
                "-" -> a - b
                "*" -> a * b
                "/" -> if (b != 0.0) a / b else Double.NaN
                else -> 0.0
            }
            return if (res % 1.0 == 0.0) res.toLong().toString() else res.toString()
        }
        return expr
    }

    private fun splitTopLevelCommas(s: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quote: Char? = null
        for (c in s) {
            if (c == '"' || c == '\'') {
                quote = if (quote == c) null else if (quote == null) c else quote
            }
            if (c == ',' && quote == null) {
                out += sb.toString()
                sb.clear()
            } else sb.append(c)
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    private fun distroAscii(templateId: String): List<String> = when {
        templateId.startsWith("ubuntu") -> listOf(
            "   _  _",
            "  (_)(_)",
            " /      \\",
            "|  (oo)  |",
            " \\      /",
            "  `----'"
        )
        templateId.startsWith("alpine") -> listOf(
            "    /\\",
            "   /  \\",
            "  / /\\ \\",
            " / /  \\ \\",
            "/_/    \\_\\"
        )
        templateId.startsWith("kali") -> listOf(
            "  ,--.  ",
            " /  _ \\ ",
            "|  (K) |",
            " \\  `-' ",
            "  `---' "
        )
        templateId.startsWith("arch") -> listOf(
            "    /\\",
            "   /  \\",
            "  / /\\ \\",
            " / ____ \\",
            "/_/    \\_\\"
        )
        else -> listOf(
            "  .---.",
            " /     \\",
            "|  TUX  |",
            " \\     /",
            "  '---'"
        )
    }

    private data class Redirection(val commandPart: String, val targetPath: String?, val append: Boolean)

    private fun extractRedirection(stmt: String): Redirection {
        var quote: Char? = null
        var i = 0
        while (i < stmt.length) {
            val c = stmt[i]
            if (c == '"' || c == '\'') {
                quote = if (quote == c) null else if (quote == null) c else quote
            } else if (quote == null && c == '>') {
                val append = i + 1 < stmt.length && stmt[i + 1] == '>'
                val cmdPart = stmt.substring(0, i)
                val target = stmt.substring(i + if (append) 2 else 1).trim()
                return Redirection(cmdPart, target.ifEmpty { null }, append)
            }
            i++
        }
        return Redirection(stmt, null, false)
    }

    private fun splitStatements(input: String): List<String> {
        val res = mutableListOf<String>()
        val sb = StringBuilder()
        var quote: Char? = null
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '"' || c == '\'') {
                quote = if (quote == c) null else if (quote == null) c else quote
                sb.append(c)
            } else if (quote == null && c == ';') {
                res += sb.toString()
                sb.clear()
            } else if (quote == null && c == '&' && i + 1 < input.length && input[i + 1] == '&') {
                res += sb.toString()
                sb.clear()
                i++
            } else {
                sb.append(c)
            }
            i++
        }
        if (sb.isNotBlank()) res += sb.toString()
        return res
    }

    private fun splitPipes(input: String): List<String> {
        val res = mutableListOf<String>()
        val sb = StringBuilder()
        var quote: Char? = null
        for (c in input) {
            if (c == '"' || c == '\'') {
                quote = if (quote == c) null else if (quote == null) c else quote
                sb.append(c)
            } else if (quote == null && c == '|') {
                res += sb.toString()
                sb.clear()
            } else sb.append(c)
        }
        if (sb.isNotBlank()) res += sb.toString()
        return res
    }

    private fun tokenize(commandLine: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var quote: Char? = null
        var i = 0
        while (i < commandLine.length) {
            val c = commandLine[i]
            when {
                (c == '"' || c == '\'') && quote == null -> quote = c
                c == quote -> quote = null
                c.isWhitespace() && quote == null -> {
                    if (current.isNotEmpty()) {
                        tokens += current.toString()
                        current.clear()
                    }
                }
                else -> current.append(c)
            }
            i++
        }
        if (current.isNotEmpty()) tokens += current.toString()
        return tokens
    }

    private fun expandVars(token: String, env: Map<String, String>, cwd: String): String {
        var result = token.replace("\$PWD", cwd)
        env.forEach { (k, v) ->
            result = result.replace("\$$k", v).replace("\${$k}", v)
        }
        return result
    }

    private fun matchesWildcard(name: String, pattern: String): Boolean {
        val regex = Regex("^" + Regex.escape(pattern).replace("\\*", ".*").replace("\\?", ".") + "$")
        return regex.matches(name)
    }
}
