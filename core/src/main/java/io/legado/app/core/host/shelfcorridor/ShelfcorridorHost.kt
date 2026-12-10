package io.legado.app.core.host.shelfcorridor

import io.legado.app.core.host.shelfcorridor.CorridorMark
import io.legado.app.core.host.shelfcorridor.CorridorSpec
import io.legado.app.core.host.shelfcorridor.CorridorStage
import io.legado.app.core.host.shelfcorridor.CorridorState
import io.legado.app.core.host.shelfcorridor.ShelfcorridorEvent
import io.legado.app.core.host.shelfcorridor.ShelfcorridorStats
import kotlin.math.min

/**
 * 书架过道状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，便利度与逼仄
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① aisleWidthMm 钳到 [500, 2000]，越界计 clamped。
 * - ② shelfHeightMm 钳到 [900, 2400]，越界计 clamped。
 * - ③ reachComfort = min(1, (宽−500)/1500×0.6 + (1 − 高/2400)×0.4)，钳到 [0, 1]。
 * - ④ reachComfort < 0.25 时 cramped=true，计 cramped。
 * - ⑤ 同 aisle+height 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设过道宽）/ Failed。
 */
class ShelfcorridorHost {

    private companion object {
        /** 过道宽下限（判据①）。 */
        const val AISLE_MIN = 500f

        /** 过道宽上限（判据①）。 */
        const val AISLE_MAX = 2000f

        /** 书架高下限（判据②）。 */
        const val HEIGHT_MIN = 900f

        /** 书架高上限（判据②）。 */
        const val HEIGHT_MAX = 2400f

        /** 便利度归一上限（判据③）。 */
        const val COMFORT_MAX = 1f

        /** 逼仄便利度阈值（判据④，严格小于）。 */
        const val CRAMPED_THRESHOLD = 0.25f
    }

    /** 当前过道快照（不可变，外部只读）。 */
    var state: CorridorState = CorridorState(
        spec = CorridorSpec(aisleWidthMm = AISLE_MIN, shelfHeightMm = HEIGHT_MIN),
        reachComfort = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CorridorStage = CorridorStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CorridorMark = CorridorMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcorridorStats = ShelfcorridorStats.Empty
        private set

    /** 过道宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var aisleSet: Boolean = false

    /** 当前过道宽（钳制后）。 */
    private var aisle: Float = AISLE_MIN

    /** 当前书架高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 上一条原始过道宽；用于判据⑤幂等比对。 */
    private var lastRawAisle: Float? = null

    /** 上一条原始书架高；用于判据⑤幂等比对。 */
    private var lastRawHeight: Float? = null

    /** 当前逼仄标记（快照回读）。 */
    private var cramped: Boolean = false

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcorridorEvent): CorridorState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcorridorEvent.SetAisle -> onSetAisle(event.w)
            is ShelfcorridorEvent.SetHeight -> onSetHeight(event.h)
            ShelfcorridorEvent.Reset -> onReset()
        }
    }

    private fun onSetAisle(w: Float): CorridorState {
        if (stage == CorridorStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("过道宽非有限值：$w")
            return state
        }

        val clamped = w < AISLE_MIN || w > AISLE_MAX
        aisle = w.coerceIn(AISLE_MIN, AISLE_MAX)
        aisleSet = true
        val idempotent = lastRawAisle != null && lastRawHeight != null &&
            lastRawAisle == w && lastRawHeight == height
        lastRawAisle = w
        lastRawHeight = height

        settleCramped()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = CorridorMark.CLAMPED
            }
            cramped -> {
                lastMark = CorridorMark.CRAMPED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = CorridorMark.IDEMPOTENT
            }
            else -> lastMark = CorridorMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHeight(h: Float): CorridorState {
        if (stage == CorridorStage.Failed) {
            return reject()
        }
        // 判据⑥：未设过道宽时书架高动作被拒，快照保持空态。
        if (!aisleSet) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("书架高非有限值：$h")
            return state
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        val idempotent = lastRawAisle != null && lastRawHeight != null &&
            lastRawAisle == aisle && lastRawHeight == h
        lastRawAisle = aisle
        lastRawHeight = h

        settleCramped()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = CorridorMark.CLAMPED
            }
            cramped -> {
                lastMark = CorridorMark.CRAMPED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = CorridorMark.IDEMPOTENT
            }
            else -> lastMark = CorridorMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 逼仄 = 便利度 < 0.25；合取状态边沿触发，仅 false→true 跃迁累计，两侧入口共用。 */
    private fun settleCramped(): Boolean {
        val next = computeComfort() < CRAMPED_THRESHOLD
        if (next && !cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        cramped = next
        return next
    }

    private fun onReset(): CorridorState {
        aisle = AISLE_MIN
        height = HEIGHT_MIN
        aisleSet = false
        lastRawAisle = null
        lastRawHeight = null
        cramped = false
        degraded = false
        stage = CorridorStage.Empty
        reason = null
        lastMark = CorridorMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == CorridorStage.Failed) {
            return
        }
        stage = when {
            !aisleSet -> CorridorStage.Empty
            degraded -> CorridorStage.Degraded
            else -> CorridorStage.Ready
        }
    }

    private fun reject(): CorridorState {
        lastMark = CorridorMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = CorridorStage.Failed
        lastMark = CorridorMark.INVALID
    }

    private fun publish(): CorridorState {
        val comfort = computeComfort()
        state = CorridorState(
            spec = CorridorSpec(aisleWidthMm = aisle, shelfHeightMm = height),
            reachComfort = comfort,
            cramped = cramped,
        )
        return state
    }

    /** 便利度 = min(1, (宽−500)/1500×0.6 + (1 − 高/2400)×0.4)，钳到 [0, 1]（判据③）。 */
    private fun computeComfort(): Float {
        val aisleTerm = (aisle - AISLE_MIN) / (AISLE_MAX - AISLE_MIN) * 0.6f
        val heightTerm = (1f - height / HEIGHT_MAX) * 0.4f
        return min(COMFORT_MAX, (aisleTerm + heightTerm).coerceIn(0f, COMFORT_MAX))
    }
}
