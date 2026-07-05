package com.yangleduo.trafficmonitoring.service

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.getSystemService
import com.yangleduo.trafficmonitoring.data.db.entity.TrafficUsageEntity
import com.yangleduo.trafficmonitoring.data.model.NetworkType
import kotlin.math.max
import kotlin.math.min

/**
 * 流量采集器 - 生产级实现
 *
 * 与系统设置「流量使用情况」使用同一套 API（NetworkStatsManager）。
 *
 * 关键设计：
 * 1. Android 10+ 第三方应用无法获取 subscriberId（需系统权限 READ_PRIVILEGED_PHONE_STATE），
 *    直接传 null，系统返回所有 SIM 卡累计流量。
 * 2. 已卸载应用流量不丢弃，归到「已卸载应用」便于总量对齐。
 * 3. 每次采集同时输出设备级总量（querySummaryForDevice）作为校验。
 * 4. 按时间重叠比例缩放，避免重复同步导致流量虚高。
 * 5. 当 querySummary 不按 uid 正确拆分时（如 Android 16 + VPN/代理），
 *    回退到遍历已安装应用逐个 queryDetailsForUid 查询。
 */
class TrafficCollector(private val context: Context) {

    companion object {
        private const val TAG = "TrafficCollector"
        private const val UNKNOWN_PACKAGE_PREFIX = "uninstalled."
        private const val UNKNOWN_APP_PREFIX = "已卸载应用"
    }

    private val networkStatsManager: NetworkStatsManager? = context.getSystemService()
    private val telephonyManager: TelephonyManager? = context.getSystemService()
    private val categoryClassifier = CategoryClassifier(context.packageManager)

    fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * 采集指定网络类型在时间范围内的所有应用流量。
     * 与系统设置「流量使用情况」使用同一套 API（NetworkStatsManager）。
     *
     * @param networkType MOBILE 或 WIFI
     */
    fun collectUsageByType(
        networkType: NetworkType,
        startAt: Long,
        endAt: Long
    ): List<TrafficUsageEntity> {
        if (networkType == NetworkType.ALL) return emptyList()
        if (!hasUsagePermission()) return emptyList()
        if (startAt >= endAt) return emptyList()
        return runCatching {
            collectUsage(networkType, startAt, endAt)
        }.onFailure {
            Log.w(TAG, "collectUsageByType failed for ${networkType.name}", it)
        }.getOrDefault(emptyList())
    }

    /**
     * 采集所有应用在指定时间范围内的流量（移动数据 + WiFi）。
     * 优先使用 querySummary 聚合查询；若结果明显少于设备总量，
     * 则回退到遍历已安装应用逐个 queryDetailsForUid 查询。
     */
    fun collectAllUsage(startAt: Long, endAt: Long): List<TrafficUsageEntity> {
        if (!hasUsagePermission()) {
            Log.w(TAG, "collectAllUsage aborted: PACKAGE_USAGE_STATS not granted")
            return emptyList()
        }
        if (startAt >= endAt) {
            Log.w(TAG, "collectAllUsage aborted: invalid range [$startAt..$endAt]")
            return emptyList()
        }
        val usage = mutableListOf<TrafficUsageEntity>()
        NetworkType.entries.forEach { networkType ->
            runCatching { collectUsage(networkType, startAt, endAt) }
                .onFailure { Log.w(TAG, "collectUsage failed for ${networkType.name}", it) }
                .getOrNull()?.let { usage += it }
        }
        Log.i(TAG, "collectAllUsage done: ${usage.size} rows total")
        return usage
    }

    private fun collectUsage(
        networkType: NetworkType,
        startAt: Long,
        endAt: Long
    ): List<TrafficUsageEntity> {
        val manager = networkStatsManager ?: return emptyList()
        val subscriberId = resolveSubscriberId(networkType)
        Log.i(TAG, "collect ${networkType.name} [$startAt..$endAt] subscriberId=${subscriberId ?: "null"}")

        // 设备级总量校验
        val deviceBucket = queryDeviceBytes(manager, networkType, subscriberId, startAt, endAt)
        val deviceTotal = (deviceBucket?.rxBytes ?: 0L) + (deviceBucket?.txBytes ?: 0L)
        Log.i(TAG, "${networkType.name} device total = ${deviceTotal} bytes")
        if (deviceTotal <= 0L) {
            Log.w(TAG, "${networkType.name} device total is 0, skip per-uid query")
            return emptyList()
        }

        // 方案 A：querySummary 按 uid 聚合
        val summaryUsage = collectUsageBySummary(manager, networkType, subscriberId, startAt, endAt)
        val summaryTotal = summaryUsage.sumOf { it.rxBytes + it.txBytes }
        Log.i(TAG, "${networkType.name} summary rows=${summaryUsage.size} total=$summaryTotal bytes")

        // 方案 B：遍历已安装应用逐个 queryDetailsForUid
        val detailUsage = collectUsageByInstalledApps(manager, networkType, subscriberId, startAt, endAt)
        val detailTotal = detailUsage.sumOf { it.rxBytes + it.txBytes }
        Log.i(TAG, "${networkType.name} detail rows=${detailUsage.size} total=$detailTotal bytes")

        // 合并策略：优先取每个 uid 的较大值
        val merged = mutableMapOf<Int, TrafficUsageEntity>()
        summaryUsage.forEach { merged[it.uid] = it }
        detailUsage.forEach { detail ->
            val existing = merged[detail.uid]
            if (existing == null || (detail.rxBytes + detail.txBytes) > (existing.rxBytes + existing.txBytes)) {
                merged[detail.uid] = detail
            }
        }
        val result = merged.values.toList()
        val mergedTotal = result.sumOf { it.rxBytes + it.txBytes }
        Log.i(TAG, "${networkType.name} merged rows=${result.size} total=$mergedTotal bytes (device=$deviceTotal)")

        // 如果合并后仍远小于设备总量，可能是 VPN/代理把所有流量归到少数 uid，保留所有数据
        return result
    }

    /**
     * 方案 A：querySummary 按 uid 聚合查询。
     */
    private fun collectUsageBySummary(
        manager: NetworkStatsManager,
        networkType: NetworkType,
        subscriberId: String?,
        startAt: Long,
        endAt: Long
    ): List<TrafficUsageEntity> {
        val stats = querySummary(manager, networkType, subscriberId, startAt, endAt) ?: return emptyList()
        val usage = mutableListOf<TrafficUsageEntity>()
        try {
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                if (bucket.uid <= 0) continue
                if ((bucket.rxBytes + bucket.txBytes) <= 0L) continue

                val scaled = scaleByOverlap(bucket, startAt, endAt)
                if (scaled.first + scaled.second <= 0L) continue

                val packages = context.packageManager.getPackagesForUid(bucket.uid)
                val primaryPackage = packages?.firstOrNull()
                    ?: "${UNKNOWN_PACKAGE_PREFIX}${bucket.uid}"
                val appName = resolveAppName(packages, bucket.uid)
                val category = categoryClassifier.classify(primaryPackage, appName).name

                usage += TrafficUsageEntity(
                    uid = bucket.uid,
                    packageName = primaryPackage,
                    appName = appName,
                    networkType = networkType.name,
                    category = category,
                    startAt = max(bucket.startTimeStamp, startAt),
                    endAt = min(bucket.endTimeStamp, endAt),
                    rxBytes = scaled.first,
                    txBytes = scaled.second
                )
            }
        } finally {
            stats.close()
        }
        return usage
    }

    /**
     * 方案 B：遍历已安装应用，逐个 queryDetailsForUid 查询。
     * 用于兼容 querySummary 不按 uid 正确拆分的 ROM/VPN 场景。
     */
    private fun collectUsageByInstalledApps(
        manager: NetworkStatsManager,
        networkType: NetworkType,
        subscriberId: String?,
        startAt: Long,
        endAt: Long
    ): List<TrafficUsageEntity> {
        val installedApps = try {
            context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || it.enabled }
        } catch (e: Exception) {
            Log.w(TAG, "getInstalledApplications failed", e)
            return emptyList()
        }
        Log.i(TAG, "${networkType.name} scanning ${installedApps.size} installed apps via queryDetailsForUid")

        val usage = mutableListOf<TrafficUsageEntity>()
        var successCount = 0
        installedApps.forEach { appInfo ->
            val uid = appInfo.uid
            val stats = try {
                manager.queryDetailsForUid(
                    networkType.connectivityType, subscriberId, startAt, endAt, uid
                )
            } catch (e: SecurityException) {
                return@forEach
            } catch (e: Exception) {
                Log.w(TAG, "queryDetailsForUid failed for uid=$uid", e)
                return@forEach
            }

            var rxTotal = 0L
            var txTotal = 0L
            try {
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    rxTotal += bucket.rxBytes
                    txTotal += bucket.txBytes
                }
            } finally {
                stats.close()
            }

            if (rxTotal + txTotal <= 0L) return@forEach
            successCount++

            val packageName = appInfo.packageName
            val appName = try {
                context.packageManager.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                packageName
            }
            val category = categoryClassifier.classify(packageName, appName).name

            usage += TrafficUsageEntity(
                uid = uid,
                packageName = packageName,
                appName = appName,
                networkType = networkType.name,
                category = category,
                startAt = startAt,
                endAt = endAt,
                rxBytes = rxTotal,
                txBytes = txTotal
            )
        }
        Log.i(TAG, "${networkType.name} queryDetailsForUid success for $successCount apps")
        return usage
    }

    /**
     * 诊断：使用 TrafficStats.getUidRxBytes/TxBytes 读取各 uid 累计流量。
     * Android 10+ 上某些 ROM 限制 querySummary，但 TrafficStats 可能仍可工作。
     */
    fun queryTrafficStatsSamples(): List<RawUidSample> {
        val installedApps = try {
            context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        } catch (e: Exception) {
            Log.w(TAG, "getInstalledApplications failed", e)
            return emptyList()
        }
        val samples = mutableListOf<RawUidSample>()
        installedApps.forEach { appInfo ->
            val uid = appInfo.uid
            val rx = try {
                TrafficStats.getUidRxBytes(uid)
            } catch (e: Exception) {
                -1L
            }
            val tx = try {
                TrafficStats.getUidTxBytes(uid)
            } catch (e: Exception) {
                -1L
            }
            if (rx < 0 && tx < 0) return@forEach
            if (rx + tx <= 0L) return@forEach
            val appName = try {
                context.packageManager.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                appInfo.packageName
            }
            if (samples.size < 15) {
                samples += RawUidSample(
                    uid = uid,
                    packageName = appInfo.packageName,
                    appName = appName,
                    rxBytes = rx,
                    txBytes = tx
                )
            }
        }
        Log.i(TAG, "TrafficStats samples: ${samples.size} apps with non-zero bytes")
        return samples.sortedByDescending { it.rxBytes + it.txBytes }.take(15)
    }

    /**
     * 诊断：返回 querySummary 返回的原始 uid 采样（前 10 个有流量的 bucket）。
     */
    fun queryRawUidSamples(networkType: NetworkType, startAt: Long, endAt: Long): List<RawUidSample> {
        val manager = networkStatsManager ?: return emptyList()
        if (!hasUsagePermission()) return emptyList()
        val subscriberId = resolveSubscriberId(networkType)
        val stats = querySummary(manager, networkType, subscriberId, startAt, endAt) ?: return emptyList()
        val samples = mutableListOf<RawUidSample>()
        try {
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket() && samples.size < 10) {
                stats.getNextBucket(bucket)
                if (bucket.uid <= 0) continue
                if ((bucket.rxBytes + bucket.txBytes) <= 0L) continue
                val packages = context.packageManager.getPackagesForUid(bucket.uid)
                val pkg = packages?.firstOrNull()
                val appName = pkg?.let { resolveAppName(arrayOf(it), bucket.uid) } ?: "未知"
                samples += RawUidSample(
                    uid = bucket.uid,
                    packageName = pkg ?: "(null)",
                    appName = appName,
                    rxBytes = bucket.rxBytes,
                    txBytes = bucket.txBytes
                )
            }
        } finally {
            stats.close()
        }
        return samples
    }

    data class RawUidSample(
        val uid: Int,
        val packageName: String,
        val appName: String,
        val rxBytes: Long,
        val txBytes: Long
    )

    private fun queryDeviceBytes(
        manager: NetworkStatsManager,
        networkType: NetworkType,
        subscriberId: String?,
        startAt: Long,
        endAt: Long
    ): NetworkStats.Bucket? {
        return try {
            manager.querySummaryForDevice(networkType.connectivityType, subscriberId, startAt, endAt)
        } catch (e: SecurityException) {
            Log.w(TAG, "querySummaryForDevice SecurityException ${networkType.name}", e)
            null
        } catch (e: Exception) {
            Log.w(TAG, "querySummaryForDevice failed ${networkType.name}", e)
            null
        }
    }

    private fun querySummary(
        manager: NetworkStatsManager,
        networkType: NetworkType,
        subscriberId: String?,
        startAt: Long,
        endAt: Long
    ): NetworkStats? {
        return try {
            manager.querySummary(networkType.connectivityType, subscriberId, startAt, endAt)
        } catch (e: SecurityException) {
            Log.w(TAG, "querySummary SecurityException ${networkType.name} sub=$subscriberId", e)
            null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "querySummary illegal args ${networkType.name} sub=$subscriberId", e)
            null
        } catch (e: Exception) {
            Log.w(TAG, "querySummary failed ${networkType.name}", e)
            null
        }
    }

    private fun resolveSubscriberId(networkType: NetworkType): String? {
        if (networkType != NetworkType.MOBILE) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return null
        val hasPhonePermission = context.checkPermission(
            android.Manifest.permission.READ_PHONE_STATE,
            Process.myPid(),
            Process.myUid()
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhonePermission) return null
        return try {
            @Suppress("DEPRECATION")
            telephonyManager?.subscriberId?.takeIf { it.isNotBlank() }
        } catch (e: SecurityException) {
            Log.w(TAG, "subscriberId SecurityException (legacy path)", e)
            null
        }
    }

    private fun scaleByOverlap(
        bucket: NetworkStats.Bucket,
        queryStart: Long,
        queryEnd: Long
    ): Pair<Long, Long> {
        val overlapStart = max(bucket.startTimeStamp, queryStart)
        val overlapEnd = min(bucket.endTimeStamp, queryEnd)
        if (overlapStart >= overlapEnd) return 0L to 0L
        val bucketDuration = (bucket.endTimeStamp - bucket.startTimeStamp).coerceAtLeast(1L)
        val ratio = (overlapEnd - overlapStart).toDouble() / bucketDuration.toDouble()
        return (bucket.rxBytes * ratio).toLong() to (bucket.txBytes * ratio).toLong()
    }

    /**
     * 诊断信息：返回设备级流量总量、querySummary 原始 uid 采样、
     * 以及 queryDetailsForUid 扫描结果。
     */
    fun getDiagnosticInfo(): DiagnosticInfo {
        val hasPermission = hasUsagePermission()
        val now = System.currentTimeMillis()
        val dayStart = now - 24L * 60L * 60L * 1000L
        val monthStart = now - 30L * 24L * 60L * 60L * 1000L

        val mobileDay = queryDeviceBytesPublic(NetworkType.MOBILE, dayStart, now)
        val mobileMonth = queryDeviceBytesPublic(NetworkType.MOBILE, monthStart, now)
        val wifiDay = queryDeviceBytesPublic(NetworkType.WIFI, dayStart, now)
        val wifiMonth = queryDeviceBytesPublic(NetworkType.WIFI, monthStart, now)

        val wifiRawSamples = queryRawUidSamples(NetworkType.WIFI, dayStart, now)
        val detailSamples = runCatching {
            collectUsageByInstalledAppsSample(NetworkType.WIFI, dayStart, now)
        }.getOrDefault(emptyList())
        val trafficStatsSamples = runCatching {
            queryTrafficStatsSamples()
        }.getOrDefault(emptyList())

        return DiagnosticInfo(
            hasUsagePermission = hasPermission,
            androidVersion = "Android ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})",
            mobileDayBytes = mobileDay,
            mobileMonthBytes = mobileMonth,
            wifiDayBytes = wifiDay,
            wifiMonthBytes = wifiMonth,
            wifiRawSamples = wifiRawSamples,
            wifiDetailSamples = detailSamples,
            trafficStatsSamples = trafficStatsSamples,
            checkedAt = now
        )
    }

    data class DiagnosticInfo(
        val hasUsagePermission: Boolean,
        val androidVersion: String,
        val mobileDayBytes: Long,
        val mobileMonthBytes: Long,
        val wifiDayBytes: Long,
        val wifiMonthBytes: Long,
        val wifiRawSamples: List<RawUidSample>,
        val wifiDetailSamples: List<RawUidSample>,
        val trafficStatsSamples: List<RawUidSample>,
        val checkedAt: Long
    )

    private fun collectUsageByInstalledAppsSample(
        networkType: NetworkType,
        startAt: Long,
        endAt: Long
    ): List<RawUidSample> {
        val manager = networkStatsManager ?: return emptyList()
        val subscriberId = resolveSubscriberId(networkType)
        val installedApps = try {
            context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
        } catch (e: Exception) {
            return emptyList()
        }
        val samples = mutableListOf<RawUidSample>()
        installedApps.forEach { appInfo ->
            val uid = appInfo.uid
            val stats = try {
                manager.queryDetailsForUid(
                    networkType.connectivityType, subscriberId, startAt, endAt, uid
                )
            } catch (e: Exception) {
                return@forEach
            }
            var rxTotal = 0L
            var txTotal = 0L
            try {
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    rxTotal += bucket.rxBytes
                    txTotal += bucket.txBytes
                }
            } finally {
                stats.close()
            }
            if (rxTotal + txTotal <= 0L) return@forEach
            val appName = try {
                context.packageManager.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                appInfo.packageName
            }
            if (samples.size < 10) {
                samples += RawUidSample(
                    uid = uid,
                    packageName = appInfo.packageName,
                    appName = appName,
                    rxBytes = rxTotal,
                    txBytes = txTotal
                )
            }
        }
        return samples
    }

    private fun queryDeviceBytesPublic(
        networkType: NetworkType,
        startAt: Long,
        endAt: Long
    ): Long {
        val manager = networkStatsManager ?: return -1L
        if (!hasUsagePermission()) return -2L
        val subscriberId = resolveSubscriberId(networkType)
        return try {
            val bucket = manager.querySummaryForDevice(
                networkType.connectivityType, subscriberId, startAt, endAt
            )
            (bucket?.rxBytes ?: 0L) + (bucket?.txBytes ?: 0L)
        } catch (e: SecurityException) {
            Log.w(TAG, "diagnostic SecurityException ${networkType.name}", e)
            -3L
        } catch (e: Exception) {
            Log.w(TAG, "diagnostic failed ${networkType.name}", e)
            -4L
        }
    }

    private fun resolveAppName(packages: Array<String>?, uid: Int): String {
        if (packages == null || packages.isEmpty()) {
            return "$UNKNOWN_APP_PREFIX (uid=$uid)"
        }
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packages.first(), 0)
            context.packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packages.first()
        }
    }
}
