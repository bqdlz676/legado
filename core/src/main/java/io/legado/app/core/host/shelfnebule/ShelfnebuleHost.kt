package io.legado.app.core.host.shelfnebule

import io.legado.app.core.host.shelfnebule.NebuleSpec
import io.legado.app.core.host.shelfnebule.NebuleState
import io.legado.app.core.host.shelfnebule.ShelfnebuleEvent
import io.legado.app.core.host.shelfnebule.ShelfnebuleMark
import io.legado.app.core.host.shelfnebule.ShelfnebuleStage
import io.legado.app.core.host.shelfnebule.ShelfnebuleStats
import kotlin.math.min

/**
 * 波形线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，波齿 / 波深钳制、
 * 起伏折算与呆板判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① toothCount 钳到 [6, 60]，越界计 clamped。
 * - ② waveDepthMm 钳到 [0, 12]，越界计 clamped。
 * - ③ undulation = min(1, 齿/60×0.5 + 深/12×0.5)，钳到 [0, 1]。
 * - ④ waveDepthMm < 2 时 dull=true，计 dull。
 * - ⑤ 同齿同深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dull）/ Empty（未设波齿）/ Failed。
 */
class ShelfnebuleHost {

    private companion object {
        /** 波齿数下限（判据①）。 */
        const val TOOTH_MIN = 6

        /** 波齿数上限（判据①）。 */
        const val TOOTH_MAX = 60

        /** 波齿折算基准：60 齿时波齿项为 1（判据③）。 */
        const val TOOTH_BASE = 60f

        /** 波齿项权重（判据③）。 */
        const val TOOTH_WEIGHT = 0.5f

        /** 波深下限（判据②）。 */
        const val DEPTH_MIN = 0f

        /** 波深上限（判据②）。 */
        const val DEPTH_MAX = 12f

        /** 波深折算基准：12 毫米时波深项为 1（判据③）。 */
        const val DEPTH_BASE = 12f

        /** 波深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.5f

        /** 起伏归一下限（判据③）。 */
        const val UND_MIN = 0f

        /** 起伏归一上限（判据③）。 */
        const val UND_MAX = 1f

        /** 呆板闸门：波深小于 2 毫米判呆板（判据④）。 */
        const val DULL_GATE = 2f
    }

    /** 当前波形线快照（不可变，外部只读）。 */
    var state: NebuleState = NebuleState(
        spec = NebuleSpec(toothCount = TOOTH_MIN, waveDepthMm = DEPTH_MIN),
        undulation = 0f,
        dull = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfnebuleStage = ShelfnebuleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfnebuleMark = ShelfnebuleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfnebuleStats = ShelfnebuleStats.Empty
        private set

    /** 当前波齿数（已钳制）。 */
    private var teeth: Int = TOOTH_MIN

    /** 当前波深（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 是否已设波齿（判据⑥ Empty 口径）。 */
    private var teethKnown: Boolean = false

    /** 是否已设波深；未设前不触发呆板标记，避免空数据误报。 */
    private var depthKnown: Boolean = false

    /** 当前呆板标记（快照回读）。 */
    private var dull: Boolean = false

    /** 当前线脚起伏度（快照回读）。 */
    private var undulation: Float = 0f

    /** 上一条原始波齿数；用于判据⑤幂等比对。 */
    private var rawTeeth: Int? = null

    /** 上一条原始波深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / dull 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfnebuleEvent): NebuleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfnebuleEvent.SetTeeth -> onSetTeeth(event.n)
            is ShelfnebuleEvent.SetDepth -> onSetDepth(event.v)
            ShelfnebuleEvent.Reset -> onReset()
        }
    }

    private fun onSetTeeth(n: Int): NebuleState {
        if (stage == ShelfnebuleStage.Failed) {
            return reject()
        }
        teethKnown = true

        // 判据⑤：连续同齿同深幂等，早退不改状态，避免重复累加呆板 / 钳制计数。
        val idempotent = rawTeeth != null && rawTeeth == n && rawDepth != null && rawDepth == depth
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfnebuleMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TOOTH_MIN || n > TOOTH_MAX
        teeth = n.coerceIn(TOOTH_MIN, TOOTH_MAX)
        rawTeeth = n
        rawDepth = depth

        recomputeUndulation()
        // 呆板由波深闸门判定；波齿事件只回读快照标记，不重复累计呆板计数，避免同态双计。
        dull = depthKnown && depth < DULL_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfnebuleMark.CLAMPED
        } else {
            lastMark = ShelfnebuleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(v: Float): NebuleState {
        if (stage == ShelfnebuleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设波齿时波深上报被拒，快照保持 Empty。
        if (!teethKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("波深非有限值：$v")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同深同齿幂等，早退不改状态。
        val idempotent = rawTeeth != null && rawDepth != null && rawDepth == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfnebuleMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = v

        recomputeUndulation()
        dull = depth < DULL_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfnebuleMark.CLAMPED
        } else if (dull) {
            degraded = true
            stats = stats.copy(dullCount = stats.dullCount + 1)
            lastMark = ShelfnebuleMark.DULL
        } else {
            lastMark = ShelfnebuleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：起伏 = min(1, 齿/60×0.5 + 深/12×0.5)，再钳到 [0, 1]。 */
    private fun recomputeUndulation() {
        val toothPart = teeth.toFloat() / TOOTH_BASE * TOOTH_WEIGHT
        val depthPart = depth / DEPTH_BASE * DEPTH_WEIGHT
        val rawUndulation = toothPart + depthPart
        undulation = min(UND_MAX, rawUndulation.coerceIn(UND_MIN, UND_MAX))
    }

    private fun onReset(): NebuleState {
        teeth = TOOTH_MIN
        depth = DEPTH_MIN
        teethKnown = false
        depthKnown = false
        dull = false
        undulation = 0f
        rawTeeth = null
        rawDepth = null
        degraded = false
        stage = ShelfnebuleStage.Empty
        reason = null
        lastMark = ShelfnebuleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfnebuleStage.Failed) {
            return
        }
        stage = when {
            !teethKnown -> ShelfnebuleStage.Empty
            degraded -> ShelfnebuleStage.Degraded
            else -> ShelfnebuleStage.Ready
        }
    }

    private fun reject(): NebuleState {
        lastMark = ShelfnebuleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfnebuleStage.Failed
        lastMark = ShelfnebuleMark.INVALID
    }

    private fun publish(): NebuleState {
        state = NebuleState(
            spec = NebuleSpec(toothCount = teeth, waveDepthMm = depth),
            undulation = undulation,
            dull = dull,
        )
        return state
    }
}
