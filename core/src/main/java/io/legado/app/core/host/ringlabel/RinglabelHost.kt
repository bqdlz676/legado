package io.legado.app.core.host.ringlabel

import io.legado.app.core.host.ringlabel.LabelState
import io.legado.app.core.host.ringlabel.LabelTier
import io.legado.app.core.host.ringlabel.RinglabelEvent
import io.legado.app.core.host.ringlabel.RinglabelMark
import io.legado.app.core.host.ringlabel.RinglabelStage
import io.legado.app.core.host.ringlabel.RinglabelStats

/**
 * 环内标签状态机迁移器（纯 JVM，可单测；不读系统钟，nowMs 由壳层传入）。
 *
 * 迁移要点：
 * - 进度千分比 -1 为尚未加载，落 Empty；小于 -1 或环宽为负记 INVALID 并夹紧；
 * - 百分比文案由千分比四舍五入到整数百分比；
 * - 环宽分三档字号；环宽不足阈值时隐藏剩余时长文案；
 * - 剩余时长 = 截止时刻 - 当前时刻，负值钳 0；文案按秒 / 分 / 时三档取整。
 */
class RinglabelHost {

    /** 当前标签快照（不可变，外部只读）。 */
    var state: LabelState = emptyState()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: RinglabelStage = RinglabelStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RinglabelMark = RinglabelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RinglabelStats = RinglabelStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RinglabelEvent): LabelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RinglabelEvent.Evaluate -> onEvaluate(
                percentMilli = event.percentMilli,
                deadlineMs = event.deadlineMs,
                ringWidthPx = event.ringWidthPx,
                nowMs = event.nowMs,
            )
            RinglabelEvent.Reset -> onReset()
            is RinglabelEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onEvaluate(
        percentMilli: Int,
        deadlineMs: Long,
        ringWidthPx: Int,
        nowMs: Long,
    ): LabelState {
        if (percentMilli == NOT_LOADED) {
            state = emptyState()
            stage = RinglabelStage.Empty
            reason = ""
            lastMark = RinglabelMark.PLAIN
            return state
        }
        var invalid = false
        var clamped = false
        var percent = percentMilli
        if (percent < -1) {
            invalid = true
            percent = 0
        }
        if (percent < 0) {
            percent = 0
            clamped = true
        }
        if (percent > MILLI_FULL) {
            percent = MILLI_FULL
            clamped = true
        }
        var width = ringWidthPx
        if (width < 0) {
            invalid = true
            width = 0
        }
        val percentInt = (percent + 5) / 10
        val percentText = "$percentInt%"
        val tier = tierFor(width)
        val remainVisible = width >= REMAIN_MIN
        val remainMs = (deadlineMs - nowMs).coerceAtLeast(0L)
        val remainText = if (remainVisible) formatRemain(remainMs) else ""
        state = LabelState(
            percentText = percentText,
            remainText = remainText,
            tier = tier,
            remainVisible = remainVisible,
        )
        reason = ""
        val degraded = invalid || clamped
        stage = if (degraded) RinglabelStage.Degraded else RinglabelStage.Ready
        lastMark = when {
            invalid -> RinglabelMark.INVALID
            clamped -> RinglabelMark.CLAMPED
            !remainVisible -> RinglabelMark.HIDDEN_REMAIN
            else -> RinglabelMark.PLAIN
        }
        stats = stats.copy(
            successCount = stats.successCount + 1,
            invalidCount = if (invalid) stats.invalidCount + 1 else stats.invalidCount,
            clampedCount = if (clamped) stats.clampedCount + 1 else stats.clampedCount,
            hiddenRemainCount = if (!remainVisible) stats.hiddenRemainCount + 1 else stats.hiddenRemainCount,
            degradedCount = if (degraded) stats.degradedCount + 1 else stats.degradedCount,
        )
        return state
    }

    private fun onReset(): LabelState {
        state = emptyState()
        stage = RinglabelStage.Empty
        reason = ""
        lastMark = RinglabelMark.PLAIN
        return state
    }

    private fun onDataMissing(reason: String): LabelState {
        this.reason = reason
        stage = RinglabelStage.Failed
        lastMark = RinglabelMark.INVALID
        return state
    }

    private fun tierFor(width: Int): LabelTier = when {
        width < COMPACT_MAX -> LabelTier.Compact
        width < REGULAR_MAX -> LabelTier.Regular
        else -> LabelTier.Spacious
    }

    private fun formatRemain(remainMs: Long): String = when {
        remainMs < MINUTE_MS -> "剩 ${remainMs / SECOND_MS} 秒"
        remainMs < HOUR_MS -> "剩 ${remainMs / MINUTE_MS} 分"
        else -> "剩 ${remainMs / HOUR_MS} 时"
    }

    companion object {
        /** 进度满值（千分比）。 */
        const val MILLI_FULL: Int = 1000

        /** 未加载占位：进度千分比取此值落 Empty。 */
        const val NOT_LOADED: Int = -1

        /** 窄环上限（不含）：<28 走 Compact。 */
        private const val COMPACT_MAX: Int = 28

        /** 中环上限（不含）：28..47 走 Regular，>=48 走 Spacious。 */
        private const val REGULAR_MAX: Int = 48

        /** 保留剩余时长文案的最小环宽。 */
        private const val REMAIN_MIN: Int = 36

        private const val SECOND_MS: Long = 1000L
        private const val MINUTE_MS: Long = 60_000L
        private const val HOUR_MS: Long = 3_600_000L

        private fun emptyState(): LabelState = LabelState(
            percentText = "",
            remainText = "",
            tier = LabelTier.Compact,
            remainVisible = false,
        )
    }
}
