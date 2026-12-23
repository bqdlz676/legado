package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * D20 排版方向面板（交付 1 壳层接线 + X6 竖排支线开关）。
 *
 * 上排：古籍竖排 / 现代横排两档互斥切换（遗留壳层；状态归 [D20ReaderModeState]，
 * 阅读位置快照由状态件保留，不在本面板清空）。
 * 下排：X6「竖排」支线开关，真值归阅读配置 `ReadBookConfig.verticalEnabled`，默认关闭 ——
 * 横排为主路径；竖排只是可选支线。支线掉线回退既有路径时，[fallbackHint] 给出可读提示。
 */
@Composable
fun D20ModePanel(
    state: D20ReaderModeState,
    onToggle: () -> Unit,
    verticalEnabled: Boolean,
    onToggleVertical: () -> Unit,
    fallbackHint: String? = null,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle("排版方向")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(D20PanelSpacing.ROW_GAP_DP.dp),
        ) {
            // 排版方向切换（切片-24 TOGGLE_LAYOUT）：竖线 + 横线段标记古今版式；图标随选中档取金饰 / 云灰。
            InkButton(
                text = "古籍竖排",
                onClick = { if (state.isHorizontal) onToggle() },
                modifier = Modifier.weight(1f),
                variant = if (state.isHorizontal) InkButtonVariant.SECONDARY else InkButtonVariant.PRIMARY,
                leading = {
                    Image(
                        painter = painterResource(ReaderActionIcons.iconFor(ReaderAction.TOGGLE_LAYOUT)),
                        colorFilter = ColorFilter.tint(
                            if (state.isHorizontal) ComponentTokens.textSecondary
                            else ComponentTokens.brandGold
                        ),
                        contentDescription = ReaderActionLabels.labelFor(ReaderAction.TOGGLE_LAYOUT),
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
            InkButton(
                text = "现代横排",
                onClick = { if (!state.isHorizontal) onToggle() },
                modifier = Modifier.weight(1f),
                variant = if (state.isHorizontal) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
                leading = {
                    Image(
                        painter = painterResource(ReaderActionIcons.iconFor(ReaderAction.TOGGLE_LAYOUT)),
                        colorFilter = ColorFilter.tint(
                            if (state.isHorizontal) ComponentTokens.brandGold
                            else ComponentTokens.textSecondary
                        ),
                        contentDescription = ReaderActionLabels.labelFor(ReaderAction.TOGGLE_LAYOUT),
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        }
        VerticalSwitchRow(
            verticalEnabled = verticalEnabled,
            onToggle = onToggleVertical,
            fallbackHint = fallbackHint,
        )
        state.position?.let { pos ->
            BasicText(
                text = "当前位置：第 ${pos.chapterIndex + 1} 章 · 章内偏移 ${pos.chapterPos}",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
        }
    }
}

/**
 * X6 竖排支线开关行：左文右栓，foundation 自绘，不引 material / material3，不画 ripple。
 *
 * @param verticalEnabled 支线开关当前值（true = 竖排支线开启）。
 * @param onToggle 点击栓体回调；翻转交控制器写阅读配置。
 * @param fallbackHint 支线回退提示；null = 未发生回退，展示默认说明文案。
 */
@Composable
private fun VerticalSwitchRow(
    verticalEnabled: Boolean,
    onToggle: () -> Unit,
    fallbackHint: String?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .semantics {
                role = Role.Switch
                contentDescription = "竖排"
            }
            .clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = "竖排",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = ComponentTokens.fontSize14,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    fontWeight = FontWeight.Medium,
                ),
            )
            BasicText(
                text = fallbackHint ?: "横排为默认主路径，竖排为可选支线",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
        }
        SwitchKnob(checked = verticalEnabled)
    }
}

/**
 * 开关栓体：轨道 + 滑块；颜色只取 token，无 Material 阴影 / ripple。
 * 轨道开启用强调色、关闭用次级墨色；滑块恒为纸面色。
 */
@Composable
private fun SwitchKnob(checked: Boolean) {
    Row(
        modifier = Modifier
            .background(
                color = if (checked) ComponentTokens.textAccent else ComponentTokens.textSecondary,
                shape = RoundedCornerShape(SWITCH_CORNER),
            )
            .padding(SWITCH_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (checked) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .size(SWITCH_KNOB_DP)
                .background(
                    color = ComponentTokens.bgSurface,
                    shape = RoundedCornerShape(SWITCH_KNOB_CORNER),
                ),
        )
    }
}

// ─────────────────────────── 尺寸常量（dp） ───────────────────────────

/** 轨道圆角。 */
private val SWITCH_CORNER = 12.dp

/** 轨道内边距（滑块与轨道缘间距）。 */
private val SWITCH_PADDING = 3.dp

/** 滑块边长。 */
private val SWITCH_KNOB_DP = 18.dp

/** 滑块圆角。 */
private val SWITCH_KNOB_CORNER = 9.dp
