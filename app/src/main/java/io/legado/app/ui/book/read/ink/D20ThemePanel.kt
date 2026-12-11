package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * D20 阅读主题面板（交付 2 壳层接线）。
 *
 * 四档色块只取基线 [ReaderTheme] 自带色板（或其 token 派生），面板不内联 hex；
 * 按钮统一走既有 [InkButton]，色点作前置槽。选档后交 [D20ThemeState.select] 落偏好。
 * 色板待 D23 颜色单源回填的档位（护眼 / 暗色）色点回落纸白 token，不臆造 hex。
 */
@Composable
fun D20ThemePanel(
    state: D20ThemeState,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle("阅读主题")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(D20PanelSpacing.ROW_GAP_DP.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ReaderTheme.entries.forEach { theme ->
                val selected = state.kind == theme
                InkButton(
                    text = theme.label,
                    onClick = { state.select(theme) },
                    modifier = Modifier.weight(1f),
                    variant = if (selected) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                                .background(themeDotColor(theme)),
                        )
                    },
                )
            }
        }
    }
}

/** 色点取主题底色；色板缺档（null）回落纸白页面色 token，不在面板补 hex。 */
private fun themeDotColor(theme: ReaderTheme): Color {
    val argb = theme.backgroundArgb ?: return ComponentTokens.bgPage
    return Color(argb)
}
