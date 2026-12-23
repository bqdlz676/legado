package io.legado.app.core.host.griddepth

import io.legado.app.core.host.griddepth.DepthSpec
import io.legado.app.core.host.griddepth.DepthSnapshot
import io.legado.app.core.host.griddepth.GriddepthEvent
import io.legado.app.core.host.griddepth.GriddepthMark
import io.legado.app.core.host.griddepth.GriddepthStage
import io.legado.app.core.host.griddepth.GriddepthStats
import kotlin.math.min

/**
 * 压深纸厚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 凸起推导与压穿判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，时间戳由调用方入参带入）。
 *
 * 迁移要点（对应派单判据）：
 * - ③ raised = min(压深, 剩余纸厚)；depth > paper×3/5 计压穿；建议压深 = paper×3/5。
 * - ⑤ 整除前先判零，paper ≤ 0 落 Failed，不做除零兜底。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed，全程无 null 兜底。
 */
class GriddepthHost {

    companion object {
        /** 压穿阈值分子：纸厚的五分之三（判据③）。 */
        const val PIERCE_NUM = 3

        /** 压穿阈值分母。 */
        const val PIERCE_DENOM = 5

        /** 建议压深下限（整数单位）。 */
        const val SUGGEST_FLOOR = 1

        /** 失败原因：压深为负。 */
        const val REASON_DEPTH_NEGATIVE = "grid.depth.depth_negative"

        /** 失败原因：纸厚非法。 */
        const val REASON_PAPER_ILLEGAL = "grid.depth.paper_illegal"

        /** 失败原因：压深穿透整张纸。 */
        const val REASON_BREAKTHROUGH = "grid.depth.breakthrough"
    }

    /** 当前压印快照（不可变，外部只读）。 */
    var state: DepthSnapshot = DepthSnapshot(0, 0, 0, false, SUGGEST_FLOOR)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GriddepthStage = GriddepthStage.Empty
        private set

    /** 失败原因键；常规态为空串，不用 null 占位。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GriddepthMark = GriddepthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GriddepthStats = GriddepthStats.Empty
        private set

    /** 压深是否已设置；未设置落 Empty（判据⑥）。 */
    private var depthSet: Boolean = false

    /** 纸厚是否已设置。 */
    private var paperSet: Boolean = false

    /** 当前压深。 */
    private var depth: Int = 0

    /** 当前纸厚。 */
    private var paper: Int = 0

    /** 降级置位：发生过压穿告警即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GriddepthEvent): DepthSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GriddepthEvent.SetDepth -> onSetDepth(event.depth)
            is GriddepthEvent.SetPaper -> onSetPaper(event.paper)
            GriddepthEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(d: Int): DepthSnapshot {
        if (stage == GriddepthStage.Failed) {
            return reject()
        }
        if (d < 0) {
            enterFailed(REASON_DEPTH_NEGATIVE)
            return publish()
        }
        depth = d
        depthSet = true
        recompute()
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    private fun onSetPaper(p: Int): DepthSnapshot {
        if (stage == GriddepthStage.Failed) {
            return reject()
        }
        if (p <= 0) {
            enterFailed(REASON_PAPER_ILLEGAL)
            return publish()
        }
        paper = p
        paperSet = true
        recompute()
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    /** 整除守卫：除数为零返回 0，绝不触发除零异常（判据⑤）。 */
    private fun guardDivide(dividend: Int, divisor: Int): Int {
        if (divisor == 0) {
            return 0
        }
        return dividend / divisor
    }

    /** 由当前压深与纸厚推导凸起、压穿与建议压深（判据③）。 */
    private fun computeDepth(): DepthSnapshot {
        val threshold = guardDivide(paper * PIERCE_NUM, PIERCE_DENOM)
        val remaining = paper - depth
        val raised = if (remaining > 0) min(depth, remaining) else 0
        val pierced = depth > threshold
        val suggested = if (threshold < SUGGEST_FLOOR) SUGGEST_FLOOR else threshold
        return DepthSnapshot(raised, remaining, threshold, pierced, suggested)
    }

    private fun recompute() {
        if (!depthSet || !paperSet) {
            stage = GriddepthStage.Empty
            reason = ""
            lastMark = GriddepthMark.PLAIN
            return
        }
        val snapshot = computeDepth()
        state = snapshot
        when {
            depth > paper -> enterFailed(REASON_BREAKTHROUGH)
            snapshot.pierced -> {
                degraded = true
                stats = stats.copy(piercedCount = stats.piercedCount + 1)
                lastMark = GriddepthMark.PIERCED
                refreshStage()
            }
            else -> {
                lastMark = GriddepthMark.PLAIN
                if (!degraded) {
                    stats = stats.copy(safeCount = stats.safeCount + 1)
                }
                refreshStage()
            }
        }
    }

    private fun refreshStage() {
        if (stage == GriddepthStage.Failed) {
            return
        }
        stage = when {
            !depthSet || !paperSet -> GriddepthStage.Empty
            degraded -> GriddepthStage.Degraded
            else -> GriddepthStage.Ready
        }
    }

    private fun enterFailed(reasonKey: String) {
        stage = GriddepthStage.Failed
        reason = reasonKey
        lastMark = GriddepthMark.REJECTED
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun reject(): DepthSnapshot {
        lastMark = GriddepthMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun onReset(): DepthSnapshot {
        depthSet = false
        paperSet = false
        depth = 0
        paper = 0
        degraded = false
        stage = GriddepthStage.Empty
        reason = ""
        lastMark = GriddepthMark.PLAIN
        state = DepthSnapshot(0, 0, 0, false, SUGGEST_FLOOR)
        return publish()
    }

    private fun publish(): DepthSnapshot = state

    /** 当前规格只读视图，供壳层回显压深与纸厚。 */
    fun spec(): DepthSpec = DepthSpec(depth, paper)
}
