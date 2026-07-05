package com.yangleduo.trafficmonitoring.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.yangleduo.trafficmonitoring.data.db.entity.AlertEventEntity
import com.yangleduo.trafficmonitoring.data.db.entity.QuotaSettingsEntity
import com.yangleduo.trafficmonitoring.data.db.entity.TrafficUsageEntity
import kotlinx.coroutines.flow.Flow

data class BytesAggregate(
    val rxBytes: Long?,
    val txBytes: Long?
)

data class RankedUsageRow(
    val packageName: String,
    val appName: String,
    val category: String,
    val rxBytes: Long,
    val txBytes: Long
)

data class SeriesRow(
    val bucket: String,
    val totalBytes: Long
)

data class CategoryAggregateRow(
    val category: String,
    val rxBytes: Long,
    val txBytes: Long
)

@Dao
interface TrafficUsageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsage(rows: List<TrafficUsageEntity>)

    @Query(
        """
        DELETE FROM traffic_usage
        WHERE networkType = :networkType
          AND startAt < :endAt AND endAt > :startAt
        """
    )
    suspend fun deleteUsageInRange(networkType: String, startAt: Long, endAt: Long)

    /**
     * 查询流量汇总。networkType 为 "ALL" 时不按网络类型过滤。
     */
    @Query(
        """
        SELECT COALESCE(SUM(rxBytes), 0) AS rxBytes, COALESCE(SUM(txBytes), 0) AS txBytes
        FROM traffic_usage
        WHERE (:networkType = 'ALL' OR networkType = :networkType)
          AND startAt < :endAt AND endAt > :startAt
        """
    )
    suspend fun getBytesAggregate(networkType: String, startAt: Long, endAt: Long): BytesAggregate

    @Query(
        """
        SELECT packageName, appName, category,
               COALESCE(SUM(rxBytes), 0) AS rxBytes, COALESCE(SUM(txBytes), 0) AS txBytes
        FROM traffic_usage
        WHERE (:networkType = 'ALL' OR networkType = :networkType)
          AND startAt < :endAt AND endAt > :startAt
        GROUP BY packageName, appName, category
        ORDER BY (COALESCE(SUM(rxBytes), 0) + COALESCE(SUM(txBytes), 0)) DESC
        LIMIT :limit
        """
    )
    suspend fun getTopUsage(networkType: String, startAt: Long, endAt: Long, limit: Int): List<RankedUsageRow>

    @Query(
        """
        SELECT strftime('%Y-%m-%d %H:00', startAt / 1000, 'unixepoch', 'localtime') AS bucket,
               COALESCE(SUM(rxBytes + txBytes), 0) AS totalBytes
        FROM traffic_usage
        WHERE (:networkType = 'ALL' OR networkType = :networkType)
          AND startAt < :endAt AND endAt > :startAt
        GROUP BY bucket
        ORDER BY bucket
        """
    )
    suspend fun getHourlySeries(networkType: String, startAt: Long, endAt: Long): List<SeriesRow>

    @Query(
        """
        SELECT strftime('%Y-%m-%d', startAt / 1000, 'unixepoch', 'localtime') AS bucket,
               COALESCE(SUM(rxBytes + txBytes), 0) AS totalBytes
        FROM traffic_usage
        WHERE (:networkType = 'ALL' OR networkType = :networkType)
          AND startAt < :endAt AND endAt > :startAt
        GROUP BY bucket
        ORDER BY bucket
        """
    )
    suspend fun getDailySeries(networkType: String, startAt: Long, endAt: Long): List<SeriesRow>

    @Query(
        """
        SELECT * FROM traffic_usage
        WHERE (:networkType = 'ALL' OR networkType = :networkType)
          AND startAt < :endAt AND endAt > :startAt
        ORDER BY startAt ASC
        """
    )
    suspend fun getRawRows(networkType: String, startAt: Long, endAt: Long): List<TrafficUsageEntity>

    @Query(
        """
        SELECT category,
               COALESCE(SUM(rxBytes), 0) AS rxBytes,
               COALESCE(SUM(txBytes), 0) AS txBytes
        FROM traffic_usage
        WHERE (:networkType = 'ALL' OR networkType = :networkType)
          AND startAt < :endAt AND endAt > :startAt
        GROUP BY category
        ORDER BY (COALESCE(SUM(rxBytes), 0) + COALESCE(SUM(txBytes), 0)) DESC
        """
    )
    suspend fun getCategoryAggregate(networkType: String, startAt: Long, endAt: Long): List<CategoryAggregateRow>

    @Query(
        """
        SELECT packageName, appName, category,
               COALESCE(SUM(rxBytes), 0) AS rxBytes, COALESCE(SUM(txBytes), 0) AS txBytes
        FROM traffic_usage
        WHERE (:networkType = 'ALL' OR networkType = :networkType)
          AND category = :category
          AND startAt < :endAt AND endAt > :startAt
        GROUP BY packageName, appName, category
        ORDER BY (COALESCE(SUM(rxBytes), 0) + COALESCE(SUM(txBytes), 0)) DESC
        LIMIT :limit
        """
    )
    suspend fun getTopUsageByCategory(
        networkType: String,
        category: String,
        startAt: Long,
        endAt: Long,
        limit: Int
    ): List<RankedUsageRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(entity: QuotaSettingsEntity)

    @Query("SELECT * FROM quota_settings WHERE id = 1")
    fun observeSettings(): Flow<QuotaSettingsEntity?>

    @Query("SELECT * FROM quota_settings WHERE id = 1")
    suspend fun getSettings(): QuotaSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlert(entity: AlertEventEntity): Long

    @Query("SELECT * FROM alert_event WHERE type = :type AND periodStart = :periodStart LIMIT 1")
    suspend fun getAlert(type: String, periodStart: Long): AlertEventEntity?

    @Query("UPDATE alert_event SET notifyCount = notifyCount + 1, consumedBytes = :consumedBytes WHERE type = :type AND periodStart = :periodStart")
    suspend fun incrementAlertNotifyCount(type: String, periodStart: Long, consumedBytes: Long): Int

    @Query("DELETE FROM alert_event WHERE type LIKE 'DAILY_%'")
    suspend fun clearDailyAlerts()

    @Query("DELETE FROM alert_event WHERE type LIKE 'CYCLE_%'")
    suspend fun clearCycleAlerts()

    /**
     * 清理指定时间之前的流量数据（数据保留策略）。
     * @param before 时间戳，删除 endAt < before 的所有记录
     */
    @Query("DELETE FROM traffic_usage WHERE endAt < :before")
    suspend fun deleteOldData(before: Long): Int
}
