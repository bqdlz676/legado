package io.legado.app.core.host.shelfhinge

import io.legado.app.core.host.shelfhinge.HingeSpec
import io.legado.app.core.host.shelfhinge.HingeState
import io.legado.app.core.host.shelfhinge.ShelfhingeEvent
import io.legado.app.core.host.shelfhinge.ShelfhingeMark
import io.legado.app.core.host.shelfhinge.ShelfhingeStage
import io.legado.app.core.host.shelfhinge.ShelfhingeStats
import kotlin.math.min

/**
 * 书铰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，负荷比 / 双铰
 * 公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① openDeg 钳到 [0,180] 度，越界计 clamped。
 * - ② bookWeightKg 钳到 [0.05,8] 千克，越界计 clamped。
 * - ③ loadRatio = min(1, 书重/6 × (1 + 角度/180 × 0.6))。
 * - ④ openDeg > 150 且 bookWeightKg > 4.5 时 doubleHinge = true，计 doubleHinge。
 * - ⑤ 同一 (openDeg, bookWeightKg) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / doubleHinge）/ Empty（未设角度）/ Failed。
 */
class ShelfhingeHost {

    private companion object {
        /** 开合角度下限（度，判据①）。 */
        const val OPEN_MIN = 0f

        /** 开合角度上限（度，判据①）。 */
        const val OPEN_MAX = 180f

        /** 书重下限（千克，判据②）。 */
        const val WEIGHT_MIN = 0.05f

        /** 书重上限（千克，判据②）。 */
        const val WEIGHT_MAX = 8f

        /** 负荷比重量折算除数（判据③）。 */
        const val WEIGHT_DIVISOR = 6f

        /** 负荷比角度增长系数（判据③）。 */
        const val OPEN_FACTOR = 0.6f

        /** 角度满档折算分母（判据③）。 */
        const val OPEN_FULL = 180f

        /** 负荷比上限（判据③）。 */
        const val LOAD_CAP = 1f

        /** 双铰触发角度阈值（度，判据④）。 */
        const val DOUBLE_OPEN = 150f

        /** 双铰触发重量阈值（千克，判据④）。 */
        const val DOUBLE_WEIGHT = 4.5f
    }

    /** 当前书铰快照（不可变，外部只读）。 */
    var state: HingeState = HingeState(
        spec = HingeSpec(openDeg = 0f, bookWeightKg = 0f),
        loadRatio = 0f,
        doubleHinge = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfhingeStage = ShelfhingeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfhingeMark = ShelfhingeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfhingeStats = ShelfhingeStats.Empty
        private set

    /** 角度是否已设置；未设置落 Empty（判据⑥）。 */
    private var openSet: Boolean = false

    /** 书重是否已上报；双铰判定需两维齐套（判据④）。 */
    private var weightSet: Boolean = false

    /** 当前归一后的开合角度（度）。 */
    private var openDeg: Float = 0f

    /** 当前归一后的书重（千克）。 */
    private var bookWeightKg: Float = 0f

    /** 当前负荷比。 */
    private var loadRatio: Float = 0f

    /** 当前是否需要双铰。 */
    private var doubleHinge: Boolean = false

    /** 降级置位：发生过 clamped / doubleHinge 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfhingeEvent): HingeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfhingeEvent.SetOpen -> onSetOpen(event.deg)
            is ShelfhingeEvent.SetWeight -> onSetWeight(event.kg)
            ShelfhingeEvent.Reset -> onReset()
        }
    }

    private fun onSetOpen(deg: Float): HingeState {
        if (stage == ShelfhingeStage.Failed) {
            return reject()
        }
        if (deg.isNaN() || deg.isInfinite()) {
            fail("角度含非有限浮点：$deg")
            return state
        }

        val clamped = deg < OPEN_MIN || deg > OPEN_MAX
        val open = deg.coerceIn(OPEN_MIN, OPEN_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (openSet && open == openDeg && bookWeightKg == this.bookWeightKg) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfhingeMark.IDEMPOTENT
            return publish()
        }

        openDeg = open
        openSet = true
        // 判据④：书重未上报时不据默认零值判双铰；齐套后按 false→true 跃迁落账一次。
        val wasHinge = doubleHinge
        recompute()
        val hingeNow = weightSet && openDeg > DOUBLE_OPEN && bookWeightKg > DOUBLE_WEIGHT
        doubleHinge = hingeNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (hingeNow) {
            degraded = true
            if (!wasHinge) {
                stats = stats.copy(doubleHingeCount = stats.doubleHingeCount + 1)
            }
        }
        lastMark = when {
            clamped -> ShelfhingeMark.CLAMPED
            hingeNow -> ShelfhingeMark.DOUBLE_HINGE
            else -> ShelfhingeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWeight(kg: Float): HingeState {
        if (stage == ShelfhingeStage.Failed) {
            return reject()
        }
        if (kg.isNaN() || kg.isInfinite()) {
            fail("书重含非有限浮点：$kg")
            return state
        }

        val clamped = kg < WEIGHT_MIN || kg > WEIGHT_MAX
        val weight = kg.coerceIn(WEIGHT_MIN, WEIGHT_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (openSet && weight == bookWeightKg && openDeg == this.openDeg) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfhingeMark.IDEMPOTENT
            return publish()
        }

        bookWeightKg = weight
        weightSet = true
        // 判据④：只在 false→true 跃迁时落一次双铰账，重复落定事件不重复累计。
        val wasHinge = doubleHinge
        recompute()
        val hingeNow = openDeg > DOUBLE_OPEN && bookWeightKg > DOUBLE_WEIGHT
        doubleHinge = hingeNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (hingeNow) {
            degraded = true
            if (!wasHinge) {
                stats = stats.copy(doubleHingeCount = stats.doubleHingeCount + 1)
            }
        }
        lastMark = when {
            clamped -> ShelfhingeMark.CLAMPED
            hingeNow -> ShelfhingeMark.DOUBLE_HINGE
            else -> ShelfhingeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 负荷比 = min(1, 书重/6 × (1 + 角度/180 × 0.6))（判据③）；双铰判定在两个 setter 内按齐套守卫落账（判据④）。 */
    private fun recompute() {
        loadRatio = min(
            LOAD_CAP,
            bookWeightKg / WEIGHT_DIVISOR * (1f + openDeg / OPEN_FULL * OPEN_FACTOR),
        )
    }

    private fun onReset(): HingeState {
        openSet = false
        weightSet = false
        openDeg = 0f
        bookWeightKg = 0f
        loadRatio = 0f
        doubleHinge = false
        degraded = false
        stage = ShelfhingeStage.Empty
        reason = null
        lastMark = ShelfhingeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfhingeStage.Failed) {
            return
        }
        stage = when {
            !openSet -> ShelfhingeStage.Empty
            degraded -> ShelfhingeStage.Degraded
            else -> ShelfhingeStage.Ready
        }
    }

    private fun reject(): HingeState {
        lastMark = ShelfhingeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfhingeStage.Failed
        lastMark = ShelfhingeMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): HingeState {
        state = HingeState(
            spec = HingeSpec(openDeg = openDeg, bookWeightKg = bookWeightKg),
            loadRatio = loadRatio,
            doubleHinge = doubleHinge,
        )
        return state
    }
}
