package com.yangleduo.trafficmonitoring.ui.screen

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yangleduo.trafficmonitoring.data.model.QuotaSettings

@Composable
fun SettingsScreen(
    settings: QuotaSettings,
    hasUsagePermission: Boolean,
    hasPhonePermission: Boolean,
    canPostNotifications: Boolean,
    onSave: (QuotaSettings) -> Unit,
    onRefresh: () -> Unit,
    onExport: () -> Unit,
    onRequestPhonePermission: () -> Unit
) {
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onRefresh() }

    var cycleDay by rememberSaveable(settings.cycleDay) { mutableStateOf(settings.cycleDay.toString()) }
    var dailyLimitGb by rememberSaveable(settings.dailyLimitBytes) {
        mutableStateOf((settings.dailyLimitBytes / 1024f / 1024f / 1024f).toString())
    }
    var monthlyLimitGb by rememberSaveable(settings.monthlyLimitBytes) {
        mutableStateOf((settings.monthlyLimitBytes / 1024f / 1024f / 1024f).toString())
    }
    var warningPercent by rememberSaveable(settings.warningPercent) { mutableStateOf(settings.warningPercent.toString()) }
    var notificationsEnabled by rememberSaveable(settings.notificationsEnabled) { mutableStateOf(settings.notificationsEnabled) }
    var notificationLimit by rememberSaveable(settings.notificationLimit) { mutableStateOf(settings.notificationLimit.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "设置",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        SectionHeader("权限管理")
        PermissionStatusCard(
            hasUsagePermission = hasUsagePermission,
            hasPhonePermission = hasPhonePermission,
            canPostNotifications = canPostNotifications,
            onOpenSettings = {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            },
            onOpenNotificationSettings = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    })
                }
            },
            onRequestNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onRequestPhonePermission = onRequestPhonePermission
        )

        SectionHeader("限额配置")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = cycleDay,
                        onValueChange = { cycleDay = it },
                        label = { Text("月结日") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = warningPercent,
                        onValueChange = { warningPercent = it },
                        label = { Text("预警阈值(%)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value = dailyLimitGb,
                    onValueChange = { dailyLimitGb = it },
                    label = { Text("每日流量上限（GB）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = monthlyLimitGb,
                    onValueChange = { monthlyLimitGb = it },
                    label = { Text("账期流量上限（GB）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "开启状态栏通知",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { enabled ->
                            notificationsEnabled = enabled
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                }

                OutlinedTextField(
                    value = notificationLimit,
                    onValueChange = { notificationLimit = it },
                    label = { Text("通知次数（0 为不限制）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = notificationsEnabled,
                    supportingText = {
                        Text(
                            text = "每个周期内同类型预警最多通知次数，0 表示无限制",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )

                Button(
                    onClick = {
                        onSave(
                            QuotaSettings(
                                cycleDay = cycleDay.toIntOrNull() ?: settings.cycleDay,
                                dailyLimitBytes = parseGbToBytes(dailyLimitGb, settings.dailyLimitBytes),
                                monthlyLimitBytes = parseGbToBytes(monthlyLimitGb, settings.monthlyLimitBytes),
                                warningPercent = warningPercent.toIntOrNull() ?: settings.warningPercent,
                                notificationsEnabled = notificationsEnabled,
                                notificationLimit = notificationLimit.toIntOrNull()?.coerceAtLeast(0) ?: settings.notificationLimit
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("保存配置")
                }
            }
        }

        SectionHeader("数据操作")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onRefresh,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("立即同步")
            }
            OutlinedButton(
                onClick = onExport,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("导出 CSV")
            }
        }

        AboutCard()
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
    )
}

@Composable
private fun AboutCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "知",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "知流",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "知晓流量 · 掌控网络",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    hasUsagePermission: Boolean,
    hasPhonePermission: Boolean,
    canPostNotifications: Boolean,
    onOpenSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onRequestNotification: () -> Unit,
    onRequestPhonePermission: () -> Unit
) {
    val usageColor = if (hasUsagePermission) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val phoneColor = if (hasPhonePermission) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
    val notificationColor = if (canPostNotifications) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PermissionRow(
                icon = if (hasUsagePermission) Icons.Default.Smartphone else Icons.Default.Warning,
                color = usageColor,
                title = if (hasUsagePermission) "使用情况权限已启用" else "需要使用情况访问权限",
                subtitle = if (hasUsagePermission) "可读取各应用流量消耗" else "未授权将无法统计应用流量",
                buttonText = if (hasUsagePermission) "检查权限" else "去授权",
                onClick = onOpenSettings
            )

            PermissionRow(
                icon = Icons.Default.Smartphone,
                color = phoneColor,
                title = if (hasPhonePermission) "电话权限已启用" else "需要电话权限",
                subtitle = if (hasPhonePermission) "可读取移动数据流量" else "未授权将无法统计移动数据流量",
                buttonText = if (hasPhonePermission) "已授权" else "去授权",
                onClick = onRequestPhonePermission
            )

            PermissionRow(
                icon = Icons.Default.Notifications,
                color = notificationColor,
                title = if (canPostNotifications) "通知权限已启用" else "通知权限未开启",
                subtitle = if (canPostNotifications) "超出限额时会弹通知提醒" else "未开启将无法收到限额提醒",
                buttonText = if (canPostNotifications) "通知设置" else "开启通知",
                onClick = if (canPostNotifications) onOpenNotificationSettings else onRequestNotification
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String,
    buttonText: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(onClick = onClick) {
            Text(buttonText)
        }
    }
}

private fun parseGbToBytes(value: String, fallback: Long): Long {
    val gb = value.toFloatOrNull() ?: return fallback
    return (gb * 1024 * 1024 * 1024).toLong()
}
