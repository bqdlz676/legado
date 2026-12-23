package io.legado.app.core.host.woodhang

/**
 * 挂孔对位迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、牌高、孔位合法性，非法落 Failed，不抛异常；
 * - 中线 = 牌高 整除 2；偏移 = 孔中心 y 与中线之差的绝对值（手算绝对值，不引浮点）；
 * - 偏孔判定：偏移 > 容差 3；绳长建议 = 孔中心 y + 牌高 整除 4 的预留段。
 */
class WoodhangHost {

    /** 居中容差：偏移不超过该值即视为稳妥，适用牌高为正。 */
    private val centerTolerance: Int = 3

    /** 绳长预留段占牌高的比例分母：预留 = 牌高 整除 4。 */
    private val ropeReserveDivisor: Int = 4

    /** 初始占位面孔：未挂牌。 */
    var state: WoodhangFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WoodhangStage = WoodhangStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WoodhangMark = WoodhangMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WoodhangStats = WoodhangStats.Empty
        private set

    /** 是否完成过至少一次有效挂牌。 */
    private var hungOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WoodhangEvent): WoodhangFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WoodhangEvent.Hang -> onHang(event.holeY, event.tagHeight, event.nowMs)
            WoodhangEvent.Reset -> onReset()
        }
    }

    /** 一次挂孔对位判定，装配对应面孔。 */
    fun hang(holeY: Int, tagHeight: Int, nowMs: Long): WoodhangFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "hang time is negative")
        }
        if (tagHeight <= 0) {
            return markInvalid("non-positive-height", "tag height must be positive")
        }
        if (holeY < 0 || holeY > tagHeight) {
            return markInvalid("hole-out-of-range", "hole y must be 0..tag height")
        }

        hungOnce = true
        val midline = tagHeight / 2
        val offset = if (holeY >= midline) holeY - midline else midline - holeY
        val offCenter = offset > centerTolerance
        val ropeSuggestion = holeY + tagHeight / ropeReserveDivisor

        val face = WoodhangFace(
            holeY = holeY,
            tagHeight = tagHeight,
            holeCenterY = holeY,
            midline = midline,
            offset = offset,
            offCenter = offCenter,
            ropeSuggestion = ropeSuggestion,
            copyKey = if (offCenter) "woodhang.off_center" else "woodhang.balanced",
            prompt = "孔位 $holeY，偏移 $offset",
        )
        state = face

        when {
            offCenter -> {
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = WoodhangMark.DEGRADED
                lastHint = "off-center"
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = WoodhangMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onHang(holeY: Int, tagHeight: Int, nowMs: Long): WoodhangFace =
        hang(holeY, tagHeight, nowMs)

    private fun markInvalid(hint: String, cause: String): WoodhangFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = WoodhangMark.INVALID
        lastHint = hint
        stage = WoodhangStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): WoodhangFace {
        state = emptyFace()
        hungOnce = false
        stage = WoodhangStage.Empty
        reason = ""
        lastMark = WoodhangMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WoodhangStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> WoodhangStage.Degraded
            !hungOnce -> WoodhangStage.Empty
            else -> WoodhangStage.Ready
        }
    }

    private fun emptyFace(): WoodhangFace = WoodhangFace(
        holeY = 0,
        tagHeight = 0,
        holeCenterY = 0,
        midline = 0,
        offset = 0,
        offCenter = false,
        ropeSuggestion = 0,
        copyKey = "",
        prompt = "",
    )
}
