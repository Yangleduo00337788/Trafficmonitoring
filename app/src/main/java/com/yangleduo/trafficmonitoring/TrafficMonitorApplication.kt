package com.yangleduo.trafficmonitoring

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.yangleduo.trafficmonitoring.data.db.AppDatabase
import com.yangleduo.trafficmonitoring.data.repository.SyncPreferencesRepository
import com.yangleduo.trafficmonitoring.data.repository.TrafficRepository
import com.yangleduo.trafficmonitoring.notification.NotificationHelper
import com.yangleduo.trafficmonitoring.service.ReportExporter
import com.yangleduo.trafficmonitoring.service.TrafficCollector
import com.yangleduo.trafficmonitoring.worker.TrafficSyncWorker
import java.util.concurrent.TimeUnit

class TrafficMonitorApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
        appContainer.notificationHelper.ensureChannel()
        scheduleSync()
        // 启动前台采集服务，确保后台持续采集
        com.yangleduo.trafficmonitoring.service.TrafficForegroundService.start(this)
    }

    fun scheduleSync() {
        val request = PeriodicWorkRequestBuilder<TrafficSyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            TrafficSyncWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}

class AppContainer(val application: Application) {
    private val database = AppDatabase.getInstance(application)

    val trafficRepository = TrafficRepository(database.trafficUsageDao())
    val syncPreferencesRepository = SyncPreferencesRepository(application)
    val trafficCollector = TrafficCollector(application)
    val trafficStatsPoller = com.yangleduo.trafficmonitoring.service.TrafficStatsPoller(
        application,
        com.yangleduo.trafficmonitoring.service.CategoryClassifier(application.packageManager)
    )
    val notificationHelper = NotificationHelper(application)
    val reportExporter = ReportExporter(application)
}
