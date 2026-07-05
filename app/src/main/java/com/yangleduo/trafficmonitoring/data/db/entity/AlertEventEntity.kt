package com.yangleduo.trafficmonitoring.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "alert_event",
    indices = [Index(value = ["createdAt"]), Index(value = ["type", "periodStart"], unique = true)]
)
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val type: String,
    val periodStart: Long,
    val thresholdBytes: Long,
    val consumedBytes: Long,
    val createdAt: Long,
    // 本周期内该类型预警已通知次数
    val notifyCount: Int = 1
)
