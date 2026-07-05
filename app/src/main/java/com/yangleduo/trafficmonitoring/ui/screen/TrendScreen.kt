package com.yangleduo.trafficmonitoring.ui.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangleduo.trafficmonitoring.common.Formatters
import com.yangleduo.trafficmonitoring.data.model.AppUsageSummary
import com.yangleduo.trafficmonitoring.data.model.CategoryAggregate
import com.yangleduo.trafficmonitoring.data.model.TrafficCategory
import com.yangleduo.trafficmonitoring.data.model.TrafficOverview
import kotlin.math.max

private data class PieSlice(
    val label: String,
    val value: Long,
    val color: Color
)

@Composable
fun TrendScreen(overview: TrafficOverview) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            text = "流量构成",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        HeroSummaryCard(overview = overview)

        DirectionPieCard(rxBytes = overview.rxBytes, txBytes = overview.txBytes)

        if (overview.categoryStats.isNotEmpty()) {
            CategoryPieCard(categoryStats = overview.categoryStats)
        } else {
            EmptyCard(text = "暂无分类流量数据。")
        }

        if (overview.ranking.isNotEmpty()) {
            AppPieCard(ranking = overview.ranking)
        } else {
            EmptyCard(text = "暂无应用流量数据，无法展示应用占比。")
        }
    }
}

@Composable
private fun HeroSummaryCard(overview: TrafficOverview) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "合计流量",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "${overview.ranking.size} 个应用",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
            }
            Text(
                text = Formatters.formatBytes(overview.totalBytes),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricPill(
                    label = "下载",
                    value = Formatters.formatBytes(overview.rxBytes),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "上传",
                    value = Formatters.formatBytes(overview.txBytes),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(color, CircleShape)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun DirectionPieCard(rxBytes: Long, txBytes: Long) {
    val slices = listOf(
        PieSlice(label = "下载", value = rxBytes, color = MaterialTheme.colorScheme.primary),
        PieSlice(label = "上传", value = txBytes, color = MaterialTheme.colorScheme.secondary)
    )
    ChartCard(title = "上下行分布", total = rxBytes + txBytes) {
        PieChart(slices = slices)
        LegendList(slices = slices, total = rxBytes + txBytes)
    }
}

private val CategoryPalette = mapOf(
    TrafficCategory.VIDEO_WEB to Color(0xFF2563EB),
    TrafficCategory.SOCIAL to Color(0xFFF97316),
    TrafficCategory.INTERACTION to Color(0xFF10B981),
    TrafficCategory.SYSTEM to Color(0xFF8B5CF6),
    TrafficCategory.DOWNLOAD to Color(0xFFF59E0B),
    TrafficCategory.OTHER to Color(0xFF94A3B8)
)

@Composable
private fun CategoryPieCard(categoryStats: List<CategoryAggregate>) {
    val total = categoryStats.sumOf { it.totalBytes }
    val sorted = categoryStats.sortedByDescending { it.totalBytes }
    val slices = sorted.map { aggregate ->
        PieSlice(
            label = aggregate.category.label,
            value = aggregate.totalBytes,
            color = CategoryPalette[aggregate.category] ?: MaterialTheme.colorScheme.primary
        )
    }
    ChartCard(title = "分类统计", total = total) {
        PieChart(slices = slices)
        LegendList(slices = slices, total = total)
    }
}

@Composable
private fun AppPieCard(ranking: List<AppUsageSummary>) {
    val total = ranking.sumOf { it.totalBytes }
    val sorted = ranking.sortedByDescending { it.totalBytes }
    val top = sorted.take(5)
    val others = sorted.drop(5).sumOf { it.totalBytes }

    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFF8B5CF6),
        Color(0xFFF59E0B)
    )

    val slices = top.mapIndexed { index, app ->
        PieSlice(label = app.appName, value = app.totalBytes, color = palette[index % palette.size])
    }.toMutableList()

    if (others > 0) {
        slices.add(PieSlice(label = "其他", value = others, color = Color(0xFF94A3B8)))
    }

    ChartCard(title = "应用占比", total = total) {
        PieChart(slices = slices)
        LegendList(slices = slices, total = total)
    }
}

@Composable
private fun ChartCard(
    title: String,
    total: Long,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = Formatters.formatBytes(total),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

@Composable
private fun PieChart(slices: List<PieSlice>) {
    val total = max(slices.sumOf { it.value }, 1L)
    val animatedSweep = remember { Animatable(0f) }
    LaunchedEffect(slices) {
        animatedSweep.animateTo(360f, tween(durationMillis = 800))
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(220.dp)) {
            val diameter = size.minDimension
            val strokeWidth = diameter * 0.22f
            val topLeft = Offset(
                x = (size.width - diameter) / 2,
                y = (size.height - diameter) / 2
            )
            val arcSize = Size(diameter, diameter)
            val centerOffset = Offset(size.width / 2, size.height / 2)

            var startAngle = -90f
            val sweep = animatedSweep.value

            // 背景轨道
            drawArc(
                color = Color.Gray.copy(alpha = 0.12f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            slices.forEach { slice ->
                val sliceSweep = (slice.value.toFloat() / total.toFloat()) * sweep
                drawArc(
                    color = slice.color,
                    startAngle = startAngle,
                    sweepAngle = sliceSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                startAngle += sliceSweep
            }

            if (sweep >= 360f) {
                drawCircle(
                    color = Color.Black.copy(alpha = 0.04f),
                    radius = diameter * 0.28f,
                    center = centerOffset
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = Formatters.formatBytes(total),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "总计",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendList(slices: List<PieSlice>, total: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        slices.forEach { slice ->
            val percent = if (total > 0) (slice.value.toFloat() / total.toFloat()) else 0f
            LegendRow(
                color = slice.color,
                label = slice.label,
                value = Formatters.formatBytes(slice.value),
                percent = percent
            )
        }
    }
}

@Composable
private fun LegendRow(
    color: Color,
    label: String,
    value: String,
    percent: Float
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(color, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(percent * 100).toInt()}%",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { percent },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
private fun EmptyCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 48.dp, horizontal = 24.dp)
        )
    }
}
