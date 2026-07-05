package com.yangleduo.trafficmonitoring.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "quota_settings")
data class QuotaSettingsEntity(
    @PrimaryKey
    val id: Int = 1,
    val cycleDay: Int,
    val dailyLimitBytes: Long,
    val monthlyLimitBytes: Long,
    val warningPercent: Int,
    val notificationsEnabled: Boolean,
    val notificationLimit: Int = 0
)
