package io.legado.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * InkDotsLoading · 三竖排云灰小点加载件（切片-15 逐字：
 * 「加载指示器—三个竖排云灰小点依次亮灭 600ms 循环，不放菊花」）。
 *
 * 职责分界：相位偏移 / 亮灭包络收口在纯 JVM 件 [InkDotsPhase]（可单测）；
 * 本 Composable 只做两件事——用 [rememberInfiniteTransition] 驱动一个 600ms 线性时钟，
 * 把时刻交给 [InkDotsPhase.alpha] 取亮度，再画三枚竖排圆点。
 *
 * 生命周期：过渡随组合退出自动停掉，不挂 Handler / 监听，无泄漏；不引 Material 进度条，
 * 不画菊花 / 转圈。颜色只取 [ComponentTokens] 既有 `textTertiary`（云灰三级字），不在件内联写 hex。
 *
 * @param dotSize 单点直径，默认 6dp
 * @param dotSpacing 点与点之间的竖向呼吸间距（上下各半），默认 6dp
 */
@Composable
fun InkDotsLoading(
    modifier: Modifier = Modifier,
    dotSize: Dp = 6.dp,
    dotSpacing: Dp = 6.dp,
) {
    val transition = rememberInfiniteTransition(label = "ink-dots-loading")
    val tMs by transition.animateFloat(
        initialValue = 0f,
        targetValue = InkDotsPhase.PERIOD_MS.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(InkDotsPhase.PERIOD_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ink-dots-phase-clock",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        repeat(InkDotsPhase.DOT_COUNT) { index ->
            val alpha = InkDotsPhase.alpha(index, tMs.toLong())
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .padding(vertical = dotSpacing / 2)
                    .clip(RoundedCornerShape(50))
                    .background(ComponentTokens.textTertiary.copy(alpha = alpha)),
            )
        }
    }
}
