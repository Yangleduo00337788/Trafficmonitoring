package com.yangleduo.trafficmonitoring.service

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.util.Log
import com.yangleduo.trafficmonitoring.data.db.entity.TrafficUsageEntity
import com.yangleduo.trafficmonitoring.data.model.NetworkType
import java.util.concurrent.ConcurrentHashMap

/**
 * 基于 TrafficStats 的流量采集器。
 *
 * 原理：TrafficStats.getUidRxBytes(uid) 返回设备启动以来该 uid 的累计流量字节数。
 * 通过定时轮询，计算两次采样之间的差值，即可得到每个应用在时间区间内的流量增量。
 *
 * 优势：
 * - 不需要 VPN
 * - 不需要 READ_PRIVILEGED_PHONE_STATE 权限
 * - 只需 PACKAGE_USAGE_STATS 权限（查询已安装应用列表）
 * - 可获取所有已安装应用的流量（WiFi + 移动数据合计）
 *
 * 限制：
 * - TrafficStats 返回的是所有网络类型的累计值，不能区分 WiFi/移动数据
 * - 设备重启后计数器归零
 * - Android 10+ 上部分 ROM 可能限制非自身 uid 的查询（返回 -1）
 *
 * 数据源说明：
 * - TrafficStats 方案作为主要数据源，记录为 ALL 网络类型
 * - 同时检测当前网络类型，额外记录一份到对应类型（MOBILE/WIFI），
 *   便于用户按网络类型筛选（虽然不完全精确，但覆盖了主要使用场景）
 */
class TrafficStatsPoller(
    private val context: Context,
    private val categoryClassifier: CategoryClassifier
) {

    companion object {
        private const val TAG = "TrafficStatsPoller"
        private const val UNSUPPORTED = -1L
    }

    /**
     * 上次采样的累计值快照。
     * key: uid, value: 上次的 rxBytes 和 txBytes
     */
    private val lastSnapshot = ConcurrentHashMap<Int, UidSnapshot>()

    /**
     * 上次记录的设备总流量，用于检测设备重启（计数器归零）。
     */
    @Volatile
    private var lastTotalRx: Long = -1L
    @Volatile
    private var lastTotalTx: Long = -1L

    data class UidSnapshot(
        val uid: Int,
        val rxBytes: Long,
        val txBytes: Long,
        val timestamp: Long
    )

    /**
     * 检测设备是否已重启。
     *
     * TrafficStats 计数器在设备重启后归零。
     * 当检测到当前总流量小于上次记录值时，说明设备已重启，
     * 需要清空所有快照重新建立基线，避免丢重启期间的流量。
     */
    private fun detectRebootAndResetSnapshot() {
        val currentTotalRx = try {
            TrafficStats.getTotalRxBytes()
        } catch (_: Exception) { -1L }
        val currentTotalTx = try {
            TrafficStats.getTotalTxBytes()
        } catch (_: Exception) { -1L }

        if (lastTotalRx >= 0 && lastTotalTx >= 0 &&
            (currentTotalRx in 0 until lastTotalRx || currentTotalTx in 0 until lastTotalTx)
        ) {
            Log.i(TAG, "device reboot detected, resetting snapshot. totalRx: $lastTotalRx -> $currentTotalRx")
            lastSnapshot.clear()
        }
        lastTotalRx = currentTotalRx
        lastTotalTx = currentTotalTx
    }

    /**
     * 采集所有应用的流量增量。
     *
     * 首次调用时会记录当前累计值但不产生增量（因为没有上次快照）。
     * 后续调用会计算差值并返回有流量的应用列表。
     *
     * @return 流量增量实体列表，networkType 为当前活跃网络类型
     */
    fun collectDelta(): List<TrafficUsageEntity> {
        // 检测设备重启，若重启则清空快照重新建立基线
        detectRebootAndResetSnapshot()

        val installedApps = try {
            context.packageManager.getInstalledApplications(
                PackageManager.GET_META_DATA
            )
        } catch (e: Exception) {
            Log.w(TAG, "getInstalledApplications failed", e)
            return emptyList()
        }

        val now = System.currentTimeMillis()
        val currentNetworkType = resolveCurrentNetworkType()
        val results = mutableListOf<TrafficUsageEntity>()
        var successCount = 0
        var skippedCount = 0

        installedApps.forEach { appInfo ->
            val uid = appInfo.uid

            val rxTotal = try {
                TrafficStats.getUidRxBytes(uid)
            } catch (e: Exception) {
                UNSUPPORTED
            }
            val txTotal = try {
                TrafficStats.getUidTxBytes(uid)
            } catch (e: Exception) {
                UNSUPPORTED
            }

            // TrafficStats 不支持该 uid（Android 10+ 部分ROM限制）
            if (rxTotal == UNSUPPORTED && txTotal == UNSUPPORTED) {
                skippedCount++
                return@forEach
            }

            val rxSafe = rxSafe(rxTotal)
            val txSafe = txSafe(txTotal)
            val last = lastSnapshot[uid]

            // 更新快照
            lastSnapshot[uid] = UidSnapshot(uid, rxSafe, txSafe, now)

            // 首次采样没有差值
            if (last == null) return@forEach

            val deltaRx = (rxSafe - last.rxBytes).coerceAtLeast(0L)
            val deltaTx = (txSafe - last.txBytes).coerceAtLeast(0L)

            if (deltaRx + deltaTx <= 0L) return@forEach

            successCount++

            val packageName = appInfo.packageName
            val appName = try {
                context.packageManager.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                packageName
            }
            val category = categoryClassifier.classify(packageName, appName).name

            // 记录到 ALL 类型（WiFi + 移动数据合计）
            results += TrafficUsageEntity(
                uid = uid,
                packageName = packageName,
                appName = appName,
                networkType = NetworkType.ALL.name,
                category = category,
                startAt = last.timestamp,
                endAt = now,
                rxBytes = deltaRx,
                txBytes = deltaTx
            )

            // 同时记录到当前网络类型（便于按类型筛选）
            if (currentNetworkType != NetworkType.ALL) {
                results += TrafficUsageEntity(
                    uid = uid,
                    packageName = packageName,
                    appName = appName,
                    networkType = currentNetworkType.name,
                    category = category,
                    startAt = last.timestamp,
                    endAt = now,
                    rxBytes = deltaRx,
                    txBytes = deltaTx
                )
            }
        }

        Log.i(TAG, "collectDelta: ${results.size} rows, $successCount apps with delta, $skippedCount unsupported")
        return results
    }

    /**
     * 检测当前活跃网络类型。
     */
    private fun resolveCurrentNetworkType(): NetworkType {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return NetworkType.ALL
        val activeNetwork = connectivity.activeNetwork ?: return NetworkType.ALL
        val capabilities = connectivity.getNetworkCapabilities(activeNetwork)
            ?: return NetworkType.ALL
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.MOBILE
            else -> NetworkType.ALL
        }
    }

    private fun rxSafe(value: Long): Long = if (value == UNSUPPORTED) 0L else value
    private fun txSafe(value: Long): Long = if (value == UNSUPPORTED) 0L else value
}
