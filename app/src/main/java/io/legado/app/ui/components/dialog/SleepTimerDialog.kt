package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 定时睡眠弹窗（旧 `dialog_sleep_timer` / `SleepTimerDialog` 重写，阅读辅助族，与阅读器主界面同族）。
 *
 * 旧宿主行为对照：
 * - 时间档 15 / 30 / 45 / 60 分钟；章节档 1 / 2 / 3 / 5 章（单集模式下文案换「单集」）；
 * - 「自定义」展开数字输入行，确认后回传自定义分钟 / 章节数；
 * - 状态行右侧关闭按钮：有生效定时（分钟或章节 >0）时可用，点按清零；
 * - 选择任一档位即回调宿主并关闭弹窗（旧 `dismissAllowingStateLoss`）。
 *
 * 形参纪律：只收状态快照与回调；档位 / 文案不读 SP / 配置，全部由宿主灌入。
 */

/** 档位默认值（与旧 `TIME_PRESETS` / `CHAPTER_PRESETS` 逐字一致）。 */
object SleepTimerDefaults {
    val timePresets: List<Int> = listOf(15, 30, 45, 60)
    val chapterPresets: List<Int> = listOf(1, 2, 3, 5)
}

/** 睡眠定时状态快照。 */
data class SleepTimerState(
    val minute: Int,
    val chapter: Int,
    val useEpisodes: Boolean,
    val statusLabel: String,
    val timePresets: List<Int> = SleepTimerDefaults.timePresets,
    val chapterPresets: List<Int> = SleepTimerDefaults.chapterPresets,
    val customOpen: Boolean = false,
    val customIsChapter: Boolean = false,
    val customValue: String = "",
)

/**
 * @param onPickMinute 选时间档（分钟）
 * @param onPickChapter 选章节档（章 / 集数）
 * @param onOpenCustom 展开自定义输入（true = 章节模式，false = 分钟模式）
 * @param onCustomValueChange 自定义输入文本变更
 * @param onCustomConfirm 确认自定义输入
 * @param onOff 状态行关闭按钮：清零当前定时
 * @param onDismiss 关闭弹窗
 */
@Composable
fun SleepTimerDialog(
    state: SleepTimerState,
    onPickMinute: (Int) -> Unit,
    onPickChapter: (Int) -> Unit,
    onOpenCustom: (Boolean) -> Unit,
    onCustomValueChange: (String) -> Unit,
    onCustomConfirm: () -> Unit,
    onOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = "定时睡眠", onClose = onDismiss)

        // 状态行：当前生效状态 + 清零入口
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                state.statusLabel,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.weight(1f),
            )
            val hasActive = state.minute > 0 || state.chapter > 0
            DialogGhostButton("关闭", onClick = onOff, enabled = hasActive)
        }

        TimerSection(
            label = "按时间",
            presets = state.timePresets,
            selected = state.minute,
            customSelected = state.customOpen && !state.customIsChapter,
            onPick = onPickMinute,
            onOpenCustom = { onOpenCustom(false) },
        )

        TimerSection(
            label = if (state.useEpisodes) "按单集" else "按章节",
            presets = state.chapterPresets,
            selected = state.chapter,
            customSelected = state.customOpen && state.customIsChapter,
            onPick = onPickChapter,
            onOpenCustom = { onOpenCustom(true) },
        )

        if (state.customOpen) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DialogTextField(
                    hint = "1–180",
                    value = state.customValue,
                    onValueChange = onCustomValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                DialogPrimaryButton("确定", onClick = onCustomConfirm)
            }
        }
    }
}

@Composable
private fun TimerSection(
    label: String,
    presets: List<Int>,
    selected: Int,
    customSelected: Boolean,
    onPick: (Int) -> Unit,
    onOpenCustom: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { value ->
                PresetChip(
                    label = value.toString(),
                    selected = selected == value,
                    onClick = { onPick(value) },
                )
            }
            PresetChip(label = "自定义", selected = customSelected, onClick = onOpenCustom)
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .background(
                if (selected) ComponentTokens.brandGold else ComponentTokens.bgSurface,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            label,
            style = TextStyle(
                color = if (selected) ComponentTokens.bgPage else ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
