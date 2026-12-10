package io.legado.app.core.host.bindingthread

import io.legado.app.core.host.bindingthread.BindingThreadEvent
import io.legado.app.core.host.bindingthread.BindingThreadMark
import io.legado.app.core.host.bindingthread.BindingThreadStage
import io.legado.app.core.host.bindingthread.BindingThreadStats
import io.legado.app.core.host.bindingthread.Hole
import io.legado.app.core.host.bindingthread.ThreadState

/**
 * 线装书脊状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① holes 按 y 升序稳定排序；y 不在 [0,1] 的孔丢弃计 dropped。
 * - ② 有效孔少于 3 个视为无法缝制，stitched 恒 0 计 tooFew。
 * - ③ tension 钳到 [0,1]，越界计 clamped。
 * - ④ Pull 在无孔或 tooFew 时被拒计 rejected。
 * - ⑤ Stitch 每调用一次 stitched+1，但不超过 holes.size，超限计 noop。
 * - ⑥ 四态 Ready / Degraded（有 dropped / clamped / tooFew）/ Empty（无孔）/ Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class BindingThreadHost {

    private companion object {
        /** 可缝制最少孔数（判据②）。 */
        const val MIN_HOLES = 3

        /** 孔位 y 与张力共用的归一区间下限（判据①③）。 */
        const val RANGE_MIN = 0f

        /** 孔位 y 与张力共用的归一区间上限。 */
        const val RANGE_MAX = 1f
    }

    /** 当前缝线快照（不可变，外部只读）。 */
    var state: ThreadState = ThreadState(holes = emptyList(), tension = 0f, stitched = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BindingThreadStage = BindingThreadStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BindingThreadMark = BindingThreadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BindingThreadStats = BindingThreadStats.Empty
        private set

    /** 当前有效孔位（归一排序后）。 */
    private var holes: List<Hole> = emptyList()

    /** 当前张力。 */
    private var tension: Float = 0f

    /** 当前已缝孔数。 */
    private var stitched: Int = 0

    /** 降级置位：发生过 dropped / clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 当前批次是否不足三孔（判据②）。 */
    private var tooFew: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，迁移口径只此一处。 */
    fun dispatch(event: BindingThreadEvent): ThreadState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BindingThreadEvent.DataReady -> onDataReady(event.holes)
            is BindingThreadEvent.Pull -> onPull(event.delta)
            is BindingThreadEvent.Stitch -> onStitch()
            is BindingThreadEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: List<Hole>): ThreadState {
        if (stage == BindingThreadStage.Failed) {
            return reject()
        }
        val nonFinite = raw.any { it.y.isNaN() || it.y.isInfinite() }
        if (nonFinite) {
            fail("孔位 y 含非有限浮点值：$raw")
            return publish()
        }

        val kept = raw.filter { it.y in RANGE_MIN..RANGE_MAX }
        val dropped = raw.size - kept.size
        val sorted = kept.sortedBy { it.y }

        holes = sorted
        tooFew = sorted.size < MIN_HOLES
        stitched = 0

        if (dropped > 0) {
            degraded = true
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        if (tooFew) {
            stats = stats.copy(tooFewCount = stats.tooFewCount + 1)
        }
        lastMark = when {
            tooFew -> BindingThreadMark.TOO_FEW
            dropped > 0 -> BindingThreadMark.DROPPED
            else -> BindingThreadMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onPull(delta: Float): ThreadState {
        if (stage == BindingThreadStage.Failed) {
            return reject()
        }
        if (holes.isEmpty() || tooFew) {
            return reject()
        }
        if (delta.isNaN() || delta.isInfinite()) {
            fail("拉线增量为非有限浮点值：$delta")
            return publish()
        }

        val rawTension = tension + delta
        val clamped = rawTension < RANGE_MIN || rawTension > RANGE_MAX
        tension = rawTension.coerceIn(RANGE_MIN, RANGE_MAX)

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = BindingThreadMark.CLAMPED
        } else {
            lastMark = BindingThreadMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onStitch(): ThreadState {
        if (stage == BindingThreadStage.Failed) {
            return reject()
        }
        if (holes.isEmpty() || tooFew || stitched >= holes.size) {
            stats = stats.copy(noopCount = stats.noopCount + 1)
            lastMark = BindingThreadMark.NOOP
            return publish()
        }
        stitched += 1
        lastMark = BindingThreadMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ThreadState {
        holes = emptyList()
        tension = 0f
        stitched = 0
        degraded = false
        tooFew = false
        stage = BindingThreadStage.Empty
        reason = null
        lastMark = BindingThreadMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == BindingThreadStage.Failed) {
            return
        }
        stage = when {
            holes.isEmpty() -> BindingThreadStage.Empty
            degraded || tooFew -> BindingThreadStage.Degraded
            else -> BindingThreadStage.Ready
        }
    }

    private fun reject(): ThreadState {
        lastMark = BindingThreadMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BindingThreadStage.Failed
        lastMark = BindingThreadMark.REJECTED
    }

    private fun publish(): ThreadState {
        state = ThreadState(holes = holes, tension = tension, stitched = stitched)
        return state
    }
}
