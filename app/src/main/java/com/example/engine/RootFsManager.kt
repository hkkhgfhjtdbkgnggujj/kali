package com.example.engine

import android.content.Context
import com.example.data.local.DistroInstanceEntity
import com.example.data.local.InstalledPackageEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VirtualFileEntry(
    val name: String,
    val virtualPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val permissions: String
)

class RootFsManager(private val context: Context) {

    private val distrosRoot: File
        get() = File(context.filesDir, "distros").apply { mkdirs() }

    fun getRootFsDir(distroId: String): File =
        File(distrosRoot, "$distroId/rootfs").apply { mkdirs() }

    fun initializeRootFs(
        instance: DistroInstanceEntity,
        packages: List<InstalledPackageEntity>
    ) {
        val root = getRootFsDir(instance.id)
        val homeVirtual = if (instance.username == "root") "/root" else "/home/${instance.username}"

        val dirs = listOf(
            "bin", "etc", "etc/apt", "etc/apk", "home",
            "home/${instance.username}", "home/${instance.username}/projects",
            "root", "tmp", "usr", "usr/bin", "usr/local/bin",
            "var", "var/log", "var/lib/tuxbox"
        )
        dirs.forEach { File(root, it).mkdirs() }

        val osRelease = """
            PRETTY_NAME="${instance.distroName} ${instance.version} (${instance.codename})"
            NAME="${instance.distroName}"
            VERSION_ID="${instance.version}"
            VERSION="${instance.version} (${instance.codename})"
            ID=${instance.templateId.substringBefore("-")}
            ARCHITECTURE=${instance.architecture}
            HOME_URL="https://tuxbox.local"
        """.trimIndent() + "\n"
        File(root, "etc/os-release").writeText(osRelease)

        File(root, "etc/hostname").writeText("${instance.hostname}\n")
        File(root, "etc/hosts").writeText(
            "127.0.0.1\tlocalhost\n127.0.1.1\t${instance.hostname}\n::1\t\tlocalhost ip6-localhost\n"
        )
        File(root, "etc/passwd").writeText(
            buildString {
                appendLine("root:x:0:0:root:/root:/bin/sh")
                if (instance.username != "root") {
                    appendLine("${instance.username}:x:1000:1000:${instance.username}:/home/${instance.username}:/bin/bash")
                }
            }
        )
        File(root, "etc/motd").writeText(
            "Welcome to ${instance.distroName} ${instance.version} (${instance.codename}) [${instance.architecture}]\n" +
                "Type 'help' for available commands or 'neofetch' for system summary.\n"
        )

        val pkgManifest = packages.joinToString("\n") { "${it.packageName} ${it.version}" }
        File(root, "var/lib/tuxbox/packages.list").writeText(pkgManifest)

        val bashrc = """
            # ~/.bashrc - ${instance.distroName} ${instance.version}
            export USER=${instance.username}
            export HOSTNAME=${instance.hostname}
            export HOME=$homeVirtual
            export PATH=/usr/local/bin:/usr/bin:/bin
            alias ll='ls -la'
            alias cls='clear'
        """.trimIndent() + "\n"
        File(root, "${homeVirtual.trimStart('/')}/.bashrc").writeText(bashrc)

        val readme = """
            # ${instance.distroName} ${instance.version} Workspace
            
            Hostname : ${instance.hostname}
            User     : ${instance.username}
            Pkg Mgr  : ${instance.packageManager}
            
            Useful commands:
              neofetch              Show distro & hardware telemetry
              ls -la                List files in current directory
              nano hello.sh         Open built-in text editor
              sh projects/hello.sh  Run shell script
              ${instance.packageManager} install git       Install packages
        """.trimIndent() + "\n"
        File(root, "${homeVirtual.trimStart('/')}/README.md").writeText(readme)

        val helloScript = """
            #!/bin/sh
            echo "Hello from ${instance.distroName} on Android!"
            uname -a
            date
        """.trimIndent() + "\n"
        File(root, "${homeVirtual.trimStart('/')}/projects/hello.sh").writeText(helloScript)

        val pyScript = """
            import os
            print("Python running inside ${instance.distroName}!")
            print("2 + 2 =", 2 + 2)
        """.trimIndent() + "\n"
        File(root, "${homeVirtual.trimStart('/')}/projects/demo.py").writeText(pyScript)

        appendBootLog(instance)
    }

    fun appendBootLog(instance: DistroInstanceEntity) {
        val root = getRootFsDir(instance.id)
        val logDir = File(root, "var/log").apply { mkdirs() }
        val logFile = File(logDir, "boot.log")
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        logFile.appendText("[$stamp] systemd/init: booted ${instance.distroName} (${instance.hostname}) ram=${instance.ramLimitMb}MB vcpu=${instance.cpuCores}\n")
    }

    fun normalizeVirtualPath(cwdVirtual: String, target: String, homeVirtual: String): String {
        val raw = when {
            target.isBlank() -> homeVirtual
            target == "~" -> homeVirtual
            target.startsWith("~/") -> "$homeVirtual/${target.removePrefix("~/")}"
            target.startsWith("/") -> target
            else -> "${cwdVirtual.trimEnd('/')}/$target"
        }
        val parts = mutableListOf<String>()
        raw.split("/").forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(segment)
            }
        }
        return "/" + parts.joinToString("/")
    }

    fun resolveFile(distroId: String, virtualPath: String): File {
        val root = getRootFsDir(distroId).canonicalFile
        val cleanRel = virtualPath.trimStart('/')
        val candidate = if (cleanRel.isEmpty()) root else File(root, cleanRel).canonicalFile
        val rootPath = root.path
        val candPath = candidate.path
        if (candPath != rootPath && !candPath.startsWith("$rootPath${File.separator}")) {
            return root
        }
        return candidate
    }

    fun listEntries(distroId: String, virtualPath: String): List<VirtualFileEntry> {
        val dir = resolveFile(distroId, virtualPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val normBase = if (virtualPath == "/") "" else virtualPath.trimEnd('/')
        return (dir.listFiles()?.toList() ?: emptyList())
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            .map { f ->
                val perms = buildString {
                    append(if (f.isDirectory) 'd' else '-')
                    append(if (f.canRead()) 'r' else '-')
                    append(if (f.canWrite()) 'w' else '-')
                    append(if (f.canExecute() || f.name.endsWith(".sh")) 'x' else '-')
                    append("r-xr-x")
                }
                VirtualFileEntry(
                    name = f.name,
                    virtualPath = "$normBase/${f.name}",
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isDirectory) (f.listFiles()?.size?.toLong() ?: 0L) else f.length(),
                    lastModified = f.lastModified(),
                    permissions = perms
                )
            }
    }

    fun readText(distroId: String, virtualPath: String): Result<String> = runCatching {
        val file = resolveFile(distroId, virtualPath)
        require(file.exists() && file.isFile) { "No such file: $virtualPath" }
        file.readText()
    }

    fun writeText(distroId: String, virtualPath: String, content: String, append: Boolean = false): Result<Unit> = runCatching {
        val file = resolveFile(distroId, virtualPath)
        file.parentFile?.mkdirs()
        if (append) file.appendText(content) else file.writeText(content)
    }

    fun createDirectory(distroId: String, virtualPath: String): Result<Unit> = runCatching {
        val dir = resolveFile(distroId, virtualPath)
        if (!dir.exists() && !dir.mkdirs()) {
            error("Failed to create directory: $virtualPath")
        }
    }

    fun deleteEntry(distroId: String, virtualPath: String): Result<Unit> = runCatching {
        if (virtualPath == "/") error("Cannot remove root /")
        val target = resolveFile(distroId, virtualPath)
        if (!target.exists()) error("No such file or directory: $virtualPath")
        target.deleteRecursively()
    }

    fun resetRootFs(instance: DistroInstanceEntity, packages: List<InstalledPackageEntity>) {
        val root = getRootFsDir(instance.id)
        root.deleteRecursively()
        initializeRootFs(instance, packages)
    }

    fun deleteDistroStorage(distroId: String) {
        File(distrosRoot, distroId).deleteRecursively()
    }

    fun calculateUsedBytes(distroId: String): Long {
        val root = getRootFsDir(distroId)
        return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
