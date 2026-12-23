package io.legado.app.core.host.inkredochre

import io.legado.app.core.host.inkredochre.InkredochreEvent
import io.legado.app.core.host.inkredochre.InkredochreMark
import io.legado.app.core.host.inkredochre.InkredochreStage
import io.legado.app.core.host.inkredochre.InkredochreStats
import io.legado.app.core.host.inkredochre.RedochreSpec
import io.legado.app.core.host.inkredochre.RedochreState
import kotlin.math.min

/**
 * 红赭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，含铁量 / 细度钳制、
 * 饱和折算与发暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ironContent 钳到 [0, 1]，越界计 clamped。
 * - ② finenessPct 钳到 [0, 100]，越界计 clamped。
 * - ③ brickRed = min(1, 铁×0.7 + 细/100×0.3)，钳到 [0, 1]。
 * - ④ finenessPct < 20 时 darkened=true，计 darkened。
 * - ⑤ 同比同细幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / darkened）/ Empty（未设含铁）/ Failed。
 */
class InkredochreHost {

    private companion object {
        /** 含铁量下限（判据①）。 */
        const val IRON_MIN = 0f

        /** 含铁量上限（判据①）。 */
        const val IRON_MAX = 1f

        /** 含铁量项权重（判据③）。 */
        const val IRON_WEIGHT = 0.7f

        /** 细度下限（判据②）。 */
        const val FINE_MIN = 0

        /** 细度上限（判据②）。 */
        const val FINE_MAX = 100

        /** 细度归一基准：100% 满幅（判据③）。 */
        const val FINE_BASE = 100f

        /** 细度项权重（判据③）。 */
        const val FINE_WEIGHT = 0.3f

        /** 砖红归一下限（判据③）。 */
        const val BRICK_MIN = 0f

        /** 砖红归一上限（判据③）。 */
        const val BRICK_MAX = 1f

        /** 发暗闸门：细度严格小于 20% 才判发暗（判据④）。 */
        const val DARKENED_GATE = 20
    }

    /** 当前红赭快照（不可变，外部只读）。 */
    var state: RedochreState = RedochreState(
        spec = RedochreSpec(ironContent = IRON_MIN, finenessPct = FINE_MIN),
        brickRed = 0f,
        darkened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkredochreStage = InkredochreStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkredochreMark = InkredochreMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkredochreStats = InkredochreStats.Empty
        private set

    /** 当前含铁量（已钳制）。 */
    private var iron: Float = IRON_MIN

    /** 当前研磨细度（已钳制）。 */
    private var fine: Int = FINE_MIN

    /** 是否已设含铁量（判据⑥ Empty 口径）。 */
    private var ironKnown: Boolean = false

    /** 是否已设细度；未设前不触发发暗标记，避免空数据误报。 */
    private var fineKnown: Boolean = false

    /** 当前发暗标记（快照回读）。 */
    private var darkened: Boolean = false

    /** 当前砖红饱和度（快照回读）。 */
    private var brickRed: Float = 0f

    /** 上一条原始含铁量；用于判据⑤幂等比对。 */
    private var rawIron: Float? = null

    /** 上一条原始细度；用于判据⑤幂等比对。 */
    private var rawFine: Int? = null

    /** 降级置位：发生过 clamped / darkened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkredochreEvent): RedochreState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkredochreEvent.SetIron -> onSetIron(event.v)
            is InkredochreEvent.SetFine -> onSetFine(event.n)
            InkredochreEvent.Reset -> onReset()
        }
    }

    private fun onSetIron(v: Float): RedochreState {
        if (stage == InkredochreStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("含铁量非有限值：$v")
            return state
        }

        // 判据⑤：连续同比同细幂等，早退不改状态，避免重复累加发暗 / 钳制计数。
        val idempotent = rawIron != null && rawIron == v && rawFine != null && rawFine == fine
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkredochreMark.IDEMPOTENT
            return publish()
        }

        ironKnown = true
        val clamped = v < IRON_MIN || v > IRON_MAX
        iron = v.coerceIn(IRON_MIN, IRON_MAX)
        rawIron = v
        rawFine = fine

        recomputeBrick()
        // 发暗由细度闸门判定；含铁事件只回读快照标记，不重复累计发暗计数，避免同态双计。
        darkened = fineKnown && fine < DARKENED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkredochreMark.CLAMPED
        } else {
            lastMark = InkredochreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFine(n: Int): RedochreState {
        if (stage == InkredochreStage.Failed) {
            return reject()
        }
        // 判据⑥：未设含铁量时细度上报被拒，快照保持 Empty。
        if (!ironKnown) {
            return reject()
        }

        // 判据⑤：连续同细同比幂等，早退不改状态。
        val idempotent = rawFine != null && rawFine == n && rawIron != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkredochreMark.IDEMPOTENT
            return publish()
        }

        fineKnown = true
        val clamped = n < FINE_MIN || n > FINE_MAX
        fine = n.coerceIn(FINE_MIN, FINE_MAX)
        rawFine = n

        recomputeBrick()
        darkened = fine < DARKENED_GATE
        // 钳制与发暗两条判定独立：可同时成立，两条计数各落一笔，互不挤占。
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (darkened) {
            degraded = true
            stats = stats.copy(darkenedCount = stats.darkenedCount + 1)
        }
        lastMark = when {
            clamped -> InkredochreMark.CLAMPED
            darkened -> InkredochreMark.DARKENED
            else -> InkredochreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：砖红 = min(1, 铁×0.7 + 细/100×0.3)，再钳到 [0, 1]。 */
    private fun recomputeBrick() {
        val ironPart = iron * IRON_WEIGHT
        val finePart = fine.toFloat() / FINE_BASE * FINE_WEIGHT
        val rawBrick = ironPart + finePart
        brickRed = min(BRICK_MAX, rawBrick.coerceIn(BRICK_MIN, BRICK_MAX))
    }

    private fun onReset(): RedochreState {
        iron = IRON_MIN
        fine = FINE_MIN
        ironKnown = false
        fineKnown = false
        darkened = false
        brickRed = 0f
        rawIron = null
        rawFine = null
        degraded = false
        stage = InkredochreStage.Empty
        reason = null
        lastMark = InkredochreMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkredochreStage.Failed) {
            return
        }
        stage = when {
            !ironKnown -> InkredochreStage.Empty
            degraded -> InkredochreStage.Degraded
            else -> InkredochreStage.Ready
        }
    }

    private fun reject(): RedochreState {
        lastMark = InkredochreMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkredochreStage.Failed
        lastMark = InkredochreMark.INVALID
    }

    private fun publish(): RedochreState {
        state = RedochreState(
            spec = RedochreSpec(ironContent = iron, finenessPct = fine),
            brickRed = brickRed,
            darkened = darkened,
        )
        return state
    }
}
