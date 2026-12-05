package io.legado.app.ui.discover.view

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.discover.FadeSequence

/**
 * FU-251 占位与淡入时序视觉层（乙-6 发现页与导航，挂载 D21）。
 *
 * 〔消费契约〕时序表唯一来源是 host 侧纯函数 [FadeSequence.fadePlan]；本件只把延迟表
 * 换算成可渲染的占位槽位，不读时钟、不调平台 API、不发起无限延迟。
 *
 * 〔口径〕第 i 项基准延迟 = `baseDelayMs × (i + 1)`；任一项受 [FadeSequence.DEFAULT_CAP_MS]
 * 钳制；`count <= 0` 回空表；返回表长度恒等于合法 count，元素非负、单调不递减。
 */

/** FU-251 淡入时序视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object FadeSequenceVisualPlan {

    /** 单槽位淡入视图模型（不可变）。 */
    data class FadeSlot(
        val index: Int,
        val delayMs: Long,
    )

    /** 淡入时序排布决策（不可变）。 */
    data class FadePlan(
        val slots: List<FadeSlot>,
        val totalDelayMs: Long,
        val capMs: Long,
        val nonNegative: Boolean,
        val monotonic: Boolean,
        val withinCap: Boolean,
    )

    /** 由卡数推导淡入时序；纯函数，同输入两次调用逐元素相等。 */
    fun plan(
        count: Int,
        baseDelayMs: Long = FadeSequence.DEFAULT_BASE_DELAY_MS,
        capMs: Long = FadeSequence.DEFAULT_CAP_MS,
    ): FadePlan {
        val delays = FadeSequence.fadePlan(count, baseDelayMs, capMs)
        val slots = delays.mapIndexed { index, delay -> FadeSlot(index = index, delayMs = delay) }
        return FadePlan(
            slots = slots,
            totalDelayMs = delays.lastOrNull() ?: 0L,
            capMs = if (capMs > 0L) capMs else 0L,
            nonNegative = delays.all { it >= 0L },
            monotonic = delays.zipWithNext { a, b -> b >= a }.all { it },
            withinCap = delays.all { it <= (if (capMs > 0L) capMs else 0L) },
        )
    }

    /** 延迟表直读（透传 host 纯函数）。 */
    fun delays(
        count: Int,
        baseDelayMs: Long = FadeSequence.DEFAULT_BASE_DELAY_MS,
        capMs: Long = FadeSequence.DEFAULT_CAP_MS,
    ): List<Long> = FadeSequence.fadePlan(count, baseDelayMs, capMs)

    /** 槽位数；`count <= 0` 为 0。 */
    fun slotCount(count: Int): Int = count.coerceAtLeast(0)

    /** 首项延迟；空表为 0。 */
    fun firstDelay(plan: FadePlan): Long = plan.slots.firstOrNull()?.delayMs ?: 0L

    /** 取指定下标的槽位；越界返回 null。 */
    fun slotAt(plan: FadePlan, index: Int): FadeSlot? = plan.slots.getOrNull(index)

    /** 末项即总时长（错峰序列末项最大）。 */
    fun totalDelay(plan: FadePlan): Long = plan.totalDelayMs

    /** 是否出现过触顶 cap 的槽位（末项等于 cap 且 cap 为正）。 */
    fun hitCap(plan: FadePlan): Boolean =
        plan.capMs > 0L && plan.slots.isNotEmpty() && plan.totalDelayMs == plan.capMs
}

/**
 * FU-251 淡入占位 Composable。
 *
 * @param count 待淡入卡数；<= 0 不渲染占位槽。
 * @param baseDelayMs 错峰基数（毫秒）。
 * @param capMs 总时长上限（毫秒）。
 */
@Composable
fun FadeSequenceView(
    count: Int,
    modifier: Modifier = Modifier,
    baseDelayMs: Long = FadeSequence.DEFAULT_BASE_DELAY_MS,
    capMs: Long = FadeSequence.DEFAULT_CAP_MS,
) {
    val plan = FadeSequenceVisualPlan.plan(count, baseDelayMs, capMs)
    Row(modifier = modifier.fillMaxWidth()) {
        plan.slots.forEach { slot ->
            BasicText(
                text = "占位 ${slot.index + 1}",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
