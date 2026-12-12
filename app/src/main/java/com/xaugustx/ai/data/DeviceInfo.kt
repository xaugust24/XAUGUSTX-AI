package com.xaugustx.ai.data

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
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
    /** Porcentaje de bateria 0-100 si BatteryManager lo expone; null si no. */
    val batteryPercent: Int? = null,
    /** Estado termico legible (none/light/moderate/severe/... o "desconocida"). */
    val thermalStatus: String = "desconocida",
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
            batteryPercent = readBatteryPercent(context),
            thermalStatus = readThermalStatus(context),
        )
    }

    private fun readBatteryPercent(context: Context): Int? = try {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
    } catch (_: Exception) {
        null
    }

    private fun readThermalStatus(context: Context): String = try {
        if (Build.VERSION.SDK_INT >= 29) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (pm?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "none"
                PowerManager.THERMAL_STATUS_LIGHT -> "light"
                PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "critical"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "emergency"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "shutdown"
                else -> "desconocida"
            }
        } else "desconocida"
    } catch (_: Exception) {
        "desconocida"
    }
}
