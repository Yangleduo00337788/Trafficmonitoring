package com.yangleduo.trafficmonitoring.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.yangleduo.trafficmonitoring.TrafficMonitorApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TrafficSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME = "traffic_sync_work"
    }

    private val container = (appContext.applicationContext as TrafficMonitorApplication).appContainer

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val endAt = System.currentTimeMillis()

        // 1. TrafficStats 采集 ALL 增量
        val deltaRows = container.trafficStatsPoller.collectDelta()
        if (deltaRows.isNotEmpty()) {
            container.trafficRepository.insertUsage(deltaRows)
        }

        // 2. NetworkStatsManager 采集 MOBILE + WIFI
        if (container.trafficCollector.hasUsagePermission()) {
            val startAt = endAt - 15L * 60L * 1000L // 最近 15 分钟
            com.yangleduo.trafficmonitoring.data.model.NetworkType.entries
                .filter { it != com.yangleduo.trafficmonitoring.data.model.NetworkType.ALL }
                .forEach { networkType ->
                    runCatching {
                        container.trafficRepository.deleteUsageInRange(
                            networkType.name, startAt, endAt
                        )
                        val rows = container.trafficCollector.collectUsageByType(
                            networkType, startAt, endAt
                        )
                        if (rows.isNotEmpty()) {
                            container.trafficRepository.insertUsage(rows)
                        }
                    }
                }
        }

        container.syncPreferencesRepository.updateLastSyncAt(endAt)
        container.trafficRepository.evaluateQuota(endAt) { title, message ->
            container.notificationHelper.showAlert(title, message)
        }
        Result.success()
    }
}
