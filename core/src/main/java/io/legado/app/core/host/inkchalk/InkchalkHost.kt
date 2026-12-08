package io.legado.app.core.host.inkchalk

import kotlin.math.min

/**
 * 白垩墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例钳制、
 * 遮盖亮度折算与粉化判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① calciteRatio 钳到 [0, 1]，越界计 clamped。
 * - ② binderRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ whiteness = min(1, 纯度×0.7 + 胶量×0.3)，钳到 [0, 1]。
 * - ④ binderRatio < 0.12 时 powdery=true，计 powdery。
 * - ⑤ 同纯度同胶量幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / powdery）/ Empty（未设白垩）/ Failed。
 */
class InkchalkHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val CALCITE_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val CALCITE_MAX = 1f

        /** 胶量下限（判据②）。 */
        const val BINDER_MIN = 0f

        /** 胶量上限（判据②）。 */
        const val BINDER_MAX = 1f

        /** 纯度在遮盖亮度中的权重（判据③）。 */
        const val CALCITE_WEIGHT = 0.7f

        /** 胶量在遮盖亮度中的权重（判据③）。 */
        const val BINDER_WEIGHT = 0.3f

        /** 遮盖亮度归一上限（判据③）。 */
        const val WHITENESS_MAX = 1f

        /** 遮盖亮度归一下限（判据③）。 */
        const val WHITENESS_MIN = 0f

        /** 粉化触发胶量阈值（判据④）。 */
        const val POWDER_THRESHOLD = 0.12f
    }

    /** 当前白垩墨快照（不可变，外部只读）。 */
    var state: ChalkState = ChalkState(
        spec = ChalkSpec(calciteRatio = 0f, binderRatio = 0f),
        whiteness = 0f,
        powdery = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkchalkStage = InkchalkStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkchalkMark = InkchalkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkchalkStats = InkchalkStats.Empty
        private set

    /** 是否已设纯度（判据⑥ Empty 口径）。 */
    private var calciteKnown: Boolean = false

    /** 是否已设胶量；未设前不触发粉化标记，避免空数据误报。 */
    private var binderKnown: Boolean = false

    /** 当前归一后的纯度比例。 */
    private var calciteRatio: Float = 0f

    /** 当前归一后的胶量比例。 */
    private var binderRatio: Float = 0f

    /** 当前遮盖亮度归一值（快照回读）。 */
    private var whiteness: Float = 0f

    /** 当前粉化标记（快照回读）。 */
    private var powdery: Boolean = false

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawCalcite: Float? = null

    /** 上一条原始胶量；用于判据⑤幂等比对。 */
    private var rawBinder: Float? = null

    /** 降级置位：发生过 clamped / powdery 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkchalkEvent): ChalkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkchalkEvent.SetCalcite -> onSetCalcite(event.c)
            is InkchalkEvent.SetBinder -> onSetBinder(event.b)
            InkchalkEvent.Reset -> onReset()
        }
    }

    private fun onSetCalcite(c: Float): ChalkState {
        if (stage == InkchalkStage.Failed) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("纯度非有限值：$c")
            return state
        }

        // 判据⑤：连续同比幂等，早退不改状态，避免重复累加粉化 / 钳制计数。
        val idempotent = rawCalcite != null && rawCalcite == c
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkchalkMark.IDEMPOTENT
            return publish()
        }

        val clamped = c < CALCITE_MIN || c > CALCITE_MAX
        calciteRatio = c.coerceIn(CALCITE_MIN, CALCITE_MAX)
        calciteKnown = true
        rawCalcite = c
        rawBinder = binderRatio

        recompute()
        // 粉化归属胶量维度：纯度事件只回读快照标记，不重复累计粉化计数，避免同态双计。
        powdery = binderKnown && binderRatio < POWDER_THRESHOLD
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> InkchalkMark.CLAMPED
            powdery -> InkchalkMark.POWDERY
            else -> InkchalkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBinder(b: Float): ChalkState {
        if (stage == InkchalkStage.Failed) {
            return reject()
        }
        if (b.isNaN() || b.isInfinite()) {
            fail("胶量非有限值：$b")
            return state
        }
        // 判据⑥：未设纯度时胶量上报被拒，快照保持 Empty。
        if (!calciteKnown) {
            return reject()
        }

        // 判据⑤：连续同胶幂等，早退不改状态。
        val idempotent = rawBinder != null && rawBinder == b
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkchalkMark.IDEMPOTENT
            return publish()
        }

        val clamped = b < BINDER_MIN || b > BINDER_MAX
        binderRatio = b.coerceIn(BINDER_MIN, BINDER_MAX)
        binderKnown = true
        rawBinder = b
        rawCalcite = calciteRatio

        recompute()
        powdery = binderRatio < POWDER_THRESHOLD
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (powdery) {
            degraded = true
            stats = stats.copy(powderyCount = stats.powderyCount + 1)
        }
        lastMark = when {
            clamped -> InkchalkMark.CLAMPED
            powdery -> InkchalkMark.POWDERY
            else -> InkchalkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③④：遮盖亮度 = min(1, 纯度×0.7 + 胶量×0.3) 钳到 [0,1]；胶量 < 0.12 判粉化。 */
    private fun recompute() {
        val raw = calciteRatio * CALCITE_WEIGHT + binderRatio * BINDER_WEIGHT
        whiteness = min(WHITENESS_MAX, raw.coerceIn(WHITENESS_MIN, WHITENESS_MAX))
        powdery = binderRatio < POWDER_THRESHOLD
    }

    private fun onReset(): ChalkState {
        calciteRatio = 0f
        binderRatio = 0f
        calciteKnown = false
        binderKnown = false
        whiteness = 0f
        powdery = false
        rawCalcite = null
        rawBinder = null
        degraded = false
        stage = InkchalkStage.Empty
        reason = null
        lastMark = InkchalkMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkchalkStage.Failed) {
            return
        }
        stage = when {
            !calciteKnown -> InkchalkStage.Empty
            degraded -> InkchalkStage.Degraded
            else -> InkchalkStage.Ready
        }
    }

    private fun reject(): ChalkState {
        lastMark = InkchalkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkchalkStage.Failed
        lastMark = InkchalkMark.INVALID
    }

    private fun publish(): ChalkState {
        state = ChalkState(
            spec = ChalkSpec(calciteRatio = calciteRatio, binderRatio = binderRatio),
            whiteness = whiteness,
            powdery = powdery,
        )
        return state
    }
}
