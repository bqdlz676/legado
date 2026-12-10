package io.legado.app.ui.book.read.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import android.content.Context
import androidx.core.content.ContextCompat
import io.legado.app.R
import io.legado.app.ui.book.read.gesture.Zone
import io.legado.app.ui.book.read.gesture.ZoneConfig
import io.legado.app.ui.book.read.gesture.zoneOf

/**
 * FU-301 手势分区命中区渲染层（左 / 上 / 右 / 下 / 中）。
 *
 * 覆盖层矩形由 [GestureZoneVisualPlan] 纯函数排布；触摸命中判定消费宿主纯函数
 * [zoneOf]，本层不重复实现分区规则。极窄屏中央区优先扩占，左右各 15% 保底，口径与
 * [ZoneConfig.sideFloorRatio] 一致。
 *
 * @param config 分区配置（竖带 / 横带宽度与保底比例）
 * @param onZoneDetected 命中分区回调（回抛宿主 [Zone]，不持状态）
 */
@Composable
fun GestureZoneView(
    config: ZoneConfig,
    onZoneDetected: (Zone) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val size = remember { mutableStateOf(IntSize.Zero) }

    val rects = remember(size.value.width, size.value.height, config) {
        GestureZoneVisualPlan.layoutZones(
            size.value.width.toFloat(),
            size.value.height.toFloat(),
            config
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size.value = it }
            .pointerInput(config) {
                detectTapGestures { offset ->
                    val zone = zoneOf(
                        offset.x,
                        offset.y,
                        size.value.width.toFloat(),
                        size.value.height.toFloat(),
                        config
                    )
                    onZoneDetected(zone)
                }
            }
    ) {
        rects.forEach { rect ->
            val leftDp = with(density) { rect.left.toDp() }
            val topDp = with(density) { rect.top.toDp() }
            val widthDp = with(density) { (rect.right - rect.left).toDp() }
            val heightDp = with(density) { (rect.bottom - rect.top).toDp() }
            Box(
                modifier = Modifier
                    .offset(leftDp, topDp)
                    .width(widthDp)
                    .height(heightDp)
                    .background(zoneColor(context, rect.zone))
            )
        }
    }
}

private fun zoneColor(context: Context, zone: Zone): Color {
    val resId = when (zone) {
        Zone.LEFT, Zone.RIGHT -> R.color.ink_text_accent
        Zone.TOP, Zone.BOTTOM -> R.color.ink_brand_gold
        Zone.CENTER -> R.color.ink_divider
    }
    return Color(ContextCompat.getColor(context, resId))
}
