package com.xaugustx.ai.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs

data class DeviceInfo(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val freeStorageBytes: Long,
    val usableStorageBytes: Long,
    val abis: List<String>,
    val primaryAbi: String,
    val cpuCores: Int,
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
) {
    val totalRamGb: Double get() = totalRamBytes / 1_073_741_824.0
    val hasSupportedAbi: Boolean get() = abis.any { it == "arm64-v8a" || it == "x86_64" }
}

object DeviceInfoReader {
    fun read(context: Context): DeviceInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val internal = StatFs(context.filesDir.absolutePath)
        return DeviceInfo(
            totalRamBytes = mi.totalMem,
            availableRamBytes = mi.availMem,
            freeStorageBytes = internal.availableBytes,
            usableStorageBytes = internal.availableBytes,
            abis = Build.SUPPORTED_ABIS.toList(),
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "desconocida",
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            manufacturer = Build.MANUFACTURER ?: "",
            model = Build.MODEL ?: "",
            androidRelease = Build.VERSION.RELEASE ?: "",
            sdkInt = Build.VERSION.SDK_INT,
        )
    }
}
