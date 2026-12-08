package io.legado.app.core.host.inkwell

import io.legado.app.core.host.inkwell.InkwellEvent
import io.legado.app.core.host.inkwell.InkwellMark
import io.legado.app.core.host.inkwell.InkwellStage
import io.legado.app.core.host.inkwell.InkwellState
import io.legado.app.core.host.inkwell.InkwellStats
import io.legado.app.core.host.inkwell.WellSpec

/**
 * 墨池状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，消耗与补水规则收口在
 * 本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① capacityMl 钳到 [0.5, 50] ml，越界计 clamped。
 * - ② Consume 的 ml ≤ 0 被拒，计 rejected。
 * - ③ 消耗后 level 钳到 [0, capacity]，余量不足按剩余扣减，计 starved。
 * - ④ level < capacity × 0.15 时 dryWarn=true，计 warned。
 * - ⑤ Refill 超过容量部分不累加，计 overflow。
 * - ⑥ 四态 Ready / Degraded（clamped / starved / overflow）/ Empty（未设容量）/ Failed。
 */
class InkwellHost {

    private companion object {
        /** 容量下限 ml（判据①）。 */
        const val CAPACITY_MIN = 0.5f

        /** 容量上限 ml（判据①）。 */
        const val CAPACITY_MAX = 50f

        /** 干涩预警比例：容量的 15%（判据④）。 */
        const val DRY_RATIO = 0.15f
    }

    /** 当前墨池快照（不可变，外部只读）。 */
    var state: InkwellState = InkwellState(spec = WellSpec(0f, 0f), dryWarn = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkwellStage = InkwellStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkwellMark = InkwellMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkwellStats = InkwellStats.Empty
        private set

    /** 当前容量；null 表示未设容量（Empty）。 */
    private var capacity: Float? = null

    /** 当前墨量 ml。 */
    private var level: Float = 0f

    /** 当前干涩预警标记（快照回读）。 */
    private var dryWarn: Boolean = false

    /** 上一帧干涩状态：用于 false→true 边沿触发，避免同一记录被多个入口重复计次。 */
    private var wasDryWarn: Boolean = false

    /** 降级置位：发生过 clamped / starved / overflow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkwellEvent): InkwellState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkwellEvent.DataReady -> onDataReady(event.spec)
            is InkwellEvent.Consume -> onConsume(event.ml)
            is InkwellEvent.Refill -> onRefill(event.ml)
            is InkwellEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: WellSpec): InkwellState {
        if (stage == InkwellStage.Failed) {
            return reject()
        }
        if (!raw.level.isFinite() || !raw.capacityMl.isFinite()) {
            fail("墨量规格含非有限浮点值：$raw")
            return state
        }
        val capClamped = raw.capacityMl < CAPACITY_MIN || raw.capacityMl > CAPACITY_MAX
        val cap = raw.capacityMl.coerceIn(CAPACITY_MIN, CAPACITY_MAX)
        val levelClamped = raw.level < 0f || raw.level > cap
        capacity = cap
        level = raw.level.coerceIn(0f, cap)
        if (capClamped || levelClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkwellMark.CLAMPED
        } else {
            lastMark = InkwellMark.PLAIN
        }
        refreshDryWarn()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onConsume(ml: Float): InkwellState {
        if (stage == InkwellStage.Failed) {
            return reject()
        }
        val cap = capacity
        if (cap == null) {
            return reject()
        }
        if (ml <= 0f) {
            return reject()
        }
        if (!ml.isFinite()) {
            fail("消耗墨量含非有限浮点值：$ml")
            return state
        }
        val starved = ml > level
        val consumed = if (starved) level else ml
        level = (level - consumed).coerceIn(0f, cap)
        if (starved) {
            degraded = true
            stats = stats.copy(starvedCount = stats.starvedCount + 1)
            lastMark = InkwellMark.STARVED
        } else {
            lastMark = InkwellMark.PLAIN
        }
        refreshDryWarn()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onRefill(ml: Float): InkwellState {
        if (stage == InkwellStage.Failed) {
            return reject()
        }
        val cap = capacity
        if (cap == null) {
            return reject()
        }
        if (ml <= 0f) {
            return reject()
        }
        if (!ml.isFinite()) {
            fail("补水量含非有限浮点值：$ml")
            return state
        }
        val overflow = level + ml > cap
        level = if (overflow) cap else level + ml
        if (overflow) {
            degraded = true
            stats = stats.copy(overflowCount = stats.overflowCount + 1)
            lastMark = InkwellMark.OVERFLOW
        } else {
            lastMark = InkwellMark.PLAIN
        }
        refreshDryWarn()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): InkwellState {
        capacity = null
        level = 0f
        dryWarn = false
        wasDryWarn = false
        degraded = false
        stage = InkwellStage.Empty
        reason = null
        lastMark = InkwellMark.PLAIN
        return publish()
    }

    /** 干涩判定：墨量低于容量 15%（判据④）；未设容量时不预警。 */
    private fun currentDryWarn(): Boolean {
        val cap = capacity ?: return false
        return level < cap * DRY_RATIO
    }

    /** 合取从属标记：只在 false→true 边沿累计，三个入口共用本段判定，同一条记录不双计。 */
    private fun refreshDryWarn() {
        val next = currentDryWarn()
        if (next && !wasDryWarn) {
            stats = stats.copy(warnedCount = stats.warnedCount + 1)
        }
        wasDryWarn = next
        dryWarn = next
    }

    private fun refreshStage() {
        if (stage == InkwellStage.Failed) {
            return
        }
        stage = when {
            capacity == null -> InkwellStage.Empty
            degraded -> InkwellStage.Degraded
            else -> InkwellStage.Ready
        }
    }

    private fun reject(): InkwellState {
        lastMark = InkwellMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkwellStage.Failed
        lastMark = InkwellMark.INVALID
    }

    private fun publish(): InkwellState {
        state = InkwellState(
            spec = WellSpec(level = level, capacityMl = capacity ?: 0f),
            dryWarn = dryWarn,
        )
        return state
    }
}
