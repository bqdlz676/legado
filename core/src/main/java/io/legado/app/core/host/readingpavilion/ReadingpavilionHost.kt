package io.legado.app.core.host.readingpavilion

import io.legado.app.core.host.readingpavilion.ReadingpavilionEvent
import io.legado.app.core.host.readingpavilion.ReadingpavilionMark
import io.legado.app.core.host.readingpavilion.ReadingpavilionStage
import io.legado.app.core.host.readingpavilion.ReadingpavilionStats
import io.legado.app.core.host.readingpavilion.PavilionSpec
import io.legado.app.core.host.readingpavilion.PavilionState
import kotlin.math.max
import kotlin.math.min

/**
 * 阅读亭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，跨度 / 立柱数钳制、
 * 遮蔽率折算与漏风判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① spanDp 钳到 [300, 1200]，越界计 clamped。
 * - ② pillarCount 钳到 [1, 12]，越界计 clamped。
 * - ③ coverRatio = min(1, pillarCount / max(spanDp / 100, 1))，钳到 [0, 1]。
 * - ④ coverRatio < 0.25 时 leaky=true，计 leaky。
 * - ⑤ 同 span+pillars 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / leaky）/ Empty（未设跨度）/ Failed。
 */
class ReadingpavilionHost {

    private companion object {
        /** 跨度下限（判据①）。 */
        const val SPAN_MIN = 300f

        /** 跨度上限（判据①）。 */
        const val SPAN_MAX = 1200f

        /** 立柱数下限（判据②）。 */
        const val PILLAR_MIN = 1

        /** 立柱数上限（判据②）。 */
        const val PILLAR_MAX = 12

        /** 跨度折算分母：dp 折成百档（判据③）。 */
        const val SPAN_DIV = 100f

        /** 折算分母下限，避免除零（判据③）。 */
        const val DENOM_FLOOR = 1f

        /** 遮蔽率下限（判据③）。 */
        const val RATIO_MIN = 0f

        /** 遮蔽率上限（判据③）。 */
        const val RATIO_MAX = 1f

        /** 漏风阈值：遮蔽率严格小于该值判漏风（判据④）。 */
        const val LEAK_THRESHOLD = 0.25f
    }

    /** 当前阅读亭快照（不可变，外部只读）。 */
    var state: PavilionState = PavilionState(
        spec = PavilionSpec(spanDp = 0f, pillarCount = 1),
        coverRatio = 0f,
        leaky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpavilionStage = ReadingpavilionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpavilionMark = ReadingpavilionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpavilionStats = ReadingpavilionStats.Empty
        private set

    /** 当前跨度（已钳制）。 */
    private var spanDp: Float = 0f

    /** 当前立柱数（已钳制）。 */
    private var pillarCount: Int = 1

    /** 是否已设跨度（判据⑥ Empty 口径）。 */
    private var spanKnown: Boolean = false

    /** 立柱数是否已上报；漏风判定需两维齐套（判据④）。 */
    private var pillarsKnown: Boolean = false

    /** 当前漏风标记（快照回读）。 */
    private var leaky: Boolean = false

    /** 当前遮蔽率（快照回读）。 */
    private var coverRatio: Float = 0f

    /** 上一条原始跨度；用于判据⑤幂等比对。 */
    private var rawSpan: Float? = null

    /** 上一条原始立柱数；用于判据⑤幂等比对。 */
    private var rawPillars: Int? = null

    /** 降级置位：发生过 clamped / leaky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpavilionEvent): PavilionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpavilionEvent.SetSpan -> onSetSpan(event.d)
            is ReadingpavilionEvent.SetPillars -> onSetPillars(event.n)
            ReadingpavilionEvent.Reset -> onReset()
        }
    }

    private fun onSetSpan(d: Float): PavilionState {
        if (stage == ReadingpavilionStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("跨度非有限值：$d")
            return state
        }
        spanKnown = true

        // 判据⑤：连续同跨度同立柱数幂等，早退不改状态，避免重复累加漏风 / 钳制计数。
        val idempotent = rawSpan != null && rawSpan == d && rawPillars != null && rawPillars == pillarCount
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpavilionMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < SPAN_MIN || d > SPAN_MAX
        spanDp = d.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = d
        rawPillars = pillarCount

        recomputeRatio()
        // 判据④：次维未上报时不据默认零值判漏风；齐套后按 false→true 跃迁落账一次。
        val wasLeaky = leaky
        val leakyNow = pillarsKnown && coverRatio < LEAK_THRESHOLD
        leaky = leakyNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpavilionMark.CLAMPED
            }
            leakyNow -> {
                degraded = true
                if (!wasLeaky) {
                    stats = stats.copy(leakyCount = stats.leakyCount + 1)
                }
                lastMark = ReadingpavilionMark.LEAKY
            }
            else -> lastMark = ReadingpavilionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPillars(n: Int): PavilionState {
        if (stage == ReadingpavilionStage.Failed) {
            return reject()
        }
        // 判据⑥：未设跨度时立柱数上报被拒，快照保持 Empty。
        if (!spanKnown) {
            return reject()
        }

        // 判据⑤：连续同立柱数同跨度幂等，早退不改状态。
        val idempotent = rawSpan != null && rawPillars != null && rawPillars == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpavilionMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PILLAR_MIN || n > PILLAR_MAX
        pillarCount = n.coerceIn(PILLAR_MIN, PILLAR_MAX)
        rawPillars = n
        pillarsKnown = true

        recomputeRatio()
        val wasLeaky = leaky
        val leakyNow = coverRatio < LEAK_THRESHOLD
        leaky = leakyNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpavilionMark.CLAMPED
            }
            leakyNow -> {
                degraded = true
                if (!wasLeaky) {
                    stats = stats.copy(leakyCount = stats.leakyCount + 1)
                }
                lastMark = ReadingpavilionMark.LEAKY
            }
            else -> lastMark = ReadingpavilionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PavilionState {
        spanDp = 0f
        pillarCount = 1
        spanKnown = false
        pillarsKnown = false
        leaky = false
        coverRatio = 0f
        rawSpan = null
        rawPillars = null
        degraded = false
        stage = ReadingpavilionStage.Empty
        reason = null
        lastMark = ReadingpavilionMark.PLAIN
        return publish()
    }

    /** 判据③：遮蔽率 = 立柱数 / max(跨度/100, 1)，min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeRatio() {
        val denom = max(spanDp / SPAN_DIV, DENOM_FLOOR)
        val rawRatio = pillarCount.toFloat() / denom
        coverRatio = min(RATIO_MAX, rawRatio.coerceIn(RATIO_MIN, RATIO_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingpavilionStage.Failed) {
            return
        }
        stage = when {
            !spanKnown -> ReadingpavilionStage.Empty
            degraded -> ReadingpavilionStage.Degraded
            else -> ReadingpavilionStage.Ready
        }
    }

    private fun reject(): PavilionState {
        lastMark = ReadingpavilionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingpavilionStage.Failed
        lastMark = ReadingpavilionMark.INVALID
    }

    private fun publish(): PavilionState {
        state = PavilionState(
            spec = PavilionSpec(spanDp = spanDp, pillarCount = pillarCount),
            coverRatio = coverRatio,
            leaky = leaky,
        )
        return state
    }
}
