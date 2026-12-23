package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * D20 阅读主题面板（交付 2 壳层接线；X63 追加底色预设段）。
 *
 * 上半段：五档基线 [ReaderTheme] 自带色板（或其 token 派生），面板不内联 hex；按钮走既有
 * [InkButton]，色点作前置槽。选档后交 [D20ThemeState.select] 落偏好。
 *
 * 下半段（X63）：四套成体系底色预设 [D20ThemePresets]，每套纸 / 墨 / 金 / 次阶四值；
 * 选自 [D20PresetController] 单例，即时切换并回写偏好键，重进 App 保持。色板块直接铺预设
 * 纸色 + 墨色点心，让用户在块上看到纸墨关系；面板自身不缓存草稿选择。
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
                        // 主题色块图标（切片-24 THEME_SWATCH）：环 + 实心圆，tint 取该主题真实底色，
                        // 保证图标色值与所选皮肤一一对应，不另立裸色 hex。
                        Image(
                            painter = painterResource(ReaderActionIcons.iconFor(ReaderAction.THEME_SWATCH)),
                            colorFilter = ColorFilter.tint(themeDotColor(theme)),
                            contentDescription = ReaderActionLabels.labelFor(ReaderAction.THEME_SWATCH),
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }
        }

        // X63 底色预设：四套成体系纸 / 墨 / 金 / 次阶；选中态由单例控制器现读。
        D20SectionTitle("底色预设")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(D20PanelSpacing.ROW_GAP_DP.dp),
            verticalAlignment = Alignment.Top,
        ) {
            D20ThemePresets.ALL.forEach { preset ->
                val selected = D20PresetController.current == preset
                InkButton(
                    text = preset.label,
                    onClick = { D20PresetController.select(preset) },
                    modifier = Modifier.weight(1f),
                    variant = if (selected) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                                .background(Color(preset.paper.toArgbInt())),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                                    .background(Color(preset.ink.toArgbInt())),
                            )
                        }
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
