package io.legado.app.core.host.inkorchid

import io.legado.app.core.host.inkorchid.OrchidSpec
import io.legado.app.core.host.inkorchid.OrchidState
import io.legado.app.core.host.inkorchid.InkorchidEvent
import io.legado.app.core.host.inkorchid.InkorchidMark
import io.legado.app.core.host.inkorchid.InkorchidStage
import io.legado.app.core.host.inkorchid.InkorchidStats
import kotlin.math.min

/**
 * 墨兰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，飘逸度折算与
 * 板滞判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① leafWidthMm 钳到 [2,20] 毫米，越界计 clamped。
 * - ② inkMoisture 钳到 [0,1]，越界计 clamped。
 * - ③ grace = min(1, (1 - |叶宽-8|/12) × 0.5 + 墨润 × 0.5)，钳到 [0,1]。
 * - ④ grace < 0.3 时 stiff = true，计 stiff。
 * - ⑤ 同一 (leafWidthMm, inkMoisture) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / stiff）/ Empty（未设叶宽）/ Failed。
 */
class InkorchidHost {

    private companion object {
        /** 叶宽下限（毫米，判据①）。 */
        const val LEAF_MIN = 2f

        /** 叶宽上限（毫米，判据①）。 */
        const val LEAF_MAX = 20f

        /** 墨润下限（判据②）。 */
        const val MOIST_MIN = 0f

        /** 墨润上限（判据②）。 */
        const val MOIST_MAX = 1f

        /** 叶宽理想值（毫米，判据③）。 */
        const val LEAF_IDEAL = 8f

        /** 叶宽偏离满档跨度（毫米，判据③）。 */
        const val LEAF_SPAN = 12f

        /** 叶宽在飘逸度中的权重（判据③）。 */
        const val LEAF_WEIGHT = 0.5f

        /** 墨润在飘逸度中的权重（判据③）。 */
        const val MOIST_WEIGHT = 0.5f

        /** 飘逸度下限（判据③）。 */
        const val GRACE_MIN = 0f

        /** 飘逸度上限（判据③）。 */
        const val GRACE_MAX = 1f

        /** 板滞触发飘逸阈值（判据④）：严格小于才板滞。 */
        const val STIFF_THRESHOLD = 0.3f
    }

    /** 当前墨兰快照（不可变，外部只读）。 */
    var state: OrchidState = OrchidState(
        spec = OrchidSpec(leafWidthMm = 0f, inkMoisture = 0f),
        grace = 0f,
        stiff = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkorchidStage = InkorchidStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkorchidMark = InkorchidMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkorchidStats = InkorchidStats.Empty
        private set

    /** 叶宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var leafSet: Boolean = false
    private var moistureSet: Boolean = false

    /** 当前归一后的叶宽（毫米）。 */
    private var leafWidthMm: Float = 0f

    /** 当前归一后的墨润。 */
    private var inkMoisture: Float = 0f

    /** 当前飘逸度。 */
    private var grace: Float = 0f

    /** 当前是否板滞。 */
    private var stiff: Boolean = false

    /** 降级置位：发生过 clamped / stiff 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkorchidEvent): OrchidState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkorchidEvent.SetLeaf -> onSetLeaf(event.w)
            is InkorchidEvent.SetMoisture -> onSetMoisture(event.m)
            InkorchidEvent.Reset -> onReset()
        }
    }

    private fun onSetLeaf(w: Float): OrchidState {
        if (stage == InkorchidStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("叶宽含非有限浮点：$w")
            return state
        }

        val clamped = w < LEAF_MIN || w > LEAF_MAX
        val leaf = w.coerceIn(LEAF_MIN, LEAF_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (leafSet && leaf == leafWidthMm && inkMoisture == this.inkMoisture) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkorchidMark.IDEMPOTENT
            return publish()
        }

        val wasStiff = stiff
        leafWidthMm = leaf
        leafSet = true
        recompute()
        // 判据④：次维未齐套前不据默认零值判板滞；齐套后按 false→true 跃迁落账一次。
        val stiffNow = moistureSet && grace < STIFF_THRESHOLD
        stiff = stiffNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (stiffNow) {
            degraded = true
            if (!wasStiff) {
                stats = stats.copy(stiffCount = stats.stiffCount + 1)
            }
        }
        lastMark = when {
            clamped -> InkorchidMark.CLAMPED
            stiffNow -> InkorchidMark.STIFF
            else -> InkorchidMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMoisture(m: Float): OrchidState {
        if (stage == InkorchidStage.Failed) {
            return reject()
        }
        if (m.isNaN() || m.isInfinite()) {
            fail("墨润含非有限浮点：$m")
            return state
        }

        val clamped = m < MOIST_MIN || m > MOIST_MAX
        val moist = m.coerceIn(MOIST_MIN, MOIST_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (leafSet && moistureSet && moist == inkMoisture && leafWidthMm == this.leafWidthMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkorchidMark.IDEMPOTENT
            return publish()
        }

        val wasStiff = stiff
        inkMoisture = moist
        moistureSet = true
        recompute()
        // 判据④：首维未齐套前不据默认零值判板滞；齐套后按 false→true 跃迁落账一次。
        val stiffNow = leafSet && grace < STIFF_THRESHOLD
        stiff = stiffNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (stiffNow) {
            degraded = true
            if (!wasStiff) {
                stats = stats.copy(stiffCount = stats.stiffCount + 1)
            }
        }
        lastMark = when {
            clamped -> InkorchidMark.CLAMPED
            stiffNow -> InkorchidMark.STIFF
            else -> InkorchidMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 飘逸度 = (1 - |叶宽-8|/12) × 0.5 + 墨润 × 0.5（钳到 [0,1]）；板滞 = grace < 0.3（判据③④）。 */
    private fun recompute() {
        val diff = leafWidthMm - LEAF_IDEAL
        val gap = if (diff < 0f) -diff else diff
        val leafPart = (1f - gap / LEAF_SPAN) * LEAF_WEIGHT
        val raw = leafPart + inkMoisture * MOIST_WEIGHT
        grace = min(GRACE_MAX, raw.coerceIn(GRACE_MIN, GRACE_MAX))
        stiff = grace < STIFF_THRESHOLD
    }

    private fun onReset(): OrchidState {
        leafSet = false
        moistureSet = false
        leafWidthMm = 0f
        inkMoisture = 0f
        grace = 0f
        stiff = false
        degraded = false
        stage = InkorchidStage.Empty
        reason = null
        lastMark = InkorchidMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkorchidStage.Failed) {
            return
        }
        stage = when {
            !leafSet -> InkorchidStage.Empty
            degraded -> InkorchidStage.Degraded
            else -> InkorchidStage.Ready
        }
    }

    private fun reject(): OrchidState {
        lastMark = InkorchidMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkorchidStage.Failed
        lastMark = InkorchidMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): OrchidState {
        state = OrchidState(
            spec = OrchidSpec(leafWidthMm = leafWidthMm, inkMoisture = inkMoisture),
            grace = grace,
            stiff = stiff,
        )
        return state
    }
}
