package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.compute.ReadingPaceEstimator
import io.legado.app.core.compute.ReadingPaceEstimator.ReadingEvent
import io.legado.app.help.config.ReadTipConfig
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * 语速 / 剩余时长桥（core `ReadingPaceEstimator` 的界面接线件）。
 *
 * 分工（不另起一套估速算法）：
 *  - 剔除瞬时误触 / 超长停顿、字/分估算、剩余时长快慢区间、样本偏少 / 失真归类，全部在
 *    core [ReadingPaceEstimator] 纯内核内完成；本桥只做三件壳层琐事：采翻页事件、注入时钟戳与
 *    昼夜标注、把内核封闭四态格式化成脚注一行文案。
 *  - 阅读进度真值仍由 `ReadBook` 派生，本桥不存进度镜像；事件环只保留最近 [MAX_EVENTS] 条，
 *    切章即清空，不把上一本书的节奏带进下一章。
 *  - 内核 `InsufficientData` 分支不出假文案（不猜默认速度、不补「0 分钟」），标签回落空串，
 *    脚注槽位自身零高度，不留空白态。
 *
 * 昼夜口径：内核只按调用方注入的 `isNight` 分账，不判时区；本桥按本地钟点 22:00–06:00 标注夜间，
 * 与内核 `NIGHT_START_HOUR` / `NIGHT_END_HOUR` 常量同口径。
 */
object InkPaceBridge {

    /** 事件环上限：足够覆盖一段阅读的翻页节奏，又不让长会话的远古样本拉偏当前速度。 */
    private const val MAX_EVENTS: Int = 40

    private val events = ArrayDeque<ReadingEvent>()

    /** 最近一次格式化出的脚注文案；空串表示样本不足 / 数据非法，不上屏。 */
    var lastLabel: String by mutableStateOf("")
        private set

    /** 记录一次翻页 / 滚动推进。[charsAdvanced] 为本页正文字数（非负口径，负 advance 直接丢弃）。 */
    fun recordTurn(charsAdvanced: Int, isNight: Boolean) {
        if (charsAdvanced < 0) return
        events.addLast(
            ReadingEvent(
                timestampMs = System.currentTimeMillis(),
                charsAdvanced = charsAdvanced,
                isNight = isNight,
            ),
        )
        while (events.size > MAX_EVENTS) events.removeFirst()
    }

    /** 切章 / 切书时清空节奏样本，避免跨书、跨章速度串味。 */
    fun reset() {
        events.clear()
        lastLabel = ""
    }

    /**
     * 按当前剩余字数重估本段语速并刷新脚注文案。
     * @param remainingChars 待读字数（字符序列长度口径）；< 0 属上层坏数据，交内核拒绝分支。
     */
    fun refresh(remainingChars: Int) {
        lastLabel = when (
            val outcome = ReadingPaceEstimator.estimateSegment(events.toList(), remainingChars)
        ) {
            is ReadingPaceEstimator.PaceOutcome.Estimated -> {
                val pace = outcome.pace.roundToInt()
                if (outcome.done || outcome.remaining.highMinutes <= 0.0) {
                    "${pace} 字/分"
                } else {
                    "约 ${formatMinutes(outcome.remaining.lowMinutes)}–" +
                        "${formatMinutes(outcome.remaining.highMinutes)} · ${pace} 字/分"
                }
            }

            // 样本偏少：速度可算但低置信，文案显式标注，不伪装成稳定估值。
            is ReadingPaceEstimator.PaceOutcome.Sparse ->
                "约 ${outcome.pace.roundToInt()} 字/分（样本偏少）"

            // 样本被停顿 / 误触污染：仅作参考，文案点明波动大。
            is ReadingPaceEstimator.PaceOutcome.Skewed ->
                "约 ${outcome.pace.roundToInt()} 字/分（节奏波动大）"

            // 数据不足 / 非法：不出假速度，回落空串。
            is ReadingPaceEstimator.PaceOutcome.InsufficientData -> ""
        }
    }

    /** 本地钟点是否落入夜间口径（22:00–06:00，不含 6 点）。 */
    fun isNightNow(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= ReadingPaceEstimator.NIGHT_START_HOUR ||
            hour < ReadingPaceEstimator.NIGHT_END_HOUR
    }

    /** 分钟数 → 可读短文案；不足 1 分钟给「不到 1 分钟」，与既有 `ReadTimer.formatDuration` 同体感。 */
    private fun formatMinutes(minutes: Double): String {
        if (minutes < 1.0) return "不到 1 分钟"
        val total = minutes.roundToInt()
        val hours = total / 60
        val rest = total % 60
        return when {
            hours <= 0 -> "${total} 分钟"
            rest == 0 -> "${hours} 小时"
            else -> "${hours} 小时 ${rest} 分"
        }
    }
}

/**
 * 脚注语速行：仅在 [InkPaceBridge.lastLabel] 非空时占一行；空样本 / 数据不足时零高度，
 * 不预留空条、不出空白态。字号 / 配色沿用提示条既有令牌，不另立色值与字体。
 */
@Composable
fun InkPaceLabel(modifier: Modifier = Modifier) {
    val label = InkPaceBridge.lastLabel
    if (label.isBlank()) return
    BasicText(
        text = label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = ReadTipConfig.tipTextSize.sp,
            color = InkTokens.textSecondary,
            textAlign = TextAlign.Center,
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
    )
}
