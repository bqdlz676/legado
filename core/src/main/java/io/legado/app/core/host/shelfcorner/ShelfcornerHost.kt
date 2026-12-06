package io.legado.app.core.host.shelfcorner

import io.legado.app.core.host.shelfcorner.CornerSpec
import io.legado.app.core.host.shelfcorner.CornerState
import io.legado.app.core.host.shelfcorner.ShelfcornerEvent
import io.legado.app.core.host.shelfcorner.ShelfcornerMark
import io.legado.app.core.host.shelfcorner.ShelfcornerStage
import io.legado.app.core.host.shelfcorner.ShelfcornerStats
import kotlin.math.max
import kotlin.math.min

/**
 * 书架角托状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，角部应力与加固撑
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelfWidthDp 钳到 [200, 1000]，越界计 clamped。
 * - ② bookCount < 0 钳到 0，计 clamped。
 * - ③ stress = min(1, bookCount/40 × (1 + max(0, 300 - width)/300 × 0.5))，钳到 [0, 1]。
 * - ④ stress > 0.8 时 braced=true，计 braced。
 * - ⑤ 同 width+count 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / braced）/ Empty（未设格宽）/ Failed。
 */
class ShelfcornerHost {

    private companion object {
        /** 格宽下限（判据①）。 */
        const val WIDTH_MIN = 200f

        /** 格宽上限（判据①）。 */
        const val WIDTH_MAX = 1000f

        /** 折算应力的每册书贡献（判据③）。 */
        const val COUNT_PER_STRESS = 40f

        /** 窄宽补偿基准宽度（判据③）。 */
        const val WIDTH_BASE = 300f

        /** 窄宽补偿权重（判据③）。 */
        const val WIDTH_PENALTY = 0.5f

        /** 应力归一上限（判据③）。 */
        const val STRESS_MAX = 1f

        /** 加固撑应力阈值（判据④）。 */
        const val BRACE_THRESHOLD = 0.8f
    }

    /** 当前角托快照（不可变，外部只读）。 */
    var state: CornerState = CornerState(
        spec = CornerSpec(shelfWidthDp = WIDTH_MIN, bookCount = 0),
        stress = 0f,
        braced = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcornerStage = ShelfcornerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcornerMark = ShelfcornerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcornerStats = ShelfcornerStats.Empty
        private set

    /** 格宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var widthKnown: Boolean = false

    /** 当前格宽（钳制后）。 */
    private var width: Float = WIDTH_MIN

    /** 当前书本数（钳制后）。 */
    private var count: Int = 0

    /** 上一条原始格宽；用于判据⑤幂等比对。 */
    private var lastRawWidth: Float? = null

    /** 上一条原始书本数；用于判据⑤幂等比对。 */
    private var lastRawCount: Int? = null

    /** 降级置位：发生过 clamped / braced 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcornerEvent): CornerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcornerEvent.SetWidth -> onSetWidth(event.w)
            is ShelfcornerEvent.DataReady -> onDataReady(event.count)
            ShelfcornerEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): CornerState {
        if (stage == ShelfcornerStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("格宽非有限值：$w")
            return state
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        widthKnown = true
        val idempotent = lastRawWidth != null && lastRawCount != null &&
            lastRawWidth == w && lastRawCount == count
        lastRawWidth = w
        lastRawCount = count

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcornerMark.CLAMPED
            }
            computeStress() > BRACE_THRESHOLD -> {
                degraded = true
                stats = stats.copy(bracedCount = stats.bracedCount + 1)
                lastMark = ShelfcornerMark.BRACED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfcornerMark.IDEMPOTENT
            }
            else -> lastMark = ShelfcornerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDataReady(countIn: Int): CornerState {
        if (stage == ShelfcornerStage.Failed) {
            return reject()
        }
        // 判据⑥：未设格宽时书本数动作被拒，快照保持空态。
        if (!widthKnown) {
            return reject()
        }

        val clamped = countIn < 0
        count = if (clamped) 0 else countIn
        val idempotent = lastRawWidth != null && lastRawCount != null &&
            lastRawWidth == width && lastRawCount == countIn
        lastRawWidth = width
        lastRawCount = countIn

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcornerMark.CLAMPED
            }
            computeStress() > BRACE_THRESHOLD -> {
                degraded = true
                stats = stats.copy(bracedCount = stats.bracedCount + 1)
                lastMark = ShelfcornerMark.BRACED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfcornerMark.IDEMPOTENT
            }
            else -> lastMark = ShelfcornerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CornerState {
        width = WIDTH_MIN
        count = 0
        widthKnown = false
        lastRawWidth = null
        lastRawCount = null
        degraded = false
        stage = ShelfcornerStage.Empty
        reason = null
        lastMark = ShelfcornerMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcornerStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfcornerStage.Empty
            degraded -> ShelfcornerStage.Degraded
            else -> ShelfcornerStage.Ready
        }
    }

    private fun reject(): CornerState {
        lastMark = ShelfcornerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfcornerStage.Failed
        lastMark = ShelfcornerMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): CornerState {
        val stress = computeStress()
        state = CornerState(
            spec = CornerSpec(shelfWidthDp = width, bookCount = count),
            stress = stress,
            braced = stress > BRACE_THRESHOLD,
        )
        return state
    }

    /** 应力 = min(1, 册数/40 × (1 + max(0, 300-宽)/300 × 0.5))，钳到 [0, 1]（判据③）。 */
    private fun computeStress(): Float {
        val narrowFactor = max(0f, WIDTH_BASE - width) / WIDTH_BASE * WIDTH_PENALTY
        val raw = (count.toFloat() / COUNT_PER_STRESS) * (1f + narrowFactor)
        return min(STRESS_MAX, raw.coerceIn(0f, STRESS_MAX))
    }
}
