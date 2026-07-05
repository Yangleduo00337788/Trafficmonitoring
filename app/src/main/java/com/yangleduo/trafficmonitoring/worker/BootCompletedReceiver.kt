package com.yangleduo.trafficmonitoring.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yangleduo.trafficmonitoring.TrafficMonitorApplication
import com.yangleduo.trafficmonitoring.service.TrafficForegroundService

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val application = context.applicationContext as TrafficMonitorApplication
            application.scheduleSync()
            // 重启后重新启动前台采集服务
            TrafficForegroundService.start(context)
        }
    }
}
