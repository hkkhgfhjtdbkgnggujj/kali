package com.example.data.model

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.system.Os
import java.io.File

data class HostTelemetry(
    val kernelName: String,
    val kernelRelease: String,
    val kernelVersion: String,
    val architecture: String,
    val deviceModel: String,
    val androidVersion: String,
    val cpuCores: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val totalStorageGb: Float,
    val freeStorageGb: Float,
    val uptimeSeconds: Long
) {
    val usedRamMb: Long get() = (totalRamMb - availableRamMb).coerceAtLeast(0L)
    val ramUsageFraction: Float
        get() = if (totalRamMb > 0) usedRamMb.toFloat() / totalRamMb.toFloat() else 0f
}

object HostTelemetryProvider {
    fun read(context: Context): HostTelemetry {
        val uname = runCatching { Os.uname() }.getOrNull()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availableRamMb = memInfo.availMem / (1024L * 1024L)

        val statFs = runCatching { StatFs(context.filesDir.absolutePath) }
            .getOrElse { StatFs(Environment.getDataDirectory().absolutePath) }
        val totalBytes = statFs.totalBytes
        val availBytes = statFs.availableBytes
        val totalStorageGb = totalBytes / (1024f * 1024f * 1024f)
        val freeStorageGb = availBytes / (1024f * 1024f * 1024f)

        val procVersion = runCatching {
            File("/proc/version").takeIf { it.canRead() }?.readText()?.trim()
        }.getOrNull()

        return HostTelemetry(
            kernelName = uname?.sysname ?: "Linux",
            kernelRelease = uname?.release ?: System.getProperty("os.version") ?: "6.1-android",
            kernelVersion = procVersion ?: (uname?.version ?: "SMP PREEMPT"),
            architecture = uname?.machine ?: Build.SUPPORTED_ABIS.firstOrNull() ?: "aarch64",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            totalStorageGb = totalStorageGb,
            freeStorageGb = freeStorageGb,
            uptimeSeconds = SystemClock.elapsedRealtime() / 1000L
        )
    }
}
