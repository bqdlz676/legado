package io.legado.app.core.host.shelfplatband

import io.legado.app.core.host.shelfplatband.PlatbandSpec
import io.legado.app.core.host.shelfplatband.PlatbandState
import io.legado.app.core.host.shelfplatband.ShelfplatbandEvent
import io.legado.app.core.host.shelfplatband.ShelfplatbandMark
import io.legado.app.core.host.shelfplatband.ShelfplatbandStage
import io.legado.app.core.host.shelfplatband.ShelfplatbandStats
import kotlin.math.min

/**
 * 平板带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带宽 / 层级钳制、
 * 立面分隔度折算与偏斜判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandWidthMm 钳到 [10, 200]，越界计 clamped。
 * - ② mouldingLayers 钳到 [1, 5]，越界计 clamped。
 * - ③ division = min(1, 带宽/200×0.6 + 层级/5×0.4)，钳到 [0, 1]。
 * - ④ mouldingLayers > 3 时 skewed=true，计 skewed。
 * - ⑤ 同宽同层幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / skewed）/ Empty（未设带宽）/ Failed。
 */
class ShelfplatbandHost {

    private companion object {
        /** 带宽下限（毫米，判据①）。 */
        const val WIDTH_MIN = 10f

        /** 带宽上限（毫米，判据①）。 */
        const val WIDTH_MAX = 200f

        /** 带宽折算基准：200mm 时带宽项为 1（判据③）。 */
        const val WIDTH_BASE = 200f

        /** 带宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.6f

        /** 层级下限（判据②）。 */
        const val LAYER_MIN = 1

        /** 层级上限（判据②）。 */
        const val LAYER_MAX = 5

        /** 层级折算基准：5 层时层级项为 1（判据③）。 */
        const val LAYER_BASE = 5f

        /** 层级项权重（判据③）。 */
        const val LAYER_WEIGHT = 0.4f

        /** 立面分隔度下限（判据③）。 */
        const val DIVISION_MIN = 0f

        /** 立面分隔度上限（判据③）。 */
        const val DIVISION_MAX = 1f

        /** 偏斜闸门：层级严格大于 3 才计入偏斜（判据④）。 */
        const val SKEW_GATE = 3
    }

    /** 当前平板带快照（不可变，外部只读）。 */
    var state: PlatbandState = PlatbandState(
        spec = PlatbandSpec(bandWidthMm = WIDTH_MIN, mouldingLayers = LAYER_MIN),
        division = 0f,
        skewed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfplatbandStage = ShelfplatbandStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfplatbandMark = ShelfplatbandMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfplatbandStats = ShelfplatbandStats.Empty
        private set

    /** 当前带宽（已钳制）。 */
    private var widthMm: Float = WIDTH_MIN

    /** 当前层级（已钳制）。 */
    private var layers: Int = LAYER_MIN

    /** 是否已设带宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 当前偏斜标记（快照回读）。 */
    private var skewed: Boolean = false

    /** 当前立面分隔度（快照回读）。 */
    private var division: Float = 0f

    /** 上一条原始带宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始层级；用于判据⑤幂等比对。 */
    private var rawLayers: Int? = null

    /** 降级置位：发生过 clamped / skewed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfplatbandEvent): PlatbandState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfplatbandEvent.SetWidth -> onSetWidth(event.v)
            is ShelfplatbandEvent.SetLayers -> onSetLayers(event.n)
            ShelfplatbandEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(v: Float): PlatbandState {
        if (stage == ShelfplatbandStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("带宽非有限值：$v")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同宽同层幂等，早退不改状态，避免重复累加偏斜 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == v && rawLayers != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfplatbandMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIDTH_MIN || v > WIDTH_MAX
        widthMm = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = v

        recomputeDivision()
        // 偏斜由层级闸门判定：带宽事件只回读快照标记，不重复累计偏斜计数，避免同态双计。
        skewed = layers > SKEW_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfplatbandMark.CLAMPED
            }
            skewed -> {
                degraded = true
                stats = stats.copy(skewedCount = stats.skewedCount + 1)
                lastMark = ShelfplatbandMark.SKEWED
            }
            else -> lastMark = ShelfplatbandMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLayers(n: Int): PlatbandState {
        if (stage == ShelfplatbandStage.Failed) {
            return reject()
        }
        // 判据⑥：未设带宽时层级上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }

        // 判据⑤：连续同层同宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawLayers != null && rawLayers == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfplatbandMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LAYER_MIN || n > LAYER_MAX
        layers = n.coerceIn(LAYER_MIN, LAYER_MAX)
        rawLayers = n

        recomputeDivision()
        skewed = layers > SKEW_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfplatbandMark.CLAMPED
            }
            skewed -> {
                degraded = true
                stats = stats.copy(skewedCount = stats.skewedCount + 1)
                lastMark = ShelfplatbandMark.SKEWED
            }
            else -> lastMark = ShelfplatbandMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：立面分隔度 = min(1, 带宽/200×0.6 + 层级/5×0.4)，再钳到 [0, 1]。 */
    private fun recomputeDivision() {
        val widthPart = widthMm / WIDTH_BASE * WIDTH_WEIGHT
        val layerPart = layers.toFloat() / LAYER_BASE * LAYER_WEIGHT
        val rawDivision = widthPart + layerPart
        division = min(DIVISION_MAX, rawDivision.coerceIn(DIVISION_MIN, DIVISION_MAX))
    }

    private fun onReset(): PlatbandState {
        widthMm = WIDTH_MIN
        layers = LAYER_MIN
        widthKnown = false
        skewed = false
        division = 0f
        rawWidth = null
        rawLayers = null
        degraded = false
        stage = ShelfplatbandStage.Empty
        reason = null
        lastMark = ShelfplatbandMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfplatbandStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfplatbandStage.Empty
            degraded -> ShelfplatbandStage.Degraded
            else -> ShelfplatbandStage.Ready
        }
    }

    private fun reject(): PlatbandState {
        lastMark = ShelfplatbandMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfplatbandStage.Failed
        lastMark = ShelfplatbandMark.INVALID
    }

    private fun publish(): PlatbandState {
        state = PlatbandState(
            spec = PlatbandSpec(bandWidthMm = widthMm, mouldingLayers = layers),
            division = division,
            skewed = skewed,
        )
        return state
    }
}
