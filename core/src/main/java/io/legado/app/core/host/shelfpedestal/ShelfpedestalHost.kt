package io.legado.app.core.host.shelfpedestal

import io.legado.app.core.host.shelfpedestal.PedestalSpec
import io.legado.app.core.host.shelfpedestal.PedestalState
import io.legado.app.core.host.shelfpedestal.ShelfpedestalEvent
import io.legado.app.core.host.shelfpedestal.ShelfpedestalMark
import io.legado.app.core.host.shelfpedestal.ShelfpedestalStage
import io.legado.app.core.host.shelfpedestal.ShelfpedestalStats
import kotlin.math.min

/**
 * 书架座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，稳定性折算与
 * 靠墙固定判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① baseHeightMm 钳到 [40,300] 毫米，越界计 clamped。
 * - ② totalWeightKg 钳到 [0,200] 千克，越界计 clamped。
 * - ③ stability = min(1, 基座高/300 × 0.4 + (1 - 总重/200) × 0.6)，钳到 [0,1]。
 * - ④ stability < 0.45 时 anchorWall = true，计 anchorWall。
 * - ⑤ 同一 (baseHeightMm, totalWeightKg) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / anchorWall）/ Empty（未设基座）/ Failed。
 */
class ShelfpedestalHost {

    private companion object {
        /** 基座高下限（毫米，判据①）。 */
        const val BASE_MIN = 40f

        /** 基座高上限（毫米，判据①）。 */
        const val BASE_MAX = 300f

        /** 总重下限（千克，判据②）。 */
        const val WEIGHT_MIN = 0f

        /** 总重上限（千克，判据②）。 */
        const val WEIGHT_MAX = 200f

        /** 基座高满档折算分母（判据③）。 */
        const val BASE_FULL = 300f

        /** 总重满档折算分母（判据③）。 */
        const val WEIGHT_FULL = 200f

        /** 基座高在稳定性中的权重（判据③）。 */
        const val BASE_WEIGHT = 0.4f

        /** 余重在稳定性中的权重（判据③）。 */
        const val WEIGHT_WEIGHT = 0.6f

        /** 稳定性下限（判据③）。 */
        const val STABILITY_MIN = 0f

        /** 稳定性上限（判据③）。 */
        const val STABILITY_MAX = 1f

        /** 靠墙固定触发稳定性阈值（判据④）。 */
        const val ANCHOR_THRESHOLD = 0.45f
    }

    /** 当前书架座快照（不可变，外部只读）。 */
    var state: PedestalState = PedestalState(
        spec = PedestalSpec(baseHeightMm = 0f, totalWeightKg = 0f),
        stability = 0f,
        anchorWall = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfpedestalStage = ShelfpedestalStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfpedestalMark = ShelfpedestalMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfpedestalStats = ShelfpedestalStats.Empty
        private set

    /** 基座高是否已设置；未设置落 Empty（判据⑥）。 */
    private var baseSet: Boolean = false
    private var weightSet: Boolean = false

    /** 当前归一后的基座高（毫米）。 */
    private var baseHeightMm: Float = 0f

    /** 当前归一后的总重（千克）。 */
    private var totalWeightKg: Float = 0f

    /** 当前稳定性。 */
    private var stability: Float = 0f

    /** 当前是否需靠墙固定。 */
    private var anchorWall: Boolean = false

    /** 降级置位：发生过 clamped / anchorWall 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfpedestalEvent): PedestalState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfpedestalEvent.SetBase -> onSetBase(event.mm)
            is ShelfpedestalEvent.SetWeight -> onSetWeight(event.kg)
            ShelfpedestalEvent.Reset -> onReset()
        }
    }

    private fun onSetBase(mm: Float): PedestalState {
        if (stage == ShelfpedestalStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("基座高含非有限浮点：$mm")
            return state
        }

        val clamped = mm < BASE_MIN || mm > BASE_MAX
        val base = mm.coerceIn(BASE_MIN, BASE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (baseSet && base == baseHeightMm && totalWeightKg == this.totalWeightKg) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfpedestalMark.IDEMPOTENT
            return publish()
        }

        baseHeightMm = base
        baseSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (anchorWall) {
            degraded = true
            stats = stats.copy(anchorWallCount = stats.anchorWallCount + 1)
        }
        lastMark = when {
            clamped -> ShelfpedestalMark.CLAMPED
            anchorWall -> ShelfpedestalMark.ANCHOR_WALL
            else -> ShelfpedestalMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWeight(kg: Float): PedestalState {
        if (stage == ShelfpedestalStage.Failed) {
            return reject()
        }
        if (kg.isNaN() || kg.isInfinite()) {
            fail("总重含非有限浮点：$kg")
            return state
        }

        val clamped = kg < WEIGHT_MIN || kg > WEIGHT_MAX
        val weight = kg.coerceIn(WEIGHT_MIN, WEIGHT_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (baseSet && weightSet && weight == totalWeightKg && baseHeightMm == this.baseHeightMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfpedestalMark.IDEMPOTENT
            return publish()
        }

        totalWeightKg = weight
        weightSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (anchorWall) {
            degraded = true
            stats = stats.copy(anchorWallCount = stats.anchorWallCount + 1)
        }
        lastMark = when {
            clamped -> ShelfpedestalMark.CLAMPED
            anchorWall -> ShelfpedestalMark.ANCHOR_WALL
            else -> ShelfpedestalMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 稳定性 = 基座高/300 × 0.4 + (1 - 总重/200) × 0.6（钳到 [0,1]）；靠墙 = 稳定性 < 0.45（判据③④）。 */
    private fun recompute() {
        val heightPart = baseHeightMm / BASE_FULL * BASE_WEIGHT
        val weightPart = (1f - totalWeightKg / WEIGHT_FULL) * WEIGHT_WEIGHT
        stability = min(STABILITY_MAX, (heightPart + weightPart).coerceIn(STABILITY_MIN, STABILITY_MAX))
        anchorWall = stability < ANCHOR_THRESHOLD
    }

    private fun onReset(): PedestalState {
        baseSet = false
        weightSet = false
        baseHeightMm = 0f
        totalWeightKg = 0f
        stability = 0f
        anchorWall = false
        degraded = false
        stage = ShelfpedestalStage.Empty
        reason = null
        lastMark = ShelfpedestalMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfpedestalStage.Failed) {
            return
        }
        stage = when {
            !baseSet -> ShelfpedestalStage.Empty
            degraded -> ShelfpedestalStage.Degraded
            else -> ShelfpedestalStage.Ready
        }
    }

    private fun reject(): PedestalState {
        lastMark = ShelfpedestalMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfpedestalStage.Failed
        lastMark = ShelfpedestalMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): PedestalState {
        state = PedestalState(
            spec = PedestalSpec(baseHeightMm = baseHeightMm, totalWeightKg = totalWeightKg),
            stability = stability,
            anchorWall = anchorWall,
        )
        return state
    }
}
