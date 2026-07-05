@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
package com.yangleduo.trafficmonitoring.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yangleduo.trafficmonitoring.AppContainer
import com.yangleduo.trafficmonitoring.data.model.NetworkType
import com.yangleduo.trafficmonitoring.data.model.QuotaSettings
import com.yangleduo.trafficmonitoring.data.model.ReportExport
import com.yangleduo.trafficmonitoring.data.model.AppUsageSummary
import com.yangleduo.trafficmonitoring.data.model.StatsRange
import com.yangleduo.trafficmonitoring.data.model.TrafficCategory
import com.yangleduo.trafficmonitoring.data.model.TrafficOverview
import com.yangleduo.trafficmonitoring.service.TrafficCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private data class OverviewParams(
    val range: StatsRange,
    val networkType: NetworkType,
    val settings: QuotaSettings,
    val export: ReportExport?,
    val error: String?,
    val isSyncing: Boolean,
    val selectedCategory: TrafficCategory?,
    val diagnosticInfo: TrafficCollector.DiagnosticInfo?
)

data class TrafficUiState(
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val selectedRange: StatsRange = StatsRange.DAY,
    val selectedNetworkType: NetworkType = NetworkType.ALL,
    val selectedCategory: TrafficCategory? = null,
    val overview: TrafficOverview? = null,
    val categoryRanking: List<AppUsageSummary> = emptyList(),
    val settings: QuotaSettings = QuotaSettings(),
    val export: ReportExport? = null,
    val hasUsagePermission: Boolean = false,
    val hasPhonePermission: Boolean = false,
    val canPostNotifications: Boolean = false,
    val diagnosticInfo: TrafficCollector.DiagnosticInfo? = null,
    val errorMessage: String? = null
)

class TrafficViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val selectedRange = MutableStateFlow(StatsRange.DAY)
    private val selectedNetworkType = MutableStateFlow(NetworkType.ALL)
    private val selectedCategory = MutableStateFlow<TrafficCategory?>(null)
    private val refreshTick = MutableStateFlow(0)
    private val exportState = MutableStateFlow<ReportExport?>(null)
    private val errorState = MutableStateFlow<String?>(null)
    private val isSyncing = MutableStateFlow(false)
    private val diagnosticState = MutableStateFlow<TrafficCollector.DiagnosticInfo?>(null)
    private val syncMutex = Mutex()
    @Volatile
    private var lastAutoSyncAt: Long? = null

    private val selectionFlow = combine(
        selectedRange,
        selectedNetworkType,
        refreshTick
    ) { range, networkType, _ ->
        range to networkType
    }

    val uiState: StateFlow<TrafficUiState> = combine(
        selectionFlow,
        selectedCategory,
        container.trafficRepository.observeSettings(),
        exportState,
        errorState,
        isSyncing,
        diagnosticState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val selection = values[0] as Pair<StatsRange, NetworkType>
        val category = values[1] as TrafficCategory?
        val settings = values[2] as QuotaSettings
        val export = values[3] as ReportExport?
        val error = values[4] as String?
        val syncing = values[5] as Boolean
        val diagnostic = values[6] as TrafficCollector.DiagnosticInfo?
        OverviewParams(selection.first, selection.second, settings, export, error, syncing, category, diagnostic)
    }.flatMapLatest { params ->
        flow {
            var currentError = params.error
            val overview = try {
                container.trafficRepository.buildOverview(params.range, params.networkType)
            } catch (throwable: Throwable) {
                currentError = throwable.message ?: "加载统计失败"
                null
            }
            val categoryRanking = try {
                params.selectedCategory?.let { category ->
                    container.trafficRepository.getRankingByCategory(
                        params.range,
                        params.networkType,
                        category,
                        limit = 50
                    )
                } ?: emptyList()
            } catch (throwable: Throwable) {
                currentError = throwable.message ?: "加载分类排行失败"
                emptyList()
            }
            emit(
                TrafficUiState(
                    isLoading = false,
                    isSyncing = params.isSyncing,
                    selectedRange = params.range,
                    selectedNetworkType = params.networkType,
                    selectedCategory = params.selectedCategory,
                    overview = overview,
                    categoryRanking = categoryRanking,
                    settings = params.settings,
                    export = params.export,
                    hasUsagePermission = container.trafficCollector.hasUsagePermission(),
                    hasPhonePermission = ContextCompat.checkSelfPermission(
                        container.application,
                        Manifest.permission.READ_PHONE_STATE
                    ) == PackageManager.PERMISSION_GRANTED,
                    canPostNotifications = container.notificationHelper.canPostNotifications(),
                    diagnosticInfo = params.diagnosticInfo,
                    errorMessage = currentError ?: if (overview == null) "暂无可展示数据" else null
                )
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrafficUiState()
    )

    init {
        refresh()
        runDiagnostic()
        // 启动时立即执行一次 TrafficStats 采样（记录基线，不产生增量）
        viewModelScope.launch {
            container.trafficStatsPoller.collectDelta()
        }
        // 若已有使用权限，启动时自动执行一次完整同步
        if (container.trafficCollector.hasUsagePermission()) {
            syncNow()
        }
        viewModelScope.launch {
            while (isActive) {
                delay(15_000)
                autoSync()
            }
        }
    }

    fun runDiagnostic() {
        viewModelScope.launch {
            runCatching {
                diagnosticState.value = container.trafficCollector.getDiagnosticInfo()
            }
        }
    }

    /**
     * 自动同步（每 15 秒执行一次）。
     *
     * 双数据源策略：
     * 1. TrafficStats 轮询：采集 ALL 网络类型增量，写入数据库（不删除已有数据）
     * 2. NetworkStatsManager：当用户选中 MOBILE/WIFI 时，按网络类型删除后重新采集
     *    （只删除对应网络类型的数据，不影响其他网络类型）
     */
    private fun autoSync() {
        viewModelScope.launch {
            syncMutex.withLock {
                runCatching {
                    val endAt = System.currentTimeMillis()

                    // 1. TrafficStats 轮询采集 ALL 类型增量
                    val deltaRows = container.trafficStatsPoller.collectDelta()
                    if (deltaRows.isNotEmpty()) {
                        container.trafficRepository.insertUsage(deltaRows)
                    }

                    // 2. NetworkStatsManager 按当前选中网络类型采集
                    val selectedType = selectedNetworkType.value
                    if (selectedType != NetworkType.ALL && container.trafficCollector.hasUsagePermission()) {
                        runCatching {
                            val startAt = lastAutoSyncAt ?: (endAt - 60 * 60 * 1000L)
                            if (startAt < endAt) {
                                container.trafficRepository.deleteUsageInRange(
                                    selectedType.name, startAt, endAt
                                )
                                val rows = container.trafficCollector.collectUsageByType(
                                    selectedType, startAt, endAt
                                )
                                if (rows.isNotEmpty()) {
                                    container.trafficRepository.insertUsage(rows)
                                }
                            }
                        }
                    }

                    lastAutoSyncAt = endAt
                    container.syncPreferencesRepository.updateLastSyncAt(endAt)
                    refresh()
                    container.trafficRepository.evaluateQuota(endAt) { title, message ->
                        container.notificationHelper.showAlert(title, message)
                    }
                }.onFailure {
                    Log.w("TrafficViewModel", "autoSync failed", it)
                }
            }
        }
    }

    fun selectRange(range: StatsRange) {
        Log.d("TrafficViewModel", "selectRange: $range")
        selectedRange.value = range
        refresh()
    }

    fun selectNetworkType(networkType: NetworkType) {
        Log.d("TrafficViewModel", "selectNetworkType: $networkType")
        selectedNetworkType.value = networkType
        if (networkType != NetworkType.ALL) {
            syncNow()
        } else {
            refresh()
        }
    }

    fun selectCategory(category: TrafficCategory?) {
        selectedCategory.value = category
    }

    fun refresh() {
        refreshTick.value = refreshTick.value + 1
    }

    /**
     * 手动同步。
     *
     * 采集策略：
     * 1. NetworkStatsManager：采集 MOBILE 和 WIFI 两种网络类型的流量
     *    （按网络类型删除后重新插入，互不干扰）
     * 2. TrafficStats：采集 ALL 网络类型增量
     *    （增量轮询，不删除已有数据）
     */
    fun syncNow() {
        if (isSyncing.value) return
        viewModelScope.launch {
            syncMutex.withLock {
                isSyncing.value = true
                runCatching {
                    val endAt = System.currentTimeMillis()

                    // 1. NetworkStatsManager 采集 MOBILE + WIFI
                    if (container.trafficCollector.hasUsagePermission()) {
                        val startAt = endAt - 24L * 60L * 60L * 1000L // 最近 24 小时
                        NetworkType.entries.filter { it != NetworkType.ALL }.forEach { networkType ->
                            runCatching {
                                container.trafficRepository.deleteUsageInRange(
                                    networkType.name, startAt, endAt
                                )
                                val rows = container.trafficCollector.collectUsageByType(
                                    networkType, startAt, endAt
                                )
                                if (rows.isNotEmpty()) {
                                    container.trafficRepository.insertUsage(rows)
                                }
                            }.onFailure {
                                Log.w("TrafficViewModel", "collect ${networkType.name} failed", it)
                            }
                        }
                    }

                    // 2. TrafficStats 采集 ALL 增量
                    val deltaRows = container.trafficStatsPoller.collectDelta()
                    if (deltaRows.isNotEmpty()) {
                        container.trafficRepository.insertUsage(deltaRows)
                    }

                    lastAutoSyncAt = endAt
                    container.syncPreferencesRepository.updateLastSyncAt(endAt)
                    refresh()
                    runDiagnostic()
                    container.trafficRepository.evaluateQuota(endAt) { title, message ->
                        container.notificationHelper.showAlert(title, message)
                    }
                }.onFailure {
                    errorState.value = it.message ?: "同步失败"
                }
                isSyncing.value = false
            }
        }
    }

    fun saveSettings(settings: QuotaSettings) {
        viewModelScope.launch {
            runCatching {
                container.trafficRepository.saveSettings(settings)
                refresh()
            }.onFailure {
                errorState.value = it.message ?: "保存配置失败"
            }
        }
    }

    fun exportCurrentRange() {
        viewModelScope.launch {
            runCatching {
                val range = selectedRange.value
                val networkType = selectedNetworkType.value
                val rows = container.trafficRepository.exportRows(range, networkType)
                container.reportExporter.exportCsv(
                    fileName = "traffic_${networkType.name.lowercase()}_${range.name.lowercase()}.csv",
                    rows = rows
                )
            }.onSuccess {
                exportState.value = it
            }.onFailure {
                errorState.value = it.message ?: "导出失败"
            }
        }
    }

    fun buildShareIntent(uriString: String): Intent {
        val uri = Uri.parse(uriString)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun clearExportState() {
        exportState.value = null
    }

    fun clearErrorState() {
        errorState.value = null
    }
}

class TrafficViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TrafficViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TrafficViewModel(container) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
