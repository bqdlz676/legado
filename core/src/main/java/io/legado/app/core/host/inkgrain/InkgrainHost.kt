package io.legado.app.core.host.inkgrain

import io.legado.app.core.host.inkgrain.GrainSpec
import io.legado.app.core.host.inkgrain.GrainState
import io.legado.app.core.host.inkgrain.InkgrainEvent
import io.legado.app.core.host.inkgrain.InkgrainMark
import io.legado.app.core.host.inkgrain.InkgrainStage
import io.legado.app.core.host.inkgrain.InkgrainStats

/**
 * 墨纹粒状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，颗粒粗细 /
 * 晕散公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① inkLoad 钳到 [0,1]，越界计 clamped。
 * - ② paperGrain 钳到 [0,1]，越界计 clamped。
 * - ③ grainSize = 1 + 墨量×2.5 + 纸纹×1.5，钳到 [1,5]。
 * - ④ inkLoad > 0.85 且 paperGrain > 0.6 时 blooming = true，计 blooming。
 * - ⑤ 同一 (inkLoad, paperGrain) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / blooming）/ Empty（未设墨量）/ Failed。
 */
class InkgrainHost {

    private companion object {
        /** 墨量下限（判据①）。 */
        const val INK_MIN = 0f

        /** 墨量上限（判据①）。 */
        const val INK_MAX = 1f

        /** 纸纹下限（判据②）。 */
        const val PAPER_MIN = 0f

        /** 纸纹上限（判据②）。 */
        const val PAPER_MAX = 1f

        /** 颗粒粗细基数（判据③）。 */
        const val GRAIN_BASE = 1f

        /** 墨量对颗粒粗细的增长系数（判据③）。 */
        const val INK_FACTOR = 2.5f

        /** 纸纹对颗粒粗细的增长系数（判据③）。 */
        const val PAPER_FACTOR = 1.5f

        /** 颗粒粗细下限（判据③）。 */
        const val GRAIN_MIN = 1f

        /** 颗粒粗细上限（判据③）。 */
        const val GRAIN_MAX = 5f

        /** 晕散触发墨量阈值（判据④）。 */
        const val BLOOM_INK = 0.85f

        /** 晕散触发纸纹阈值（判据④）。 */
        const val BLOOM_PAPER = 0.6f
    }

    /** 当前墨纹粒快照（不可变，外部只读）。 */
    var state: GrainState = GrainState(
        spec = GrainSpec(inkLoad = 0f, paperGrain = 0f),
        grainSize = 0f,
        blooming = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkgrainStage = InkgrainStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkgrainMark = InkgrainMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkgrainStats = InkgrainStats.Empty
        private set

    /** 墨量是否已设置；未设置落 Empty（判据⑥）。 */
    private var inkSet: Boolean = false

    /** 当前归一后的墨量。 */
    private var inkLoad: Float = 0f

    /** 当前归一后的纸纹密度。 */
    private var paperGrain: Float = 0f

    /** 上一条原始墨量；幂等按原始入参比对（判据⑤）。 */
    private var rawInk: Float? = null

    /** 上一条原始纸纹；幂等按原始入参比对（判据⑤）。 */
    private var rawPaper: Float? = null

    /** 当前颗粒粗细。 */
    private var grainSize: Float = 0f

    /** 当前是否晕散。 */
    private var blooming: Boolean = false

    /** 降级置位：发生过 clamped / blooming 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkgrainEvent): GrainState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkgrainEvent.SetInk -> onSetInk(event.v)
            is InkgrainEvent.SetPaper -> onSetPaper(event.v)
            InkgrainEvent.Reset -> onReset()
        }
    }

    private fun onSetInk(v: Float): GrainState {
        if (stage == InkgrainStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("墨量含非有限浮点：$v")
            return state
        }

        val clamped = v < INK_MIN || v > INK_MAX
        val ink = v.coerceIn(INK_MIN, INK_MAX)
        // 判据⑤：同墨量同纸纹重复提交幂等，按原始入参比对，钳后同值不算幂等。
        if (rawInk != null && rawInk == v && rawPaper != null) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkgrainMark.IDEMPOTENT
            return publish()
        }

        inkLoad = ink
        rawInk = v
        inkSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blooming) {
            degraded = true
            stats = stats.copy(bloomingCount = stats.bloomingCount + 1)
        }
        lastMark = when {
            clamped -> InkgrainMark.CLAMPED
            blooming -> InkgrainMark.BLOOMING
            else -> InkgrainMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPaper(v: Float): GrainState {
        if (stage == InkgrainStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("纸纹含非有限浮点：$v")
            return state
        }

        val clamped = v < PAPER_MIN || v > PAPER_MAX
        val paper = v.coerceIn(PAPER_MIN, PAPER_MAX)
        // 判据⑤：同纸纹同墨量重复提交幂等，按原始入参比对，钳后同值不算幂等。
        if (rawPaper != null && rawPaper == v && rawInk != null) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkgrainMark.IDEMPOTENT
            return publish()
        }

        paperGrain = paper
        rawPaper = v
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blooming) {
            degraded = true
            stats = stats.copy(bloomingCount = stats.bloomingCount + 1)
        }
        lastMark = when {
            clamped -> InkgrainMark.CLAMPED
            blooming -> InkgrainMark.BLOOMING
            else -> InkgrainMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 颗粒粗细 = 1 + 墨量×2.5 + 纸纹×1.5（钳到 [1,5]）；晕散 = 墨量 >0.85 且纸纹 >0.6（判据③④）。 */
    private fun recompute() {
        grainSize = (GRAIN_BASE + inkLoad * INK_FACTOR + paperGrain * PAPER_FACTOR)
            .coerceIn(GRAIN_MIN, GRAIN_MAX)
        blooming = inkLoad > BLOOM_INK && paperGrain > BLOOM_PAPER
    }

    private fun onReset(): GrainState {
        inkSet = false
        inkLoad = 0f
        paperGrain = 0f
        rawInk = null
        rawPaper = null
        grainSize = 0f
        blooming = false
        degraded = false
        stage = InkgrainStage.Empty
        reason = null
        lastMark = InkgrainMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkgrainStage.Failed) {
            return
        }
        stage = when {
            !inkSet -> InkgrainStage.Empty
            degraded -> InkgrainStage.Degraded
            else -> InkgrainStage.Ready
        }
    }

    private fun reject(): GrainState {
        lastMark = InkgrainMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkgrainStage.Failed
        lastMark = InkgrainMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): GrainState {
        state = GrainState(
            spec = GrainSpec(inkLoad = inkLoad, paperGrain = paperGrain),
            grainSize = grainSize,
            blooming = blooming,
        )
        return state
    }
}
