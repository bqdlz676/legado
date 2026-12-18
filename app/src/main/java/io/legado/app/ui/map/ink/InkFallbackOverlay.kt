package io.legado.app.ui.map.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.ComponentTokens

/**
 * MAP-INK-01 水墨兜底轻提示条（Compose 叠层，与纯 JVM 状态机分离）。
 *
 * 渲染口径：只渲染提示文案，水墨底图与 3D 主场景由宿主层负责铺底；本件不画全屏兜底层，
 * 避免与宿主既有水墨层重复叠盖。颜色 / 间距全走 token，不写裸 hex、不另造尺寸档位；
 * 无 emoji；进场只做 alpha 淡入（背景以低 alpha 档叠色，不做位移 / 缩放动效）。
 *
 * 接线口径：宿主把 [InkFallbackController.snapshot] 回填到本件；[InkHint.NONE] 时不渲染。
 * 点按热区 48dp 与淡入动画由宿主层按既有组件规范接线，本件只出静态条体。
 */
@Composable
fun InkFallbackHintStrip(
    snapshot: InkFallbackSnapshot,
    modifier: Modifier = Modifier,
) {
    if (snapshot.hint == InkHint.NONE) return
    Box(
        modifier = modifier
            .background(ComponentTokens.bgSurface.copy(alpha = 0.92f))
            .padding(ComponentTokens.spaceMd),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = snapshot.message.ifBlank { INK_PROMPT_AUTO_RETRY },
            style = TextStyle(
                color = InkTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}
