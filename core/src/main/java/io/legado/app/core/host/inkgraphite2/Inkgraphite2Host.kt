package io.legado.app.core.host.inkgraphite2

import io.legado.app.core.host.inkgraphite2.Graphite2Spec
import io.legado.app.core.host.inkgraphite2.Graphite2State
import io.legado.app.core.host.inkgraphite2.Inkgraphite2Event
import io.legado.app.core.host.inkgraphite2.Inkgraphite2Mark
import io.legado.app.core.host.inkgraphite2.Inkgraphite2Stage
import io.legado.app.core.host.inkgraphite2.Inkgraphite2Stats

/**
 * 石墨灰墨状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，粉份 / 黏土钳制与粗糙判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 黏土比例为浮点，非有限输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① powderParts 钳到 [0, 18]，越界计 clamped。
 * - ② clayRatio 钳到 [0, 1]，非有限浮点进 Failed，计 invalid。
 * - ③ sheen = min(1, 粉份/18×0.7 + (1−黏土)×0.3)，钳到 [0,1]。
 * - ④ powderParts < 2 份时 gritty=true，计 gritty（2 不判）。
 * - ⑤ 同一 (powderParts, clayRatio) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / gritty）/ Empty（未设粉份）/ Failed。
 * - ⑦ 未设粉份时黏土动作被拒，计 rejected。
 */
class Inkgraphite2Host {

    private companion object {
        /** 粉份下限（判据①）。 */
        const val POWDER_MIN = 0

        /** 粉份上限（判据①）。 */
        const val POWDER_MAX = 18

        /** 黏土下限（判据②）。 */
        const val CLAY_MIN = 0f

        /** 黏土上限（判据②）。 */
        const val CLAY_MAX = 1f

        /** 粗糙阈值：粉份严格小于此值判 gritty（判据④）。 */
        const val GRITTY_BELOW = 2

        /** 粉份折合光泽权重（判据③）。 */
        const val WEIGHT_POWDER = 0.7f

        /** 黏土折合光泽权重（判据③）。 */
        const val WEIGHT_CLAY = 0.3f

        /** 粉份归一满量程（判据③）。 */
        const val POWDER_FULL = 18f
    }

    /** 当前石墨灰快照（不可变，外部只读）；未设粉份时规格为零值。 */
    var state: Graphite2State = Graphite2State(
        spec = Graphite2Spec(powderParts = POWDER_MIN, clayRatio = CLAY_MIN),
        sheen = 0f,
        gritty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkgraphite2Stage = Inkgraphite2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkgraphite2Mark = Inkgraphite2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkgraphite2Stats = Inkgraphite2Stats.Empty
        private set

    /** 粉份是否已设置；未设置落 Empty（判据⑥）。 */
    private var powderSet: Boolean = false

    /** 当前归一后的粉份份数。 */
    private var powder: Int = POWDER_MIN

    /** 当前归一后的黏土比例。 */
    private var clay: Float = CLAY_MIN

    /** 黏土是否已设置；齐套前占位默认值不参与幂等旧值判定。 */
    private var claySet: Boolean = false

    /** 当前墨面光泽。 */
    private var sheen: Float = 0f

    /** 当前是否粗糙。 */
    private var gritty: Boolean = false

    /** 降级置位：发生过 clamped / gritty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkgraphite2Event): Graphite2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkgraphite2Event.SetPowder -> onSetPowder(event.n)
            is Inkgraphite2Event.SetClay -> onSetClay(event.v)
            Inkgraphite2Event.Reset -> onReset()
        }
    }

    private fun onSetPowder(n: Int): Graphite2State {
        if (stage == Inkgraphite2Stage.Failed) {
            return reject()
        }
        val clamped = n < POWDER_MIN || n > POWDER_MAX
        val powderClamped = n.coerceIn(POWDER_MIN, POWDER_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (powderSet && claySet && powderClamped == powder && clay == this.clay) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkgraphite2Mark.IDEMPOTENT
            return publish()
        }

        powder = powderClamped
        powderSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gritty) {
            degraded = true
            stats = stats.copy(grittyCount = stats.grittyCount + 1)
        }
        lastMark = when {
            gritty -> Inkgraphite2Mark.GRITTY
            clamped -> Inkgraphite2Mark.CLAMPED
            else -> Inkgraphite2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetClay(v: Float): Graphite2State {
        if (stage == Inkgraphite2Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设粉份时黏土动作被拒，快照保持空态。
        if (!powderSet) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("黏土比例含非有限浮点：$v")
            return state
        }

        val clamped = v < CLAY_MIN || v > CLAY_MAX
        val clayClamped = v.coerceIn(CLAY_MIN, CLAY_MAX)
        // 判据⑤：归一后规格完全相同才幂等；黏土齐套前占位值不参与旧值判定。
        if (claySet && clayClamped == clay && powder == this.powder) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkgraphite2Mark.IDEMPOTENT
            return publish()
        }

        clay = clayClamped
        claySet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gritty) {
            degraded = true
            stats = stats.copy(grittyCount = stats.grittyCount + 1)
        }
        lastMark = when {
            gritty -> Inkgraphite2Mark.GRITTY
            clamped -> Inkgraphite2Mark.CLAMPED
            else -> Inkgraphite2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 光泽 = 粉份/18×0.7 + (1−黏土)×0.3，钳到 [0,1]；粗糙 = 粉份 < 2（判据③④）。 */
    private fun recompute() {
        val powderPart = powder.toFloat() / POWDER_FULL * WEIGHT_POWDER
        val clayPart = (1f - clay) * WEIGHT_CLAY
        sheen = minOf(1f, powderPart + clayPart).coerceIn(0f, 1f)
        gritty = powder < GRITTY_BELOW
    }

    private fun onReset(): Graphite2State {
        powderSet = false
        powder = POWDER_MIN
        clay = CLAY_MIN
        claySet = false
        sheen = 0f
        gritty = false
        degraded = false
        stage = Inkgraphite2Stage.Empty
        reason = null
        lastMark = Inkgraphite2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkgraphite2Stage.Failed) {
            return
        }
        stage = when {
            !powderSet -> Inkgraphite2Stage.Empty
            degraded -> Inkgraphite2Stage.Degraded
            else -> Inkgraphite2Stage.Ready
        }
    }

    private fun reject(): Graphite2State {
        lastMark = Inkgraphite2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkgraphite2Stage.Failed
        lastMark = Inkgraphite2Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): Graphite2State {
        state = Graphite2State(
            spec = Graphite2Spec(powderParts = powder, clayRatio = clay),
            sheen = sheen,
            gritty = gritty,
        )
        return state
    }
}
