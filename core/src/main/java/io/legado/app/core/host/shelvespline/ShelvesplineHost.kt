package io.legado.app.core.host.shelvespline

import io.legado.app.core.host.shelvespline.ShelvesplineEvent
import io.legado.app.core.host.shelvespline.ShelvesplineMark
import io.legado.app.core.host.shelvespline.ShelvesplineStage
import io.legado.app.core.host.shelvespline.ShelvesplineStats
import io.legado.app.core.host.shelvespline.SplineSpec
import io.legado.app.core.host.shelvespline.SplineState
import kotlin.math.min

/**
 * 书架花键状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，键槽数 / 键宽钳制、
 * 平稳度折算与打滑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① splineCount 钳到 [2, 16]，越界计 clamped。
 * - ② keyWidthMm 钳到 [2, 20]，越界计 clamped。
 * - ③ smoothness = min(1, splineCount/16 × 0.5 + keyWidthMm/20 × 0.5)，钳到 [0, 1]。
 * - ④ keyWidthMm < 5 时 slipping=true，计 slipping。
 * - ⑤ 同槽数同键宽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / slipping）/ Empty（未设键槽）/ Failed。
 */
class ShelvesplineHost {

    private companion object {
        /** 键槽数下限（判据①）。 */
        const val COUNT_MIN = 2

        /** 键槽数上限（判据①）。 */
        const val COUNT_MAX = 16

        /** 键宽下限（判据②）。 */
        const val WIDTH_MIN = 2f

        /** 键宽上限（判据②）。 */
        const val WIDTH_MAX = 20f

        /** 键槽数折算基准：16 槽时槽数比为 1（判据③）。 */
        const val COUNT_DIV = 16f

        /** 键宽折算基准：20mm 时键宽比为 1（判据③）。 */
        const val WIDTH_DIV = 20f

        /** 键槽数折算权重（判据③）。 */
        const val COUNT_WEIGHT = 0.5f

        /** 键宽折算权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.5f

        /** 平稳度下限（判据③）。 */
        const val SMOOTH_MIN = 0f

        /** 平稳度上限（判据③）。 */
        const val SMOOTH_MAX = 1f

        /** 打滑阈值：键宽严格小于该值判打滑（判据④）。 */
        const val SLIP_GATE = 5f
    }

    /** 当前花键快照（不可变，外部只读）。 */
    var state: SplineState = SplineState(
        spec = SplineSpec(splineCount = 0, keyWidthMm = 0f),
        smoothness = 0f,
        slipping = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelvesplineStage = ShelvesplineStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelvesplineMark = ShelvesplineMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelvesplineStats = ShelvesplineStats.Empty
        private set

    /** 当前键槽数（已钳制）。 */
    private var splineCount: Int = 0

    /** 当前键宽（已钳制）。 */
    private var keyWidthMm: Float = 0f

    /** 是否已设键槽数（判据⑥ Empty 口径）。 */
    private var countKnown: Boolean = false

    /** 键宽是否已上报；打滑判定需两维齐套（判据④）。 */
    private var widthSet: Boolean = false

    /** 当前打滑标记（快照回读）。 */
    private var slipping: Boolean = false

    /** 当前平稳度（快照回读）。 */
    private var smoothness: Float = 0f

    /** 上一条原始键槽数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 上一条原始键宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 降级置位：发生过 clamped / slipping 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelvesplineEvent): SplineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelvesplineEvent.SetCount -> onSetCount(event.n)
            is ShelvesplineEvent.SetWidth -> onSetWidth(event.w)
            ShelvesplineEvent.Reset -> onReset()
        }
    }

    private fun onSetCount(n: Int): SplineState {
        if (stage == ShelvesplineStage.Failed) {
            return reject()
        }
        countKnown = true

        // 判据⑤：连续同槽数同键宽幂等，早退不改状态，避免重复累加打滑 / 钳制计数。
        val idempotent = rawCount != null && rawCount == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelvesplineMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COUNT_MIN || n > COUNT_MAX
        splineCount = n.coerceIn(COUNT_MIN, COUNT_MAX)
        rawCount = n

        recomputeSmoothness()
        // 判据④：次维未上报时不据默认零值判打滑；齐套后按 false→true 跃迁落账一次。
        val wasSlipping = slipping
        val slippingNow = widthSet && keyWidthMm < SLIP_GATE
        slipping = slippingNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelvesplineMark.CLAMPED
            }
            slippingNow -> {
                degraded = true
                if (!wasSlipping) {
                    stats = stats.copy(slippingCount = stats.slippingCount + 1)
                }
                lastMark = ShelvesplineMark.SLIPPING
            }
            else -> lastMark = ShelvesplineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWidth(w: Float): SplineState {
        if (stage == ShelvesplineStage.Failed) {
            return reject()
        }
        // 判据⑥：未设键槽数时键宽上报被拒，快照保持 Empty。
        if (!countKnown) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("键宽非有限值：$w")
            return state
        }

        // 判据⑤：连续同键宽同槽数幂等，早退不改状态。
        val idempotent = rawWidth != null && rawWidth == w
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelvesplineMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        keyWidthMm = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = w
        widthSet = true

        recomputeSmoothness()
        val wasSlipping = slipping
        val slippingNow = keyWidthMm < SLIP_GATE
        slipping = slippingNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelvesplineMark.CLAMPED
            }
            slippingNow -> {
                degraded = true
                if (!wasSlipping) {
                    stats = stats.copy(slippingCount = stats.slippingCount + 1)
                }
                lastMark = ShelvesplineMark.SLIPPING
            }
            else -> lastMark = ShelvesplineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SplineState {
        splineCount = 0
        keyWidthMm = 0f
        countKnown = false
        widthSet = false
        slipping = false
        smoothness = 0f
        rawCount = null
        rawWidth = null
        degraded = false
        stage = ShelvesplineStage.Empty
        reason = null
        lastMark = ShelvesplineMark.PLAIN
        return publish()
    }

    /** 判据③：平稳度 = min(1, 槽数/16×0.5 + 键宽/20×0.5)，再钳到 [0, 1]。 */
    private fun recomputeSmoothness() {
        val countPart = splineCount.toFloat() / COUNT_DIV * COUNT_WEIGHT
        val widthPart = keyWidthMm / WIDTH_DIV * WIDTH_WEIGHT
        val rawValue = countPart + widthPart
        smoothness = min(1f, rawValue).coerceIn(SMOOTH_MIN, SMOOTH_MAX)
    }

    private fun refreshStage() {
        if (stage == ShelvesplineStage.Failed) {
            return
        }
        stage = when {
            !countKnown -> ShelvesplineStage.Empty
            degraded -> ShelvesplineStage.Degraded
            else -> ShelvesplineStage.Ready
        }
    }

    private fun reject(): SplineState {
        lastMark = ShelvesplineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelvesplineStage.Failed
        lastMark = ShelvesplineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): SplineState {
        state = SplineState(
            spec = SplineSpec(splineCount = splineCount, keyWidthMm = keyWidthMm),
            smoothness = smoothness,
            slipping = slipping,
        )
        return state
    }
}
