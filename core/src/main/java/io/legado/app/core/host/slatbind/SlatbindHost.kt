package io.legado.app.core.host.slatbind

/**
 * 束绳几何迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 几何口径：
 * - 每道绳横向穿行长度 = 简数 × 简宽；
 * - 每道绳两端系结余量取一个简宽；总耗绳 = 穿行长度 × 绳数 + 余量 × 绳数；
 * - 简高方向绳道间距为 [CORD_SPACING]，需用绳道数 = 简高向上取整除以间距，至少一道；
 * - 越界简宽 / 简高钳到上限并计降级；负时刻、负数量、零宽零高、绳数非正落 Failed；
 * - 简数为零落 Empty；四态 Ready / Degraded / Empty / Failed，无 null 兜底。
 */
class SlatbindHost {

    private companion object {
        /** 简高方向相邻两道绳的间距（几何单位）。 */
        const val CORD_SPACING = 4

        /** 简宽合法上限，越界钳制。 */
        const val WIDE_MAX = 4096

        /** 简高合法上限，越界钳制。 */
        const val TALL_MAX = 4096
    }

    /** 当前几何面孔（不可变，外部只读）。 */
    var state: SlatbindFace = emptyFace(0L)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SlatbindStage = SlatbindStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SlatbindMark = SlatbindMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SlatbindStats = SlatbindStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: SlatbindEvent): SlatbindFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SlatbindEvent.Bind -> onBind(event.count, event.width, event.height, event.cords, event.nowMs)
            SlatbindEvent.Reset -> onReset()
        }
    }

    /** 一次束绳装配，算出穿行长度、总耗绳与需用绳道数。 */
    fun bind(count: Int, width: Int, height: Int, cords: Int, nowMs: Long): SlatbindFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "nowMs is negative", nowMs)
        }
        if (count < 0 || width < 0 || height < 0 || cords < 0) {
            return markInvalid("negative-value", "count/width/height/cords is negative", nowMs)
        }
        if (count == 0) {
            state = emptyFace(nowMs)
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastMark = SlatbindMark.EMPTY
            lastHint = "count-zero"
            stage = SlatbindStage.Empty
            reason = ""
            return state
        }
        if (width == 0 || height == 0) {
            return markInvalid("zero-dimension", "width or height is zero", nowMs)
        }
        if (cords == 0) {
            return markInvalid("cord-zero", "cords is zero", nowMs)
        }

        var degraded = false
        var effectiveWidth = width
        var effectiveHeight = height
        if (width > WIDE_MAX) {
            effectiveWidth = WIDE_MAX
            degraded = true
        }
        if (height > TALL_MAX) {
            effectiveHeight = TALL_MAX
            degraded = true
        }
        if (degraded) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }

        val passLength = count * effectiveWidth
        val knotExtra = effectiveWidth
        val totalRope = passLength * cords + knotExtra * cords
        val cordsNeeded = cordsNeeded(effectiveHeight)

        state = SlatbindFace(
            count = count,
            width = effectiveWidth,
            height = effectiveHeight,
            cords = cords,
            passLength = passLength,
            totalRope = totalRope,
            cordsNeeded = cordsNeeded,
            nowMs = nowMs,
        )
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = if (degraded) SlatbindMark.CLAMPED else SlatbindMark.READY
        lastHint = if (degraded) "clamped" else ""
        stage = if (degraded) SlatbindStage.Degraded else SlatbindStage.Ready
        reason = ""
        return state
    }

    /** 简高向上取整除以间距；间距为正常量，除数不会为零；至少一道绳。 */
    private fun cordsNeeded(height: Int): Int {
        if (CORD_SPACING <= 0) {
            return 1
        }
        val raw = (height + CORD_SPACING - 1) / CORD_SPACING
        return if (raw < 1) 1 else raw
    }

    private fun onBind(count: Int, width: Int, height: Int, cords: Int, nowMs: Long): SlatbindFace =
        bind(count, width, height, cords, nowMs)

    private fun markInvalid(hint: String, cause: String, nowMs: Long): SlatbindFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = SlatbindMark.INVALID
        lastHint = hint
        stage = SlatbindStage.Failed
        reason = cause
        state = emptyFace(nowMs)
        return state
    }

    private fun onReset(): SlatbindFace {
        state = emptyFace(0L)
        stage = SlatbindStage.Empty
        reason = ""
        lastMark = SlatbindMark.PLAIN
        lastHint = ""
        return state
    }

    private fun emptyFace(nowMs: Long): SlatbindFace = SlatbindFace(
        count = 0,
        width = 0,
        height = 0,
        cords = 0,
        passLength = 0,
        totalRope = 0,
        cordsNeeded = 0,
        nowMs = nowMs,
    )
}
