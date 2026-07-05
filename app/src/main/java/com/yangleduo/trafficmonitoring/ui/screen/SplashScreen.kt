package com.yangleduo.trafficmonitoring.ui.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yangleduo.trafficmonitoring.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SPLASH_DURATION_MS = 1500

// 品牌蓝（参考微信/飞书开屏的简约蓝调）
private val BrandPrimary = Color(0xFF2563EB)
private val BrandPrimaryLight = Color(0xFF60A5FA)

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit
) {
    val scale = remember { Animatable(0.6f) }
    val alpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffset = remember { Animatable(24f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SPLASH_DURATION_MS,
                    easing = FastOutSlowInEasing
                )
            )
        }
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SPLASH_DURATION_MS / 2,
                    easing = FastOutSlowInEasing
                )
            )
        }
        launch {
            textAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SPLASH_DURATION_MS / 2,
                    delayMillis = SPLASH_DURATION_MS / 3,
                    easing = FastOutSlowInEasing
                )
            )
        }
        launch {
            textOffset.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = SPLASH_DURATION_MS / 2,
                    delayMillis = SPLASH_DURATION_MS / 3,
                    easing = FastOutSlowInEasing
                )
            )
        }
        // 等待动画完成后回调
        delay(SPLASH_DURATION_MS.toLong())
        onSplashFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        // 居中 Logo：信号波纹图标（缩放 + 淡入）
        Box(
            modifier = Modifier
                .size(140.dp)
                .scale(scale.value)
                .alpha(alpha.value),
            contentAlignment = Alignment.Center
        ) {
            SignalWaveLogo()
        }

        // 底部应用名称与标语（上滑淡入）
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 80.dp)
                .alpha(textAlpha.value)
                .offset(y = textOffset.value.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(id = R.string.app_name),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                ),
                color = BrandPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(id = R.string.app_slogan),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 简约信号波纹 Logo：3 条同心圆弧 + 中心圆点，蓝色渐变。
 */
@Composable
private fun SignalWaveLogo() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        val centerX = canvasWidth / 2f
        // 信号源位于画布偏下位置，弧线向上发散，视觉重心落在画布中心
        val centerY = canvasHeight * 0.75f
        val strokeWidth = canvasWidth * 0.06f

        val brush = Brush.sweepGradient(
            colors = listOf(
                BrandPrimaryLight,
                BrandPrimary,
                BrandPrimaryLight
            ),
            center = Offset(centerX, centerY)
        )

        // 三条信号波纹弧线（同心圆弧，开口向下）
        val radii = listOf(
            canvasWidth * 0.18f,
            canvasWidth * 0.32f,
            canvasWidth * 0.46f
        )
        radii.forEach { radius ->
            drawArc(
                brush = brush,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(centerX - radius, centerY - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        // 信号源圆点
        drawCircle(
            brush = brush,
            radius = strokeWidth / 2f,
            center = Offset(centerX, centerY)
        )
    }
}
