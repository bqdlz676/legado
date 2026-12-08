package io.legado.app.core.host.shelfseat

import io.legado.app.core.host.shelfseat.SeatSpec
import io.legado.app.core.host.shelfseat.SeatState
import io.legado.app.core.host.shelfseat.ShelfseatEvent
import io.legado.app.core.host.shelfseat.ShelfseatMark
import io.legado.app.core.host.shelfseat.ShelfseatStage
import io.legado.app.core.host.shelfseat.ShelfseatStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 书架座凳状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座高 / 凳宽钳制
 * 与靠背判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatHeightMm 钳到 [350, 520]，越界计 clamped。
 * - ② seatWidthMm 钳到 [280, 600]，越界计 clamped。
 * - ③ comfort = min(1, (1 − |座高−430|/90)×0.6 + 凳宽/600×0.4)，钳到 [0, 1]。
 * - ④ comfort < 0.3 时 needsBack=true，计 needsBack。
 * - ⑤ 同高同宽重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / needsBack）/ Empty（未设座面高）/ Failed。
 */
class ShelfseatHost {

    private companion object {
        /** 座面高下限（判据①）。 */
        const val HEIGHT_MIN = 350f

        /** 座面高上限（判据①）。 */
        const val HEIGHT_MAX = 520f

        /** 凳宽下限（判据②）。 */
        const val WIDTH_MIN = 280f

        /** 凳宽上限（判据②）。 */
        const val WIDTH_MAX = 600f

        /** 舒适度归一上限（判据③）。 */
        const val COMFORT_MAX = 1f

        /** 靠背舒适度阈值（判据④，严格小于）。 */
        const val NEEDS_BACK = 0.3f

        /** 座高理想参照（判据③）。 */
        const val HEIGHT_IDEAL = 430f

        /** 座高偏离公差（判据③）。 */
        const val HEIGHT_DELTA = 90f

        /** 座高在舒适度中的权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 凳宽在舒适度中的权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.4f
    }

    /** 当前座凳快照（不可变，外部只读）。 */
    var state: SeatState = SeatState(
        spec = SeatSpec(seatHeightMm = HEIGHT_MIN, seatWidthMm = WIDTH_MIN),
        comfort = 0f,
        needsBack = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfseatStage = ShelfseatStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfseatMark = ShelfseatMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfseatStats = ShelfseatStats.Empty
        private set

    /** 座面高是否已设置；未设置落 Empty（判据⑥）。 */
    private var heightSet: Boolean = false

    /** 凳宽是否已设置；未设前不触发靠背标记，避免空数据误报。 */
    private var widthSet: Boolean = false

    /** 当前舒适度（快照回读）。 */
    private var comfort: Float = 0f

    /** 当前靠背标记（快照回读）。 */
    private var needsBack: Boolean = false

    /** 当前座面高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前凳宽（钳制后）。 */
    private var width: Float = WIDTH_MIN

    /** 上一条原始座高；用于判据⑤幂等比对。 */
    private var lastRawHeight: Float? = null

    /** 上一条原始凳宽；用于判据⑤幂等比对。 */
    private var lastRawWidth: Float? = null

    /** 降级置位：发生过 clamped / needsBack 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfseatEvent): SeatState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfseatEvent.SetHeight -> onSetHeight(event.h)
            is ShelfseatEvent.SetWidth -> onSetWidth(event.w)
            ShelfseatEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): SeatState {
        if (stage == ShelfseatStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("座面高非有限值：$h")
            return state
        }

        val idempotent = lastRawHeight != null && lastRawHeight == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfseatMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        heightSet = true
        lastRawHeight = h
        // 不播种凳宽原始值：首条凳宽事件不得被误判为同宽幂等（幂等只比对已上报的原始入参）。

        comfort = computeComfort()
        // 靠背归属凳宽维度：座高事件只回读快照标记，不重复累计靠背计数，避免同态双计。
        needsBack = widthSet && comfort < NEEDS_BACK
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfseatMark.CLAMPED
        } else {
            lastMark = ShelfseatMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWidth(w: Float): SeatState {
        if (stage == ShelfseatStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座面高时凳宽动作被拒，快照保持空态。
        if (!heightSet) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("凳宽非有限值：$w")
            return state
        }

        val idempotent = lastRawWidth != null && lastRawWidth == w
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfseatMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        widthSet = true
        lastRawHeight = height
        lastRawWidth = w

        comfort = computeComfort()
        needsBack = comfort < NEEDS_BACK
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfseatMark.CLAMPED
            }
            needsBack -> {
                degraded = true
                stats = stats.copy(needsBackCount = stats.needsBackCount + 1)
                lastMark = ShelfseatMark.NEEDSBACK
            }
            else -> lastMark = ShelfseatMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SeatState {
        height = HEIGHT_MIN
        width = WIDTH_MIN
        heightSet = false
        widthSet = false
        comfort = 0f
        needsBack = false
        lastRawHeight = null
        lastRawWidth = null
        degraded = false
        stage = ShelfseatStage.Empty
        reason = null
        lastMark = ShelfseatMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfseatStage.Failed) {
            return
        }
        stage = when {
            !heightSet -> ShelfseatStage.Empty
            degraded -> ShelfseatStage.Degraded
            else -> ShelfseatStage.Ready
        }
    }

    private fun reject(): SeatState {
        lastMark = ShelfseatMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfseatStage.Failed
        lastMark = ShelfseatMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): SeatState {
        state = SeatState(
            spec = SeatSpec(seatHeightMm = height, seatWidthMm = width),
            comfort = comfort,
            needsBack = needsBack,
        )
        return state
    }

    /** 舒适度 = min(1, (1 − |座高−430|/90)×0.6 + 凳宽/600×0.4)，钳到 [0, 1]（判据③）。 */
    private fun computeComfort(): Float {
        val heightTerm = (1f - abs(height - HEIGHT_IDEAL) / HEIGHT_DELTA) * HEIGHT_WEIGHT
        val widthTerm = width / WIDTH_MAX * WIDTH_WEIGHT
        return min(COMFORT_MAX, (heightTerm + widthTerm).coerceIn(0f, COMFORT_MAX))
    }
}
