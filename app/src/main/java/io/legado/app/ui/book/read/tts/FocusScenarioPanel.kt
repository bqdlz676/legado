package io.legado.app.ui.book.read.tts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.audio.focus.FocusScenario
import io.legado.app.ui.components.ComponentTokens

/**
 * 专注场景选择面板（AUDIO-FOCUS-01 选场景入口）。
 *
 * 〔职责〕列出可选专注场景，选中后由壳层动作转发给专注控制器；开始计时按钮经
 * [onFocusStart] 落控制器 `start`。场景目录由壳层传入，面板不另存累计时长 / 计时状态，
 * 节拍推进仍归控制器。
 *
 * 〔边界〕未选场景时开始按钮置灰；选择态可反复切换，进入计时后由控制器收口。
 */
@Composable
fun FocusScenarioPanel(
    scenarios: List<FocusScenario>,
    onPick: (FocusScenario) -> Unit,
    onFocusStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = scenarios.firstOrNull { it.id == selectedId }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                ComponentTokens.bgSurface,
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(ComponentTokens.spaceMd),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextToken("专注场景", ComponentTokens.textPrimary, FontWeight.SemiBold)
            TextToken("选场景后开始计时", ComponentTokens.textTertiary, FontWeight.Normal)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        ) {
            scenarios.forEach { scenario ->
                val chosen = scenario.id == selectedId
                FocusScenarioChip(
                    label = scenario.label,
                    chosen = chosen,
                    modifier = Modifier.weight(1f),
                ) {
                    selectedId = scenario.id
                    onPick(scenario)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Spacer(Modifier.weight(1f))
            FocusStartButton(
                enabled = selected != null,
                onClick = onFocusStart,
            )
        }
    }
}

@Composable
private fun FocusScenarioChip(
    label: String,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val background = if (chosen) ComponentTokens.textAccent else ComponentTokens.bgOverlay
    val content = if (chosen) ComponentTokens.bgPage else ComponentTokens.textSecondary
    Row(
        modifier = modifier
            .background(background, RoundedCornerShape(ComponentTokens.pillRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        horizontalArrangement = Arrangement.Center,
    ) {
        TextToken(label, content, FontWeight.Medium)
    }
}

@Composable
private fun FocusStartButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val background = if (enabled) ComponentTokens.textAccent else ComponentTokens.bgOverlay
    val content = if (enabled) ComponentTokens.bgPage else ComponentTokens.textTertiary
    Row(
        modifier = Modifier
            .background(background, RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceXs),
        horizontalArrangement = Arrangement.Center,
    ) {
        TextToken("开始专注", content, FontWeight.SemiBold)
    }
}

/** 面板内统一文字件；沿用既有面板字号 / 色板，不另起一套字体。 */
@Composable
private fun TextToken(
    text: String,
    color: Color,
    weight: FontWeight,
) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        style = TextStyle.Default.copy(
            color = color,
            fontSize = ComponentTokens.fontSize12,
            fontWeight = weight,
        ),
    )
}
