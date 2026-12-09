package io.legado.app.ui2.reading.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.reading.state.ReadingEvent.OpenCatalog
import io.legado.app.ui2.reading.state.ReadingEvent.PickSkin
import io.legado.app.ui2.reading.state.ReadingEvent
import io.legado.app.ui2.reading.state.ReadingEvent.TapCenter
import io.legado.app.ui2.reading.state.formatProgress
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass

/**
 * 顶部工具栏浮层：返回 / 目录 / 皮肤 / 设置四键 + 右侧章名与进度。
 * 底衬走 [frostedGlass]；`blurEnabled=false` 时由毛玻璃修饰符自身退化为 scrim 叠层。
 * [visible] 为 false 时上滑收起；时长取 `motion.durationShort`，reduced 动效下时长归 0 瞬时切换。
 */
@Composable
fun ReadingToolbar(
    visible: Boolean,
    chapterTitle: String,
    progress: Float,
    onEvent: (ReadingEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val durationMillis = if (spec.motion.reduced) 0 else spec.motion.durationShort

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = durationMillis),
            initialOffsetY = { -it },
        ),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = durationMillis),
            targetOffsetY = { -it },
        ),
        modifier = modifier,
    ) {
        Row(
            Modifier
                .frostedGlass(spec)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ToolButton(label = "返回") { onEvent(TapCenter) }
            ToolButton(label = "目录") { onEvent(OpenCatalog(chapterIndex = 0)) }
            ToolButton(label = "皮肤") { onEvent(PickSkin(skinId = spec.id)) }
            // 设置事件待后续排版 / 设置单补齐；本壳层先挂收起动作，不留死键。
            ToolButton(label = "设置") { onEvent(TapCenter) }

            Spacer(Modifier.weight(1f))

            BasicText(
                text = chapterTitle,
                style = TextStyle(color = Color(spec.palette.textSecondary)),
                modifier = Modifier.padding(end = 12.dp),
            )
            BasicText(
                text = formatProgress(progress),
                style = TextStyle(color = Color(spec.palette.textTertiary)),
            )
        }
    }
}

/** 工具栏单键：文字取 textPrimary，点击区域整键可点。 */
@Composable
private fun ToolButton(label: String, onClick: () -> Unit) {
    val spec = LocalSkin.current
    BasicText(
        text = label,
        style = TextStyle(color = Color(spec.palette.textPrimary)),
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}
