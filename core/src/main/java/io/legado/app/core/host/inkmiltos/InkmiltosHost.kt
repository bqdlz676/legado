package io.legado.app.core.host.inkmiltos

import io.legado.app.core.host.inkmiltos.InkmiltosEvent
import io.legado.app.core.host.inkmiltos.InkmiltosMark
import io.legado.app.core.host.inkmiltos.InkmiltosStage
import io.legado.app.core.host.inkmiltos.InkmiltosStats
import io.legado.app.core.host.inkmiltos.MiltosSpec
import io.legado.app.core.host.inkmiltos.MiltosState
import kotlin.math.min

/**
 * 红赭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，含铁量与时长钳制、
 * 砖红折算与发暗判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hematiteRatio 钳到 [0, 1]，越界计 clamped。
 * - ② calcineMinutes 钳到 [0, 180]，越界计 clamped。
 * - ③ brickRed = min(1, 比例×0.7 + 时长/180×0.3)，钳到 [0, 1]。
 * - ④ calcineMinutes > 140 时 dimmed = true，计 dimmed。
 * - ⑤ 同比例同时长重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / dimmed）/ Empty（未设含铁量）/ Failed。
 */
class InkmiltosHost {

    private companion object {
        /** 含铁量比例下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 含铁量比例上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 煅烧时长下限（分钟，判据②）。 */
        const val MINUTES_MIN = 0

        /** 煅烧时长上限（分钟，判据②）。 */
        const val MINUTES_MAX = 180

        /** 含铁量项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.7f

        /** 时长折算分母：满沉稳对应 180 分钟（判据③）。 */
        const val MINUTES_BASE = 180f

        /** 时长项权重（判据③）。 */
        const val MINUTES_WEIGHT = 0.3f

        /** 砖红沉稳度归一上限（判据③）。 */
        const val RED_MAX = 1f

        /** 发暗闸门：严格大于才发暗（判据④）。 */
        const val DIM_GATE = 140
    }

    /** 当前红赭快照（不可变，外部只读）。 */
    var state: MiltosState = MiltosState(
        spec = MiltosSpec(hematiteRatio = RATIO_MIN, calcineMinutes = MINUTES_MIN),
        brickRed = 0f,
        dimmed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkmiltosStage = InkmiltosStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkmiltosMark = InkmiltosMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkmiltosStats = InkmiltosStats.Empty
        private set

    /** 当前含铁量比例（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 当前煅烧时长（已钳制）。 */
    private var minutes: Int = MINUTES_MIN

    /** 是否已设含铁量（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 当前发暗标记（快照回读）。 */
    private var dimmed: Boolean = false

    /** 当前砖红沉稳度（快照回读）。 */
    private var brickRed: Float = 0f

    /** 上一条原始含铁量；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawMinutes: Int? = null

    /** 降级置位：发生过 clamped / dimmed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkmiltosEvent): MiltosState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkmiltosEvent.SetHematite -> onSetHematite(event.v)
            is InkmiltosEvent.SetMinutes -> onSetMinutes(event.m)
            InkmiltosEvent.Reset -> onReset()
        }
    }

    private fun onSetHematite(v: Float): MiltosState {
        if (stage == InkmiltosStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("含铁量非有限值：$v")
            return state
        }

        // 判据⑤：连续同比例同时长幂等，早退不改状态，避免重复累加钳制 / 发暗计数。
        val idempotent = rawRatio != null && rawMinutes != null && rawRatio == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmiltosMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        ratio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = v
        ratioKnown = true

        recompute()
        dimmed = isDimmed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmiltosMark.CLAMPED
            }
            dimmed -> {
                // 发暗归属时长维度：比例事件只回读标记，不重复累计 dimmedCount。
                degraded = true
                lastMark = InkmiltosMark.DIMMED
            }
            else -> lastMark = InkmiltosMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMinutes(m: Int): MiltosState {
        if (stage == InkmiltosStage.Failed) {
            return reject()
        }
        // 判据⑥：未设含铁量时煅烧时长上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }

        val idempotent = rawRatio != null && rawMinutes != null && rawMinutes == m
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmiltosMark.IDEMPOTENT
            return publish()
        }

        val clamped = m < MINUTES_MIN || m > MINUTES_MAX
        minutes = m.coerceIn(MINUTES_MIN, MINUTES_MAX)
        rawMinutes = m

        recompute()
        dimmed = isDimmed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmiltosMark.CLAMPED
            }
            dimmed -> {
                degraded = true
                stats = stats.copy(dimmedCount = stats.dimmedCount + 1)
                lastMark = InkmiltosMark.DIMMED
            }
            else -> lastMark = InkmiltosMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MiltosState {
        ratio = RATIO_MIN
        minutes = MINUTES_MIN
        ratioKnown = false
        dimmed = false
        brickRed = 0f
        rawRatio = null
        rawMinutes = null
        degraded = false
        stage = InkmiltosStage.Empty
        reason = null
        lastMark = InkmiltosMark.PLAIN
        return publish()
    }

    /** 判据③：比例项 ×0.7 + 时长项 ×0.3，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recompute() {
        val ratioTerm = ratio * RATIO_WEIGHT
        val minuteTerm = minutes.toFloat() / MINUTES_BASE * MINUTES_WEIGHT
        brickRed = min(RED_MAX, (ratioTerm + minuteTerm).coerceIn(0f, RED_MAX))
    }

    /** 判据④：煅烧时长严格大于 140 分钟判发暗。 */
    private fun isDimmed(): Boolean {
        return minutes > DIM_GATE
    }

    private fun refreshStage() {
        if (stage == InkmiltosStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InkmiltosStage.Empty
            degraded -> InkmiltosStage.Degraded
            else -> InkmiltosStage.Ready
        }
    }

    private fun reject(): MiltosState {
        lastMark = InkmiltosMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkmiltosStage.Failed
        lastMark = InkmiltosMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): MiltosState {
        state = MiltosState(
            spec = MiltosSpec(hematiteRatio = ratio, calcineMinutes = minutes),
            brickRed = brickRed,
            dimmed = dimmed,
        )
        return state
    }
}
