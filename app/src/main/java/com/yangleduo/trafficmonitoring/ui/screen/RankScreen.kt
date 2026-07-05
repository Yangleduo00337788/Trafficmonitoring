package com.yangleduo.trafficmonitoring.ui.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangleduo.trafficmonitoring.common.Formatters
import com.yangleduo.trafficmonitoring.data.model.AppUsageSummary
import com.yangleduo.trafficmonitoring.data.model.TrafficCategory
import com.yangleduo.trafficmonitoring.data.model.TrafficOverview
import kotlin.math.max

/** SaaS 品牌蓝主色 */
private val BrandBlue = Color(0xFF2563EB)

/** 前 3 名排名配色：金 / 银 / 铜 */
private val RankGold = Color(0xFFF5B400)
private val RankSilver = Color(0xFF94A3B8)
private val RankBronze = Color(0xFFB45309)

private val CategoryChipColors = mapOf(
    TrafficCategory.VIDEO_WEB to Color(0xFF2196F3),
    TrafficCategory.SOCIAL to Color(0xFFFF7043),
    TrafficCategory.INTERACTION to Color(0xFF66BB6A),
    TrafficCategory.SYSTEM to Color(0xFFAB47BC),
    TrafficCategory.DOWNLOAD to Color(0xFFFFCA28),
    TrafficCategory.OTHER to Color(0xFFB0BEC5)
)

/** 分类筛选项描述：null 表示“全部” */
private data class ChipSpec(
    val category: TrafficCategory?,
    val label: String,
    val color: Color
)

private val CategoryChipSpecs = listOf(
    ChipSpec(null, "全部", BrandBlue),
    ChipSpec(TrafficCategory.VIDEO_WEB, "视频网页", CategoryChipColors.getValue(TrafficCategory.VIDEO_WEB)),
    ChipSpec(TrafficCategory.SOCIAL, "社交", CategoryChipColors.getValue(TrafficCategory.SOCIAL)),
    ChipSpec(TrafficCategory.INTERACTION, "交互", CategoryChipColors.getValue(TrafficCategory.INTERACTION)),
    ChipSpec(TrafficCategory.SYSTEM, "系统", CategoryChipColors.getValue(TrafficCategory.SYSTEM)),
    ChipSpec(TrafficCategory.DOWNLOAD, "下载", CategoryChipColors.getValue(TrafficCategory.DOWNLOAD)),
    ChipSpec(TrafficCategory.OTHER, "其他", CategoryChipColors.getValue(TrafficCategory.OTHER))
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RankScreen(
    overview: TrafficOverview?,
    categoryRanking: List<AppUsageSummary>,
    selectedCategory: TrafficCategory?,
    onCategorySelected: (TrafficCategory?) -> Unit
) {
    val isQueryMode = selectedCategory != null
    val ranking = if (isQueryMode) categoryRanking else (overview?.ranking ?: emptyList())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isQueryMode) "${selectedCategory?.label} · 分类查询" else "应用排行",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "按应用流量消耗排序，点击下方分类查看明细",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            CategoryFilterChips(
                selectedCategory = selectedCategory,
                onCategorySelected = onCategorySelected
            )
        }

        if (ranking.isEmpty()) {
            item {
                EmptyRankingCard(isQueryMode = isQueryMode)
            }
        } else {
            val maxBytes = max(ranking.maxOfOrNull { it.totalBytes } ?: 1L, 1L)

            itemsIndexed(ranking.take(50)) { index, item ->
                val itemAlpha = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    itemAlpha.animateTo(1f, tween(durationMillis = 300, delayMillis = index * 40))
                }

                RankingItem(
                    index = index + 1,
                    item = item,
                    maxBytes = maxBytes,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { this.alpha = itemAlpha.value }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryFilterChips(
    selectedCategory: TrafficCategory?,
    onCategorySelected: (TrafficCategory?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "按分类筛选",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CategoryChipSpecs.forEach { spec ->
                val isSelected = selectedCategory == spec.category
                FilterChip(
                    selected = isSelected,
                    onClick = { onCategorySelected(spec.category) },
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color.White else spec.color)
                            )
                            Text(spec.label)
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = spec.color,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
    }
}

@Composable
private fun RankingItem(
    index: Int,
    item: AppUsageSummary,
    maxBytes: Long,
    modifier: Modifier = Modifier
) {
    val progress = (item.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
    val rankColor = when (index) {
        1 -> RankGold
        2 -> RankSilver
        3 -> RankBronze
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val rankTextColor = if (index <= 3) Color.White else MaterialTheme.colorScheme.onSurface
    val rankBgColor = if (index <= 3) rankColor else MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(rankBgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = index.toString(),
                            fontWeight = FontWeight.Bold,
                            color = rankTextColor,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.appName,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = Formatters.formatBytes(item.totalBytes),
                    fontWeight = FontWeight.Bold,
                    color = if (index <= 3) rankColor else MaterialTheme.colorScheme.onSurface
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (index <= 3) rankColor else BrandBlue,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyRankingCard(isQueryMode: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 48.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(BrandBlue.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "—",
                    fontWeight = FontWeight.Bold,
                    color = BrandBlue,
                    style = MaterialTheme.typography.titleLarge
                )
            }
            Text(
                text = if (isQueryMode) "该分类暂无流量数据" else "暂无应用流量排行",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (isQueryMode) "可切换时间范围或刷新后重试" else "使用一段时间后即可生成排行数据",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
