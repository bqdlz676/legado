package io.legado.app.core.host.shelfvolute

import kotlin.math.min

/**
 * 书架涡卷状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，眼距钳制、
 * 卷势张力折算与塌陷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① eyeGapMm 钳到 [4, 40]，越界计 clamped。
 * - ② scrollHeightMm 钳到 [20, 160]，越界计 clamped。
 * - ③ tension = min(1, 眼距/40×0.4 + 高度/160×0.6)，钳到 [0, 1]。
 * - ④ tension < 0.2 时 collapsed=true，计 collapsed。
 * - ⑤ 同眼距同高度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / collapsed）/ Empty（未设卷口）/ Failed。
 */
class ShelfvoluteHost {

    private companion object {
        /** 眼距下限（判据①）。 */
        const val EYE_MIN = 4f

        /** 眼距上限（判据①）。 */
        const val EYE_MAX = 40f

        /** 眼距折算基准：满张力对应眼距 40mm（判据③）。 */
        const val EYE_BASE = 40f

        /** 高度下限（判据②）。 */
        const val HEIGHT_MIN = 20f

        /** 高度上限（判据②）。 */
        const val HEIGHT_MAX = 160f

        /** 高度折算基准：满张力对应高度 160mm（判据③）。 */
        const val HEIGHT_BASE = 160f

        /** 眼距项权重（判据③）。 */
        const val EYE_WEIGHT = 0.4f

        /** 高度项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 卷势张力归一上限（判据③）。 */
        const val TENSION_MAX = 1f

        /** 塌陷闸门：张力严格小于该值判塌陷（判据④）。 */
        const val COLLAPSE_GATE = 0.2f
    }

    /** 当前涡卷快照（不可变，外部只读）。 */
    var state: VoluteState = VoluteState(
        spec = VoluteSpec(eyeGapMm = 0f, scrollHeightMm = 0f),
        tension = 0f,
        collapsed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfvoluteStage = ShelfvoluteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfvoluteMark = ShelfvoluteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfvoluteStats = ShelfvoluteStats.Empty
        private set

    /** 当前眼距（已钳制）。 */
    private var eyeMm: Float = 0f

    /** 当前高度（已钳制）。 */
    private var heightMm: Float = 0f

    /** 是否已设卷口眼距（判据⑥ Empty 口径）。 */
    private var eyeKnown: Boolean = false

    /** 是否已设高度；未设前不触发塌陷标记，避免空数据误报。 */
    private var heightKnown: Boolean = false

    /** 当前塌陷标记（快照回读）。 */
    private var collapsed: Boolean = false

    /** 当前卷势张力（快照回读）。 */
    private var tension: Float = 0f

    /** 上一条原始眼距；用于判据⑤幂等比对。 */
    private var rawEye: Float? = null

    /** 上一条原始高度；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 降级置位：发生过 clamped / collapsed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfvoluteEvent): VoluteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfvoluteEvent.SetEye -> onSetEye(event.g)
            is ShelfvoluteEvent.SetHeight -> onSetHeight(event.h)
            ShelfvoluteEvent.Reset -> onReset()
        }
    }

    private fun onSetEye(g: Float): VoluteState {
        if (stage == ShelfvoluteStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("眼距非有限值：$g")
            return state
        }
        eyeKnown = true

        // 判据⑤：连续同眼距同高度幂等，早退不改状态，避免重复累加塌陷 / 钳制计数。
        val idempotent = rawEye != null && rawEye == g && rawHeight != null && rawHeight == heightMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvoluteMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < EYE_MIN || g > EYE_MAX
        eyeMm = g.coerceIn(EYE_MIN, EYE_MAX)
        rawEye = g
        rawHeight = heightMm

        recomputeTension()
        settleCollapsed()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfvoluteMark.CLAMPED
        } else {
            lastMark = ShelfvoluteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHeight(h: Float): VoluteState {
        if (stage == ShelfvoluteStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("高度非有限值：$h")
            return state
        }
        // 判据⑥：未设卷口眼距时高度上报被拒，快照保持 Empty。
        if (!eyeKnown) {
            return reject()
        }
        heightKnown = true

        // 判据⑤：连续同高度同眼距幂等，早退不改状态。
        val idempotent = rawEye != null && rawHeight != null && rawHeight == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvoluteMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        heightMm = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h

        recomputeTension()
        settleCollapsed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfvoluteMark.CLAMPED
            }
            collapsed -> {
                lastMark = ShelfvoluteMark.COLLAPSED
            }
            else -> lastMark = ShelfvoluteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 塌陷 = 张力 < 0.2；两字段合取张力，边沿触发，仅 false→true 跃迁累计，两侧入口共用。 */
    private fun settleCollapsed(): Boolean {
        val next = heightKnown && tension < COLLAPSE_GATE
        if (next && !collapsed) {
            degraded = true
            stats = stats.copy(collapsedCount = stats.collapsedCount + 1)
        }
        collapsed = next
        return next
    }

    /** 判据③：卷势张力 = min(1, 眼距/40×0.4 + 高度/160×0.6)，再钳到 [0, 1]。 */
    private fun recomputeTension() {
        val eyePart = eyeMm / EYE_BASE * EYE_WEIGHT
        val heightPart = heightMm / HEIGHT_BASE * HEIGHT_WEIGHT
        val rawTension = eyePart + heightPart
        tension = min(TENSION_MAX, rawTension.coerceIn(0f, TENSION_MAX))
    }

    private fun onReset(): VoluteState {
        eyeMm = 0f
        heightMm = 0f
        eyeKnown = false
        heightKnown = false
        collapsed = false
        tension = 0f
        rawEye = null
        rawHeight = null
        degraded = false
        stage = ShelfvoluteStage.Empty
        reason = null
        lastMark = ShelfvoluteMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfvoluteStage.Failed) {
            return
        }
        stage = when {
            !eyeKnown -> ShelfvoluteStage.Empty
            degraded -> ShelfvoluteStage.Degraded
            else -> ShelfvoluteStage.Ready
        }
    }

    private fun reject(): VoluteState {
        lastMark = ShelfvoluteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfvoluteStage.Failed
        lastMark = ShelfvoluteMark.INVALID
    }

    private fun publish(): VoluteState {
        state = VoluteState(
            spec = VoluteSpec(eyeGapMm = eyeMm, scrollHeightMm = heightMm),
            tension = tension,
            collapsed = collapsed,
        )
        return state
    }
}
