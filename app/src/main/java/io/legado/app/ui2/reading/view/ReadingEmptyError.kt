package io.legado.app.ui2.reading.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.reading.state.ReadingEvent
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 空态 / 错误态统一渲染：图标 + 文案 + 主按钮。
 * - [ReadingUiState.Empty]：文案取 [ReadingUiState.Empty.hint]；[ReadingUiState.Empty.actionLabel]
 *   非空才画主按钮，不画幽灵键。
 * - [ReadingUiState.Error]：文案取 [ReadingUiState.Error.reason]；[ReadingUiState.Error.retryable]
 *   为 true 才画重试键。
 * 两类状态都保证屏上有可见内容，不留空白态。
 */
@Composable
fun ReadingEmptyError(
    state: ReadingUiState,
    onEvent: (ReadingEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current

    val glyph = when (state) {
        is ReadingUiState.Empty -> "空"
        is ReadingUiState.Error -> "!"
        else -> return
    }
    val message = when (state) {
        is ReadingUiState.Empty -> state.hint
        is ReadingUiState.Error -> state.reason
        else -> ""
    }
    val glyphColor = when (state) {
        is ReadingUiState.Empty -> Color(spec.palette.textSecondary)
        is ReadingUiState.Error -> Color(spec.palette.warn)
        else -> Color(spec.palette.textTertiary)
    }

    Box(
        modifier
            .background(Color(spec.palette.paperBase))
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .background(Color(spec.palette.paperRaised), CircleShape)
                    .border(1.dp, Color(spec.palette.strokeStrong), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(text = glyph, style = TextStyle(color = glyphColor))
            }

            BasicText(
                text = message,
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )

            when (state) {
                is ReadingUiState.Empty -> state.actionLabel?.let { label ->
                    ActionButton(label) { onEvent(ReadingEvent.TapCenter) }
                }
                is ReadingUiState.Error -> if (state.retryable) {
                    ActionButton("重试") { onEvent(ReadingEvent.TapCenter) }
                }
                else -> Unit
            }
        }
    }
}

/** 主按钮：浮起纸面 + 描金细边；具体动作事件由上层接线时回灌。 */
@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .background(Color(spec.palette.paperRaised), CircleShape)
            .border(1.dp, Color(spec.palette.gold1), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textPrimary)),
        )
    }
}
