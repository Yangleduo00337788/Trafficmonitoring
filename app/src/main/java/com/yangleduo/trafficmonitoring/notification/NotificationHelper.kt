package com.yangleduo.trafficmonitoring.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yangleduo.trafficmonitoring.R

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "traffic_usage_channel"
        const val ALERT_ID = 1002
    }

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "流量监控",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "流量统计、限额提醒和账单通知"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 200, 100, 200)
        }
        manager.createNotificationChannel(channel)
    }

    fun showAlert(title: String, message: String) {
        if (!canPostNotifications()) {
            Log.w("NotificationHelper", "Cannot post alert: permission denied")
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(ALERT_ID, notification)
        Log.d("NotificationHelper", "Alert posted: $title")
    }

    fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }
}
