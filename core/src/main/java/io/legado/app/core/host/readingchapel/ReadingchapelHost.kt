package io.legado.app.core.host.readingchapel

import io.legado.app.core.host.readingchapel.ChapelSpec
import io.legado.app.core.host.readingchapel.ChapelState
import io.legado.app.core.host.readingchapel.ReadingchapelEvent
import io.legado.app.core.host.readingchapel.ReadingchapelMark
import io.legado.app.core.host.readingchapel.ReadingchapelStage
import io.legado.app.core.host.readingchapel.ReadingchapelStats
import kotlin.math.min

/**
 * 阅读小堂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，堂高 / 窗比钳制、
 * 静穆折算与炫光判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① naveHeightDp 钳到 [600, 2400]，越界计 clamped。
 * - ② glassRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ solemnity = min(1, naveHeightDp/2400 × 0.7 + (1 − glassRatio) × 0.3)，钳到 [0, 1]。
 * - ④ glassRatio > 0.85 时 dazzled=true，计 dazzled。
 * - ⑤ 同高同窗幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dazzled）/ Empty（未设堂高）/ Failed。
 */
class ReadingchapelHost {

    private companion object {
        /** 堂高下限（判据①）。 */
        val HEIGHT_MIN = 600f

        /** 堂高上限（判据①）。 */
        val HEIGHT_MAX = 2400f

        /** 窗比下限（判据②）。 */
        const val GLASS_MIN = 0f

        /** 窗比上限（判据②）。 */
        const val GLASS_MAX = 1f

        /** 堂高满档除数（判据③）。 */
        val HEIGHT_DIV = 2400f

        /** 堂高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.7f

        /** 窗比项权重（判据③）。 */
        const val GLASS_WEIGHT = 0.3f

        /** 静穆度下限（判据③）。 */
        const val SOLEMN_MIN = 0f

        /** 静穆度上限（判据③）。 */
        const val SOLEMN_MAX = 1f

        /** 炫光闸门：严格大于才炫光（判据④）。 */
        const val DAZZLE_GATE = 0.85f
    }

    /** 当前小堂快照（不可变，外部只读）。 */
    var state: ChapelState = ChapelState(
        spec = ChapelSpec(naveHeightDp = 0f, glassRatio = 0f),
        solemnity = 0f,
        dazzled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingchapelStage = ReadingchapelStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingchapelMark = ReadingchapelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingchapelStats = ReadingchapelStats.Empty
        private set

    /** 当前堂高（已钳制）。 */
    private var height: Float = 0f

    /** 当前窗比（已钳制）。 */
    private var glass: Float = 0f

    /** 是否已设堂高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 当前炫光标记（快照回读）。 */
    private var dazzled: Boolean = false

    /** 当前静穆度（快照回读）。 */
    private var solemnity: Float = 0f

    /** 上一条原始堂高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始窗比；用于判据⑤幂等比对。 */
    private var rawGlass: Float? = null

    /** 降级置位：发生过 clamped / dazzled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingchapelEvent): ChapelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingchapelEvent.SetHeight -> onSetHeight(event.h)
            is ReadingchapelEvent.SetGlass -> onSetGlass(event.g)
            ReadingchapelEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): ChapelState {
        if (stage == ReadingchapelStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("堂高非有限值：$h")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同窗幂等，早退不改状态，避免重复累加炫光 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == h && rawGlass != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingchapelMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h

        recomputeSolemnity()
        dazzled = glass > DAZZLE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingchapelMark.CLAMPED
            }
            dazzled -> {
                degraded = true
                stats = stats.copy(dazzledCount = stats.dazzledCount + 1)
                lastMark = ReadingchapelMark.DAZZLED
            }
            else -> lastMark = ReadingchapelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlass(g: Float): ChapelState {
        if (stage == ReadingchapelStage.Failed) {
            return reject()
        }
        // 判据⑥：未设堂高时窗比上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("彩窗比非有限值：$g")
            return state
        }

        // 判据⑤：连续同窗同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawGlass != null && rawGlass == g
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingchapelMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GLASS_MIN || g > GLASS_MAX
        glass = g.coerceIn(GLASS_MIN, GLASS_MAX)
        rawGlass = g

        recomputeSolemnity()
        dazzled = glass > DAZZLE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingchapelMark.CLAMPED
            }
            dazzled -> {
                degraded = true
                stats = stats.copy(dazzledCount = stats.dazzledCount + 1)
                lastMark = ReadingchapelMark.DAZZLED
            }
            else -> lastMark = ReadingchapelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ChapelState {
        height = 0f
        glass = 0f
        heightKnown = false
        dazzled = false
        solemnity = 0f
        rawHeight = null
        rawGlass = null
        degraded = false
        stage = ReadingchapelStage.Empty
        reason = null
        lastMark = ReadingchapelMark.PLAIN
        return publish()
    }

    /** 判据③：堂高项 ×0.7 + 窗比项 ×0.3，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeSolemnity() {
        val heightPart = height / HEIGHT_DIV * HEIGHT_WEIGHT
        val glassPart = (1f - glass) * GLASS_WEIGHT
        val rawSolemn = heightPart + glassPart
        solemnity = min(SOLEMN_MAX, rawSolemn.coerceIn(SOLEMN_MIN, SOLEMN_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingchapelStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ReadingchapelStage.Empty
            degraded -> ReadingchapelStage.Degraded
            else -> ReadingchapelStage.Ready
        }
    }

    private fun reject(): ChapelState {
        lastMark = ReadingchapelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingchapelStage.Failed
        lastMark = ReadingchapelMark.INVALID
    }

    private fun publish(): ChapelState {
        state = ChapelState(
            spec = ChapelSpec(naveHeightDp = height, glassRatio = glass),
            solemnity = solemnity,
            dazzled = dazzled,
        )
        return state
    }
}
