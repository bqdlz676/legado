package io.legado.app.core.host.inkslab

import io.legado.app.core.host.inkslab.InkslabEvent
import io.legado.app.core.host.inkslab.InkslabMark
import io.legado.app.core.host.inkslab.InkslabStage
import io.legado.app.core.host.inkslab.InkslabStats
import io.legado.app.core.host.inkslab.SlabSpec
import io.legado.app.core.host.inkslab.SlabState
import kotlin.math.min

/**
 * 墨石台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墨浓度与续水
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① waterMl 钳到 [0, 30]，越界计 clamped。
 * - ② grindTurns 钳到 [0, 600]，越界计 clamped。
 * - ③ density = min(1, water/20×0.4 + turns/600×0.6)，钳到 [0, 1]。
 * - ④ waterMl < 2 且 grindTurns > 100 时 needWater=true，计 needWater。
 * - ⑤ 同 water+turns 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / needWater）/ Empty（未设水量）/ Failed。
 */
class InkslabHost {

    private companion object {
        /** 水量下限（判据①）。 */
        const val WATER_MIN = 0f

        /** 水量上限（判据①）。 */
        const val WATER_MAX = 30f

        /** 圈数下限（判据②）。 */
        const val TURNS_MIN = 0

        /** 圈数上限（判据②）。 */
        const val TURNS_MAX = 600

        /** 水量折算分母（判据③）。 */
        const val WATER_DIV = 20f

        /** 水量权重（判据③）。 */
        const val WATER_WEIGHT = 0.4f

        /** 圈数折算分母（判据③）。 */
        const val TURNS_DIV = 600f

        /** 圈数权重（判据③）。 */
        const val TURNS_WEIGHT = 0.6f

        /** 浓度归一上限（判据③）。 */
        const val DENSITY_MAX = 1f

        /** 续水判定水量阈值（判据④）。 */
        const val DRY_WATER = 2f

        /** 续水判定圈数阈值（判据④）。 */
        const val DRY_TURNS = 100
    }

    /** 当前砚台快照（不可变，外部只读）。 */
    var state: SlabState = SlabState(
        spec = SlabSpec(waterMl = 0f, grindTurns = 0),
        density = 0f,
        needWater = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkslabStage = InkslabStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkslabMark = InkslabMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkslabStats = InkslabStats.Empty
        private set

    /** 水量是否已设置；未设置落 Empty（判据⑥）。 */
    private var waterSet: Boolean = false

    /** 当前水量（钳制后）。 */
    private var water: Float = 0f

    /** 当前研磨圈数（钳制后）。 */
    private var turns: Int = 0

    /** 上一条原始水量；用于判据⑤幂等比对。 */
    private var lastRawWater: Float? = null

    /** 上一条原始圈数；用于判据⑤幂等比对。 */
    private var lastRawTurns: Int? = null

    /** 当前需续水标记（快照回读）。 */
    private var needWater: Boolean = false

    /** 上一帧需续水状态：用于 false→true 边沿触发，避免同一记录被两个 setter 重复计次。 */
    private var wasNeedWater: Boolean = false

    /** 降级置位：发生过 clamped / needWater 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkslabEvent): SlabState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkslabEvent.SetWater -> onSetWater(event.ml)
            is InkslabEvent.SetTurns -> onSetTurns(event.n)
            InkslabEvent.Reset -> onReset()
        }
    }

    private fun onSetWater(ml: Float): SlabState {
        if (stage == InkslabStage.Failed) {
            return reject()
        }
        if (ml.isNaN() || ml.isInfinite()) {
            fail("水量非有限值：$ml")
            return state
        }

        val clamped = ml < WATER_MIN || ml > WATER_MAX
        water = ml.coerceIn(WATER_MIN, WATER_MAX)
        waterSet = true
        val idempotent = lastRawWater != null && lastRawTurns != null &&
            lastRawWater == ml && lastRawTurns == turns
        lastRawWater = ml
        lastRawTurns = turns

        refreshNeedWater()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkslabMark.CLAMPED
            }
            needWater -> lastMark = InkslabMark.NEED_WATER
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkslabMark.IDEMPOTENT
            }
            else -> lastMark = InkslabMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTurns(n: Int): SlabState {
        if (stage == InkslabStage.Failed) {
            return reject()
        }
        // 判据⑥：未设水量时圈数动作被拒，快照保持空态。
        if (!waterSet) {
            return reject()
        }

        val clamped = n < TURNS_MIN || n > TURNS_MAX
        turns = n.coerceIn(TURNS_MIN, TURNS_MAX)
        val idempotent = lastRawWater != null && lastRawTurns != null &&
            lastRawWater == water && lastRawTurns == n
        lastRawWater = water
        lastRawTurns = n

        refreshNeedWater()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkslabMark.CLAMPED
            }
            needWater -> lastMark = InkslabMark.NEED_WATER
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkslabMark.IDEMPOTENT
            }
            else -> lastMark = InkslabMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SlabState {
        waterSet = false
        water = 0f
        turns = 0
        needWater = false
        wasNeedWater = false
        lastRawWater = null
        lastRawTurns = null
        degraded = false
        stage = InkslabStage.Empty
        reason = null
        lastMark = InkslabMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkslabStage.Failed) {
            return
        }
        stage = when {
            !waterSet -> InkslabStage.Empty
            degraded -> InkslabStage.Degraded
            else -> InkslabStage.Ready
        }
    }

    private fun reject(): SlabState {
        lastMark = InkslabMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkslabStage.Failed
        lastMark = InkslabMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): SlabState {
        val density = computeDensity()
        state = SlabState(
            spec = SlabSpec(waterMl = water, grindTurns = turns),
            density = density,
            needWater = needWater,
        )
        return state
    }

    /** 浓度 = min(1, 水/20×0.4 + 圈/600×0.6)，钳到 [0, 1]（判据③）。 */
    private fun computeDensity(): Float {
        val waterPart = water / WATER_DIV * WATER_WEIGHT
        val turnsPart = turns.toFloat() / TURNS_DIV * TURNS_WEIGHT
        val raw = waterPart + turnsPart
        return min(DENSITY_MAX, raw.coerceIn(0f, DENSITY_MAX))
    }

    /** 水 < 2 且圈数 > 100 判需续水（判据④）。 */
    private fun needsWater(): Boolean = water < DRY_WATER && turns > DRY_TURNS

    /** 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。 */
    private fun refreshNeedWater() {
        val next = needsWater()
        if (next && !wasNeedWater) {
            degraded = true
            stats = stats.copy(needWaterCount = stats.needWaterCount + 1)
        }
        wasNeedWater = next
        needWater = next
    }
}
