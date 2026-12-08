package io.legado.app.core.host.shelfswing

import io.legado.app.core.host.shelfswing.ShelfswingEvent
import io.legado.app.core.host.shelfswing.ShelfswingMark
import io.legado.app.core.host.shelfswing.ShelfswingStage
import io.legado.app.core.host.shelfswing.ShelfswingStats
import io.legado.app.core.host.shelfswing.SwingSpec
import io.legado.app.core.host.shelfswing.SwingState
import kotlin.math.min

/**
 * 书架翻板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，翻面角与书重钳制、
 * 阻力折算与锁止判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① flipDeg 钳到 [0, 90]，越界计 clamped。
 * - ② bookKg 钳到 [0, 20]，越界计 clamped。
 * - ③ resistance = min(1, bookKg/15 × (flipDeg/90))，钳到 [0, 1]。
 * - ④ resistance > 0.7 时 latch=true，计 latch。
 * - ⑤ 同 flip+weight 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / latch）/ Empty（未设翻角）/ Failed。
 */
class ShelfswingHost {

    private companion object {
        /** 翻面角下限（判据①）。 */
        const val FLIP_MIN = 0f

        /** 翻面角上限（判据①）。 */
        const val FLIP_MAX = 90f

        /** 书重下限（判据②）。 */
        const val WEIGHT_MIN = 0f

        /** 书重上限（判据②）。 */
        const val WEIGHT_MAX = 20f

        /** 满载基准（判据③）。 */
        const val WEIGHT_BASE = 15f

        /** 满角基准（判据③）。 */
        const val FLIP_BASE = 90f

        /** 阻力上限（判据③）。 */
        const val RESISTANCE_MAX = 1f

        /** 锁止阈值：阻力高于该值判需锁止（判据④）。 */
        const val LATCH_RESISTANCE = 0.7f
    }

    /** 当前翻板快照（不可变，外部只读）。 */
    var state: SwingState = SwingState(
        spec = SwingSpec(flipDeg = 0f, bookKg = 0f),
        resistance = 0f,
        latch = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfswingStage = ShelfswingStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfswingMark = ShelfswingMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfswingStats = ShelfswingStats.Empty
        private set

    /** 当前翻面角（已钳制）。 */
    private var flipDeg: Float = 0f

    /** 当前书重（已钳制）。 */
    private var bookKg: Float = 0f

    /** 是否已设翻角（判据⑥ Empty 口径）。 */
    private var flipKnown: Boolean = false

    /** 是否已设书重；未设前落闩标记不按默认 0 误判（次维齐套守卫）。 */
    private var weightKnown: Boolean = false

    /** 当前锁止标志（快照回读）。 */
    private var latch: Boolean = false

    /** 当前阻力（快照回读）。 */
    private var resistance: Float = 0f

    /** 上一条原始翻面角；用于判据⑤幂等比对。 */
    private var rawDeg: Float? = null

    /** 上一条原始书重；用于判据⑤幂等比对。 */
    private var rawKg: Float? = null

    /** 降级置位：发生过 clamped / latch 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfswingEvent): SwingState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfswingEvent.SetFlip -> onSetFlip(event.deg)
            is ShelfswingEvent.SetWeight -> onSetWeight(event.kg)
            ShelfswingEvent.Reset -> onReset()
        }
    }

    private fun onSetFlip(deg: Float): SwingState {
        if (stage == ShelfswingStage.Failed) {
            return reject()
        }
        if (deg.isNaN() || deg.isInfinite()) {
            fail("翻面角非有限值：$deg")
            return state
        }
        flipKnown = true

        // 判据⑤：连续同翻角同书重幂等；守卫按本维 raw 入参 + 另一维未设或相等判定，
        // 幂等不抢先于钳制 / 锁止判定，IDEMPOTENT 不顶掉 CLAMPED / LATCH。
        val idempotent = rawDeg != null && rawDeg == deg && (rawKg == null || rawKg == bookKg)

        val clamped = deg < FLIP_MIN || deg > FLIP_MAX
        flipDeg = deg.coerceIn(FLIP_MIN, FLIP_MAX)
        rawDeg = deg

        recomputeResistance()
        // 判据④：书重维未上报时不按默认 0 复合误判落闩；齐套后按 false→true 跃迁落账一次。
        val wasLatch = latch
        val latchNow = weightKnown && resistance > LATCH_RESISTANCE
        latch = latchNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfswingMark.CLAMPED
            }
            latchNow -> {
                degraded = true
                if (!wasLatch) {
                    stats = stats.copy(latchCount = stats.latchCount + 1)
                }
                lastMark = ShelfswingMark.LATCH
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfswingMark.IDEMPOTENT
            }
            else -> lastMark = ShelfswingMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetWeight(kg: Float): SwingState {
        if (stage == ShelfswingStage.Failed) {
            return reject()
        }
        // 判据⑥：未设翻角时书重动作被拒，快照保持 Empty。
        if (!flipKnown) {
            return reject()
        }
        if (kg.isNaN() || kg.isInfinite()) {
            fail("书重非有限值：$kg")
            return state
        }

        // 判据⑤：连续同书重同翻角幂等；守卫按本维 raw 入参 + 另一维未设或相等判定。
        val idempotent = rawKg != null && rawKg == kg && (rawDeg == null || rawDeg == flipDeg)

        val clamped = kg < WEIGHT_MIN || kg > WEIGHT_MAX
        bookKg = kg.coerceIn(WEIGHT_MIN, WEIGHT_MAX)
        weightKnown = true
        rawKg = kg

        recomputeResistance()
        val wasLatch = latch
        val latchNow = resistance > LATCH_RESISTANCE
        latch = latchNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfswingMark.CLAMPED
            }
            latchNow -> {
                degraded = true
                if (!wasLatch) {
                    stats = stats.copy(latchCount = stats.latchCount + 1)
                }
                lastMark = ShelfswingMark.LATCH
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfswingMark.IDEMPOTENT
            }
            else -> lastMark = ShelfswingMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): SwingState {
        flipDeg = 0f
        bookKg = 0f
        flipKnown = false
        weightKnown = false
        latch = false
        resistance = 0f
        rawDeg = null
        rawKg = null
        degraded = false
        stage = ShelfswingStage.Empty
        reason = null
        lastMark = ShelfswingMark.PLAIN
        return publish()
    }

    /** 判据③：阻力 = min(1, 书重 / 15 × (翻面角 / 90))，钳到 [0, 1]。 */
    private fun recomputeResistance() {
        val raw = bookKg / WEIGHT_BASE * (flipDeg / FLIP_BASE)
        resistance = min(RESISTANCE_MAX, raw.coerceIn(0f, RESISTANCE_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfswingStage.Failed) {
            return
        }
        stage = when {
            !flipKnown -> ShelfswingStage.Empty
            degraded -> ShelfswingStage.Degraded
            else -> ShelfswingStage.Ready
        }
    }

    private fun reject(): SwingState {
        lastMark = ShelfswingMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfswingStage.Failed
        lastMark = ShelfswingMark.INVALID
    }

    private fun publish(): SwingState {
        state = SwingState(
            spec = SwingSpec(flipDeg = flipDeg, bookKg = bookKg),
            resistance = resistance,
            latch = latch,
        )
        return state
    }
}
