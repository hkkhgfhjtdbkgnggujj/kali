package com.example.data.local

import android.content.Context
import com.example.data.model.DistroTemplate
import com.example.data.model.HostTelemetryProvider
import com.example.data.model.LinuxPackageCatalog
import com.example.engine.RootFsManager
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class DistroRepository(
    context: Context,
    private val db: TuxBoxDatabase,
    val rootFs: RootFsManager
) {
    private val appContext = context.applicationContext
    private val distroDao = db.distroDao()
    private val packageDao = db.packageDao()
    private val historyDao = db.historyDao()

    fun observeDistros(): Flow<List<DistroInstanceEntity>> = distroDao.observeAll()

    fun observeDistro(id: String): Flow<DistroInstanceEntity?> = distroDao.observeById(id)

    fun observePackages(distroId: String): Flow<List<InstalledPackageEntity>> =
        packageDao.observeForDistro(distroId)

    fun observeHistory(distroId: String): Flow<List<CommandHistoryEntity>> =
        historyDao.observeForDistro(distroId)

    suspend fun getDistro(id: String): DistroInstanceEntity? = distroDao.getById(id)

    suspend fun getPackages(distroId: String): List<InstalledPackageEntity> =
        packageDao.getForDistro(distroId)

    suspend fun getHistoryCommands(distroId: String): List<String> =
        historyDao.getForDistro(distroId).map { it.command }

    suspend fun createDistro(
        template: DistroTemplate,
        instanceName: String,
        hostname: String,
        username: String,
        ramLimitMb: Int,
        cpuCores: Int,
        storageLimitMb: Int,
        initCommand: String,
        autoBoot: Boolean
    ): DistroInstanceEntity {
        val telemetry = HostTelemetryProvider.read(appContext)
        val id = UUID.randomUUID().toString().take(8)
        val cleanHost = hostname.trim().ifEmpty { template.defaultHostname }.replace(" ", "-")
        val cleanUser = username.trim().ifEmpty { template.defaultUsername }.replace(" ", "")
        val now = System.currentTimeMillis()
        val instance = DistroInstanceEntity(
            id = id,
            templateId = template.id,
            name = instanceName.trim().ifEmpty { "${template.name} ${template.version}" },
            distroName = template.name,
            version = template.version,
            codename = template.codename,
            packageManager = template.packageManager,
            architecture = telemetry.architecture,
            hostname = cleanHost,
            username = cleanUser,
            ramLimitMb = ramLimitMb,
            cpuCores = cpuCores,
            storageLimitMb = storageLimitMb,
            status = if (autoBoot) DistroStatus.RUNNING.name else DistroStatus.STOPPED.name,
            bootCount = if (autoBoot) 1 else 0,
            lastStartedAt = if (autoBoot) now else 0L,
            createdAt = now,
            accentHex = template.accentColorHex,
            badgeCode = template.badgeCode,
            initCommand = initCommand.trim()
        )
        val defaultPkgs = template.defaultPackages.mapNotNull { pkgName ->
            LinuxPackageCatalog.findByName(pkgName)?.let {
                InstalledPackageEntity(
                    distroId = id,
                    packageName = it.name,
                    version = it.version,
                    sizeKb = it.sizeKb
                )
            }
        }
        distroDao.insert(instance)
        packageDao.insertAll(defaultPkgs)
        rootFs.initializeRootFs(instance, defaultPkgs)
        return instance
    }

    suspend fun startDistro(id: String) {
        val instance = distroDao.getById(id) ?: return
        val pkgs = packageDao.getForDistro(id)
        if (!rootFs.getRootFsDir(id).resolve("etc/os-release").exists()) {
            rootFs.initializeRootFs(instance, pkgs)
        }
        rootFs.appendBootLog(instance)
        distroDao.updateStatus(
            id = id,
            status = DistroStatus.RUNNING.name,
            startedAt = System.currentTimeMillis(),
            incrementBoot = 1
        )
    }

    suspend fun stopDistro(id: String) {
        distroDao.updateStatus(
            id = id,
            status = DistroStatus.STOPPED.name,
            startedAt = 0L,
            incrementBoot = 0
        )
    }

    suspend fun updateConfig(
        id: String,
        name: String,
        hostname: String,
        ramLimitMb: Int,
        cpuCores: Int,
        storageLimitMb: Int,
        initCommand: String
    ) {
        val existing = distroDao.getById(id) ?: return
        val cleanHost = hostname.trim().ifEmpty { existing.hostname }.replace(" ", "-")
        val updated = existing.copy(
            name = name.trim().ifEmpty { existing.name },
            hostname = cleanHost,
            ramLimitMb = ramLimitMb,
            cpuCores = cpuCores,
            storageLimitMb = storageLimitMb,
            initCommand = initCommand.trim()
        )
        distroDao.update(updated)
        rootFs.writeText(id, "/etc/hostname", "$cleanHost\n")
    }

    suspend fun resetRootFs(id: String) {
        val instance = distroDao.getById(id) ?: return
        val pkgs = packageDao.getForDistro(id)
        rootFs.resetRootFs(instance, pkgs)
    }

    suspend fun deleteDistro(id: String) {
        packageDao.deleteAllForDistro(id)
        historyDao.clearForDistro(id)
        distroDao.deleteById(id)
        rootFs.deleteDistroStorage(id)
    }

    suspend fun installPackage(distroId: String, packageName: String) {
        val info = LinuxPackageCatalog.findByName(packageName) ?: return
        packageDao.insert(
            InstalledPackageEntity(
                distroId = distroId,
                packageName = info.name,
                version = info.version,
                sizeKb = info.sizeKb
            )
        )
    }

    suspend fun removePackage(distroId: String, packageName: String) {
        packageDao.delete(distroId, packageName)
    }

    suspend fun recordCommand(distroId: String, command: String) {
        if (command.isNotBlank()) {
            historyDao.insert(CommandHistoryEntity(distroId = distroId, command = command))
        }
    }
}
