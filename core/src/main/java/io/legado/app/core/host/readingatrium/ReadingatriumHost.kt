package io.legado.app.core.host.readingatrium

import io.legado.app.core.host.readingatrium.ReadingatriumEvent
import io.legado.app.core.host.readingatrium.ReadingatriumMark
import io.legado.app.core.host.readingatrium.ReadingatriumStage
import io.legado.app.core.host.readingatrium.ReadingatriumStats
import io.legado.app.core.host.readingatrium.AtriumSpec
import io.legado.app.core.host.readingatrium.AtriumState
import kotlin.math.min

/**
 * 阅读中庭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，面积 / 天窗比钳制、
 * 采光通量折算与幽暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① atriumAreaDp2 钳到 [10000, 400000]，越界计 clamped。
 * - ② skylightRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ flux = min(1, skylightRatio × 0.8 + atriumAreaDp2/400000 × 0.2)，钳到 [0, 1]。
 * - ④ flux < 0.25 时 gloom=true，计 gloom。
 * - ⑤ 同 area+skylight 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / gloom）/ Empty（未设面积）/ Failed。
 */
class ReadingatriumHost {

    private companion object {
        /** 面积下限（判据①）。 */
        const val AREA_MIN = 10000f

        /** 面积上限（判据①）。 */
        const val AREA_MAX = 400000f

        /** 天窗比下限（判据②）。 */
        const val RATIO_MIN = 0f

        /** 天窗比上限（判据②）。 */
        const val RATIO_MAX = 1f

        /** 面积项满档基准（判据③）。 */
        const val AREA_BASE = 400000f

        /** 天窗比项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.8f

        /** 面积项权重（判据③）。 */
        const val AREA_WEIGHT = 0.2f

        /** 通量下限（判据③）。 */
        const val FLUX_MIN = 0f

        /** 通量上限（判据③）。 */
        const val FLUX_MAX = 1f

        /** 幽暗阈值：通量严格小于该值判幽暗（判据④）。 */
        const val GLOOM_THRESHOLD = 0.25f
    }

    /** 当前中庭快照（不可变，外部只读）。 */
    var state: AtriumState = AtriumState(
        spec = AtriumSpec(atriumAreaDp2 = 0f, skylightRatio = 0f),
        flux = 0f,
        gloom = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingatriumStage = ReadingatriumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingatriumMark = ReadingatriumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingatriumStats = ReadingatriumStats.Empty
        private set

    /** 当前面积（已钳制）。 */
    private var atriumAreaDp2: Float = 0f

    /** 当前天窗比（已钳制）。 */
    private var skylightRatio: Float = 0f

    /** 是否已设面积（判据⑥ Empty 口径）。 */
    private var areaKnown: Boolean = false

    /** 天窗比是否已上报；幽暗判定需两维齐套（判据④）。 */
    private var skylightSet: Boolean = false

    /** 当前幽暗标记（快照回读）。 */
    private var gloom: Boolean = false

    /** 当前采光通量（快照回读）。 */
    private var flux: Float = 0f

    /** 上一条原始面积；用于判据⑤幂等比对。 */
    private var rawArea: Float? = null

    /** 上一条原始天窗比；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 降级置位：发生过 clamped / gloom 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingatriumEvent): AtriumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingatriumEvent.SetArea -> onSetArea(event.a)
            is ReadingatriumEvent.SetSkylight -> onSetSkylight(event.r)
            ReadingatriumEvent.Reset -> onReset()
        }
    }

    private fun onSetArea(a: Float): AtriumState {
        if (stage == ReadingatriumStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("面积非有限值：$a")
            return state
        }

        val clamped = a < AREA_MIN || a > AREA_MAX
        val areaClamped = a.coerceIn(AREA_MIN, AREA_MAX)
        // 判据⑤：本维已设且原始入参与上一条一致才幂等；守卫排在钳制判定之后，
        // 幂等标记不得顶掉 clamped / gloom 等坏标记。
        val idempotent = areaKnown && rawArea != null && rawArea == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingatriumMark.IDEMPOTENT
            return publish()
        }

        atriumAreaDp2 = areaClamped
        rawArea = a
        rawRatio = skylightRatio
        areaKnown = true

        // 判据④：天窗比未上报时不据默认零值判幽暗；齐套后按 false→true 跃迁落账一次。
        val wasGloom = gloom
        recomputeFlux()
        val gloomNow = skylightSet && flux < GLOOM_THRESHOLD
        gloom = gloomNow
        // 钳制与幽暗用独立 if 双落，两者不互斥吞掉。
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gloomNow) {
            degraded = true
            if (!wasGloom) {
                stats = stats.copy(gloomCount = stats.gloomCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadingatriumMark.CLAMPED
            gloomNow -> ReadingatriumMark.GLOOM
            else -> ReadingatriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSkylight(r: Float): AtriumState {
        if (stage == ReadingatriumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设面积时天窗比上报被拒，快照保持 Empty。
        if (!areaKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("天窗比非有限值：$r")
            return state
        }

        val clamped = r < RATIO_MIN || r > RATIO_MAX
        val ratioClamped = r.coerceIn(RATIO_MIN, RATIO_MAX)
        // 判据⑤：本维已设且原始入参与上一条一致才幂等；早退排在钳制 / 坏标记判定之后。
        val idempotent = skylightSet && rawRatio != null && rawRatio == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingatriumMark.IDEMPOTENT
            return publish()
        }

        skylightRatio = ratioClamped
        rawRatio = r
        skylightSet = true

        // 判据④：只在 false→true 跃迁时落一次幽暗账，重复落定事件不重复累计。
        val wasGloom = gloom
        recomputeFlux()
        val gloomNow = flux < GLOOM_THRESHOLD
        gloom = gloomNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gloomNow) {
            degraded = true
            if (!wasGloom) {
                stats = stats.copy(gloomCount = stats.gloomCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadingatriumMark.CLAMPED
            gloomNow -> ReadingatriumMark.GLOOM
            else -> ReadingatriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): AtriumState {
        atriumAreaDp2 = 0f
        skylightRatio = 0f
        areaKnown = false
        skylightSet = false
        gloom = false
        flux = 0f
        rawArea = null
        rawRatio = null
        degraded = false
        stage = ReadingatriumStage.Empty
        reason = null
        lastMark = ReadingatriumMark.PLAIN
        return publish()
    }

    /** 判据③：天窗比 ×0.8 + 面积项 ×0.2，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeFlux() {
        val ratioPart = skylightRatio
        val areaPart = atriumAreaDp2 / AREA_BASE
        val rawFlux = ratioPart * RATIO_WEIGHT + areaPart * AREA_WEIGHT
        flux = min(FLUX_MAX, rawFlux.coerceIn(FLUX_MIN, FLUX_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingatriumStage.Failed) {
            return
        }
        stage = when {
            !areaKnown -> ReadingatriumStage.Empty
            degraded -> ReadingatriumStage.Degraded
            else -> ReadingatriumStage.Ready
        }
    }

    private fun reject(): AtriumState {
        lastMark = ReadingatriumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingatriumStage.Failed
        lastMark = ReadingatriumMark.INVALID
    }

    private fun publish(): AtriumState {
        state = AtriumState(
            spec = AtriumSpec(atriumAreaDp2 = atriumAreaDp2, skylightRatio = skylightRatio),
            flux = flux,
            gloom = gloom,
        )
        return state
    }
}
