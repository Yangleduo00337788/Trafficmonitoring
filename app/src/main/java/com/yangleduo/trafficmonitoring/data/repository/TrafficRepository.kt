package com.yangleduo.trafficmonitoring.data.repository

import com.yangleduo.trafficmonitoring.data.db.dao.TrafficUsageDao
import com.yangleduo.trafficmonitoring.data.db.entity.AlertEventEntity
import com.yangleduo.trafficmonitoring.data.db.entity.QuotaSettingsEntity
import com.yangleduo.trafficmonitoring.data.db.entity.TrafficUsageEntity
import com.yangleduo.trafficmonitoring.data.model.AppUsageSummary
import com.yangleduo.trafficmonitoring.data.model.NetworkType
import com.yangleduo.trafficmonitoring.data.model.QuotaSettings
import com.yangleduo.trafficmonitoring.data.model.StatsRange
import com.yangleduo.trafficmonitoring.data.model.TrafficOverview
import android.util.Log
import com.yangleduo.trafficmonitoring.data.model.CategoryAggregate
import com.yangleduo.trafficmonitoring.data.model.TrafficCategory
import com.yangleduo.trafficmonitoring.data.model.TrafficPoint
import com.yangleduo.trafficmonitoring.common.Formatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

class TrafficRepository(
    private val dao: TrafficUsageDao
) {

    fun observeSettings(): Flow<QuotaSettings> {
        return dao.observeSettings().map { entity -> entity?.toModel() ?: QuotaSettings() }
    }

    suspend fun saveSettings(settings: QuotaSettings) {
        dao.upsertSettings(settings.toEntity())
        dao.clearDailyAlerts()
        dao.clearCycleAlerts()
    }

    suspend fun getSettings(): QuotaSettings {
        return dao.getSettings()?.toModel() ?: QuotaSettings()
    }

    suspend fun insertUsage(rows: List<TrafficUsageEntity>) {
        if (rows.isNotEmpty()) {
            dao.insertUsage(rows)
        }
    }

    suspend fun deleteUsageInRange(networkType: String, startAt: Long, endAt: Long) {
        dao.deleteUsageInRange(networkType, startAt, endAt)
    }

    /**
     * 清理旧数据。默认保留 30 天。
     */
    suspend fun cleanupOldData(retentionDays: Int = 30): Int {
        val cutoff = System.currentTimeMillis() - retentionDays.toLong() * 24 * 60 * 60 * 1000L
        return dao.deleteOldData(cutoff)
    }

    suspend fun addAlert(
        type: String,
        periodStart: Long,
        thresholdBytes: Long,
        consumedBytes: Long,
        notificationLimit: Int
    ): Boolean {
        val existing = dao.getAlert(type, periodStart)
        return if (existing != null) {
            // 已达通知次数上限则不再通知
            if (notificationLimit > 0 && existing.notifyCount >= notificationLimit) {
                Log.d("TrafficRepository", "addAlert skip type=$type limit=$notificationLimit count=${existing.notifyCount}")
                false
            } else {
                dao.incrementAlertNotifyCount(type, periodStart, consumedBytes)
                true
            }
        } else {
            dao.insertAlert(
                AlertEventEntity(
                    type = type,
                    periodStart = periodStart,
                    thresholdBytes = thresholdBytes,
                    consumedBytes = consumedBytes,
                    createdAt = System.currentTimeMillis(),
                    notifyCount = 1
                )
            ) > 0
        }
    }

    suspend fun evaluateQuota(now: Long, onNotify: (String, String) -> Unit) {
        val settings = getSettings()
        Log.d("TrafficRepository", "evaluateQuota enabled=${settings.notificationsEnabled}, dailyLimit=${settings.dailyLimitBytes}, monthlyLimit=${settings.monthlyLimitBytes}")
        if (!settings.notificationsEnabled) return

        val dayRange = currentDayRange(now)
        val cycleRange = currentCycleRange(now, settings.cycleDay)
        val dayWarning = settings.dailyLimitBytes * settings.warningPercent / 100
        val cycleWarning = settings.monthlyLimitBytes * settings.warningPercent / 100

        NetworkType.entries.filter { it != NetworkType.ALL }.forEach { networkType ->
            val overview = buildOverview(StatsRange.CYCLE, networkType, now)
            Log.d("TrafficRepository", "evaluateQuota ${networkType.name} todayBytes=${overview.todayBytes}, cycleBytes=${overview.cycleBytes}")
            val prefix = networkType.label

            checkAlert(
                type = "DAILY_WARNING_${networkType.name}",
                periodStart = dayRange.first,
                threshold = dayWarning,
                consumed = overview.todayBytes,
                title = "今日${prefix}接近上限",
                message = "今日已使用 ${Formatters.formatBytes(overview.todayBytes)} ${prefix}，达到日限额预警值。",
                notificationLimit = settings.notificationLimit,
                onNotify = onNotify
            )
            checkAlert(
                type = "DAILY_LIMIT_${networkType.name}",
                periodStart = dayRange.first,
                threshold = settings.dailyLimitBytes,
                consumed = overview.todayBytes,
                title = "今日${prefix}已达上限",
                message = "今日已使用 ${Formatters.formatBytes(overview.todayBytes)} ${prefix}，请注意流量支出。",
                notificationLimit = settings.notificationLimit,
                onNotify = onNotify
            )
            checkAlert(
                type = "CYCLE_WARNING_${networkType.name}",
                periodStart = cycleRange.first,
                threshold = cycleWarning,
                consumed = overview.cycleBytes,
                title = "账期${prefix}接近上限",
                message = "当前账期已使用 ${Formatters.formatBytes(overview.cycleBytes)} ${prefix}，达到月度预警值。",
                notificationLimit = settings.notificationLimit,
                onNotify = onNotify
            )
            checkAlert(
                type = "CYCLE_LIMIT_${networkType.name}",
                periodStart = cycleRange.first,
                threshold = settings.monthlyLimitBytes,
                consumed = overview.cycleBytes,
                title = "账期${prefix}已达上限",
                message = "当前账期已使用 ${Formatters.formatBytes(overview.cycleBytes)} ${prefix}，建议尽快处理。",
                notificationLimit = settings.notificationLimit,
                onNotify = onNotify
            )
        }
    }

    private suspend fun checkAlert(
        type: String,
        periodStart: Long,
        threshold: Long,
        consumed: Long,
        title: String,
        message: String,
        notificationLimit: Int,
        onNotify: (String, String) -> Unit
    ) {
        if (threshold <= 0 || consumed < threshold) {
            Log.d("TrafficRepository", "checkAlert skip type=$type threshold=$threshold consumed=$consumed")
            return
        }
        val shouldNotify = addAlert(type, periodStart, threshold, consumed, notificationLimit)
        Log.d("TrafficRepository", "checkAlert type=$type threshold=$threshold consumed=$consumed shouldNotify=$shouldNotify")
        if (shouldNotify) onNotify(title, message)
    }

    suspend fun buildOverview(
        range: StatsRange,
        networkType: NetworkType,
        now: Long = System.currentTimeMillis()
    ): TrafficOverview {
        val settings = getSettings()
        val (startAt, endAt) = when (range) {
            StatsRange.DAY -> currentDayRange(now)
            StatsRange.WEEK -> currentWeekRange(now)
            StatsRange.MONTH -> currentMonthRange(now)
            StatsRange.CYCLE -> currentCycleRange(now, settings.cycleDay)
        }
        val networkKey = networkType.name
        val aggregate = dao.getBytesAggregate(networkKey, startAt, endAt)
        val points = when (range) {
            StatsRange.DAY -> dao.getHourlySeries(networkKey, startAt, endAt)
            else -> dao.getDailySeries(networkKey, startAt, endAt)
        }.map { TrafficPoint(label = it.bucket, totalBytes = it.totalBytes) }
        val ranking = dao.getTopUsage(networkKey, startAt, endAt, 20).map {
            AppUsageSummary(
                packageName = it.packageName,
                appName = it.appName,
                rxBytes = it.rxBytes,
                txBytes = it.txBytes,
                category = TrafficCategory.fromName(it.category)
            )
        }
        val todayRange = currentDayRange(now)
        val todayAggregate = dao.getBytesAggregate(networkKey, todayRange.first, todayRange.second)
        val cycleRange = currentCycleRange(now, settings.cycleDay)
        val cycleAggregate = dao.getBytesAggregate(networkKey, cycleRange.first, cycleRange.second)

        val categoryRows = dao.getCategoryAggregate(networkKey, startAt, endAt)
        val categoryStats = TrafficCategory.entries.map { category ->
            val row = categoryRows.find { it.category == category.name }
            CategoryAggregate(
                category = category,
                rxBytes = row?.rxBytes ?: 0L,
                txBytes = row?.txBytes ?: 0L
            )
        }.filter { it.totalBytes > 0 }

        return TrafficOverview(
            range = range,
            networkType = networkType,
            totalBytes = (aggregate.rxBytes ?: 0L) + (aggregate.txBytes ?: 0L),
            rxBytes = aggregate.rxBytes ?: 0L,
            txBytes = aggregate.txBytes ?: 0L,
            points = points,
            ranking = ranking,
            todayBytes = (todayAggregate.rxBytes ?: 0L) + (todayAggregate.txBytes ?: 0L),
            cycleBytes = (cycleAggregate.rxBytes ?: 0L) + (cycleAggregate.txBytes ?: 0L),
            categoryStats = categoryStats
        )
    }

    suspend fun exportRows(
        range: StatsRange,
        networkType: NetworkType,
        now: Long = System.currentTimeMillis()
    ): List<TrafficUsageEntity> {
        val settings = getSettings()
        val (startAt, endAt) = when (range) {
            StatsRange.DAY -> currentDayRange(now)
            StatsRange.WEEK -> currentWeekRange(now)
            StatsRange.MONTH -> currentMonthRange(now)
            StatsRange.CYCLE -> currentCycleRange(now, settings.cycleDay)
        }
        return dao.getRawRows(networkType.name, startAt, endAt)
    }

    suspend fun getRankingByCategory(
        range: StatsRange,
        networkType: NetworkType,
        category: TrafficCategory,
        limit: Int = 20,
        now: Long = System.currentTimeMillis()
    ): List<AppUsageSummary> {
        val settings = getSettings()
        val (startAt, endAt) = when (range) {
            StatsRange.DAY -> currentDayRange(now)
            StatsRange.WEEK -> currentWeekRange(now)
            StatsRange.MONTH -> currentMonthRange(now)
            StatsRange.CYCLE -> currentCycleRange(now, settings.cycleDay)
        }
        return dao.getTopUsageByCategory(networkType.name, category.name, startAt, endAt, limit).map {
            AppUsageSummary(
                packageName = it.packageName,
                appName = it.appName,
                rxBytes = it.rxBytes,
                txBytes = it.txBytes,
                category = TrafficCategory.fromName(it.category)
            )
        }
    }

    fun currentDayRange(now: Long): Pair<Long, Long> {
        val zoneId = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli() to
            date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun currentWeekRange(now: Long): Pair<Long, Long> {
        val zoneId = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return start.atStartOfDay(zoneId).toInstant().toEpochMilli() to
            start.plusWeeks(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun currentMonthRange(now: Long): Pair<Long, Long> {
        val zoneId = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val start = date.withDayOfMonth(1)
        return start.atStartOfDay(zoneId).toInstant().toEpochMilli() to
            start.plusMonths(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun currentCycleRange(now: Long, cycleDay: Int): Pair<Long, Long> {
        val zoneId = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val safeCycleDay = cycleDay.coerceIn(1, 28)
        val currentMonthCycleStartDay = date.withDayOfMonth(1)
            .withDayOfMonth(safeCycleDay.coerceAtMost(date.lengthOfMonth()))
        val start = if (date.dayOfMonth >= safeCycleDay) {
            currentMonthCycleStartDay
        } else {
            date.minusMonths(1).withDayOfMonth(1)
                .withDayOfMonth(safeCycleDay.coerceAtMost(date.minusMonths(1).lengthOfMonth()))
        }
        val nextMonth = start.plusMonths(1)
        return start.atStartOfDay(zoneId).toInstant().toEpochMilli() to
            nextMonth.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    private fun QuotaSettingsEntity.toModel(): QuotaSettings {
        return QuotaSettings(
            cycleDay = cycleDay,
            dailyLimitBytes = dailyLimitBytes,
            monthlyLimitBytes = monthlyLimitBytes,
            warningPercent = warningPercent,
            notificationsEnabled = notificationsEnabled,
            notificationLimit = notificationLimit
        )
    }

    private fun QuotaSettings.toEntity(): QuotaSettingsEntity {
        return QuotaSettingsEntity(
            cycleDay = cycleDay.coerceIn(1, 28),
            dailyLimitBytes = dailyLimitBytes,
            monthlyLimitBytes = monthlyLimitBytes,
            warningPercent = warningPercent.coerceIn(1, 100),
            notificationsEnabled = notificationsEnabled,
            notificationLimit = notificationLimit.coerceAtLeast(0)
        )
    }
}
