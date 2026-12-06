package io.legado.app.core.host.inkcinnabar

import kotlin.math.min

/**
 * 辰砂墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度与时长
 * 钳制、朱光明艳折算与发暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① purityRatio 钳到 [0, 1]，越界计 clamped。
 * - ② grindMinutes 钳到 [0, 120]，越界计 clamped。
 * - ③ luster = min(1, 纯度×0.6 + 时长/120×0.4)，钳到 [0, 1]。
 * - ④ 纯度 < 0.4 时 darkened=true，计 darkened。
 * - ⑤ 同纯度同时长重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / darkened）/ Empty（未设纯度）/ Failed。
 */
class InkcinnabarHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val PURITY_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val PURITY_MAX = 1f

        /** 时长下限（判据②）。 */
        const val MINUTES_MIN = 0

        /** 时长上限（判据②）。 */
        const val MINUTES_MAX = 120

        /** 时长折算分母：满明艳对应时长 120（判据③）。 */
        const val MINUTES_BASE = 120f

        /** 纯度权重（判据③）。 */
        const val PURITY_WEIGHT = 0.6f

        /** 时长权重（判据③）。 */
        const val MINUTES_WEIGHT = 0.4f

        /** 明艳归一上限（判据③）。 */
        const val LUSTER_MAX = 1f

        /** 发暗闸门：纯度严格小于该值判发暗（判据④，不含等号）。 */
        const val DARK_PURITY_GATE = 0.4f
    }

    /** 当前辰砂墨快照（不可变，外部只读）。 */
    var state: CinnabarState = CinnabarState(
        spec = CinnabarSpec(purityRatio = PURITY_MIN, grindMinutes = MINUTES_MIN),
        luster = 0f,
        darkened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcinnabarStage = InkcinnabarStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcinnabarMark = InkcinnabarMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcinnabarStats = InkcinnabarStats.Empty
        private set

    /** 当前纯度（已钳制）。 */
    private var purity: Float = PURITY_MIN

    /** 当前时长（已钳制）。 */
    private var minutes: Int = MINUTES_MIN

    /** 是否已设纯度（判据⑥ Empty 口径）。 */
    private var purityKnown: Boolean = false

    /** 当前发暗标记（快照回读）。 */
    private var darkened: Boolean = false

    /** 当前朱光明艳（快照回读）。 */
    private var luster: Float = 0f

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawPurity: Float? = null

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawMinutes: Int? = null

    /** 降级置位：发生过 clamped / darkened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcinnabarEvent): CinnabarState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcinnabarEvent.SetPurity -> onSetPurity(event.p)
            is InkcinnabarEvent.SetMinutes -> onSetMinutes(event.m)
            InkcinnabarEvent.Reset -> onReset()
        }
    }

    private fun onSetPurity(p: Float): CinnabarState {
        if (stage == InkcinnabarStage.Failed) {
            return reject()
        }
        if (!p.isFinite()) {
            fail("purity non-finite")
            return publish()
        }

        val clamped = p < PURITY_MIN || p > PURITY_MAX
        purity = p.coerceIn(PURITY_MIN, PURITY_MAX)
        val idempotent = rawPurity != null && rawMinutes != null && rawPurity == p && rawMinutes == minutes
        rawPurity = p
        purityKnown = true

        recomputeLuster()
        darkened = isDarkened()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcinnabarMark.CLAMPED
            }
            darkened -> {
                degraded = true
                stats = stats.copy(darkenedCount = stats.darkenedCount + 1)
                lastMark = InkcinnabarMark.DARKENED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkcinnabarMark.IDEMPOTENT
            }
            else -> lastMark = InkcinnabarMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMinutes(m: Int): CinnabarState {
        if (stage == InkcinnabarStage.Failed) {
            return reject()
        }
        // 判据⑥：未设纯度时时长上报被拒，快照保持 Empty。
        if (!purityKnown) {
            return reject()
        }

        val clamped = m < MINUTES_MIN || m > MINUTES_MAX
        minutes = m.coerceIn(MINUTES_MIN, MINUTES_MAX)
        val idempotent = rawPurity != null && rawMinutes != null && rawMinutes == m && rawPurity == purity
        rawMinutes = m

        recomputeLuster()
        darkened = isDarkened()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcinnabarMark.CLAMPED
            }
            darkened -> {
                // 发暗归属纯度维度：时长事件只回读标记，不重复累计 darkenedCount。
                degraded = true
                lastMark = InkcinnabarMark.DARKENED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkcinnabarMark.IDEMPOTENT
            }
            else -> lastMark = InkcinnabarMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CinnabarState {
        purity = PURITY_MIN
        minutes = MINUTES_MIN
        purityKnown = false
        darkened = false
        luster = 0f
        rawPurity = null
        rawMinutes = null
        degraded = false
        stage = InkcinnabarStage.Empty
        reason = null
        lastMark = InkcinnabarMark.PLAIN
        return publish()
    }

    /** 判据③：明艳 = min(1, 纯度×0.6 + 时长/120×0.4)，再钳到 [0, 1]。 */
    private fun recomputeLuster() {
        val minutesRatio = minutes.toFloat() / MINUTES_BASE
        val raw = purity * PURITY_WEIGHT + minutesRatio * MINUTES_WEIGHT
        luster = min(LUSTER_MAX, raw.coerceIn(0f, LUSTER_MAX))
    }

    /** 判据④：纯度 < 0.4 判发暗；取值已钳制，不会越界。 */
    private fun isDarkened(): Boolean {
        return purity < DARK_PURITY_GATE
    }

    private fun refreshStage() {
        if (stage == InkcinnabarStage.Failed) {
            return
        }
        stage = when {
            !purityKnown -> InkcinnabarStage.Empty
            degraded -> InkcinnabarStage.Degraded
            else -> InkcinnabarStage.Ready
        }
    }

    private fun reject(): CinnabarState {
        lastMark = InkcinnabarMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkcinnabarStage.Failed
        lastMark = InkcinnabarMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): CinnabarState {
        state = CinnabarState(
            spec = CinnabarSpec(purityRatio = purity, grindMinutes = minutes),
            luster = luster,
            darkened = darkened,
        )
        return state
    }
}
