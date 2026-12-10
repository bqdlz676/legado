package io.legado.app.core.host.remindfreq

import io.legado.app.core.host.remindfreq.FreqBand
import io.legado.app.core.host.remindfreq.FreqMark
import io.legado.app.core.host.remindfreq.FreqState
import io.legado.app.core.host.remindfreq.RemindfreqEvent
import io.legado.app.core.host.remindfreq.RemindfreqStage
import io.legado.app.core.host.remindfreq.RemindfreqStats

/**
 * 频率评估迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 晚于 nowMs 的时刻判未来值剔除，记 invalid（判据①）；
 * - 负时刻判非法剔除，记 invalid（判据②）；
 * - 按日分桶，同日多次打开只计一个活跃日（判据③）；
 * - 档位：活跃 ≥5 每日、2–4 每三日、1 每周、0 未知（判据④）；
 * - 平均间隔 = 首尾日跨度 /（活跃日 -1）向下取整（判据⑤）；
 * - 四态 Ready / Degraded(有 invalid) / Empty(无样本) / Failed（判据⑥）。
 *
 * 边界兜底：负 nowMs 按 0 收；窗口外样本静默排除，不计非法。
 *
 * 收口取舍：档位阈值按活跃日数闭区间等号归属，5 日即每日、2 日即每三日，贴线不跨档；同日多次打开只计一个活跃日，避免同日重复打卡抬高档位；窗口外样本静默排除不计非法，未来与负值才记 invalid；平均间隔首尾跨度除以（活跃日 -1）向下取整，单活跃日间隔记 0 禁除零；nowMs 负值钳零并记 invalid，不读系统钟。
 */
class RemindfreqHost {

    /** 当前频率建议快照（不可变，外部只读）。 */
    var state: FreqState = FreqState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RemindfreqStage = RemindfreqStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FreqMark = FreqMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RemindfreqStats = RemindfreqStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RemindfreqEvent): FreqState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = FreqMark.PLAIN
        return when (event) {
            is RemindfreqEvent.Evaluate -> onEvaluate(event.nowMs, event.opens)
            RemindfreqEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(nowMs: Long, opens: List<Long>): FreqState {
        configured = true
        var invalid = false
        var baseMs = nowMs
        if (baseMs < 0) {
            invalid = true
            baseMs = 0L
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }

        val nowDay = baseMs / FreqState.DAY_MS
        val windowStart = nowDay - (FreqState.WINDOW_DAYS - 1).toLong()

        var kept = 0
        var excluded = 0
        val activeDays = mutableSetOf<Long>()
        var minDay = 0L
        var maxDay = 0L
        var first = true

        for (ts in opens) {
            if (ts < 0 || ts > baseMs) {
                invalid = true
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                continue
            }
            val day = ts / FreqState.DAY_MS
            if (day < windowStart || day > nowDay) {
                excluded = excluded + 1
                continue
            }
            kept = kept + 1
            activeDays.add(day)
            if (first) {
                minDay = day
                maxDay = day
                first = false
            } else {
                if (day < minDay) minDay = day
                if (day > maxDay) maxDay = day
            }
        }

        val active = activeDays.size
        val gapDays = if (active <= 1) 0 else ((maxDay - minDay) / (active - 1)).toInt()
        val band = resolveBand(active)
        val basis = "active=$active;opens=$kept;gap=$gapDays"

        lastMark = when {
            active == 0 -> FreqMark.EMPTY
            invalid -> FreqMark.INVALID
            else -> FreqMark.PLAIN
        }
        state = FreqState(
            band = band,
            activeDays = active,
            openCount = kept,
            gapDays = gapDays,
            basis = basis,
            configured = configured,
        )
        stage = deriveStage(active)
        stats = stats.copy(
            keptCount = stats.keptCount + kept,
            excludedCount = stats.excludedCount + excluded,
            successCount = stats.successCount + 1,
        )
        return state
    }

    private fun onReset(): FreqState {
        state = FreqState.Empty
        configured = false
        stage = RemindfreqStage.Empty
        return state
    }

    private fun resolveBand(active: Int): FreqBand = when {
        active >= 5 -> FreqBand.DAILY
        active >= 2 -> FreqBand.EVERY_THIRD_DAY
        active == 1 -> FreqBand.WEEKLY
        else -> FreqBand.UNKNOWN
    }

    private fun deriveStage(active: Int): RemindfreqStage {
        if (stats.invalidCount > 0) return RemindfreqStage.Degraded
        if (active == 0) return RemindfreqStage.Empty
        return RemindfreqStage.Ready
    }
}
