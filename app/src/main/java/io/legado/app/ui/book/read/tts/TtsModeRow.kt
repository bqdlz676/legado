package io.legado.app.ui.book.read.tts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 朗读面板辅助提示行 + 模式入口行（AUDIO-FOCUS / DRIVE / PREVIEW 主路径接线）。
 *
 * 〔职责〕[TtsAuxHints] 渲染链路文案 / 多轨上限 / 驾驶遮罩 / 专注摘要四条可选提示；
 * [TtsModeRow] 挂试听一句、驾驶模式、专注结束三个入口。两件只读面板快照与动作槽，
 * 不持引擎 / 会话句柄，状态归 [TtsReaderHost] 映射。
 *
 * 〔视觉口径〕与 [TtsControlPanel] 同磨砂暖金体系；色值只取 token 与皮肤槽，不写裸色码。
 */

/** 辅助提示列：任一文案为空则不占行；多条自上而下排列。 */
@Composable
fun TtsAuxHints(state: TtsPanelUiState) {
    val hints = listOfNotNull(
        state.listenLabel,
        state.trackOverflowHint,
        state.driveMaskedTitle,
        state.focusSummary,
    )
    if (hints.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        BasicText(
            text = hints.joinToString(" · "),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            ),
        )
    }
}

/** 模式入口行：试听 / 驾驶 / 专注场景 / 专注结束四个等距胶囊钮。 */
@Composable
fun TtsModeRow(state: TtsPanelUiState, actions: TtsPanelActions) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeChip(
            label = "试听一句",
            enabled = state.previewEnabled && state.actionsEnabled,
            onClick = actions.onPreview,
        )
        ModeChip(
            label = if (state.driveMaskedTitle != null) "退出驾驶" else "驾驶",
            enabled = state.actionsEnabled,
            onClick = actions.onDriveToggle,
        )
        ModeChip(
            label = if (state.focusPickerOpen) "收起场景" else "专注场景",
            enabled = state.actionsEnabled,
            onClick = actions.onFocusPickerToggle,
        )
        ModeChip(
            label = "专注结束",
            enabled = state.focusSummary != null && state.actionsEnabled,
            onClick = actions.onFocusEnd,
        )
    }
}

/** 模式胶囊钮：与面板 GlyphButton 同描边 / 衬底口径，次阶钮不强调。 */
@Composable
private fun ModeChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    val background = if (enabled) ComponentTokens.bgSurface else ComponentTokens.textPrimary.copy(alpha = 0.08f)
    val contentColor = if (enabled) ComponentTokens.textPrimary else ComponentTokens.textTertiary
    Box(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.tagRadius))
            .background(background)
            .border(
                ComponentTokens.borderWidth,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.tagRadius),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = contentColor, fontSize = 13.sp, fontWeight = FontWeight.Medium),
        )
    }
}
