package io.legado.app.core.host.shelfverge

import io.legado.app.core.host.shelfverge.VergeSpec
import io.legado.app.core.host.shelfverge.VergeState
import io.legado.app.core.host.shelfverge.ShelfvergeEvent
import io.legado.app.core.host.shelfverge.ShelfvergeMark
import io.legado.app.core.host.shelfverge.ShelfvergeStage
import io.legado.app.core.host.shelfverge.ShelfvergeStats
import kotlin.math.min

/**
 * 檐口滴水线状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，分离度 / 倒流公式与钳制回落规则收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① overhangMm 钳到 [10, 300]，越界计 clamped。
 * - ② cornerCount 钳到 [0, 8]，越界计 clamped。
 * - ③ shedding = min(1, 出檐/300×0.7 + 转角/8×0.3)，钳到 [0,1]。
 * - ④ overhangMm < 40mm 时 backflow = true，计 backflow。
 * - ⑤ 同一 (出檐量, 转角数) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / backflow）/ Empty（未设出檐）/ Failed。
 */
class ShelfvergeHost {

    private companion object {
        /** 出檐量下限（毫米，判据①）。 */
        const val OVERHANG_MIN = 10f

        /** 出檐量上限（毫米，判据①）。 */
        const val OVERHANG_MAX = 300f

        /** 出檐折算基准：300mm 时出檐项为 1（判据③）。 */
        const val OVERHANG_BASE = 300f

        /** 出檐项权重（判据③）。 */
        const val OVERHANG_WEIGHT = 0.7f

        /** 转角数下限（判据②）。 */
        const val CORNER_MIN = 0

        /** 转角数上限（判据②）。 */
        const val CORNER_MAX = 8

        /** 转角折算基准：8 角时转角项为 1（判据③）。 */
        const val CORNER_BASE = 8f

        /** 转角项权重（判据③）。 */
        const val CORNER_WEIGHT = 0.3f

        /** 分离度下限（判据③）。 */
        const val SHED_MIN = 0f

        /** 分离度上限（判据③）。 */
        const val SHED_MAX = 1f

        /** 倒流闸门：出檐量严格小于 40mm 才判倒流（判据④）。 */
        const val BACKFLOW_GATE = 40f
    }

    /** 当前檐口快照（不可变，外部只读）。 */
    var state: VergeState = VergeState(
        spec = VergeSpec(overhangMm = OVERHANG_MIN, cornerCount = CORNER_MIN),
        shedding = 0f,
        backflow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfvergeStage = ShelfvergeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfvergeMark = ShelfvergeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfvergeStats = ShelfvergeStats.Empty
        private set

    /** 出檐是否已设置；未设置落 Empty（判据⑥）。 */
    private var overhangSet: Boolean = false

    /** 转角是否已设置；未设前不触发倒流计数，避免空数据误报。 */
    private var cornersKnown: Boolean = false

    /** 当前归一后的出檐量（毫米）。 */
    private var overhang: Float = 0f

    /** 当前归一后的转角数。 */
    private var corners: Int = 0

    /** 当前雨幕分离度。 */
    private var shedding: Float = 0f

    /** 当前是否倒流。 */
    private var backflow: Boolean = false

    /** 降级置位：发生过 clamped / backflow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfvergeEvent): VergeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfvergeEvent.SetOverhang -> onSetOverhang(event.v)
            is ShelfvergeEvent.SetCorners -> onSetCorners(event.n)
            ShelfvergeEvent.Reset -> onReset()
        }
    }

    private fun onSetOverhang(v: Float): VergeState {
        if (stage == ShelfvergeStage.Failed) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("出檐量含非有限浮点：$v")
            return state
        }

        val clamped = v < OVERHANG_MIN || v > OVERHANG_MAX
        val overhangClamped = v.coerceIn(OVERHANG_MIN, OVERHANG_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (overhangSet && overhang == overhangClamped && corners == this.corners) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvergeMark.IDEMPOTENT
            return publish()
        }

        overhang = overhangClamped
        overhangSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (backflow) {
            degraded = true
            stats = stats.copy(backflowCount = stats.backflowCount + 1)
        }
        lastMark = when {
            clamped -> ShelfvergeMark.CLAMPED
            backflow -> ShelfvergeMark.BACKFLOW
            else -> ShelfvergeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCorners(n: Int): VergeState {
        if (stage == ShelfvergeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设出檐时转角动作被拒，快照保持空态。
        if (!overhangSet) {
            return reject()
        }

        val clamped = n < CORNER_MIN || n > CORNER_MAX
        val cornerClamped = n.coerceIn(CORNER_MIN, CORNER_MAX)
        // 判据⑤：归一后规格完全相同才幂等；转角尚未显式设过时不计幂等。
        if (cornersKnown && corners == cornerClamped && overhang == this.overhang) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvergeMark.IDEMPOTENT
            return publish()
        }

        corners = cornerClamped
        cornersKnown = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (backflow) {
            degraded = true
            stats = stats.copy(backflowCount = stats.backflowCount + 1)
        }
        lastMark = when {
            clamped -> ShelfvergeMark.CLAMPED
            backflow -> ShelfvergeMark.BACKFLOW
            else -> ShelfvergeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：分离度 = 出檐/300×0.7 + 转角/8×0.3，钳到 [0,1]；倒流 = 出檐 < 40mm（判据④）。 */
    private fun recompute() {
        val overhangPart = overhang / OVERHANG_BASE * OVERHANG_WEIGHT
        val cornerPart = corners.toFloat() / CORNER_BASE * CORNER_WEIGHT
        val raw = overhangPart + cornerPart
        shedding = min(SHED_MAX, raw.coerceIn(SHED_MIN, SHED_MAX))
        backflow = overhang < BACKFLOW_GATE
    }

    private fun onReset(): VergeState {
        overhangSet = false
        cornersKnown = false
        overhang = 0f
        corners = 0
        shedding = 0f
        backflow = false
        degraded = false
        stage = ShelfvergeStage.Empty
        reason = null
        lastMark = ShelfvergeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfvergeStage.Failed) {
            return
        }
        stage = when {
            !overhangSet -> ShelfvergeStage.Empty
            degraded -> ShelfvergeStage.Degraded
            else -> ShelfvergeStage.Ready
        }
    }

    private fun reject(): VergeState {
        lastMark = ShelfvergeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfvergeStage.Failed
        lastMark = ShelfvergeMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): VergeState {
        state = VergeState(
            spec = VergeSpec(overhangMm = overhang, cornerCount = corners),
            shedding = shedding,
            backflow = backflow,
        )
        return state
    }
}
