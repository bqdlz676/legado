package io.legado.app.core.host.remindsched

import io.legado.app.core.host.remindsched.RemindschedEvent
import io.legado.app.core.host.remindsched.RemindschedStage
import io.legado.app.core.host.remindsched.RemindschedStats
import io.legado.app.core.host.remindsched.SchedMark
import io.legado.app.core.host.remindsched.SchedState

/**
 * 调度推算迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 时 / 分越界回落默认 09:00，记 invalid（判据①）；
 * - 固定时刻已过当日则滚到次日，记 rolled（判据②）；
 * - 落入免打扰区间顺延到区间结束，记 pushedDnd（判据③）；
 * - 起点晚于终点按跨夜包裹判定（判据④）；
 * - nextMs 严格晚于 nowMs，daysAhead 为相隔整日数（判据⑤）；
 * - 四态 Ready / Degraded(有 invalid) / Empty(未调度) / Failed（判据⑥）。
 *
 * 边界兜底：负 nowMs 按 0 收；免打扰起点终点相等视为区间关闭。
 *
 * 收口取舍：时刻分量闭区间 [0,23] / [0,59]，端点等号合法、越界才回落默认 09:00；固定时刻与当前 tod 等号也滚到次日，保证 nextMs 严格晚于 nowMs；免打扰起点终点相等视为区间关闭，不做顺延；跨夜区间按隔夜包裹判定；推算只用整数除法取余，不读系统钟。
 */
class RemindschedHost {

    /** 当前调度结果快照（不可变，外部只读）。 */
    var state: SchedState = SchedState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RemindschedStage = RemindschedStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SchedMark = SchedMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RemindschedStats = RemindschedStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RemindschedEvent): SchedState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = SchedMark.PLAIN
        return when (event) {
            is RemindschedEvent.Schedule -> onSchedule(event)
            RemindschedEvent.Reset -> onReset()
        }
    }

    private fun onSchedule(event: RemindschedEvent.Schedule): SchedState {
        configured = true
        var invalid = false

        var h = event.hour
        var m = event.minute
        if (h < 0 || h > 23 || m < 0 || m > 59) {
            invalid = true
            h = SchedState.DEFAULT_HOUR
            m = SchedState.DEFAULT_MINUTE
        }

        var dsh = event.dndStartHour
        var dsm = event.dndStartMin
        var deh = event.dndEndHour
        var dem = event.dndEndMin
        val dndBad = dsh < 0 || dsh > 23 || dsm < 0 || dsm > 59 ||
            deh < 0 || deh > 23 || dem < 0 || dem > 59
        if (dndBad) {
            invalid = true
            dsh = 0
            dsm = 0
            deh = 0
            dem = 0
        }

        var baseMs = event.nowMs
        if (baseMs < 0) {
            invalid = true
            baseMs = 0L
        }

        if (invalid) {
            lastMark = SchedMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }

        val day = baseMs / SchedState.DAY_MS
        val tod = baseMs % SchedState.DAY_MS
        val targetTod = h * SchedState.HOUR_MS + m * SchedState.MIN_MS

        var candDay = day
        var candTod = targetTod
        var rolled = false
        if (targetTod <= tod) {
            candDay = day + 1
            rolled = true
            stats = stats.copy(rolledCount = stats.rolledCount + 1)
        }

        val start = dsh * SchedState.HOUR_MS + dsm * SchedState.MIN_MS
        val end = deh * SchedState.HOUR_MS + dem * SchedState.MIN_MS
        val closed = start == end
        val inDnd = !closed && insideWindow(candTod, start, end)

        var pushed = false
        if (inDnd) {
            val origTod = candTod
            candTod = end
            if (end <= origTod) candDay = candDay + 1
            pushed = true
            stats = stats.copy(pushedDndCount = stats.pushedDndCount + 1)
        }

        val nextMs = candDay * SchedState.DAY_MS + candTod
        val daysAhead = (candDay - day).toInt()

        lastMark = when {
            invalid -> SchedMark.INVALID
            pushed -> SchedMark.PUSHED_DND
            rolled -> SchedMark.ROLLED_DAY
            else -> SchedMark.PLAIN
        }
        state = SchedState(
            nextMs = nextMs,
            targetHour = h,
            targetMinute = m,
            daysAhead = daysAhead,
            inDnd = inDnd,
            configured = configured,
        )
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onReset(): SchedState {
        state = SchedState.Empty
        configured = false
        stage = RemindschedStage.Empty
        return state
    }

    /** 区间包裹判定：start<end 为普通区间；start>end 为跨夜区间。 */
    private fun insideWindow(t: Long, start: Long, end: Long): Boolean {
        if (start < end) return t >= start && t < end
        return t >= start || t < end
    }

    private fun deriveStage(): RemindschedStage {
        if (stats.invalidCount > 0) return RemindschedStage.Degraded
        if (!configured) return RemindschedStage.Empty
        return RemindschedStage.Ready
    }
}
