package io.legado.app.core.host.readingcloister

import io.legado.app.core.host.readingcloister.CloisterSpec
import io.legado.app.core.host.readingcloister.CloisterState
import io.legado.app.core.host.readingcloister.ReadingcloisterEvent
import io.legado.app.core.host.readingcloister.ReadingcloisterMark
import io.legado.app.core.host.readingcloister.ReadingcloisterStage
import io.legado.app.core.host.readingcloister.ReadingcloisterStats
import kotlin.math.min

/**
 * 阅读回廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，静谧度折算与
 * 嘈杂判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① corridorWidthDp 钳到 [600,2400] dp，越界计 clamped。
 * - ② pillarGapDp 钳到 [200,1200] dp，越界计 clamped。
 * - ③ quietness = min(1, (1 - 柱距/1200) × 0.6 + 廊宽/2400 × 0.4)，钳到 [0,1]。
 * - ④ quietness < 0.35 时 noisy = true，计 noisy。
 * - ⑤ 同一 (corridorWidthDp, pillarGapDp) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / noisy）/ Empty（未设廊宽）/ Failed。
 */
class ReadingcloisterHost {

    private companion object {
        /** 廊宽下限（dp，判据①）。 */
        const val WIDTH_MIN = 600f

        /** 廊宽上限（dp，判据①）。 */
        const val WIDTH_MAX = 2400f

        /** 柱距下限（dp，判据②）。 */
        const val GAP_MIN = 200f

        /** 柱距上限（dp，判据②）。 */
        const val GAP_MAX = 1200f

        /** 廊宽满档折算分母（判据③）。 */
        const val WIDTH_FULL = 2400f

        /** 柱距满档折算分母（判据③）。 */
        const val GAP_FULL = 1200f

        /** 柱距在静谧度中的权重（判据③）。 */
        const val GAP_WEIGHT = 0.6f

        /** 廊宽在静谧度中的权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.4f

        /** 静谧度下限（判据③）。 */
        const val QUIET_MIN = 0f

        /** 静谧度上限（判据③）。 */
        const val QUIET_MAX = 1f

        /** 嘈杂触发静谧阈值（判据④）：严格小于才嘈杂。 */
        const val NOISY_THRESHOLD = 0.35f
    }

    /** 当前阅读回廊快照（不可变，外部只读）。 */
    var state: CloisterState = CloisterState(
        spec = CloisterSpec(corridorWidthDp = 0f, pillarGapDp = 0f),
        quietness = 0f,
        noisy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcloisterStage = ReadingcloisterStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcloisterMark = ReadingcloisterMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcloisterStats = ReadingcloisterStats.Empty
        private set

    /** 廊宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var widthSet: Boolean = false

    /** 当前归一后的廊宽（dp）。 */
    private var corridorWidthDp: Float = 0f

    /** 当前归一后的柱距（dp）。 */
    private var pillarGapDp: Float = 0f

    /** 当前静谧度。 */
    private var quietness: Float = 0f

    /** 当前是否嘈杂。 */
    private var noisy: Boolean = false

    /** 降级置位：发生过 clamped / noisy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcloisterEvent): CloisterState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcloisterEvent.SetWidth -> onSetWidth(event.w)
            is ReadingcloisterEvent.SetGap -> onSetGap(event.g)
            ReadingcloisterEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): CloisterState {
        if (stage == ReadingcloisterStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("廊宽含非有限浮点：$w")
            return state
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        val width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (widthSet && width == corridorWidthDp && pillarGapDp == this.pillarGapDp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcloisterMark.IDEMPOTENT
            return publish()
        }

        corridorWidthDp = width
        widthSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (noisy) {
            degraded = true
            stats = stats.copy(noisyCount = stats.noisyCount + 1)
        }
        lastMark = when {
            clamped -> ReadingcloisterMark.CLAMPED
            noisy -> ReadingcloisterMark.NOISY
            else -> ReadingcloisterMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGap(g: Float): CloisterState {
        if (stage == ReadingcloisterStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("柱距含非有限浮点：$g")
            return state
        }

        val clamped = g < GAP_MIN || g > GAP_MAX
        val gap = g.coerceIn(GAP_MIN, GAP_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (widthSet && gap == pillarGapDp && corridorWidthDp == this.corridorWidthDp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcloisterMark.IDEMPOTENT
            return publish()
        }

        pillarGapDp = gap
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (noisy) {
            degraded = true
            stats = stats.copy(noisyCount = stats.noisyCount + 1)
        }
        lastMark = when {
            clamped -> ReadingcloisterMark.CLAMPED
            noisy -> ReadingcloisterMark.NOISY
            else -> ReadingcloisterMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 静谧度 = (1 - 柱距/1200) × 0.6 + 廊宽/2400 × 0.4（钳到 [0,1]）；嘈杂 = quietness < 0.35（判据③④）。 */
    private fun recompute() {
        val gapPart = (1f - pillarGapDp / GAP_FULL) * GAP_WEIGHT
        val widthPart = corridorWidthDp / WIDTH_FULL * WIDTH_WEIGHT
        quietness = min(QUIET_MAX, (gapPart + widthPart).coerceIn(QUIET_MIN, QUIET_MAX))
        noisy = quietness < NOISY_THRESHOLD
    }

    private fun onReset(): CloisterState {
        widthSet = false
        corridorWidthDp = 0f
        pillarGapDp = 0f
        quietness = 0f
        noisy = false
        degraded = false
        stage = ReadingcloisterStage.Empty
        reason = null
        lastMark = ReadingcloisterMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcloisterStage.Failed) {
            return
        }
        stage = when {
            !widthSet -> ReadingcloisterStage.Empty
            degraded -> ReadingcloisterStage.Degraded
            else -> ReadingcloisterStage.Ready
        }
    }

    private fun reject(): CloisterState {
        lastMark = ReadingcloisterMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingcloisterStage.Failed
        lastMark = ReadingcloisterMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CloisterState {
        state = CloisterState(
            spec = CloisterSpec(corridorWidthDp = corridorWidthDp, pillarGapDp = pillarGapDp),
            quietness = quietness,
            noisy = noisy,
        )
        return state
    }
}
