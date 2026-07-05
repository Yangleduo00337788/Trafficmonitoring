package com.yangleduo.trafficmonitoring.common

import java.text.DecimalFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Formatters {

    private val decimalFormat = DecimalFormat("0.##")
    private val bucketFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024 && index < units.lastIndex) {
            value /= 1024
            index++
        }
        return "${decimalFormat.format(value)} ${units[index]}"
    }

    fun formatTimestamp(timestamp: Long): String {
        return Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .format(bucketFormatter)
    }
}
