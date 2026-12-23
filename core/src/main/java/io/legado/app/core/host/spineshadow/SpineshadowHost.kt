package io.legado.app.core.host.spineshadow

/** 水平斜切系数分母：偏移取书脊宽的六分之一。 */
private const val SKEW_DENOM = 6

/** 竖直下沉系数分母：偏移取书脊高的十二分之一。 */
private const val DROP_DENOM = 12

/** 投影长度系数分母：投影长取书脊高的四分之一。 */
private const val LENGTH_DENOM = 4

/**
 * 投影回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的投影快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截或截断原因；正常通过为空串
 */
data class SpineshadowResult(
    val state: SpineshadowState,
    val mark: SpineshadowMark,
    val reason: String,
)

/**
 * 书脊投影宿主（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 投影口径：
 * - 矩形宽高非正或屏界非正落失败态，不改既有快照。
 * - 光源在左投影落右（offsetX 正），光源在右投影落左（offsetX 负），下沉恒为正。
 * - 投影长度沿向下方向展开；左右或上下越界即截断，长度不下探 0，记 clipped。
 */
class SpineshadowHost {

    private var rect: SpineshadowRect = SpineshadowRect(0, 0, 0, 0)
    private var outcome: SpineshadowOutcome = SpineshadowOutcome(0, 0, 0, false)
    private var reason: String = ""
    private var hasInvalid: Boolean = false
    private val recorder = SpineshadowStatsRecorder()

    /** 投递一个投影事件，返回迁移回执。 */
    fun accept(event: SpineshadowEvent): SpineshadowResult {
        recorder.recordEvent()
        return when (event) {
            is SpineshadowEvent.Cast -> onCast(event.rect, event.lightFromLeft, event.screenWidth, event.screenHeight)
            is SpineshadowEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SpineshadowStats = recorder.snapshot()

    /** 当前投影只读快照。 */
    fun state(): SpineshadowState = SpineshadowState(rect, outcome, reason)

    /** 当前宿主显式状态。 */
    fun stage(): SpineshadowStage = refreshStage()

    private fun onCast(
        input: SpineshadowRect,
        lightFromLeft: Boolean,
        screenWidth: Int,
        screenHeight: Int,
    ): SpineshadowResult {
        if (input.width <= 0 || input.height <= 0) {
            recorder.recordInvalid()
            hasInvalid = true
            reason = "书脊矩形宽高非正，投影未受理"
            return SpineshadowResult(state(), SpineshadowMark.INVALID, reason)
        }
        if (screenWidth <= 0 || screenHeight <= 0) {
            recorder.recordInvalid()
            hasInvalid = true
            reason = "屏界尺寸非正，投影未受理"
            return SpineshadowResult(state(), SpineshadowMark.INVALID, reason)
        }
        val sign = if (lightFromLeft) 1 else -1
        val offsetX = sign * (input.width / SKEW_DENOM)
        val offsetY = input.height / DROP_DENOM
        var length = input.height / LENGTH_DENOM
        var clipped = false
        val shadowLeft = input.x + offsetX
        val shadowRight = shadowLeft + input.width
        if (shadowRight > screenWidth) {
            clipped = true
            val over = shadowRight - screenWidth
            length = (length - over).coerceAtLeast(0)
        }
        if (shadowLeft < 0) {
            clipped = true
            val over = -shadowLeft
            length = (length - over).coerceAtLeast(0)
        }
        val shadowBottom = input.y + offsetY + length
        if (shadowBottom > screenHeight) {
            clipped = true
            length = (screenHeight - input.y - offsetY).coerceAtLeast(0)
        }
        if (input.y < 0) {
            clipped = true
        }
        rect = input
        outcome = SpineshadowOutcome(offsetX, offsetY, length, clipped)
        reason = if (clipped) "投影贴界截断后落位" else ""
        recorder.recordCast(clipped)
        val mark = if (clipped) SpineshadowMark.CLAMPED else SpineshadowMark.OK
        return SpineshadowResult(state(), mark, reason)
    }

    private fun onReset(): SpineshadowResult {
        rect = SpineshadowRect(0, 0, 0, 0)
        outcome = SpineshadowOutcome(0, 0, 0, false)
        reason = ""
        hasInvalid = false
        return SpineshadowResult(state(), SpineshadowMark.OK, "")
    }

    private fun refreshStage(): SpineshadowStage = when {
        hasInvalid -> SpineshadowStage.Failed
        else -> SpineshadowStage.Ready
    }
}
