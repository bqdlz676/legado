package io.legado.app.core.host.ribbonsheart

import kotlin.math.max

/**
 * 护书皮状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，包覆余量、接缝判定与接缝条数
 * 公式及钳位回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① thickness <= 0 判非法输入，进 Failed。
 * - ② width 钳到 [0, 600]，负值计 invalid，越上界计 clamped。
 * - ③ 包覆余量 margin = 护皮宽 - 2 * 书厚。
 * - ④ 需接缝判据：margin < 0。
 * - ⑤ 接缝条数：欠覆量按单条接缝宽向上取整；建议宽补到所需宽加一条接缝宽。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed；包间互不 import。
 */
class RibbonsheartHost {

    private companion object {
        /** 前后折面倍数：包覆所需宽 = 倍数 * 书厚（判据③）。 */
        const val FLAP_PAGES = 2

        /** 单条接缝宽（px，判据⑤）。 */
        const val SEAM_WIDTH = 40

        /** 宽度下限（px）。 */
        const val WIDTH_MIN = 0

        /** 宽度上限（px）。 */
        const val WIDTH_MAX = 600
    }

    /** 当前包覆评估快照（不可变，外部只读）。 */
    var state: RibbonsheartState = RibbonsheartState(
        spec = RibbonsheartSpec(width = 0, thickness = 0),
        required = 0,
        margin = 0,
        spare = 0,
        seamNeeded = false,
        seamCount = 0,
        suggestedWidth = 0,
        clamped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RibbonsheartStage = RibbonsheartStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RibbonsheartMark = RibbonsheartMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RibbonsheartStats = RibbonsheartStats.Empty
        private set

    /** 是否已量皮；未量皮落 Empty（判据⑥）。 */
    private var measured: Boolean = false

    /** 当前归一后的护皮宽。 */
    private var width: Int = 0

    /** 当前书厚。 */
    private var thickness: Int = 0

    /** 降级置位：发生过 clamped / invalid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RibbonsheartEvent): RibbonsheartState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RibbonsheartEvent.Measure -> onMeasure(event.width, event.thickness, event.nowMs)
            is RibbonsheartEvent.TuneWidth -> onTune(event.width, event.nowMs)
            RibbonsheartEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(widthIn: Int, thickIn: Int, nowMs: Long): RibbonsheartState {
        if (stage == RibbonsheartStage.Failed) {
            return reject()
        }
        if (thickIn <= 0) {
            fail("书厚必须为正：$thickIn")
            return state
        }

        val invalid = widthIn < 0
        val upperClamped = widthIn > WIDTH_MAX
        val w = widthIn.coerceIn(WIDTH_MIN, WIDTH_MAX)
        if (measured && w == width && thickIn == thickness) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonsheartMark.IDEMPOTENT
            return publish()
        }

        width = w
        thickness = thickIn
        measured = true
        recompute()
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (upperClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            invalid -> RibbonsheartMark.INVALID
            upperClamped -> RibbonsheartMark.CLAMPED
            else -> RibbonsheartMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onTune(widthIn: Int, nowMs: Long): RibbonsheartState {
        if (stage == RibbonsheartStage.Failed) {
            return reject()
        }
        if (!measured) {
            return reject()
        }

        val invalid = widthIn < 0
        val upperClamped = widthIn > WIDTH_MAX
        val w = widthIn.coerceIn(WIDTH_MIN, WIDTH_MAX)
        if (!invalid && !upperClamped && w == width) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = RibbonsheartMark.IDEMPOTENT
            return publish()
        }

        width = w
        recompute()
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (upperClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            invalid -> RibbonsheartMark.INVALID
            upperClamped -> RibbonsheartMark.CLAMPED
            else -> RibbonsheartMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    /** 余量、接缝判定与条数自规格推出（判据③④⑤）；向上取整仅在欠覆量为正时调用，分母为常量。 */
    private fun recompute() {
        val required = FLAP_PAGES * thickness
        val margin = width - required
        val spare = max(margin, 0)
        val seamNeeded = margin < 0
        val seamCount = if (seamNeeded) ceilDiv(-margin, SEAM_WIDTH) else 0
        val suggestedWidth = if (seamNeeded) required + SEAM_WIDTH else width
        state = state.copy(
            required = required,
            margin = margin,
            spare = spare,
            seamNeeded = seamNeeded,
            seamCount = seamCount,
            suggestedWidth = suggestedWidth,
        )
    }

    /** 正整数向上取整：a > 0，b > 0，避免整除向下取整少算一条接缝。 */
    private fun ceilDiv(a: Int, b: Int): Int = (a + b - 1) / b

    private fun onReset(): RibbonsheartState {
        measured = false
        width = 0
        thickness = 0
        degraded = false
        stage = RibbonsheartStage.Empty
        reason = ""
        lastMark = RibbonsheartMark.PLAIN
        state = RibbonsheartState(
            spec = RibbonsheartSpec(width = 0, thickness = 0),
            required = 0,
            margin = 0,
            spare = 0,
            seamNeeded = false,
            seamCount = 0,
            suggestedWidth = 0,
            clamped = false,
        )
        return state
    }

    private fun refreshStage() {
        if (stage == RibbonsheartStage.Failed) {
            return
        }
        stage = when {
            !measured -> RibbonsheartStage.Empty
            degraded -> RibbonsheartStage.Degraded
            else -> RibbonsheartStage.Ready
        }
    }

    private fun reject(): RibbonsheartState {
        lastMark = RibbonsheartMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RibbonsheartStage.Failed
        lastMark = RibbonsheartMark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): RibbonsheartState {
        state = RibbonsheartState(
            spec = RibbonsheartSpec(width = width, thickness = thickness),
            required = state.required,
            margin = state.margin,
            spare = state.spare,
            seamNeeded = state.seamNeeded,
            seamCount = state.seamCount,
            suggestedWidth = state.suggestedWidth,
            clamped = degraded,
        )
        return state
    }
}
