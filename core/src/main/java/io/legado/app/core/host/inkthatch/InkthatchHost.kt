package io.legado.app.core.host.inkthatch

import io.legado.app.core.host.inkthatch.InkthatchEvent
import io.legado.app.core.host.inkthatch.InkthatchMark
import io.legado.app.core.host.inkthatch.InkthatchStage
import io.legado.app.core.host.inkthatch.InkthatchStats
import io.legado.app.core.host.inkthatch.ThatchSpec
import io.legado.app.core.host.inkthatch.ThatchState
import kotlin.math.min

/**
 * 屋檐墨瓦排布状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，檐宽钳制、
 * 覆盖密度折算与漏雨判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① eaveWidthDp 钳到 [120, 900]，越界计 clamped。
 * - ② tileCount < 0 钳到 0，越界计 clamped。
 * - ③ coverage = min(1, tileCount × 24 / eaveWidthDp)，钳到 [0, 1]。
 * - ④ coverage < 0.7 时 leaking=true，计 leaking。
 * - ⑤ 同 width+count 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / leaking）/ Empty（未设檐宽）/ Failed。
 */
class InkthatchHost {

    private companion object {
        /** 檐宽下限（判据①）。 */
        const val WIDTH_MIN = 120f

        /** 檐宽上限（判据①）。 */
        const val WIDTH_MAX = 900f

        /** 单片瓦覆盖宽度（判据③）。 */
        const val TILE_WIDTH = 24f

        /** 覆盖密度上限（判据③）。 */
        const val COVERAGE_MAX = 1f

        /** 漏雨阈值：密度低于该值判漏雨（判据④）。 */
        const val LEAKING_COVERAGE = 0.7f
    }

    /** 当前茅檐快照（不可变，外部只读）。 */
    var state: ThatchState = ThatchState(
        spec = ThatchSpec(eaveWidthDp = 0f, tileCount = 0),
        coverage = 0f,
        leaking = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkthatchStage = InkthatchStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkthatchMark = InkthatchMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkthatchStats = InkthatchStats.Empty
        private set

    /** 当前檐宽（已钳制）。 */
    private var eaveWidthDp: Float = 0f

    /** 当前瓦数（已钳制）。 */
    private var tileCount: Int = 0

    /** 是否已设檐宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设瓦数；漏雨判定需两维齐套（判据④）。 */
    private var countSet: Boolean = false

    /** 当前漏雨标记（快照回读）。 */
    private var leaking: Boolean = false

    /** 当前覆盖密度（快照回读）。 */
    private var coverage: Float = 0f

    /** 上一条原始檐宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始瓦数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 降级置位：发生过 clamped / leaking 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkthatchEvent): ThatchState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkthatchEvent.SetWidth -> onSetWidth(event.w)
            is InkthatchEvent.DataReady -> onDataReady(event.n)
            InkthatchEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): ThatchState {
        if (stage == InkthatchStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("檐宽非有限值：$w")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同檐宽同瓦数幂等，早退不改状态，避免重复累加漏雨 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == w && rawCount != null && rawCount == tileCount
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkthatchMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        eaveWidthDp = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = w
        rawCount = tileCount

        recomputeCoverage()
        // 判据④：次维瓦数未上报时不据默认零值判漏雨；齐套后按 false→true 跃迁落账一次。
        val wasLeaking = leaking
        val leakingNow = countSet && coverage < LEAKING_COVERAGE
        leaking = leakingNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkthatchMark.CLAMPED
            }
            leakingNow -> {
                degraded = true
                if (!wasLeaking) {
                    stats = stats.copy(leakingCount = stats.leakingCount + 1)
                }
                lastMark = InkthatchMark.LEAKING
            }
            else -> lastMark = InkthatchMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDataReady(n: Int): ThatchState {
        if (stage == InkthatchStage.Failed) {
            return reject()
        }
        // 判据⑥：未设檐宽时瓦数上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }

        // 判据⑤：连续同瓦数同檐宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawCount != null && rawCount == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkthatchMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < 0
        tileCount = n.coerceAtLeast(0)
        countSet = true
        rawCount = n

        recomputeCoverage()
        val wasLeaking = leaking
        val leakingNow = coverage < LEAKING_COVERAGE
        leaking = leakingNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkthatchMark.CLAMPED
            }
            leakingNow -> {
                degraded = true
                if (!wasLeaking) {
                    stats = stats.copy(leakingCount = stats.leakingCount + 1)
                }
                lastMark = InkthatchMark.LEAKING
            }
            else -> lastMark = InkthatchMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ThatchState {
        eaveWidthDp = 0f
        tileCount = 0
        widthKnown = false
        countSet = false
        leaking = false
        coverage = 0f
        rawWidth = null
        rawCount = null
        degraded = false
        stage = InkthatchStage.Empty
        reason = null
        lastMark = InkthatchMark.PLAIN
        return publish()
    }

    /** 判据③：覆盖密度 = min(1, 瓦数 × 24 / 檐宽)，钳到 [0, 1]。 */
    private fun recomputeCoverage() {
        val raw = tileCount.toFloat() * TILE_WIDTH / eaveWidthDp
        coverage = min(COVERAGE_MAX, raw.coerceIn(0f, COVERAGE_MAX))
    }

    private fun refreshStage() {
        if (stage == InkthatchStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> InkthatchStage.Empty
            degraded -> InkthatchStage.Degraded
            else -> InkthatchStage.Ready
        }
    }

    private fun reject(): ThatchState {
        lastMark = InkthatchMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkthatchStage.Failed
        lastMark = InkthatchMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): ThatchState {
        state = ThatchState(
            spec = ThatchSpec(eaveWidthDp = eaveWidthDp, tileCount = tileCount),
            coverage = coverage,
            leaking = leaking,
        )
        return state
    }
}
