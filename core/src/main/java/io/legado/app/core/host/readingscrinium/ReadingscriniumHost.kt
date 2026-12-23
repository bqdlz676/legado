package io.legado.app.core.host.readingscrinium

import io.legado.app.core.host.readingscrinium.ReadingscriniumEvent
import io.legado.app.core.host.readingscrinium.ReadingscriniumMark
import io.legado.app.core.host.readingscrinium.ReadingscriniumStage
import io.legado.app.core.host.readingscrinium.ReadingscriniumStats
import io.legado.app.core.host.readingscrinium.ScriniumSpec
import io.legado.app.core.host.readingscrinium.ScriniumState
import kotlin.math.min

/**
 * 阅读卷轴匣状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格宽 / 卷轴数钳制、
 * 顺手度折算与挤压判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① slotWidthMm 钳到 [60, 600]，越界计 clamped。
 * - ② scrollCount 钳到 [1, 120]，越界计 clamped。
 * - ③ extraction = min(1, 格宽/600×0.6 + (120−卷轴数)/120×0.4)，钳到 [0, 1]。
 * - ④ scrollCount > 90 时 squeezed = true，计 squeezed。
 * - ⑤ 同宽同卷轴数重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / squeezed）/ Empty（未设格宽）/ Failed。
 *
 * 内部不变量破裂（如归一结果出现 NaN），公开事件集当前不会进入 Failed；fail() 与
 * failedCount / INVALID 标记按三包统计契约保留对称位，待后续扩展浮点入参再接触发路径。
 */
class ReadingscriniumHost {

    private companion object {
        /** 格位宽度下限（毫米，判据①）。 */
        const val WIDTH_MIN = 60

        /** 格位宽度上限（毫米，判据①）。 */
        const val WIDTH_MAX = 600

        /** 卷轴数下限（判据②）。 */
        const val SCROLL_MIN = 1

        /** 卷轴数上限（判据②）。 */
        const val SCROLL_MAX = 120

        /** 格宽折算分母：满顺手对应格宽 600mm（判据③）。 */
        const val WIDTH_BASE = 600f

        /** 格宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.6f

        /** 卷轴差折算分母：120 − 1 = 119 的对称口径取 120（判据③）。 */
        const val SCROLL_SPAN = 120f

        /** 卷轴项权重（判据③）。 */
        const val SCROLL_WEIGHT = 0.4f

        /** 顺手度归一上限（判据③）。 */
        const val EXTRACTION_MAX = 1f

        /** 挤压闸门：严格大于才挤压（判据④）。 */
        const val SQUEEZE_GATE = 90
    }

    /** 当前卷轴匣快照（不可变，外部只读）。 */
    var state: ScriniumState = ScriniumState(
        spec = ScriniumSpec(slotWidthMm = WIDTH_MIN, scrollCount = SCROLL_MIN),
        extraction = 0f,
        squeezed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingscriniumStage = ReadingscriniumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingscriniumMark = ReadingscriniumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingscriniumStats = ReadingscriniumStats.Empty
        private set

    /** 当前格位宽度（已钳制）。 */
    private var width: Int = WIDTH_MIN

    /** 当前卷轴数（已钳制）。 */
    private var scrolls: Int = SCROLL_MIN

    /** 是否已设格宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 当前挤压标记（快照回读）。 */
    private var squeezed: Boolean = false

    /** 当前抽取顺手度（快照回读）。 */
    private var extraction: Float = 0f

    /** 上一条原始格宽；用于判据⑤幂等比对。 */
    private var rawWidth: Int? = null

    /** 上一条原始卷轴数；用于判据⑤幂等比对。 */
    private var rawScrolls: Int? = null

    /** 降级置位：发生过 clamped / squeezed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingscriniumEvent): ScriniumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingscriniumEvent.SetWidth -> onSetWidth(event.n)
            is ReadingscriniumEvent.SetScrolls -> onSetScrolls(event.n)
            ReadingscriniumEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(n: Int): ScriniumState {
        if (stage == ReadingscriniumStage.Failed) {
            return reject()
        }

        // 判据⑤：连续同宽同卷轴数幂等，早退不改状态，避免重复累加钳制 / 挤压计数。
        val idempotent = rawWidth != null && rawScrolls != null && rawWidth == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingscriniumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WIDTH_MIN || n > WIDTH_MAX
        width = n.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = n
        widthKnown = true

        recomputeExtraction()
        // 挤压归属卷轴数维度：格宽事件只回读标记，不重复累计 squeezedCount。
        squeezed = isSqueezed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingscriniumMark.CLAMPED
            }
            squeezed -> {
                degraded = true
                lastMark = ReadingscriniumMark.SQUEEZED
            }
            else -> lastMark = ReadingscriniumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetScrolls(n: Int): ScriniumState {
        if (stage == ReadingscriniumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设格宽时卷轴数上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }

        val idempotent = rawWidth != null && rawScrolls != null && rawScrolls == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingscriniumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SCROLL_MIN || n > SCROLL_MAX
        scrolls = n.coerceIn(SCROLL_MIN, SCROLL_MAX)
        rawScrolls = n

        recomputeExtraction()
        squeezed = isSqueezed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingscriniumMark.CLAMPED
            }
            squeezed -> {
                degraded = true
                stats = stats.copy(squeezedCount = stats.squeezedCount + 1)
                lastMark = ReadingscriniumMark.SQUEEZED
            }
            else -> lastMark = ReadingscriniumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：格宽项 ×0.6 + 卷轴差项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeExtraction() {
        val widthTerm = width.toFloat() / WIDTH_BASE * WIDTH_WEIGHT
        val scrollTerm = (SCROLL_SPAN - scrolls.toFloat()) / SCROLL_SPAN * SCROLL_WEIGHT
        val rawExtraction = widthTerm + scrollTerm
        extraction = min(EXTRACTION_MAX, rawExtraction.coerceIn(0f, EXTRACTION_MAX))
    }

    /** 判据④：卷轴数严格大于 90 判挤压。 */
    private fun isSqueezed(): Boolean {
        return scrolls > SQUEEZE_GATE
    }

    private fun onReset(): ScriniumState {
        width = WIDTH_MIN
        scrolls = SCROLL_MIN
        widthKnown = false
        squeezed = false
        extraction = 0f
        rawWidth = null
        rawScrolls = null
        degraded = false
        stage = ReadingscriniumStage.Empty
        reason = null
        lastMark = ReadingscriniumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingscriniumStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ReadingscriniumStage.Empty
            degraded -> ReadingscriniumStage.Degraded
            else -> ReadingscriniumStage.Ready
        }
    }

    private fun reject(): ScriniumState {
        lastMark = ReadingscriniumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingscriniumStage.Failed
        lastMark = ReadingscriniumMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): ScriniumState {
        state = ScriniumState(
            spec = ScriniumSpec(slotWidthMm = width, scrollCount = scrolls),
            extraction = extraction,
            squeezed = squeezed,
        )
        return state
    }
}
