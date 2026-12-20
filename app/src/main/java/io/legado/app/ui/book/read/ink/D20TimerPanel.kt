package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * D20 阅读计时 + 目标面板（交付 6 壳层接线）。
 *
 * 进度快照由 [ReadingProgressUi] 只读映射；目标草稿先落 [GoalDraft]，提交前在纯层
 * [GoalDraft.validate] 校验夹取，非法草稿不写偏好。计时生命周期（进 / 出阅读页记账）
 * 由 Activity onStart / onPause 挂接控制器计时器，本面板只做展示与目标录入。
 *
 * 兜底：目标未设置（0）时进度按 0 展示，不除零；输入非法给本地提示，不落盘。
 */
@Composable
fun D20TimerPanel(
    progress: ReadingProgressUi,
    goals: ReadingGoals,
    onSaveGoals: (ReadingGoals) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember {
        mutableStateOf(
            GoalDraft(
                dailyMinutesText = goals.dailyMinutes.toString(),
                weeklyDaysText = goals.weeklyDays.toString(),
            ),
        )
    }
    val validated = draft.validate()

    D20PanelColumn(modifier) {
        D20SectionTitle("阅读计时")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText(
                text = "今日已读 ${progress.todayMinutes} 分钟" +
                    if (progress.dailyGoalSet) " · 目标 ${goals.dailyMinutes} 分钟（${(progress.dailyProgress * 100).toInt()}%）" else "",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = ComponentTokens.fontSize14,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
            BasicText(
                text = "本周已读 ${progress.weekDays} 天 · 累计 ${progress.weekMinutes} 分钟" +
                    if (progress.weeklyGoalSet) " · 目标 ${goals.weeklyDays} 天（${(progress.weeklyProgress * 100).toInt()}%）" else "",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
        }

        D20SectionTitle("阅读目标")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(D20PanelSpacing.ROW_GAP_DP.dp),
        ) {
            GoalField(
                label = "每日分钟",
                value = draft.dailyMinutesText,
                onValueChange = { draft = draft.copy(dailyMinutesText = it) },
                modifier = Modifier.weight(1f),
            )
            GoalField(
                label = "每周天数",
                value = draft.weeklyDaysText,
                onValueChange = { draft = draft.copy(weeklyDaysText = it) },
                modifier = Modifier.weight(1f),
            )
        }
        if (validated == null) {
            BasicText(
                text = "目标需为非负整数；每周天数不超过 7",
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
        }
        InkButton(
            text = "保存目标",
            onClick = { validated?.let(onSaveGoals) },
            modifier = Modifier.fillMaxWidth(),
            variant = InkButtonVariant.PRIMARY,
            enabled = validated != null,
        )
    }
}

/** 目标录入小字段：标签 + 单行数字输入；样式沿用既有编辑面板 BasicTextField 口径。 */
@Composable
private fun GoalField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = ComponentTokens.fontSize12,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = ComponentTokens.fontSize15,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
    }
}
