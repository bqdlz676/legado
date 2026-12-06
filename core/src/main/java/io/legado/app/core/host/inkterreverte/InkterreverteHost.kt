package io.legado.app.core.host.inkterreverte

import kotlin.math.min

/**
 * 绿土墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，绿泥比例与研磨时长
 * 钳制、灰绿底调折算与发黄判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① glauconiteRatio 钳到 [0, 1]，越界计 clamped。
 * - ② grindMinutes 钳到 [0, 120]，越界计 clamped。
 * - ③ undertone = min(1, 绿泥比例×0.6 + 时长/120×0.4)，钳到 [0, 1]。
 * - ④ 研磨时长 > 90 时 yellowed = true，计 yellowed。
 * - ⑤ 同比例同时长重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / yellowed）/ Empty（未设绿泥）/ Failed。
 */
class InkterreverteHost {

    private companion object {
        /** 绿泥比例下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 绿泥比例上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 研磨时长下限（分钟，判据②）。 */
        const val MINUTES_MIN = 0

        /** 研磨时长上限（分钟，判据②）。 */
        const val MINUTES_MAX = 120

        /** 比例权重（判据③）。 */
        const val RATIO_WEIGHT = 0.6f

        /** 时长折算分母：满底调对应 120 分钟（判据③）。 */
        const val MINUTES_BASE = 120f

        /** 时长权重（判据③）。 */
        const val MINUTES_WEIGHT = 0.4f

        /** 底调归一上限（判据③）。 */
        const val UNDERTONE_MAX = 1f

        /** 发黄阈值：研磨时长严格大于该值判发黄（判据④）。 */
        const val YELLOW_GATE = 90
    }

    /** 当前绿土墨快照（不可变，外部只读）。 */
    var state: TerreverteState = TerreverteState(
        spec = TerreverteSpec(glauconiteRatio = RATIO_MIN, grindMinutes = MINUTES_MIN),
        undertone = 0f,
        yellowed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkterreverteStage = InkterreverteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkterreverteMark = InkterreverteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkterreverteStats = InkterreverteStats.Empty
        private set

    /** 当前绿泥比例（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 当前研磨时长（已钳制）。 */
    private var minutes: Int = MINUTES_MIN

    /** 是否已设绿泥（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 当前发黄标记（快照回读）。 */
    private var yellowed: Boolean = false

    /** 当前灰绿底调（快照回读）。 */
    private var undertone: Float = 0f

    /** 上一条原始比例；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawMinutes: Int? = null

    /** 降级置位：发生过 clamped / yellowed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkterreverteEvent): TerreverteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkterreverteEvent.SetGlauconite -> onSetGlauconite(event.v)
            is InkterreverteEvent.SetMinutes -> onSetMinutes(event.m)
            InkterreverteEvent.Reset -> onReset()
        }
    }

    private fun onSetGlauconite(v: Float): TerreverteState {
        if (stage == InkterreverteStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("绿泥比例非有限值：$v")
            return state
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        ratio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        val idempotent = rawRatio != null && rawMinutes != null && rawRatio == v && rawMinutes == minutes
        rawRatio = v
        ratioKnown = true

        recompute()
        yellowed = isYellowed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkterreverteMark.CLAMPED
            }
            yellowed -> {
                // 发黄归属时长维度：比例事件只回读标记，不重复累计 yellowedCount。
                degraded = true
                lastMark = InkterreverteMark.YELLOWED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkterreverteMark.IDEMPOTENT
            }
            else -> lastMark = InkterreverteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMinutes(m: Int): TerreverteState {
        if (stage == InkterreverteStage.Failed) {
            return reject()
        }
        // 判据⑥：未设绿泥时时长上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }

        val clamped = m < MINUTES_MIN || m > MINUTES_MAX
        minutes = m.coerceIn(MINUTES_MIN, MINUTES_MAX)
        val idempotent = rawRatio != null && rawMinutes != null && rawMinutes == m && rawRatio == ratio
        rawMinutes = m

        recompute()
        yellowed = isYellowed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkterreverteMark.CLAMPED
            }
            yellowed -> {
                degraded = true
                stats = stats.copy(yellowedCount = stats.yellowedCount + 1)
                lastMark = InkterreverteMark.YELLOWED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkterreverteMark.IDEMPOTENT
            }
            else -> lastMark = InkterreverteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TerreverteState {
        ratio = RATIO_MIN
        minutes = MINUTES_MIN
        ratioKnown = false
        yellowed = false
        undertone = 0f
        rawRatio = null
        rawMinutes = null
        degraded = false
        stage = InkterreverteStage.Empty
        reason = null
        lastMark = InkterreverteMark.PLAIN
        return publish()
    }

    /** 判据③：底调 = min(1, 比例×0.6 + 时长/120×0.4)，再钳到 [0, 1]。 */
    private fun recompute() {
        val ratioTerm = ratio * RATIO_WEIGHT
        val minutesTerm = minutes.toFloat() / MINUTES_BASE * MINUTES_WEIGHT
        undertone = min(UNDERTONE_MAX, (ratioTerm + minutesTerm).coerceIn(0f, UNDERTONE_MAX))
    }

    /** 判据④：研磨时长严格大于 90 判发黄。 */
    private fun isYellowed(): Boolean {
        return minutes > YELLOW_GATE
    }

    private fun refreshStage() {
        if (stage == InkterreverteStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InkterreverteStage.Empty
            degraded -> InkterreverteStage.Degraded
            else -> InkterreverteStage.Ready
        }
    }

    private fun reject(): TerreverteState {
        lastMark = InkterreverteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkterreverteStage.Failed
        lastMark = InkterreverteMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): TerreverteState {
        state = TerreverteState(
            spec = TerreverteSpec(glauconiteRatio = ratio, grindMinutes = minutes),
            undertone = undertone,
            yellowed = yellowed,
        )
        return state
    }
}
