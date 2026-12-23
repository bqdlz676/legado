package io.legado.app.core.host.mandashlift

import io.legado.app.core.host.mandashlift.DashliftEvent
import io.legado.app.core.host.mandashlift.DashliftMark
import io.legado.app.core.host.mandashlift.DashliftStage
import io.legado.app.core.host.mandashlift.DashliftState
import io.legado.app.core.host.mandashlift.DashliftStats

/**
 * 抬笔分段规划器（纯 JVM 整数，可单测）。
 *
 * 职责：接收 [DashliftEvent]，按本包冻结的规则产出下一个 [DashliftState] 与显式
 * [DashliftStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟，nowMs 由入参带入。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：liftCount / totalLength 为负，判 Failed，计 rejected；
 * - 判据②：totalLength 为零落 Empty，不算降级；
 * - 判据③：segmentCount = liftCount + 1；avgSegment = totalLength / segmentCount，
 *   段数至少为 1，除法先判零在此成立；
 * - 判据④：平均段长 < 目标下限记过碎（fragmented）；
 * - 判据⑤：目标段数 = totalLength / 目标段长（不足一段记 1 段）；建议抬笔数 = 目标段数 − 1，
 *   下限钳到 0；
 * - 判据⑥：Ready 段长充裕；Degraded 过碎；Empty 未规划 / 总长为零；Failed 非法参数。
 */
class DashliftHost {

    private companion object {
        /** 单段目标长度下限（整数像素）：平均段长低于此值记过碎。 */
        const val TARGET_SEGMENT: Int = 6
    }

    /** 当前规划快照（不可变，外部只读）。 */
    var state: DashliftState = DashliftState(
        liftCount = 0,
        totalLength = 0,
        segmentCount = 0,
        avgSegment = 0,
        fragmented = false,
        suggestedLifts = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: DashliftStage = DashliftStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DashliftMark = DashliftMark.PLAIN
        private set

    /** 失败原因文案键；空串表示无失败。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DashliftStats = DashliftStats.Empty
        private set

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: DashliftEvent): DashliftState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DashliftEvent.Plan -> onPlan(event.liftCount, event.totalLength, event.nowMs)
            is DashliftEvent.Reset -> onReset()
        }
    }

    private fun onPlan(liftCount: Int, totalLength: Int, nowMs: Long): DashliftState {
        if (stage == DashliftStage.Failed) return reject()

        // 判据①：参数为负，判 Failed。
        if (liftCount < 0 || totalLength < 0) {
            fail("抬笔次数或总长为负：lift=$liftCount total=$totalLength")
            return publish(nowMs)
        }

        // 判据②：总长为零落 Empty，不算降级。
        if (totalLength == 0) {
            state = DashliftState(
                liftCount = liftCount,
                totalLength = 0,
                segmentCount = 0,
                avgSegment = 0,
                fragmented = false,
                suggestedLifts = 0,
                nowMs = nowMs,
            )
            stage = DashliftStage.Empty
            lastMark = DashliftMark.PLAIN
            reason = ""
            stats = stats.copy(planCount = stats.planCount + 1)
            return state
        }

        // 判据③：段数 = 抬笔数 + 1，至少 1 段；整数除法安全。
        val segmentCount = liftCount + 1
        val avgSegment = totalLength / segmentCount

        // 判据④：低于目标下限记过碎。
        val fragmented = avgSegment < TARGET_SEGMENT

        // 判据⑤：总长不足一段时目标段数记 1；建议抬笔数下限钳到 0。
        val targetSegments = if (totalLength < TARGET_SEGMENT) 1 else totalLength / TARGET_SEGMENT
        val suggestedLifts = targetSegments - 1
        val clampedLifts = if (suggestedLifts > 0) suggestedLifts else 0

        state = DashliftState(
            liftCount = liftCount,
            totalLength = totalLength,
            segmentCount = segmentCount,
            avgSegment = avgSegment,
            fragmented = fragmented,
            suggestedLifts = clampedLifts,
            nowMs = nowMs,
        )
        stage = if (fragmented) DashliftStage.Degraded else DashliftStage.Ready
        lastMark = if (fragmented) DashliftMark.FRAGMENTED else DashliftMark.PLAIN
        reason = ""
        stats = stats.copy(
            planCount = stats.planCount + 1,
            fragmentedCount = stats.fragmentedCount + if (fragmented) 1 else 0,
        )
        return state
    }

    private fun onReset(): DashliftState {
        state = DashliftState(
            liftCount = 0,
            totalLength = 0,
            segmentCount = 0,
            avgSegment = 0,
            fragmented = false,
            suggestedLifts = 0,
            nowMs = 0L,
        )
        stage = DashliftStage.Empty
        reason = ""
        lastMark = DashliftMark.PLAIN
        return state
    }

    private fun reject(): DashliftState {
        lastMark = DashliftMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(cause: String) {
        reason = cause
        stage = DashliftStage.Failed
        lastMark = DashliftMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): DashliftState {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
