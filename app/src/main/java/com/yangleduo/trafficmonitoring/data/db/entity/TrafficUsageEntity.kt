package com.yangleduo.trafficmonitoring.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "traffic_usage",
    indices = [
        Index(value = ["startAt"]),
        Index(value = ["packageName", "startAt"]),
        Index(value = ["category", "startAt"]),
        Index(value = ["uid", "networkType", "startAt", "endAt"], unique = true)
    ]
)
data class TrafficUsageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val uid: Int,
    val packageName: String,
    val appName: String,
    val networkType: String,
    // 流量分类，如视频与网页、社交媒体等
    val category: String = "OTHER",
    val startAt: Long,
    val endAt: Long,
    val rxBytes: Long,
    val txBytes: Long
)
