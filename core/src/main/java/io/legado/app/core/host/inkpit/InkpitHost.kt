package io.legado.app.core.host.inkpit

import io.legado.app.core.host.inkpit.InkpitEvent
import io.legado.app.core.host.inkpit.InkpitMark
import io.legado.app.core.host.inkpit.InkpitStage
import io.legado.app.core.host.inkpit.InkpitStats
import io.legado.app.core.host.inkpit.PitSpec
import io.legado.app.core.host.inkpit.PitState
import kotlin.math.min

/**
 * 墨池坑状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，坑深 / 水量钳制与
 * 溢出判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① depthMm 钳到 [1, 12]，越界计 clamped。
 * - ② waterMl 钳到 [0, 40]，越界计 clamped。
 * - ③ reserve = min(1, waterMl / (depthMm × 3))，钳到 [0, 1]。
 * - ④ waterMl > depthMm × 3 时 overflow=true，计 overflow。
 * - ⑤ 同 depth+water 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / overflow）/ Empty（未设坑深）/ Failed。
 */
class InkpitHost {

    private companion object {
        /** 坑深下限（判据①）。 */
        const val DEPTH_MIN = 1f

        /** 坑深上限（判据①）。 */
        const val DEPTH_MAX = 12f

        /** 水量下限（判据②）。 */
        const val WATER_MIN = 0f

        /** 水量上限（判据②）。 */
        const val WATER_MAX = 40f

        /** 每 mm 坑深对应的容墨量（ml）（判据③④）。 */
        const val DEPTH_PER_CAPACITY = 3f

        /** 储墨余量归一上限（判据③）。 */
        const val RESERVE_MAX = 1f
    }

    /** 当前砚池快照（不可变，外部只读）。 */
    var state: PitState = PitState(
        spec = PitSpec(depthMm = DEPTH_MIN, waterMl = WATER_MIN),
        reserve = 0f,
        overflow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpitStage = InkpitStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpitMark = InkpitMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpitStats = InkpitStats.Empty
        private set

    /** 坑深是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasDepth: Boolean = false

    /** 当前坑深（钳制后）。 */
    private var depth: Float = DEPTH_MIN

    /** 当前水量（钳制后）。 */
    private var water: Float = WATER_MIN

    /** 上一条原始坑深；用于判据⑤幂等比对。 */
    private var lastRawDepth: Float? = null

    /** 上一条原始水量；用于判据⑤幂等比对。 */
    private var lastRawWater: Float? = null

    /** 降级置位：发生过 clamped / overflow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpitEvent): PitState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpitEvent.SetDepth -> onSetDepth(event.mm)
            is InkpitEvent.SetWater -> onSetWater(event.ml)
            InkpitEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(mm: Float): PitState {
        if (stage == InkpitStage.Failed) {
            return reject()
        }
        if (!mm.isFinite()) {
            return fail("坑深非有限值：$mm")
        }

        val clamped = mm < DEPTH_MIN || mm > DEPTH_MAX
        depth = mm.coerceIn(DEPTH_MIN, DEPTH_MAX)
        hasDepth = true
        val idempotent = lastRawDepth != null && lastRawWater != null &&
            lastRawWater == water && lastRawDepth == mm
        lastRawDepth = mm
        lastRawWater = water

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpitMark.CLAMPED
            }
            isOverflow() -> {
                degraded = true
                stats = stats.copy(overflowCount = stats.overflowCount + 1)
                lastMark = InkpitMark.OVERFLOW
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkpitMark.IDEMPOTENT
            }
            else -> lastMark = InkpitMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetWater(ml: Float): PitState {
        if (stage == InkpitStage.Failed) {
            return reject()
        }
        // 判据⑥：未设坑深时水量动作被拒，快照保持空态。
        if (!hasDepth) {
            return reject()
        }
        if (!ml.isFinite()) {
            return fail("水量非有限值：$ml")
        }

        val clamped = ml < WATER_MIN || ml > WATER_MAX
        water = ml.coerceIn(WATER_MIN, WATER_MAX)
        val idempotent = lastRawDepth != null && lastRawWater != null &&
            lastRawDepth == depth && lastRawWater == ml
        lastRawDepth = depth
        lastRawWater = ml

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpitMark.CLAMPED
            }
            isOverflow() -> {
                degraded = true
                stats = stats.copy(overflowCount = stats.overflowCount + 1)
                lastMark = InkpitMark.OVERFLOW
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkpitMark.IDEMPOTENT
            }
            else -> lastMark = InkpitMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): PitState {
        depth = DEPTH_MIN
        water = WATER_MIN
        hasDepth = false
        lastRawDepth = null
        lastRawWater = null
        degraded = false
        stage = InkpitStage.Empty
        reason = null
        lastMark = InkpitMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkpitStage.Failed) {
            return
        }
        stage = when {
            !hasDepth -> InkpitStage.Empty
            degraded -> InkpitStage.Degraded
            else -> InkpitStage.Ready
        }
    }

    private fun reject(): PitState {
        lastMark = InkpitMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): PitState {
        stage = InkpitStage.Failed
        reason = message
        lastMark = InkpitMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PitState {
        val reserve = computeReserve()
        state = PitState(
            spec = PitSpec(depthMm = depth, waterMl = water),
            reserve = reserve,
            overflow = isOverflow(),
        )
        return state
    }

    /** 储墨余量 = min(1, water / (depth × 3))，钳到 [0, 1]（判据③）。 */
    private fun computeReserve(): Float {
        val capacity = depth * DEPTH_PER_CAPACITY
        if (capacity <= 0f) {
            return 0f
        }
        val raw = water / capacity
        return min(RESERVE_MAX, raw.coerceIn(0f, RESERVE_MAX))
    }

    /** 水量 > 坑深 × 3 即溢出（判据④）。 */
    private fun isOverflow(): Boolean = water > depth * DEPTH_PER_CAPACITY
}
