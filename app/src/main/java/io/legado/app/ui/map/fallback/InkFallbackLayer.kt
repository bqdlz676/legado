package io.legado.app.ui.map.fallback

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.ComponentTokens

/**
 * 2D 水墨兜底占位层（Compose 适配，与纯 JVM 状态机分离）。
 *
 * 渲染口径：[content] 槽先画 3D 主场景；兜底或水墨模式下在其上覆盖水墨底 + 提示文字。
 * 任何状态至少有水墨底与提示文案，不空白；颜色 / 间距全走 InkTokens / ComponentTokens，
 * 不写裸 hex、不另造尺寸档位。
 *
 * 占位口径：当前内置墨纹 Canvas 晕染；既有场景 patch PNG 作为复用位登记在交付说明，
 * 本件不接资产读取链路，解码失败路径由后续接入层补。
 */
@Composable
fun InkFallbackLayer(
    snapshot: MapFallbackSnapshot,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        content()
        if (snapshot.state != MapFallbackState.NORMAL) {
            InkWashBackdrop(Modifier.matchParentSize())
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(ComponentTokens.spaceLg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = snapshot.message.ifBlank { "水墨图" },
                    style = TextStyle(
                        color = InkTokens.textSecondary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }
        }
    }
}

/**
 * 内置墨纹底：淡墨晕染三团 + 暖金远山一抹。
 * 圆心与半径按画布比例派生，透明度取 token 色的低 alpha 档，不写独立色值。
 */
@Composable
private fun InkWashBackdrop(modifier: Modifier) {
    Canvas(modifier = modifier.background(InkTokens.bgPage)) {
        val washes = listOf(
            Triple(0.25f, 0.30f, 0.32f),
            Triple(0.75f, 0.60f, 0.28f),
            Triple(0.50f, 0.80f, 0.24f),
        )
        washes.forEach { (x, y, radius) ->
            drawCircle(
                color = InkTokens.textPrimary.copy(alpha = 0.06f),
                center = Offset(size.width * x, size.height * y),
                radius = size.minDimension * radius,
            )
        }
        drawCircle(
            color = InkTokens.brandGold.copy(alpha = 0.10f),
            center = Offset(size.width * 0.70f, size.height * 0.25f),
            radius = size.minDimension * 0.18f,
        )
    }
}
