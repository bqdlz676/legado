package io.legado.app.core.host.shelfcolophon

import io.legado.app.core.host.shelfcolophon.ColophonSpec
import io.legado.app.core.host.shelfcolophon.ColophonState
import io.legado.app.core.host.shelfcolophon.ShelfcolophonEvent
import io.legado.app.core.host.shelfcolophon.ShelfcolophonMark
import io.legado.app.core.host.shelfcolophon.ShelfcolophonStage
import io.legado.app.core.host.shelfcolophon.ShelfcolophonStats
import kotlin.math.min

/**
 * 书架题签状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，签宽 / 墨密钳制、
 * 辨识度折算与拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① labelWidthMm 钳到 [20, 120]，越界计 clamped。
 * - ② glyphDensity 钳到 [0, 1]，越界计 clamped。
 * - ③ legibility = min(1, labelWidthMm/120 × 0.5 + (1 − glyphDensity) × 0.5)，钳到 [0, 1]。
 * - ④ legibility < 0.3 时 crowded=true，计 crowded。
 * - ⑤ 同宽同密幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / crowded）/ Empty（未设签宽）/ Failed。
 */
class ShelfcolophonHost {

    private companion object {
        /** 签宽下限（判据①）。 */
        const val WIDTH_MIN = 20f

        /** 签宽上限（判据①）。 */
        const val WIDTH_MAX = 120f

        /** 墨密下限（判据②）。 */
        const val DENSITY_MIN = 0f

        /** 墨密上限（判据②）。 */
        const val DENSITY_MAX = 1f

        /** 签宽项满档基准（判据③）。 */
        const val WIDTH_BASE = 120f

        /** 签宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.5f

        /** 墨密项权重（判据③）。 */
        const val DENSITY_WEIGHT = 0.5f

        /** 辨识度下限（判据③）。 */
        const val LEGIBILITY_MIN = 0f

        /** 辨识度上限（判据③）。 */
        const val LEGIBILITY_MAX = 1f

        /** 拥挤闸门：辨识度严格小于才拥挤（判据④）。 */
        const val CROWD_MIN = 0.3f
    }

    /** 当前题签快照（不可变，外部只读）。 */
    var state: ColophonState = ColophonState(
        spec = ColophonSpec(labelWidthMm = 0f, glyphDensity = 0f),
        legibility = 0f,
        crowded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcolophonStage = ShelfcolophonStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcolophonMark = ShelfcolophonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcolophonStats = ShelfcolophonStats.Empty
        private set

    /** 当前签宽（已钳制）。 */
    private var width: Float = 0f

    /** 当前墨密（已钳制）。 */
    private var density: Float = 0f

    /** 是否已设签宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 当前拥挤标记（快照回读）。 */
    private var crowded: Boolean = false

    /** 当前辨识度（快照回读）。 */
    private var legibility: Float = 0f

    /** 上一条原始签宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始墨密；用于判据⑤幂等比对。 */
    private var rawDensity: Float? = null

    /** 降级置位：发生过 clamped / crowded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcolophonEvent): ColophonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcolophonEvent.SetWidth -> onSetWidth(event.w)
            is ShelfcolophonEvent.SetDensity -> onSetDensity(event.d)
            ShelfcolophonEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(a: Float): ColophonState {
        if (stage == ShelfcolophonStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("签宽非有限值：$a")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同签宽同墨密幂等，早退不改状态，避免重复累加拥挤 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == a &&
            rawDensity != null && rawDensity == density
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcolophonMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < WIDTH_MIN || a > WIDTH_MAX
        width = a.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = a
        rawDensity = density

        recomputeLegibility()
        crowded = legibility < CROWD_MIN
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcolophonMark.CLAMPED
            }
            crowded -> {
                degraded = true
                stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
                lastMark = ShelfcolophonMark.CROWDED
            }
            else -> lastMark = ShelfcolophonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDensity(d: Float): ColophonState {
        if (stage == ShelfcolophonStage.Failed) {
            return reject()
        }
        // 判据⑥：未设签宽时墨密上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("墨密非有限值：$d")
            return state
        }

        // 判据⑤：连续同墨密同签宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawDensity != null && rawDensity == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcolophonMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DENSITY_MIN || d > DENSITY_MAX
        density = d.coerceIn(DENSITY_MIN, DENSITY_MAX)
        rawDensity = d

        recomputeLegibility()
        crowded = legibility < CROWD_MIN
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcolophonMark.CLAMPED
            }
            crowded -> {
                degraded = true
                stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
                lastMark = ShelfcolophonMark.CROWDED
            }
            else -> lastMark = ShelfcolophonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ColophonState {
        width = 0f
        density = 0f
        widthKnown = false
        crowded = false
        legibility = 0f
        rawWidth = null
        rawDensity = null
        degraded = false
        stage = ShelfcolophonStage.Empty
        reason = null
        lastMark = ShelfcolophonMark.PLAIN
        return publish()
    }

    /** 判据③：签宽项 ×0.5 + 墨密项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeLegibility() {
        val widthPart = width / WIDTH_BASE * WIDTH_WEIGHT
        val densityPart = (1f - density) * DENSITY_WEIGHT
        val rawLegibility = widthPart + densityPart
        legibility = min(LEGIBILITY_MAX, rawLegibility.coerceIn(LEGIBILITY_MIN, LEGIBILITY_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfcolophonStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfcolophonStage.Empty
            degraded -> ShelfcolophonStage.Degraded
            else -> ShelfcolophonStage.Ready
        }
    }

    private fun reject(): ColophonState {
        lastMark = ShelfcolophonMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfcolophonStage.Failed
        lastMark = ShelfcolophonMark.INVALID
    }

    private fun publish(): ColophonState {
        state = ColophonState(
            spec = ColophonSpec(labelWidthMm = width, glyphDensity = density),
            legibility = legibility,
            crowded = crowded,
        )
        return state
    }
}
