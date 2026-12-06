package io.legado.app.core.host.shelfovolo

import kotlin.math.min

/**
 * 书架凸圆线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，凸圆高与间距
 * 钳制、圆凸张力折算与压扁判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ovoloHeightMm 钳到 [2, 30]，越界计 clamped。
 * - ② gapMm 钳到 [2, 40]，越界计 clamped。
 * - ③ tension = min(1, 凸高/30×0.6 + (1 - 间距/40)×0.4)，钳到 [0, 1]。
 * - ④ 凸圆高 < 5 时 flattened=true，计 flattened。
 * - ⑤ 同高同距重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / flattened）/ Empty（未设凸高）/ Failed。
 */
class ShelfovoloHost {

    private companion object {
        /** 凸圆高下限（判据①）。 */
        const val HEIGHT_MIN = 2f

        /** 凸圆高上限（判据①）。 */
        const val HEIGHT_MAX = 30f

        /** 间距下限（判据②）。 */
        const val GAP_MIN = 2f

        /** 间距上限（判据②）。 */
        const val GAP_MAX = 40f

        /** 凸高折算分母：满张力对应凸高 30（判据③）。 */
        const val HEIGHT_BASE = 30f

        /** 间距折算分母：满张力对应间距 40（判据③）。 */
        const val GAP_BASE = 40f

        /** 凸高权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 间距权重（判据③）。 */
        const val GAP_WEIGHT = 0.4f

        /** 张力归一上限（判据③）。 */
        const val TENSION_MAX = 1f

        /** 压扁闸门：凸圆高严格小于该值判压扁（判据④，不含等号）。 */
        const val FLAT_HEIGHT_GATE = 5f
    }

    /** 当前凸圆线快照（不可变，外部只读）。 */
    var state: OvoloState = OvoloState(
        spec = OvoloSpec(ovoloHeightMm = HEIGHT_MIN, gapMm = GAP_MIN),
        tension = 0f,
        flattened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfovoloStage = ShelfovoloStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfovoloMark = ShelfovoloMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfovoloStats = ShelfovoloStats.Empty
        private set

    /** 当前凸圆高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前间距（已钳制）。 */
    private var gap: Float = GAP_MIN

    /** 是否已设凸圆高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 当前压扁标记（快照回读）。 */
    private var flattened: Boolean = false

    /** 当前圆凸张力（快照回读）。 */
    private var tension: Float = 0f

    /** 上一条原始凸圆高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始间距；用于判据⑤幂等比对。 */
    private var rawGap: Float? = null

    /** 降级置位：发生过 clamped / flattened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfovoloEvent): OvoloState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfovoloEvent.SetHeight -> onSetHeight(event.h)
            is ShelfovoloEvent.SetGap -> onSetGap(event.g)
            ShelfovoloEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): OvoloState {
        if (stage == ShelfovoloStage.Failed) {
            return reject()
        }
        if (!h.isFinite()) {
            fail("height non-finite")
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        val idempotent = rawHeight != null && rawGap != null && rawHeight == h && rawGap == gap
        rawHeight = h
        heightKnown = true

        recomputeTension()
        flattened = isFlattened()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfovoloMark.CLAMPED
            }
            flattened -> {
                degraded = true
                stats = stats.copy(flattenedCount = stats.flattenedCount + 1)
                lastMark = ShelfovoloMark.FLATTENED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfovoloMark.IDEMPOTENT
            }
            else -> lastMark = ShelfovoloMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGap(g: Float): OvoloState {
        if (stage == ShelfovoloStage.Failed) {
            return reject()
        }
        // 判据⑥：未设凸高时间距上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (!g.isFinite()) {
            fail("gap non-finite")
            return publish()
        }

        val clamped = g < GAP_MIN || g > GAP_MAX
        gap = g.coerceIn(GAP_MIN, GAP_MAX)
        val idempotent = rawHeight != null && rawGap != null && rawGap == g && rawHeight == height
        rawGap = g

        recomputeTension()
        flattened = isFlattened()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfovoloMark.CLAMPED
            }
            flattened -> {
                // 压扁归属凸高维度：间距事件只回读标记，不重复累计 flattenedCount。
                degraded = true
                lastMark = ShelfovoloMark.FLATTENED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfovoloMark.IDEMPOTENT
            }
            else -> lastMark = ShelfovoloMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): OvoloState {
        height = HEIGHT_MIN
        gap = GAP_MIN
        heightKnown = false
        flattened = false
        tension = 0f
        rawHeight = null
        rawGap = null
        degraded = false
        stage = ShelfovoloStage.Empty
        reason = null
        lastMark = ShelfovoloMark.PLAIN
        return publish()
    }

    /** 判据③：张力 = min(1, 凸高/30×0.6 + (1 - 间距/40)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeTension() {
        val heightRatio = height / HEIGHT_BASE
        val gapRatio = gap / GAP_BASE
        val raw = heightRatio * HEIGHT_WEIGHT + (1f - gapRatio) * GAP_WEIGHT
        tension = min(TENSION_MAX, raw.coerceIn(0f, TENSION_MAX))
    }

    /** 判据④：凸圆高 < 5 判压扁；取值已钳制，不会越界。 */
    private fun isFlattened(): Boolean {
        return height < FLAT_HEIGHT_GATE
    }

    private fun refreshStage() {
        if (stage == ShelfovoloStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfovoloStage.Empty
            degraded -> ShelfovoloStage.Degraded
            else -> ShelfovoloStage.Ready
        }
    }

    private fun reject(): OvoloState {
        lastMark = ShelfovoloMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfovoloStage.Failed
        lastMark = ShelfovoloMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): OvoloState {
        state = OvoloState(
            spec = OvoloSpec(ovoloHeightMm = height, gapMm = gap),
            tension = tension,
            flattened = flattened,
        )
        return state
    }
}
