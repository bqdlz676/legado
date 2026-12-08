package io.legado.app.core.host.readingbarrow

import io.legado.app.core.host.readingbarrow.BarrowSpec
import io.legado.app.core.host.readingbarrow.BarrowState
import io.legado.app.core.host.readingbarrow.ReadingbarrowEvent
import io.legado.app.core.host.readingbarrow.ReadingbarrowMark
import io.legado.app.core.host.readingbarrow.ReadingbarrowStage
import io.legado.app.core.host.readingbarrow.ReadingbarrowStats
import kotlin.math.min

/**
 * 阅读书车状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，载书数与轮径钳制、
 * 阻力折算与加轮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① loadCount 钳到 [0, 120]，越界计 clamped。
 * - ② wheelMm 钳到 [30, 200]，越界计 clamped。
 * - ③ resistance = min(1, loadCount / 90 × (100 / wheelMm))，钳到 [0, 1]。
 * - ④ resistance > 0.7 时 needsWheel=true，计 needsWheel。
 * - ⑤ 同 count+wheel 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / needsWheel）/ Empty（未设书数）/ Failed。
 */
class ReadingbarrowHost {

    private companion object {
        /** 载书数下限（判据①）。 */
        const val LOAD_MIN = 0

        /** 载书数上限（判据①）。 */
        const val LOAD_MAX = 120

        /** 轮径下限（判据②）。 */
        const val WHEEL_MIN = 30f

        /** 轮径上限（判据②）。 */
        const val WHEEL_MAX = 200f

        /** 满载基准（判据③）。 */
        const val LOAD_BASE = 90f

        /** 标准轮径（判据③）。 */
        const val WHEEL_BASE = 100f

        /** 阻力上限（判据③）。 */
        const val RESISTANCE_MAX = 1f

        /** 加轮阈值：阻力高于该值判需加轮（判据④）。 */
        const val NEEDS_WHEEL_RESISTANCE = 0.7f

        /** 轮径未设时的兜底轮径，避免除零（边界迂回：壳层尚未注入轮径前按标准轮径估算）。 */
        const val DEFAULT_WHEEL = 100f
    }

    /** 当前书车快照（不可变，外部只读）。 */
    var state: BarrowState = BarrowState(
        spec = BarrowSpec(loadCount = 0, wheelMm = 0f),
        resistance = 0f,
        needsWheel = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbarrowStage = ReadingbarrowStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbarrowMark = ReadingbarrowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbarrowStats = ReadingbarrowStats.Empty
        private set

    /** 当前载书数（已钳制）。 */
    private var loadCount: Int = 0

    /** 当前轮径（已钳制）。 */
    private var wheelMm: Float = 0f

    /** 是否已设书数（判据⑥ Empty 口径）。 */
    private var loadKnown: Boolean = false

    /** 是否已设轮径；未设时按兜底轮径折算阻力。 */
    private var wheelKnown: Boolean = false

    /** 当前加轮标志（快照回读）。 */
    private var needsWheel: Boolean = false

    /** 上一帧加轮标志：合取派生标记只在 false→true 跃迁时计一次，用于边沿触发。 */
    private var wasNeedsWheel: Boolean = false

    /** 当前阻力（快照回读）。 */
    private var resistance: Float = 0f

    /** 上一条原始轮径；用于判据⑤幂等比对。 */
    private var rawWheel: Float? = null

    /** 上一条原始书数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 降级置位：发生过 clamped / needsWheel 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbarrowEvent): BarrowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbarrowEvent.DataReady -> onDataReady(event.n)
            is ReadingbarrowEvent.SetWheel -> onSetWheel(event.mm)
            ReadingbarrowEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(n: Int): BarrowState {
        if (stage == ReadingbarrowStage.Failed) {
            return reject()
        }
        loadKnown = true

        // 判据⑤：连续同书数同轮径幂等，早退不改状态，避免重复累加加轮 / 钳制计数。
        val idempotent = rawWheel != null && rawCount != null && rawCount == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbarrowMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LOAD_MIN || n > LOAD_MAX
        loadCount = n.coerceIn(LOAD_MIN, LOAD_MAX)
        rawCount = n

        recomputeResistance()
        needsWheel = resistance > NEEDS_WHEEL_RESISTANCE
        commitNeedsWheelTransition()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbarrowMark.CLAMPED
            }
            needsWheel -> lastMark = ReadingbarrowMark.NEEDS_WHEEL
            else -> lastMark = ReadingbarrowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWheel(mm: Float): BarrowState {
        if (stage == ReadingbarrowStage.Failed) {
            return reject()
        }
        // 判据⑥：未设书数时轮径动作被拒，快照保持 Empty。
        if (!loadKnown) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("轮径非有限值：$mm")
            return state
        }

        // 判据⑤：连续同轮径同书数幂等，早退不改状态。
        val idempotent = rawWheel != null && rawWheel == mm && rawCount != null && rawCount == loadCount
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbarrowMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < WHEEL_MIN || mm > WHEEL_MAX
        wheelMm = mm.coerceIn(WHEEL_MIN, WHEEL_MAX)
        wheelKnown = true
        rawWheel = mm
        rawCount = loadCount

        recomputeResistance()
        needsWheel = resistance > NEEDS_WHEEL_RESISTANCE
        commitNeedsWheelTransition()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbarrowMark.CLAMPED
            }
            needsWheel -> lastMark = ReadingbarrowMark.NEEDS_WHEEL
            else -> lastMark = ReadingbarrowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BarrowState {
        loadCount = 0
        wheelMm = 0f
        loadKnown = false
        wheelKnown = false
        needsWheel = false
        wasNeedsWheel = false
        resistance = 0f
        rawWheel = null
        rawCount = null
        degraded = false
        stage = ReadingbarrowStage.Empty
        reason = null
        lastMark = ReadingbarrowMark.PLAIN
        return publish()
    }

    /**
     * 加轮由载书数与轮径合取派生，不归任一 setter：只在 false→true 跃迁时计一次，
     * 两入口共用本段，避免同一加轮态被第二个字段事件重复累计。
     */
    private fun commitNeedsWheelTransition() {
        val became = needsWheel && !wasNeedsWheel
        if (became) {
            degraded = true
            stats = stats.copy(needsWheelCount = stats.needsWheelCount + 1)
        }
        wasNeedsWheel = needsWheel
    }

    /** 判据③：阻力 = min(1, 载书数 / 90 × (100 / 轮径))，钳到 [0, 1]。 */
    private fun recomputeResistance() {
        val wheel = if (wheelKnown) wheelMm else DEFAULT_WHEEL
        val raw = loadCount.toFloat() / LOAD_BASE * (WHEEL_BASE / wheel)
        resistance = min(RESISTANCE_MAX, raw.coerceIn(0f, RESISTANCE_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingbarrowStage.Failed) {
            return
        }
        stage = when {
            !loadKnown -> ReadingbarrowStage.Empty
            degraded -> ReadingbarrowStage.Degraded
            else -> ReadingbarrowStage.Ready
        }
    }

    private fun reject(): BarrowState {
        lastMark = ReadingbarrowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingbarrowStage.Failed
        lastMark = ReadingbarrowMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): BarrowState {
        state = BarrowState(
            spec = BarrowSpec(loadCount = loadCount, wheelMm = wheelMm),
            resistance = resistance,
            needsWheel = needsWheel,
        )
        return state
    }
}
