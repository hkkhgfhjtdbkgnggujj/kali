package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DistroStatus {
    STOPPED,
    BOOTING,
    RUNNING
}

@Entity(tableName = "distro_instances")
data class DistroInstanceEntity(
    @PrimaryKey val id: String,
    val templateId: String,
    val name: String,
    val distroName: String,
    val version: String,
    val codename: String,
    val packageManager: String,
    val architecture: String,
    val hostname: String,
    val username: String,
    val ramLimitMb: Int,
    val cpuCores: Int,
    val storageLimitMb: Int,
    val status: String = DistroStatus.STOPPED.name,
    val bootCount: Int = 0,
    val lastStartedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val accentHex: Long,
    val badgeCode: String,
    val initCommand: String = ""
) {
    val statusEnum: DistroStatus
        get() = runCatching { DistroStatus.valueOf(status) }.getOrDefault(DistroStatus.STOPPED)
}

@Entity(tableName = "installed_packages", primaryKeys = ["distroId", "packageName"])
data class InstalledPackageEntity(
    val distroId: String,
    val packageName: String,
    val version: String,
    val sizeKb: Int,
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "command_history")
data class CommandHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val distroId: String,
    val command: String,
    val executedAt: Long = System.currentTimeMillis()
)
