package com.yangleduo.trafficmonitoring.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.yangleduo.trafficmonitoring.MainActivity
import com.yangleduo.trafficmonitoring.R
import com.yangleduo.trafficmonitoring.TrafficMonitorApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 流量采集前台服务。
 *
 * 通过前台通知保活，确保应用进程不被系统杀死，
 * 维持 TrafficStats 轮询采集的持续运行。
 *
 * 工作流程：
 * 1. 启动后立即创建前台通知（用户可见，不可取消）
 * 2. 每 15 秒执行一次 TrafficStats 采集
 * 3. 采集结果写入数据库，更新通知显示最近同步时间
 */
class TrafficForegroundService : Service() {

    companion object {
        private const val TAG = "TrafficFgService"
        private const val CHANNEL_ID = "traffic_collection"
        private const val NOTIFICATION_ID = 1001
        private const val COLLECT_INTERVAL_MS = 15_000L

        fun start(context: Context) {
            val intent = Intent(context, TrafficForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TrafficForegroundService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var collectJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var container: com.yangleduo.trafficmonitoring.AppContainer

    override fun onCreate() {
        super.onCreate()
        container = (application as TrafficMonitorApplication).appContainer
        ensureChannel()
        startForeground(NOTIFICATION_ID, buildNotification("正在监控流量..."))

        // 获取 WakeLock 确保采集期间 CPU 不休眠
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "TrafficMonitoring::CollectLock"
        ).apply { acquire(10 * 60 * 1000L) /* 10 分钟自动释放 */ }

        startCollectLoop()
        Log.i(TAG, "foreground service started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY // 被杀后自动重启
    }

    override fun onDestroy() {
        collectJob?.cancel()
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        Log.i(TAG, "foreground service stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startCollectLoop() {
        collectJob = scope.launch {
            var lastCleanupTime = 0L
            while (true) {
                try {
                    val now = System.currentTimeMillis()
                    val deltaRows = container.trafficStatsPoller.collectDelta()
                    if (deltaRows.isNotEmpty()) {
                        container.trafficRepository.insertUsage(deltaRows)
                    }
                    container.syncPreferencesRepository.updateLastSyncAt(now)

                    // 每 4 小时清理一次 30 天前的旧数据
                    if (now - lastCleanupTime > 4 * 60 * 60 * 1000L) {
                        val deleted = container.trafficRepository.cleanupOldData()
                        if (deleted > 0) {
                            Log.i(TAG, "cleaned up $deleted old rows")
                        }
                        lastCleanupTime = now
                    }

                    // 更新通知显示
                    val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                    updateNotification("最近同步：$timeStr · 监控中")

                    // 周期性续期 WakeLock
                    wakeLock?.takeIf { !it.isHeld }?.acquire(10 * 60 * 1000L)
                } catch (e: Exception) {
                    Log.w(TAG, "collect loop error", e)
                }
                delay(COLLECT_INTERVAL_MS)
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "流量采集服务",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "持续在后台采集应用流量数据"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }
}
